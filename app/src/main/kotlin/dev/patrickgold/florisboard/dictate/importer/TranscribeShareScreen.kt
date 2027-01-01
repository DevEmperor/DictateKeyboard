/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.importer

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import android.content.res.Configuration
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import android.widget.Toast
import dev.patrickgold.florisboard.app.settings.dictate.AudioPlaybackRow
import dev.patrickgold.florisboard.app.settings.dictate.rememberAudioPlayer
import dev.patrickgold.florisboard.dictate.ActiveTranscription
import dev.patrickgold.florisboard.dictate.DictateLanguages
import dev.patrickgold.florisboard.dictate.data.history.DictateHistorySource
import dev.patrickgold.florisboard.dictate.data.history.DictateHistoryStore
import dev.patrickgold.florisboard.dictate.data.prompts.PromptModel
import dev.patrickgold.florisboard.dictate.data.prompts.PromptsDatabaseHelper
import dev.patrickgold.florisboard.dictate.data.prompts.snippetBody
import dev.patrickgold.florisboard.dictate.dictateProxyConfig
import dev.patrickgold.florisboard.dictate.provider.DictateRewording
import dev.patrickgold.florisboard.dictate.provider.OpenAiCompatibleClient
import dev.patrickgold.florisboard.dictate.provider.ProviderRegistry
import dev.patrickgold.florisboard.dictate.provider.RewordingBlocker
import dev.patrickgold.florisboard.dictate.provider.TranscriptionApi
import dev.patrickgold.florisboard.dictate.provider.chatModelFor
import dev.patrickgold.florisboard.dictate.provider.rewordingBlocker
import dev.patrickgold.florisboard.dictate.provider.rewordingKeyFor
import dev.patrickgold.florisboard.dictate.report.ProblemLog
import dev.patrickgold.florisboard.dictate.report.engineForReport
import dev.patrickgold.florisboard.dictate.rewordingReasoningWire
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import dev.patrickgold.jetpref.material.ui.JetPrefAlertDialog
import org.florisboard.lib.compose.florisDialogScroll
import org.florisboard.lib.compose.stringRes
import java.io.File

/**
 * The screen a shared voice message lands on (issue #301).
 *
 * It starts transcribing on its own. Sharing a file to a transcriber has already said what should
 * happen to it; a second button would be a toll on a decision the user has made twice by then. What
 * the screen adds over committing at a cursor is everything after the transcript: playback while
 * reading it, and a prompt from the library applied to it — for a ten-minute voice message the
 * summary is the payload, not the words.
 */
