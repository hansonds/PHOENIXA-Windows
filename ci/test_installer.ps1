# Installs, updates, repairs and removes PHOENIXA the way people do. Prints PASS / FAIL lines (read by the workflow).
param([string]$Setup, [string]$OldMsi)
$ErrorActionPreference = "Continue"
$fails = 0
function Ok($name, $cond, $detail = "") { if (-not $cond) { $script:fails++ }; "INSTALLTEST " + $(if ($cond) { "PASS" } else { "FAIL" }) + " $name · $detail" }
$new = "$env:LOCALAPPDATA\Programs\PHOENIXA"; $data = "$env:LOCALAPPDATA\PHOENIXA"
$start = [Environment]::GetFolderPath("Programs"); $desk = [Environment]::GetFolderPath("Desktop")
function Entries { Get-ChildItem "HKCU:\Software\Microsoft\Windows\CurrentVersion\Uninstall", "HKLM:\Software\Microsoft\Windows\CurrentVersion\Uninstall" -ErrorAction SilentlyContinue | Get-ItemProperty | Where-Object { $_.DisplayName -eq "PHOENIXA" } }
function Install($more = "") {
  $log = "$env:RUNNER_TEMP\setup.log"; Remove-Item $log -ErrorAction SilentlyContinue
  $sw = [Diagnostics.Stopwatch]::StartNew()
  $p = Start-Process $Setup "/VERYSILENT /SUPPRESSMSGBOXES /NORESTART /LOG=`"$log`" $more" -PassThru; $null = $p.WaitForExit(300000)
  Get-Content $log -ErrorAction SilentlyContinue | Select-String "Old PHOENIXA|Kept aside|closing it|Clearing|Could not|error|failed" | ForEach-Object { Write-Host "INSTALLTEST   $_" }
  Write-Host "INSTALLTEST   exit $($p.ExitCode) in $([math]::Round($sw.Elapsed.TotalSeconds)) s"
  $p.ExitCode
}
function Works($name) {
  $p = Start-Process "$new\PHOENIXA.exe" -PassThru; Start-Sleep 12
  $w = Get-Process PHOENIXA -ErrorAction SilentlyContinue | Where-Object { $_.MainWindowHandle -ne 0 }
  Ok "$name starts" ($null -ne $w)
}
function Shot($name) {
  Add-Type -AssemblyName System.Drawing, System.Windows.Forms
  $b = [System.Windows.Forms.Screen]::PrimaryScreen.Bounds; $i = New-Object System.Drawing.Bitmap $b.Width, $b.Height
  [System.Drawing.Graphics]::FromImage($i).CopyFromScreen($b.Location, [System.Drawing.Point]::Empty, $b.Size)
  $s = New-Object IO.MemoryStream; $i.Save($s, [System.Drawing.Imaging.ImageFormat]::Jpeg); $t = [Convert]::ToBase64String($s.ToArray())
  $n = [math]::Ceiling($t.Length / 8000); for ($k = 0; $k -lt $n; $k++) { "SHOT|$name|$k|$n|" + $t.Substring($k * 8000, [math]::Min(8000, $t.Length - $k * 8000)) }
}
# 0. As an ordinary person, not an administrator (as on most computers)
function Plain($what) { runas /trustlevel:0x20000 $what | Out-Null; Start-Sleep 5; foreach ($i in 1..60) { if (-not (Get-Process PHOENIXA-Windows-Setup*, msiexec -ErrorAction SilentlyContinue | Where-Object { $_.SessionId -ne 0 })) { break }; Start-Sleep 2 }; Start-Sleep 2 }
if ($OldMsi -and (Test-Path $OldMsi)) {
  Start-Process msiexec "/i `"$OldMsi`" /qn" -Wait   # (that one needed an administrator)
  "INSTALLTEST   ordinary person, old MSI: entries $(@(Entries).Count) in $((Entries).PSParentPath), exe $(Test-Path "$data\PHOENIXA.exe")"
  New-Item -ItemType Directory -Force "$data\downloads\film" | Out-Null; Set-Content "$data\downloads\film\a.mkv" "film"
}
$log = "$env:RUNNER_TEMP\plain.log"
Plain "$Setup /VERYSILENT /SUPPRESSMSGBOXES /NORESTART /LOG=$log"
Get-Content $log -ErrorAction SilentlyContinue | Select-String "User privileges|Old PHOENIXA|Kept aside|Clearing|Could not|rror|succeeded" | Where-Object { $_ -notmatch "Dest filename" } | ForEach-Object { "INSTALLTEST   $_" }
Ok "ordinary person: installed" (Test-Path "$new\PHOENIXA.exe") "$(@(Entries).Count) entries"
Ok "ordinary person: the older version is gone" (-not (Test-Path "$data\PHOENIXA.exe") -and (-not $OldMsi -or -not (Test-Path $OldMsi) -or (Test-Path "$data\downloads\film\a.mkv")))
Plain "$new\unins000.exe /VERYSILENT /SUPPRESSMSGBOXES"; Start-Sleep 5
Ok "ordinary person: removed" (-not (Test-Path "$new\PHOENIXA.exe"))
if ($OldMsi -and (Test-Path $OldMsi)) { Start-Process msiexec "/x `"$OldMsi`" /qn" -Wait; "INSTALLTEST   entries now $(@(Entries).Count)" }
# 1. Over the older MSI version, with downloads in its folder
if ($OldMsi -and (Test-Path $OldMsi)) {
  foreach ($broken in $false, $true) {
    $how = if ($broken) { "damaged older version" } else { "older version" }
    $p = Start-Process msiexec "/i `"$OldMsi`" /qn" -PassThru -Wait; "INSTALLTEST   old MSI: exit $($p.ExitCode), entries $(@(Entries).Count) in $((Entries).PSParentPath), exe $(Test-Path "$data\PHOENIXA.exe")"
    New-Item -ItemType Directory -Force "$data\downloads\film" | Out-Null; Set-Content "$data\downloads\film\a.mkv" "film"
    if ($broken) {
      # Its uninstall can't work any more: the kept package is gone
      Get-ChildItem C:\Windows\Installer -Filter *.msi -Force | Where-Object { $_.LastWriteTime -gt (Get-Date).AddMinutes(-10) -or $_.Length -gt 100MB } | Remove-Item -Force
      Move-Item $OldMsi "$OldMsi.away"
    } else { Start-Process "$data\PHOENIXA.exe"; Start-Sleep 8 }
    $c = Install
    Ok "over the $how" ($c -eq 0 -and (Test-Path "$new\PHOENIXA.exe")) "exit $c"
    Ok "$how is gone" (@(Entries).Count -eq 1 -and -not (Test-Path "$data\PHOENIXA.exe") -and -not (Test-Path "$data\app")) "$(@(Entries).Count) entries; left: $((Get-ChildItem $data -ErrorAction SilentlyContinue).Name -join ', ')"
    Ok "downloads stay" ((Get-Content "$data\downloads\film\a.mkv" -ErrorAction SilentlyContinue) -eq "film")
    Ok "one shortcut each" ((Test-Path "$start\PHOENIXA.lnk") -and -not (Test-Path "$start\PHOENIXA") -and (Test-Path "$desk\PHOENIXA.lnk"))
    if (-not $broken) { Works "after replacing the older version" }
    $u = Start-Process "$new\unins000.exe" "/VERYSILENT /SUPPRESSMSGBOXES" -PassThru; $null = $u.WaitForExit(120000); Start-Sleep 3
    Ok "removed" (-not (Test-Path $new) -and @(Entries).Count -eq 0 -and (Test-Path "$data\downloads\film\a.mkv") -and -not (Test-Path "$desk\PHOENIXA.lnk"))
  }
}
# 2. New computer, then the same version again while PHOENIXA is open, then remove and install again
$c = Install; Ok "first install" ($c -eq 0 -and (Test-Path "$new\PHOENIXA.exe")) "exit $c"
Works "first install"
Set-Content "$new\app\old-left-over.jar" "x"
$c = Install; Ok "again while it is open" ($c -eq 0 -and @(Entries).Count -eq 1 -and -not (Test-Path "$new\app\old-left-over.jar")) "exit $c"
Works "after the update"
$u = Start-Process "$new\unins000.exe" "/VERYSILENT /SUPPRESSMSGBOXES" -PassThru; $null = $u.WaitForExit(120000); Start-Sleep 3
Ok "uninstall while it is open" (-not (Test-Path $new) -and @(Entries).Count -eq 0) "$(Get-ChildItem $new -Recurse -ErrorAction SilentlyContinue | Select-Object -First 5)"
$c = Install; Ok "installed after removing" ($c -eq 0 -and (Test-Path "$new\PHOENIXA.exe")) "exit $c"
$null = (Start-Process "$new\unins000.exe" "/VERYSILENT /SUPPRESSMSGBOXES" -PassThru).WaitForExit(120000); Start-Sleep 3
# 3. Into a folder on another drive (where the MSI stopped with "Could not set file security")
if (Test-Path D:\) {
  $c = Install '/DIR="D:\My Programs\PHOENIXA"'; Ok "on another drive" ($c -eq 0 -and (Test-Path "D:\My Programs\PHOENIXA\PHOENIXA.exe")) "exit $c"
  $c = Install; Ok "update stays on that drive" ($c -eq 0 -and (Test-Path "D:\My Programs\PHOENIXA\PHOENIXA.exe") -and -not (Test-Path $new)) "exit $c"
  $null = (Start-Process "D:\My Programs\PHOENIXA\unins000.exe" "/VERYSILENT /SUPPRESSMSGBOXES" -PassThru).WaitForExit(120000); Start-Sleep 3
  Ok "removed from there" (-not (Test-Path "D:\My Programs\PHOENIXA"))
}
# 4. By hand, page by page
Get-Process PHOENIXA -ErrorAction SilentlyContinue | Stop-Process -Force
$p = Start-Process $Setup -PassThru; Start-Sleep 8
$ws = New-Object -ComObject WScript.Shell
$t = Get-Process | Where-Object { $_.MainWindowTitle -like "*PHOENIXA*" } | Select-Object -First 1
if ($t) { $null = $ws.AppActivate($t.Id) }; Start-Sleep 1; Shot "I1-welcome"
foreach ($n in "I2-folder", "I3-tasks", "I4-ready") { $ws.SendKeys("{ENTER}"); Start-Sleep 2; Shot $n }
$ws.SendKeys("{ENTER}"); Start-Sleep 3; Shot "I5-installing"
foreach ($i in 1..40) { if ((Get-Process | Where-Object { $_.MainWindowTitle -like "*PHOENIXA*" }) -and (Test-Path "$new\unins000.exe")) { break }; Start-Sleep 2 }; Start-Sleep 15
Shot "I6-finished"; $ws.SendKeys("{ENTER}"); Start-Sleep 14; Shot "I7-started"
Ok "by hand" ((Test-Path "$new\PHOENIXA.exe") -and $null -ne (Get-Process PHOENIXA -ErrorAction SilentlyContinue))
Get-Process PHOENIXA -ErrorAction SilentlyContinue | Stop-Process -Force
"INSTALLTEST DONE failures=$fails"
if ($fails) { exit 1 }
