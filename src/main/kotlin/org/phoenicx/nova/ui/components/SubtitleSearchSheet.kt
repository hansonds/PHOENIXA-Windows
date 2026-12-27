package org.phoenicx.nova.ui.components

import org.phoenicx.nova.i18n.tr
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import org.phoenicx.nova.data.MediaStreamInfo
import org.phoenicx.nova.data.RemoteSubs

/**
 * "Find subtitles online" on a movie / episode page: pick a language, pick a result,
 * the server downloads it and it's chosen for playback.
 */
@Composable
fun SubtitleSearchSheet(
    itemId: String,
    mediaSourceId: String?,
    onAdded: (MediaStreamInfo) -> Unit,
    onDismiss: () -> Unit,
) {
    var lang by remember { mutableStateOf<Pair<String, String>?>(null) }
    var results by remember { mutableStateOf<List<RemoteSubs.Result>?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(lang) {
        val l = lang ?: return@LaunchedEffect
        results = null; message = null
        val (list, err) = RemoteSubs.search(itemId, l.first)
        results = list
        message = err ?: if (list.isEmpty()) tr("No {0} subtitles found. (Your server needs the OpenSubtitles plugin.)", org.phoenicx.nova.i18n.I18n.spoken(l.second)) else null
    }

    val l = lang
    when {
        busy -> OptionSheet(
            tr("Adding subtitles…"),
            listOf(SheetOption(message ?: tr("Downloading to your server…"), tr("This takes a few seconds"), false)),
            onSelect = { }, onDismiss = { },
        )

        l == null -> OptionSheet(
            tr("Find subtitles"),
            RemoteSubs.languages.map { SheetOption(org.phoenicx.nova.i18n.I18n.spoken(it.second), "", false) },
            onSelect = { i -> lang = RemoteSubs.languages[i] },
            onDismiss = onDismiss,
        )

        else -> {
            val list = results
            val opts = buildList {
                when {
                    list == null -> add(SheetOption(tr("Searching…"), "", false))
                    message != null -> add(SheetOption(message!!, "", false))
                    else -> list.forEach { add(SheetOption(it.name, it.detail, false)) }
                }
                add(SheetOption(tr("Other language"), "", false))
            }
            OptionSheet(
                tr("{0} subtitles", org.phoenicx.nova.i18n.I18n.spoken(l.second)),
                opts,
                onSelect = { i ->
                    if (i == opts.lastIndex) { lang = null; return@OptionSheet }
                    val r = list?.takeIf { message == null }?.getOrNull(i) ?: return@OptionSheet
                    busy = true; message = null
                    scope.launch {
                        val (added, err) = RemoteSubs.download(itemId, mediaSourceId, r)
                        busy = false
                        if (added != null) onAdded(added) else message = err
                    }
                },
                onDismiss = { lang = null },
            )
        }
    }
}