@Composable
fun TranscribeShareScreen(uris: List<Uri>, onClose: () -> Unit) {
    val context = LocalContext.current
    val prefs by FlorisPreferenceStore
    val scope = rememberCoroutineScope()

    var audio by remember { mutableStateOf<File?>(null) }
    var info by remember { mutableStateOf<SharedFileInfo?>(null) }
    var text by remember { mutableStateOf("") }
    /** The transcript before a prompt rewrote it — both stay visible, as in the history (#240). */
    var original by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(true) }
    /** The one-line note for a rewording running over a transcript that is already on screen. */
    var status by remember { mutableStateOf("") }
    /** Which step the import is on, shown as one line over the progress bar (issue #337). */
    var progress by remember { mutableStateOf(ImportProgress(ImportStage.COPY)) }
    /** Only picks the wording of the preparing step: unpacking a video, or getting audio ready. */
    var fromVideo by remember { mutableStateOf(false) }
    /** Who will be doing the transcribing, read fresh whenever a run starts — the user may have gone to
     *  the provider settings and changed it in between. */
    var providerLabel by remember { mutableStateOf("") }
    var onDeviceProvider by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    /** What this file is transcribed in: the screen's own pick, remembered for the next one (issue #461). */
    var language by remember {
        mutableStateOf(
            DictateLanguages.forImport(prefs.dictate.importLanguage.get(), prefs.dictate.activeInputLanguage.get())
        )
    }
    var job by remember { mutableStateOf<Job?>(null) }
    val prompts = remember { mutableStateOf<List<PromptModel>>(emptyList()) }

    val skipped = (uris.size - 1).coerceAtLeast(0)
    /** Whether the failure is one the provider settings can fix, rather than a network hiccup. */
    var needsKey by remember { mutableStateOf(false) }
    var promptMenuOpen by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var activeMatch by remember { mutableStateOf(0) }
    var copied by remember { mutableStateOf(false) }
    /** Recomputed from the text and the query, so an edit while searching keeps the hits honest. */
    val matches = remember(text, query) { findMatches(text, query) }

    // The copy button says so for a moment and then goes back to being a button. Long enough to be
    // read, short enough that it is never the label you find when you look again.
    LaunchedEffect(copied) {
        if (copied) {
            delay(2200)
            copied = false
        }
    }

    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val ok = runCatching {
            context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) } != null
        }.getOrDefault(false)
        Toast.makeText(
            context,
            if (ok) R.string.dictate__import_saved else R.string.dictate__import_save_failed,
            Toast.LENGTH_SHORT,
        ).show()
    }

    /**
     * Moves a progress report onto the main thread before it touches state.
     *
     * Every one of them arrives from somewhere else: the copy runs on an IO thread and the upload count
     * comes off OkHttp's own writer. [scope] belongs to the composition, so launching on it is the hop.
     */
    fun report(update: ImportProgress) {
        scope.launch { progress = update }
    }

    /** Reads the provider this file's language goes to into the two things the step list shows about it. */
    fun refreshProvider() {
        val account = ImportTranscriber.accountFor(context, prefs, language)
        val preset = ImportTranscriber.presetFor(account)
        providerLabel = account.displayName.ifBlank { preset.displayName }
        onDeviceProvider = preset.transcriptionApi == TranscriptionApi.LOCAL_ONDEVICE
    }

    fun run() {
        val file = audio ?: return
        job?.cancel()
        error = null
        needsKey = false
        // A run replaces whatever transcript is on screen, so it shows its progress the way the first one
        // did. Kept on screen, the old text sat under a "Rewording…" line that described nothing that was
        // happening — and after a language switch it is the wrong language anyway.
        text = ""
        original = ""
        searching = false
        query = ""
        val lang = language
        val account = ImportTranscriber.accountFor(context, prefs, lang)
        refreshProvider()
        if (account.apiKey.isBlank() && account.requiresCredential) {
            // Checked before the file is touched: failing at the upload would say the same thing three
            // seconds later and with a worse message. Asked of what the provider needs, as the keyboard
            // does: the on-device engine, Ollama and a server of the user's own have no key, and a
            // keyless one used to be refused here with "No API key set" while it dictated fine.
            busy = false
            needsKey = true
            error = context.getString(R.string.dictate__error_no_api_key)
            return
        }
        busy = true
        // Retry arrives here too, with the copy long finished, so the line starts at the first step
        // that still has work in it. The transcriber overwrites this on its own within a moment.
        progress = ImportProgress(
            if (ImportTranscriber.preparesFor(file, account.providerId, onDeviceProvider)) {
                ImportStage.PREPARE
            } else if (onDeviceProvider) {
                ImportStage.TRANSCRIBE
            } else {
                ImportStage.UPLOAD
            }
        )
        job = scope.launch {
            val self = coroutineContext[Job]
            try {
                val result = ImportTranscriber.transcribe(context, prefs, file, lang) { report(it) }
                progress = ImportProgress(ImportStage.FINISH)
                original = ""
                // Kept like every other dictation, so closing this screen does not lose the transcript.
                // Wrapped, because a history write that fails must not take the transcript with it: the
                // text is the thing the user came for, the log entry is bookkeeping.
                //
                // "Like every other dictation" now includes honouring the opt-in, which this path used to
                // skip: it logged even with history switched off. That was a stray row until the folder
                // export (issue #379) turned the same omission into files appearing on someone's disk.
                withContext(Dispatchers.IO) {
                    if (prefs.dictate.historyEnabled.get()) runCatching {
                        val account = ImportTranscriber.accountFor(context, prefs, lang)
                        val preset = ImportTranscriber.presetFor(account)
                        DictateHistoryStore.record(
                            context = context,
                            prefs = prefs,
                            text = result,
                            providerId = account.providerId,
                            providerName = account.displayName.ifBlank { preset.displayName },
                            model = ImportTranscriber.modelFor(context, account, lang),
                            language = lang.takeIf { it != DictateLanguages.DETECT } ?: "",
                            durationSecs = info?.durationSecs ?: 0L,
                            source = DictateHistorySource.IMPORT,
                            reworded = false,
                            audioFile = file,
                        )
                    }
                }
                text = result
            } catch (c: CancellationException) {
                throw c
            } catch (e: ImportTranscriber.NoSpeechException) {
                error = context.getString(R.string.dictate__no_speech_detected)
            } catch (e: Exception) {
                ProblemLog.add(
                    "transcription, shared file", e,
                    ImportTranscriber.accountFor(context, prefs, lang)
                        .let { engineForReport(it, ImportTranscriber.modelFor(context, it, lang)) },
                )
                error = e.message ?: context.getString(R.string.dictate__file_read_error)
            } finally {
                // A language switch cancels this run and starts the next before this block gets to run.
                // By then the screen belongs to the new run, and switching it to idle would leave a blank
                // middle until the new transcript arrives.
                if (job === self) {
                    busy = false
                    status = ""
                }
            }
        }
    }

    /**
     * Another language for this file (issue #461): remembered for the next shared file, and a file that
     * is already here is transcribed again in it. One still being copied simply starts in it.
     */
    fun pickLanguage(code: String) {
        if (code == language) return
        language = code
        scope.launch { prefs.dictate.importLanguage.set(code) }
        run()
    }

    // Copy the file out of the temporary grant first, then start. Both happen once per screen.
    LaunchedEffect(uris) {
        val uri = uris.firstOrNull()
        if (uri == null) {
            busy = false
            error = context.getString(R.string.dictate__import_no_file)
            return@LaunchedEffect
        }
        // Name and size first, without moving a byte: the name is what says whether there is a video
        // to unpack, and the copy that follows can then report its own progress against the size
        // (issue #337).
        val header = withContext(Dispatchers.IO) { readSharedFileHeader(context, uri) }
        refreshProvider()
        fromVideo = ImportStages.looksLikeVideo(header.displayName)
        progress = ImportProgress(ImportStage.COPY, fraction = 0f)
        val copied = withContext(Dispatchers.IO) {
            copySharedFile(context, uri, header) { moved, total ->
                report(
                    ImportProgress(
                        stage = ImportStage.COPY,
                        fraction = if (total > 0L) (moved.toFloat() / total).coerceIn(0f, 1f) else null,
                    )
                )
            }
        }
        if (copied == null) {
            busy = false
            error = context.getString(R.string.dictate__file_read_error)
            return@LaunchedEffect
        }
        if (!copied.second.hasAudio) {
            // The filter accepts unknown types so voice notes get through; this is where the ones
            // that are not audio stop, before a byte leaves the phone.
            copied.first.delete()
            busy = false
            error = context.getString(R.string.dictate__import_not_audio)
            return@LaunchedEffect
        }
        audio = copied.first
        info = copied.second
        prompts.value = withContext(Dispatchers.IO) {
            // Snippets insert literal text and have nothing to say about a transcript.
            PromptsDatabaseHelper.getInstance(context).getAll().filter { it.snippetBody() == null }
        }
        run()
    }

    fun applyPrompt(prompt: PromptModel) {
        val body = prompt.prompt?.takeIf { it.isNotBlank() } ?: return
        job?.cancel()
        error = null
        busy = true
        status = context.getString(R.string.dictate__status_rewording)
        job = scope.launch {
            try {
                val before = text
                val result = rewordWith(context, prompt, body, before)
                original = before
                text = result
            } catch (c: CancellationException) {
                throw c
            } catch (_: RewordingNotSetUpException) {
                openSettings(context, "settings/dictate/rewording/setup")
            } catch (e: Exception) {
                // A toast, because [error] is drawn in place of the transcript, and there is one by now.
                Toast.makeText(
                    context,
                    e.message ?: context.getString(R.string.dictate__notice_rewording_failed),
                    Toast.LENGTH_LONG,
                ).show()
            } finally {
                busy = false
                status = ""
            }
        }
    }

    /*
     * Two arrangements out of the same pieces.
     *
     * Portrait stacks them: header, player, transcript, footer. Landscape has the opposite problem —
     * almost no height, plenty of width — so the header, the player and the buttons move into a
     * narrow left column with the buttons two to a row, and the transcript takes the rest at full
     * height. Left to right that is still the file first and its text second, which is the order one
     * thinks in.
     *
     * The player state is made **here**, above the branch, and passed down. Made inside a branch it
     * would be disposed and released every time the phone turned, which is exactly what stopped the
     * playback on rotation.
     */
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val player = rememberAudioPlayer(audio?.absolutePath, preload = true) {
        Toast.makeText(context, R.string.dictate__history_audio_missing, Toast.LENGTH_SHORT).show()
    }

    val header = @Composable { Header(info, skipped, providerLabel, language) { pickLanguage(it) } }
    val playerRow = @Composable { if (audio != null) AudioPlaybackRow(player) }
    val middle = @Composable { modifier: Modifier ->
        Box(modifier) {
            when {
                busy && text.isEmpty() -> Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // One line saying which step is running, over the bar that shows how far it has
                    // got (issue #337). The percentage only exists where something can be counted;
                    // everywhere else the bar keeps moving without claiming a number.
                    Text(
                        text = importStatusLine(progress, fromVideo, providerLabel, onDeviceProvider),
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(16.dp))
                    val fraction = progress.fraction
                    if (fraction != null) {
                        LinearProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier.fillMaxWidth(PROGRESS_WIDTH),
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth(PROGRESS_WIDTH))
                    }
                    Spacer(Modifier.height(16.dp))
                    // Cancel means cancel: the work stops, the copy is thrown away and the screen goes,
                    // which puts the user back in the app they shared from. Leaving a blank screen
                    // behind — with the file still in the cache — was the worst of both.
                    TextButton(onClick = { job?.cancel(); onClose() }) {
                        Text(stringRes(R.string.action__cancel))
                    }
                }
                text.isNotEmpty() -> TranscriptField(
                    value = text,
                    onValueChange = { text = it },
                    matches = matches,
                    activeMatch = activeMatch,
                    modifier = Modifier.fillMaxSize(),
                )
                error != null -> Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        text = error.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { run() }) {
                            Text(stringRes(R.string.dictate__import_retry))
                        }
                        // A missing key is the one error the user can act on from here, and being
                        // told about it without a way out is the definition of a dead end.
                        if (needsKey) {
                            Button(onClick = { openSettings(context, "settings/dictate/providers") }) {
                                Text(stringRes(R.string.dictate__action_settings))
                            }
                        }
                    }
                }
            }
        }
    }
    // A rewording running over a transcript that is already on screen: one line, rather than taking
    // the middle away from the text it is about to replace.
    val working = @Composable {
        if (busy && text.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Text(
                    text = status.ifBlank { stringRes(R.string.dictate__status_rewording) },
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { job?.cancel(); busy = false; status = "" }) {
                    Text(stringRes(R.string.action__cancel))
                }
            }
        }
    }
    val footer = @Composable {
        if (text.isNotEmpty()) {
            if (searching) {
                SearchRow(
                    query = query,
                    onQuery = { query = it; activeMatch = 0 },
                    hits = matches.size,
                    active = activeMatch,
                    onStep = { step ->
                        if (matches.isNotEmpty()) {
                            activeMatch = (activeMatch + step + matches.size) % matches.size
                        }
                    },
                    onClose = { searching = false; query = "" },
                )
            } else {
                Footer(
                    busy = busy,
                    twoPerRow = landscape,
                    prompts = prompts.value,
                    canRevert = original.isNotEmpty(),
                    menuOpen = promptMenuOpen,
                    copied = copied,
                    onMenu = { promptMenuOpen = it },
                    onCopy = {
                        copyToClipboard(context, text)
                        copied = true
                    },
                    onShare = { shareText(context, text) },
                    onRetry = { run() },
                    onSave = { saveLauncher.launch((info?.displayName ?: "transcript").substringBeforeLast('.') + ".txt") },
                    onSearch = { searching = true },
                    onPrompt = { applyPrompt(it) },
                    onRevert = { text = original; original = "" },
                )
            }
        }
    }

    val root = Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp, vertical = 12.dp)
    if (landscape) {
        Row(root, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(
                modifier = Modifier.weight(2f).fillMaxHeight().verticalScroll(rememberScrollState()),
            ) {
                header()
                playerRow()
                working()
                footer()
            }
            middle(Modifier.weight(3f).fillMaxHeight())
        }
    } else {
        Column(root) {
            header()
            playerRow()
            middle(Modifier.weight(1f).fillMaxWidth())
            working()
            footer()
        }
    }
}

