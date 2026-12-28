; PHOENIXA for Windows: the installer (Inno Setup 6). Built by .github/workflows/build.yml:
;   iscc /DAppVer=1.6.0 /DSource=<folder with PHOENIXA.exe> installer\PHOENIXA.iss
#ifndef AppVer
  #define AppVer "0.0.0"
#endif
#ifndef Source
  #define Source "..\build\compose\binaries\main\app\PHOENIXA"
#endif

[Setup]
AppId={{B7C1E0A4-52B6-4E0B-9C59-6D1B9E6F0A21}
AppName=PHOENIXA
AppVersion={#AppVer}
AppVerName=PHOENIXA {#AppVer}
AppPublisher=Hanson D
AppPublisherURL=https://phoenicx.org
AppSupportURL=https://github.com/hansonds/PHOENIXA-Windows
AppUpdatesURL=https://github.com/hansonds/PHOENIXA-Windows/releases/latest
AppCopyright=© 2026 Hanson D (phoenicx.org)
VersionInfoVersion={#AppVer}
VersionInfoDescription=PHOENIXA Setup
; For the person who installs it, without asking for an administrator
PrivilegesRequired=lowest
DefaultDirName={localappdata}\Programs\PHOENIXA
DisableWelcomePage=no
DisableDirPage=auto
DisableProgramGroupPage=yes
DisableReadyPage=no
UsePreviousAppDir=yes
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
MinVersion=10.0.17763
; (PHOENIXA is closed by the code below, so nothing is in use)
CloseApplications=no
RestartApplications=no
SetupMutex=PHOENIXA-Setup
SetupLogging=yes
WizardStyle=modern
WizardImageFile=side-100.bmp,side-150.bmp,side-200.bmp
WizardSmallImageFile=small-100.bmp,small-150.bmp,small-200.bmp
SetupIconFile=..\src\main\resources\icons\phoenixa.ico
UninstallDisplayIcon={app}\PHOENIXA.exe
UninstallDisplayName=PHOENIXA
OutputDir=..
OutputBaseFilename=PHOENIXA-Windows-Setup
Compression=lzma2/max
SolidCompression=yes
LZMANumBlockThreads=4

[Messages]
WelcomeLabel1=Welcome to PHOENIXA
WelcomeLabel2=This installs [name/ver] on your computer.%n%nAn older PHOENIXA is removed first, by itself. Your sign-in, settings and downloads stay.%n%nIf PHOENIXA is open, it will be closed.
FinishedHeadingLabel=PHOENIXA is ready
FinishedLabel=PHOENIXA is installed. You can start it from the Start menu or the desktop.
FinishedLabelNoIcons=PHOENIXA is installed.

[Tasks]
Name: desktopicon; Description: "Put PHOENIXA on the &desktop"

[InstallDelete]
; Nothing of the version before stays behind
Type: filesandordirs; Name: "{app}\app"
Type: filesandordirs; Name: "{app}\runtime"

[Files]
Source: "{#Source}\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs

[Icons]
Name: "{autoprograms}\PHOENIXA"; Filename: "{app}\PHOENIXA.exe"; WorkingDir: "{app}"
Name: "{autodesktop}\PHOENIXA"; Filename: "{app}\PHOENIXA.exe"; WorkingDir: "{app}"; Tasks: desktopicon

[Run]
Filename: "{app}\PHOENIXA.exe"; Description: "Start PHOENIXA"; Flags: nowait postinstall skipifsilent

[UninstallDelete]
Type: filesandordirs; Name: "{app}\app"
Type: filesandordirs; Name: "{app}\runtime"
Type: dirifempty; Name: "{app}"

[Code]
const
  UninstallKey = 'Software\Microsoft\Windows\CurrentVersion\Uninstall';

function Run(Exe, Params: String): Integer;
begin
  if not Exec(Exe, Params, '', SW_HIDE, ewWaitUntilTerminated, Result) then Result := -1;
end;

function Running(): Boolean;
begin
  { find returns 0 when the name is in the list }
  Result := Run(ExpandConstant('{cmd}'), '/C tasklist /FI "IMAGENAME eq PHOENIXA.exe" /NH | find /I "PHOENIXA.exe"') = 0;
end;

{ Closes PHOENIXA as its own X does (a film's place is saved); only when that doesn't help, the hard way }
function ClosePhoenixa(): Boolean;
var N: Integer;
begin
  if Running() then begin
    Log('PHOENIXA is open: closing it');
    Run(ExpandConstant('{sys}\taskkill.exe'), '/IM PHOENIXA.exe');
    for N := 1 to 16 do if Running() then Sleep(500);
    if Running() then begin
      Run(ExpandConstant('{sys}\taskkill.exe'), '/F /T /IM PHOENIXA.exe');
      for N := 1 to 10 do if Running() then Sleep(500);
    end;
    Sleep(700);
  end;
  Result := not Running();
end;

{ ---- The first installer (an MSI package) put the program into the folder of the downloads, and its removal could
  stop with an error. It is removed here quietly; whatever is left of it is cleared away, and the downloads stay. ---- }

function DataDir(): String; begin Result := ExpandConstant('{localappdata}\PHOENIXA'); end;
function SafeDir(): String; begin Result := ExpandConstant('{localappdata}\PHOENIXA-keep'); end;

function MoveAway(Name: String): Boolean;
begin
  Result := True;
  if DirExists(DataDir() + '\' + Name) then begin
    ForceDirectories(SafeDir());
    Result := RenameFile(DataDir() + '\' + Name, SafeDir() + '\' + Name);
    Log('Kept aside: ' + Name + ' ' + IntToStr(Ord(Result)));
  end;
end;

procedure BringBack(Name: String);
begin
  if DirExists(SafeDir() + '\' + Name) then begin
    ForceDirectories(DataDir());
    if DirExists(DataDir() + '\' + Name) then RemoveDir(DataDir() + '\' + Name);
    if not RenameFile(SafeDir() + '\' + Name, DataDir() + '\' + Name) then Log('Could not bring back ' + Name);
  end;
end;

{ Windows Installer keeps a product under its number with the digits in another order }
function Packed(Guid: String): String;
var S: String; I: Integer;
begin
  S := Guid; StringChangeEx(S, '{', '', True); StringChangeEx(S, '}', '', True); StringChangeEx(S, '-', '', True);
  Result := '';
  if Length(S) <> 32 then exit;
  for I := 8 downto 1 do Result := Result + S[I];
  for I := 12 downto 9 do Result := Result + S[I];
  for I := 16 downto 13 do Result := Result + S[I];
  for I := 0 to 7 do Result := Result + S[18 + I * 2] + S[17 + I * 2];
end;

procedure ClearFolder(Dir: String);
begin
  if (Dir = '') or not FileExists(AddBackslash(Dir) + 'PHOENIXA.exe') then exit;
  Log('Clearing what is left in ' + Dir);
  DelTree(AddBackslash(Dir) + 'app', True, True, True);
  DelTree(AddBackslash(Dir) + 'runtime', True, True, True);
  DeleteFile(AddBackslash(Dir) + 'PHOENIXA.exe');
  DeleteFile(AddBackslash(Dir) + 'PHOENIXA.ico');
  RemoveDir(Dir);
end;

procedure RemoveOld(Root: Integer; Key: String);
var Place: String; Code, I: Integer; P: String; Values: TArrayOfString; Gone: Boolean;
begin
  RegQueryStringValue(Root, UninstallKey + '\' + Key, 'InstallLocation', Place);
  Code := Run(ExpandConstant('{sys}\msiexec.exe'), '/x ' + Key + ' /qn /norestart REBOOT=ReallySuppress MSIRESTARTMANAGERCONTROL=Disable');
  Log('Old PHOENIXA ' + Key + ' (' + Place + '): Windows Installer said ' + IntToStr(Code));
  if (Code = 0) or (Code = 3010) or (Code = 1641) then exit;
  { It couldn't: without it, then }
  ClearFolder(Place);
  P := Packed(Key);
  { (For one person's installation the entry can be in either place) }
  RegDeleteKeyIncludingSubkeys(Root, UninstallKey + '\' + Key);
  Gone := not RegKeyExists(Root, UninstallKey + '\' + Key);
  Log('Old PHOENIXA: its entry in Windows'' list removed: ' + IntToStr(Ord(Gone)));
  if P <> '' then begin
    RegDeleteKeyIncludingSubkeys(HKCU, 'Software\Microsoft\Installer\Products\' + P);
    RegDeleteKeyIncludingSubkeys(HKCU, 'Software\Microsoft\Installer\Features\' + P);
    if RegGetSubkeyNames(HKCU, 'Software\Microsoft\Installer\UpgradeCodes', Values) then
      for I := 0 to GetArrayLength(Values) - 1 do
        RegDeleteValue(HKCU, 'Software\Microsoft\Installer\UpgradeCodes\' + Values[I], P);
  end;
  { Its entry belongs to the administrator: Windows asks once for permission. Without it only that entry stays in the list }
  if not Gone and not WizardSilent() then begin
    if ShellExec('runas', ExpandConstant('{cmd}'), '/C msiexec /x ' + Key + ' /qn /norestart & reg delete "HKLM\' + UninstallKey + '\' + Key + '" /f /reg:64 & reg delete "HKLM\Software\Classes\Installer\Products\' + P + '" /f /reg:64',
      '', SW_HIDE, ewWaitUntilTerminated, Code) then Log('With permission: ' + IntToStr(Code)) else Log('No permission given');
    ClearFolder(Place);
  end;
end;

function FindOld(Root: Integer; Remove: Boolean): Boolean;
var Names: TArrayOfString; I: Integer; Name: String; Msi: Cardinal;
begin
  Result := False;
  if not RegGetSubkeyNames(Root, UninstallKey, Names) then exit;
  for I := 0 to GetArrayLength(Names) - 1 do
    if (Length(Names[I]) = 38) and RegQueryStringValue(Root, UninstallKey + '\' + Names[I], 'DisplayName', Name) and (Name = 'PHOENIXA')
      and RegQueryDWordValue(Root, UninstallKey + '\' + Names[I], 'WindowsInstaller', Msi) and (Msi = 1) then begin
      Result := True;
      if Remove then RemoveOld(Root, Names[I]);
    end;
end;

function PrepareToInstall(var NeedsRestart: Boolean): String;
var Old: Boolean;
begin
  Result := '';
  if not ClosePhoenixa() then begin
    Result := 'PHOENIXA is still open and could not be closed. Please close it and press Try again.';
    exit;
  end;
  { (Left from a setup that was interrupted) }
  BringBack('downloads'); BringBack('cache');
  Old := FindOld(HKCU, False) or FindOld(HKLM64, False) or FindOld(HKLM32, False);
  if Old or FileExists(DataDir() + '\PHOENIXA.exe') then begin
    WizardForm.PreparingLabel.Visible := True;
    WizardForm.PreparingLabel.Caption := 'Removing the older PHOENIXA. Your sign-in, settings and downloads stay…';
    WizardForm.Refresh;
    if not MoveAway('downloads') then begin
      BringBack('downloads');
      Result := 'Another program is using PHOENIXA''s downloads folder. Please close it and press Try again.';
      exit;
    end;
    MoveAway('cache');
    FindOld(HKCU, True); FindOld(HKLM64, True); FindOld(HKLM32, True);
    ClearFolder(DataDir());
    { Its shortcuts }
    DelTree(ExpandConstant('{userprograms}\PHOENIXA'), True, True, True);
    DeleteFile(ExpandConstant('{userdesktop}\PHOENIXA.lnk'));
    BringBack('downloads'); BringBack('cache');
  end;
  RemoveDir(SafeDir());
end;

{ ---- Removing PHOENIXA ---- }

function InitializeUninstall(): Boolean;
begin
  Result := ClosePhoenixa();
  if not Result then SuppressibleMsgBox('PHOENIXA is still open. Please close it first.', mbError, MB_OK, IDOK);
end;

procedure CurUninstallStepChanged(CurUninstallStep: TUninstallStep);
begin
  if CurUninstallStep = usPostUninstall then
    if SuppressibleMsgBox('Also delete your sign-in, settings and downloaded films from this computer?' + #13#10#13#10 +
      'Choose No if you will install PHOENIXA again.', mbConfirmation, MB_YESNO or MB_DEFBUTTON2, IDNO) = IDYES then begin
      DelTree(ExpandConstant('{userappdata}\PHOENIXA'), True, True, True);
      DelTree(DataDir(), True, True, True);
    end;
end;