/**
 * The row of actions.
 *
 * Copy is the only filled button and so the only thing wearing the accent: on a screen whose whole
 * point is a piece of text, taking that text is the action and the rest are alternatives to it. The
 * others are icons — six labelled buttons do not fit across a phone — and in landscape, where the
 * column is narrow instead of short, they wrap two to a row.
 *
 * There is no finish button. Nothing here needs confirming, and back closes the screen; a checkmark
 * would only be a second way to do what the system already does.
 */
@Composable
private fun Footer(
    busy: Boolean,
    twoPerRow: Boolean,
    prompts: List<PromptModel>,
    canRevert: Boolean,
    menuOpen: Boolean,
    copied: Boolean,
    onMenu: (Boolean) -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onRetry: () -> Unit,
    onSave: () -> Unit,
    onSearch: () -> Unit,
    onPrompt: (PromptModel) -> Unit,
    onRevert: () -> Unit,
) {
    val copy = @Composable { modifier: Modifier ->
        // A third of a phone's width is less than "Kopieren" or "Копировать" need inside the usual padding, and the
        // last letters then went into a second line. The word gets the room first and shrinks only if that is not enough.
        Button(onClick = onCopy, modifier = modifier, contentPadding = PaddingValues(horizontal = 10.dp)) {
            Icon(
                imageVector = if (copied) Icons.Default.Check else Icons.Default.ContentCopy,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.size(6.dp))
            // The label never changes. A word that grows to "Copied!" and shrinks back resizes the
            // button under the finger that just pressed it, and the row shifts with it; the tick is
            // the same confirmation without moving anything.
            Text(
                text = stringRes(R.string.dictate__import_copy),
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 14.sp, stepSize = 0.5.sp),
            )
        }
    }
    @Composable
    fun iconButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: Int, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
        OutlinedButton(onClick = onClick, enabled = enabled, modifier = modifier) {
            Icon(icon, contentDescription = stringRes(label), modifier = Modifier.size(20.dp))
        }
    }

    val share = @Composable { m: Modifier -> iconButton(Icons.Default.Share, R.string.dictate__stats_share, true, m) { onShare() } }
    val save = @Composable { m: Modifier -> iconButton(Icons.Default.SaveAlt, R.string.dictate__import_save, true, m) { onSave() } }
    val retry = @Composable { m: Modifier -> iconButton(Icons.Default.Refresh, R.string.dictate__import_retry, !busy, m) { onRetry() } }
    val search = @Composable { m: Modifier -> iconButton(Icons.Default.Search, R.string.dictate__import_search, true, m) { onSearch() } }
    val reword = @Composable { m: Modifier ->
        Box(m) {
            iconButton(
                Icons.Default.AutoFixHigh, R.string.dictate__import_prompt_button,
                !busy && prompts.isNotEmpty(), Modifier.fillMaxWidth(),
            ) { onMenu(true) }
            PromptMenu(menuOpen, prompts, canRevert, onMenu, onPrompt, onRevert)
        }
    }

    /*
     * Six controls never fit across a phone. The first attempt put them in one row and squeezed the
     * icons out of existence — a button so narrow that its icon is clipped is worse than a second
     * row. Portrait therefore takes three and three, which leaves Copy room for its word; the
     * landscape column is narrower still, so there it is two and two and two.
     */
    val rows: List<List<@Composable (Modifier) -> Unit>> = if (twoPerRow) {
        listOf(listOf(copy, share), listOf(retry, save), listOf(reword, search))
    } else {
        listOf(listOf(copy, share, save), listOf(retry, reword, search))
    }
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (row in rows) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (cell in row) cell(Modifier.weight(1f))
            }
        }
    }
}

/** The prompts, plus the way back out of the last one applied. */
@Composable
private fun PromptMenu(
    open: Boolean,
    prompts: List<PromptModel>,
    canRevert: Boolean,
    onMenu: (Boolean) -> Unit,
    onPrompt: (PromptModel) -> Unit,
    onRevert: () -> Unit,
) {
    DropdownMenu(expanded = open, onDismissRequest = { onMenu(false) }) {
        // Undo first and set apart: it is the way back out of the last thing chosen here.
        if (canRevert) {
            DropdownMenuItem(
                text = { Text(stringRes(R.string.dictate__import_revert)) },
                leadingIcon = { Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null) },
                onClick = { onMenu(false); onRevert() },
            )
            HorizontalDivider()
        }
        for (prompt in prompts) {
            DropdownMenuItem(
                text = { Text(prompt.name.orEmpty()) },
                onClick = { onMenu(false); onPrompt(prompt) },
            )
        }
    }
}

/**
 * The action row, become a search bar.
 *
 * It replaces the buttons rather than sitting above them: in portrait every fixed line is height the
 * transcript does not get, and a search field on a twenty-second voice message is a line nobody
 * needs. Opening it is one tap, and closing it puts the buttons straight back.
 */
@Composable
private fun SearchRow(
    query: String,
    onQuery: (String) -> Unit,
    hits: Int,
    active: Int,
    onStep: (Int) -> Unit,
    onClose: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        OutlinedTextField(
            modifier = Modifier.weight(1f).focusRequester(focus),
            value = query,
            onValueChange = onQuery,
            singleLine = true,
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            placeholder = { Text(stringRes(R.string.dictate__import_search)) },
        )
        Text(
            text = if (hits == 0) {
                stringRes(R.string.dictate__import_search_none)
            } else {
                stringRes(R.string.dictate__import_search_hits, "current" to (active + 1).toString(), "total" to hits.toString())
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            // The counter belongs to the field, not against it: it sat flush on the border.
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        // Smaller and tighter than the default 48dp target, so the three of them together take about
        // as much room as one button and the field keeps the width.
        IconButton(onClick = { onStep(-1) }, enabled = hits > 0, modifier = Modifier.size(38.dp)) {
            Icon(Icons.Default.KeyboardArrowUp, contentDescription = null, modifier = Modifier.size(22.dp))
        }
        IconButton(onClick = { onStep(1) }, enabled = hits > 0, modifier = Modifier.size(38.dp)) {
            Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(22.dp))
        }
        IconButton(onClick = onClose, modifier = Modifier.size(38.dp)) {
            Icon(Icons.Default.Close, contentDescription = stringRes(R.string.action__cancel), modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun Header(
    info: SharedFileInfo?,
    skipped: Int,
    providerName: String,
    language: String,
    onLanguage: (String) -> Unit,
) {
    val context = LocalContext.current
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            // The language sits beside the two lines rather than under them: every line up here is height
            // the transcript does not get.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = info?.displayName ?: stringRes(R.string.dictate__import_title),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = listOfNotNull(
                            info?.durationSecs?.takeIf { it > 0 }?.let { formatDuration(it) },
                            info?.sizeBytes?.takeIf { it > 0 }?.let { Formatter.formatShortFileSize(context, it) },
                            providerName.takeIf { it.isNotBlank() },
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.size(12.dp))
                LanguageButton(language, onLanguage)
            }
            if (skipped > 0) {
                Spacer(Modifier.height(8.dp))
                Text(
                    // Said plainly rather than swallowed: doing part of a job silently is worse than
                    // doing one part of it out loud.
                    text = stringRes(R.string.dictate__import_only_first, "count" to skipped.toString()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * The language this file is transcribed in, and the way to change it (issue #461).
 *
 * In the header rather than beside the result, because it matters before there is a result: the
 * transcription starts on arrival, and a switch made while the file is still going up stops that upload
 * and starts over in the new language. It looks like the keyboard's language chip — the globe for
 * detection, the short code otherwise — because a full name in a chip of its own cost the header a line.
 *
 * The menu offers detection and the user's own languages, and every other one behind "More languages":
 * a voice message can be in a language nobody here dictates in. The rest is not in the menu because it is
 * a hundred rows, and building them all held the screen for a second and a half on the emulator each time
 * the menu opened, for a list that is rarely needed. Picking one outside the user's list does not add it
 * there; this screen keeps its own choice.
 */
@Composable
private fun LanguageButton(language: String, onPick: (String) -> Unit) {
    val prefs by FlorisPreferenceStore
    var open by remember { mutableStateOf(false) }
    var showAll by remember { mutableStateOf(false) }
    val detectLabel = stringRes(R.string.dictate__language_detect)
    fun label(code: String) = if (code == DictateLanguages.DETECT) detectLabel else DictateLanguages.of(code).displayName()
    val current = label(language)
    // Only a pick changes the language, and a pick closes both lists, so no row ever moves under the
    // finger. The current language counts as one of the user's own even outside their list, so it is
    // never the one left out of the menu.
    val (mine, rest) = remember(language) {
        val selected = DictateLanguages.parseSelection(prefs.dictate.inputLanguages.get()).map { it.code }.toSet()
        DictateLanguages.sortedForDisplay(DictateLanguages.all).partition {
            it.code == DictateLanguages.DETECT || it.code == language || it.code in selected
        }
    }

    Box {
        OutlinedButton(
            onClick = { open = true },
            contentPadding = PaddingValues(start = 12.dp, end = 6.dp),
            // The short code says little to a screen reader; the name says it all.
            modifier = Modifier.semantics { contentDescription = current },
        ) {
            if (language == DictateLanguages.DETECT) {
                Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(20.dp))
            } else {
                Text(DictateLanguages.of(language).shortCode, style = MaterialTheme.typography.labelLarge)
            }
            Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(20.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            mine.forEach { lang ->
                DropdownMenuItem(
                    text = { Text(label(lang.code)) },
                    trailingIcon = if (lang.code == language) {
                        { Icon(Icons.Default.Check, contentDescription = null) }
                    } else {
                        null
                    },
                    onClick = {
                        open = false
                        onPick(lang.code)
                    },
                )
            }
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text(stringRes(R.string.translate__more_languages)) },
                onClick = {
                    open = false
                    showAll = true
                },
            )
        }
    }

    // The rest in a lazy list of its own: unfolded inside the menu, all hundred rows were built at once
    // and held the screen for two seconds on the emulator. Rows as in the provider pickers; none is
    // selected, because the current language is always among the menu's own.
    if (showAll) {
        JetPrefAlertDialog(
            scrollModifier = florisDialogScroll(),
            title = stringRes(R.string.translate__more_languages),
            dismissLabel = stringRes(R.string.action__cancel),
            onDismiss = { showAll = false },
        ) {
            LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                items(rest, key = { it.code }) { lang ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showAll = false
                                onPick(lang.code)
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = false,
                            onClick = {
                                showAll = false
                                onPick(lang.code)
                            },
                        )
                        Text(text = label(lang.code), modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        }
    }
}

/** No provider to reword with yet: answered with the page that sets one up. */
private class RewordingNotSetUpException : Exception()

/**
 * Runs [prompt] (whose text is [promptBody]) over [transcript] using the configured rewording provider, at
 * the reasoning effort the keyboard would run it at.
 */
private suspend fun rewordWith(context: Context, prompt: PromptModel, promptBody: String, transcript: String): String {
    val prefs by FlorisPreferenceStore
    val accounts = prefs.dictate.providerAccounts.get()
    val account = accounts.getOrEmpty(prefs.dictate.rewordingProviderId.get())
    val preset = when {
        account.isCustom -> ProviderRegistry.custom(account.customBaseUrl, realtime = account.customRealtime)
        else -> ProviderRegistry.byId(account.providerId) ?: ProviderRegistry.OPENAI
    }
    val apiKey = rewordingKeyFor(account, ActiveTranscription.mainAccount(prefs))
    when (rewordingBlocker(account, preset, apiKey)) {
        RewordingBlocker.NO_KEY -> throw RewordingNotSetUpException()
        RewordingBlocker.NO_MODEL -> throw IllegalStateException(
            context.getString(
                R.string.dictate__error_no_rewording_model,
                account.displayName.ifBlank { preset.displayName },
            ),
        )
        null -> Unit
    }
    val client = OpenAiCompatibleClient.from(
        preset,
        apiKey,
        baseUrlOverride = if (account.isCustom || preset.allowsCustomBaseUrl) {
            account.customBaseUrl.takeIf { it.isNotBlank() }
        } else null,
        proxy = prefs.dictate.dictateProxyConfig(),
        trustUserCerts = account.trustUserCerts,
        clientCertAlias = account.clientCertAlias,
        timeoutSeconds = prefs.dictate.requestTimeout.get().toLong(),
    )
    val chatModel = chatModelFor(account, preset)
    return DictateRewording.apply(
        client = client,
        chatModel = chatModel,
        transcript = transcript,
        // The chosen prompt is the whole job here — no auto-formatting and no auto-apply chain, which
        // the transcript already went through if the user wanted them.
        autoFormatting = false,
        languageName = DictateLanguages.englishNameFor(prefs.dictate.activeInputLanguage.get()),
        systemPrompt = null,
        autoApplyPrompts = listOf(DictateRewording.Prompt(promptBody)),
        reasoningEffort = rewordingReasoningWire(account, preset, chatModel, prompt.reasoning),
    )
}

private fun formatDuration(seconds: Long): String {
    val m = seconds / 60
    val s = seconds % 60
    return if (m > 0) "%d:%02d".format(m, s) else "0:%02d".format(s)
}

/**
 * Opens the settings page at [route].
 *
 * Its own copy rather than `DictateController.openProviderSettings`, whose `clearError()` reaches
 * into the keyboard's state — the thing this whole screen exists not to touch.
 */
private fun openSettings(context: Context, route: String) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse("ui://florisboard/$route"))
                // BROWSABLE is required, or FlorisAppActivity treats the intent as an extension
                // import and lands on the wrong screen.
                .addCategory(Intent.CATEGORY_BROWSABLE)
                // CLEAR_TASK: see DictateController.openRewordingSetup. Without it, closing the settings leads
                // to the home screen instead of back to this one.
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("Dictate", text))
}

private fun shareText(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** How much of the width the progress bar takes: wide enough to read, narrow enough to look placed. */
private const val PROGRESS_WIDTH = 0.7f
