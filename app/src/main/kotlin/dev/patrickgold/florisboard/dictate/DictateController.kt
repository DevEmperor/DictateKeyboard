/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate

import android.animation.ValueAnimator
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.IntentFilter
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import android.widget.Toast
import android.content.Intent
import android.net.Uri
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import dev.patrickgold.florisboard.BuildConfig
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.FlorisAppActivity
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.dictate.audio.AudioConcat
import dev.patrickgold.florisboard.dictate.audio.AudioConvert
import dev.patrickgold.florisboard.dictate.audio.AudioDecode
import dev.patrickgold.florisboard.dictate.audio.AudioLevelSmoother
import dev.patrickgold.florisboard.dictate.audio.AudioEncode
import dev.patrickgold.florisboard.dictate.audio.AudioSpeedUp
import dev.patrickgold.florisboard.dictate.audio.BluetoothMicRouter
import dev.patrickgold.florisboard.dictate.audio.LiveSpeechSplitter
import dev.patrickgold.florisboard.dictate.audio.PauseListener
import dev.patrickgold.florisboard.dictate.audio.MicRoute
import dev.patrickgold.florisboard.dictate.audio.MicSwap
import dev.patrickgold.florisboard.dictate.audio.SmartTurnModel
import dev.patrickgold.florisboard.dictate.audio.Pcm16Resampler
import dev.patrickgold.florisboard.dictate.audio.RecordingController
import dev.patrickgold.florisboard.dictate.audio.RouteReopen
import dev.patrickgold.florisboard.dictate.audio.SpeechGate
import dev.patrickgold.florisboard.dictate.automation.AutomationRoute
import dev.patrickgold.florisboard.dictate.cloud.DictateCloud
import dev.patrickgold.florisboard.dictate.cloud.DictateCloudApi
import dev.patrickgold.florisboard.dictate.data.prompts.CommandTrigger
import dev.patrickgold.florisboard.dictate.data.prompts.DictatePromptDefaults
import dev.patrickgold.florisboard.dictate.data.prompts.PromptModel
import dev.patrickgold.florisboard.dictate.data.prompts.PromptsDatabaseHelper
import dev.patrickgold.florisboard.dictate.data.prompts.snippetBody
import dev.patrickgold.florisboard.dictate.data.history.DictateHistoryEntry
import dev.patrickgold.florisboard.dictate.data.history.DictateHistorySource
import dev.patrickgold.florisboard.dictate.data.history.DictateHistoryStore
import dev.patrickgold.florisboard.dictate.data.history.HistoryEngine
import dev.patrickgold.florisboard.dictate.data.stats.DictateStats
import dev.patrickgold.florisboard.dictate.field.LastInsertion
import dev.patrickgold.florisboard.dictate.field.SEAM_CASE_CONTEXT
import dev.patrickgold.florisboard.dictate.field.SeamCase
import dev.patrickgold.florisboard.dictate.field.TranscriptHandover
import dev.patrickgold.florisboard.dictate.field.applySeamCase
import dev.patrickgold.florisboard.dictate.field.continuesSentence
import dev.patrickgold.florisboard.dictate.field.dropSeamFullStop
import dev.patrickgold.florisboard.dictate.field.seamCaseOf
import dev.patrickgold.florisboard.dictate.provider.ChatRequest
import dev.patrickgold.florisboard.dictate.provider.ConnectionHold
import dev.patrickgold.florisboard.dictate.provider.DictateApiException
import dev.patrickgold.florisboard.dictate.provider.LanguageProviders
import dev.patrickgold.florisboard.dictate.provider.LocalModelCatalog
import dev.patrickgold.florisboard.dictate.provider.LocalModelManager
import dev.patrickgold.florisboard.dictate.provider.LocalRealtimeSession
import dev.patrickgold.florisboard.dictate.provider.LocalTranscriptionProvider
import dev.patrickgold.florisboard.dictate.provider.OpenAiCompatibleClient
import dev.patrickgold.florisboard.dictate.provider.RealtimeApi
import dev.patrickgold.florisboard.dictate.provider.RealtimeCallbacks
import dev.patrickgold.florisboard.dictate.provider.RealtimeClient
import dev.patrickgold.florisboard.dictate.provider.RealtimeSession
import dev.patrickgold.florisboard.dictate.provider.RealtimeTailWatch
import dev.patrickgold.florisboard.dictate.provider.AudioContainer
import dev.patrickgold.florisboard.dictate.provider.ModelCatalog
import dev.patrickgold.florisboard.dictate.provider.PromptReasoning
import dev.patrickgold.florisboard.dictate.provider.ProviderAccount
import dev.patrickgold.florisboard.dictate.provider.ProviderListing
import dev.patrickgold.florisboard.dictate.provider.ProviderPreset
import dev.patrickgold.florisboard.dictate.provider.ProviderRegistry
import dev.patrickgold.florisboard.dictate.provider.RewordingBlocker
import dev.patrickgold.florisboard.dictate.provider.TranscriptionApi
import dev.patrickgold.florisboard.dictate.provider.TranscriptionFallback
import dev.patrickgold.florisboard.dictate.provider.TranscriptionRequest
import dev.patrickgold.florisboard.dictate.overlay.AccessibilitySink
import dev.patrickgold.florisboard.dictate.overlay.DictateAccessibilityService
import dev.patrickgold.florisboard.dictate.overlay.floatingButtonTapBuzzes
import dev.patrickgold.florisboard.dictate.overlay.MicSwitch
import dev.patrickgold.florisboard.dictate.provider.chatModelFor
import dev.patrickgold.florisboard.dictate.provider.chatModelIsPresetDefault
import dev.patrickgold.florisboard.dictate.provider.rewordingBlocker
import dev.patrickgold.florisboard.dictate.provider.rewordingKeyFor
import dev.patrickgold.florisboard.dictate.provider.singleCallApplies
import dev.patrickgold.florisboard.dictate.recognition.RecognitionSink
import dev.patrickgold.florisboard.dictate.report.ProblemLog
import dev.patrickgold.florisboard.dictate.report.ProblemReport
import dev.patrickgold.florisboard.dictate.report.engineForReport
import dev.patrickgold.florisboard.dictate.snippet.SnippetTriggers
import dev.patrickgold.florisboard.ime.text.key.KeyVariation
import dev.patrickgold.florisboard.keyboardManager
import dev.patrickgold.florisboard.lib.util.AppVersionUtils
import org.florisboard.lib.kotlin.curlyFormat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import java.io.File
import java.text.NumberFormat
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * Orchestrates the dictation flow that fuses the recording, the provider layer and the editor: tap
 * to record, tap again to transcribe the audio and commit the result into the focused text field.
 *
 * Provider, API key and model are read from the unified JetPref store (`prefs.dictate`), which is
 * seeded once from the legacy Dictate settings on first run (see [dev.patrickgold.florisboard.
 * dictate.data.prefs.DictateLegacyMigrator]) and is editable in the in-app Dictate settings screen.
 *
 * Ported comfort features (all toggleable in the Dictate settings): pause/resume, cancel, audio
 * focus (pause other apps while recording), optional Bluetooth-SCO mic and a transcription retry
 * with a visible indicator.
 *
 * Rewording (GPT) is wired in: [applyPrompt] runs a prompt on the selection/cursor, [startLivePrompt]
 * sends a spoken instruction to the model, and every transcription runs through [postProcessTranscript]
 * (auto-formatting + auto-apply prompts). The prompt chips that drive these come later (UI phase).
 *
 * Not yet ported from the legacy service (later refinement): usage tracking.
 */
object DictateController {

    private const val LATENCY_LOG_TAG = "DictateLatency"
    private val latencyFlowIds = AtomicLong()

    /** Correlates privacy-safe phase timings for one batch transcription without logging its contents. */
    private data class BatchLatencyTrace(
        val id: Long = latencyFlowIds.incrementAndGet(),
        val startedNanos: Long = SystemClock.elapsedRealtimeNanos(),
    )

    private fun logLatency(trace: BatchLatencyTrace, phase: String, phaseStartedNanos: Long? = null) {
        val now = SystemClock.elapsedRealtimeNanos()
        val phaseMs = phaseStartedNanos?.let { TimeUnit.NANOSECONDS.toMillis(now - it) }
        Log.i(
            LATENCY_LOG_TAG,
            buildString {
                append("flow=").append(trace.id)
                append(" phase=").append(phase)
                phaseMs?.let { append(" phaseMs=").append(it) }
                append(" totalMs=")
                    .append(TimeUnit.NANOSECONDS.toMillis(now - trace.startedNanos))
            },
        )
    }

    sealed interface UiState {
        data object Idle : UiState
        data class Recording(
            /** [SystemClock.elapsedRealtime] when the current (running) segment started. */
            val startedAtMs: Long,
            /** Elapsed time accumulated across previous, already-finished segments (before pauses). */
            val accumulatedMs: Long = 0L,
            val paused: Boolean = false,
        ) : UiState
        /**
         * [attempt] is 1 for the first try, 2/3/… while retrying after a transient failure.
         * [localModel] is the on-device model doing the work, null while a provider does it — on-device
         * because it is the chosen provider, because the offline fallback took over (#104), or because the
         * user held the button to send this one dictation locally (#228/#270). The bar says so: which
         * engine is running is the difference between waiting on a network and waiting on this phone. The
         * model itself is named so the bar can also say whether it is still being loaded into memory.
         *
         * [startedAtMs] is an [SystemClock.elapsedRealtime] stamp driving the elapsed-seconds readout
         * (#355) — the moment the *wait* began, not the moment this particular state object was made, so
         * a retry or a handover to the fallback keeps counting up instead of starting over. It carries no
         * default for that reason: only [setTranscribing] knows whether this continues a wait or starts
         * one, so go through it rather than constructing this directly.
         */
        data class Transcribing(
            val attempt: Int = 1,
            val localModel: String? = null,
            val startedAtMs: Long,
            /**
             * The fallback provider this dictation was handed to because the active one could not do it
             * (#455), by name; null while the active provider is the one transcribing.
             */
            val via: String? = null,
            /**
             * The phone has no network, and the recording goes out by itself when there is one again (#420).
             * Nothing is under way until then, which every surface has to show, or the wait looks like a slow answer.
             */
            val waitingForConnection: Boolean = false,
        ) : UiState {
            val onDevice: Boolean get() = localModel != null
        }
        /** A rewording/GPT request is in flight (manual prompt, auto-apply, auto-format or live). */
        data class Rewording(val label: String) : UiState
        /**
         * A failed transcription/rewording (roadmap 1.12). [message] is the short, localized headline
         * (derived from [kind]); [detail] is the raw provider text shown when the user taps the chip;
         * [action] is the contextual button offered (resend the kept audio, open settings, or none).
         */
        data class Error(
            val message: String,
            val kind: DictateApiException.Kind? = null,
            val action: ErrorAction = ErrorAction.NONE,
            val detail: String? = null,
            /** Informational (not a failure), e.g. "no speech detected" — rendered neutral, not red. */
            val neutral: Boolean = false,
            /**
             * The recording is kept behind an [action] that is not the resend itself: the chip then offers ↻
             * next to it, and stays while the settings it opened are used, so a dictation refused over a wrong
             * key goes out again once the key is right (#524).
             */
            val canResend: Boolean = false,
        ) : UiState {
            /** Whether the kept recording can go out again from here, as the chip's one button or beside it. */
            val offersResend: Boolean get() = action == ErrorAction.RESEND || canResend
        }
        /**
         * Offer to send a recording that was interrupted because the keyboard closed mid-recording: the
         * audio was finalized and persisted, so on the next keyboard open this neutral (non-error) chip
         * offers to transcribe it or discard it. [seconds] is the captured length, shown for context.
         */
        data class Interrupted(val seconds: Long) : UiState
        /**
         * A one-time Smartbar nudge (roadmap 9.7/9.8). [message] overrides the kind's static text for
         * nudges whose text is dynamic (the [PromoKind.MILESTONE] celebration, issue #142).
         */
        data class Promo(val kind: PromoKind, val message: String? = null) : UiState
    }

    /** Why an audio file is being kept for a one-tap re-send (drives the unified resend chip copy/tint). */
    enum class RetainReason {
        /**
         * A transcription/rewording failed, or the user stopped one that was still waiting (#437); the kept
         * audio can be retried (in-memory, cache file).
         */
        FAILED,

        /** The keyboard closed mid-recording; the finalized audio was persisted to survive process death. */
        INTERRUPTED,
    }

    /** The contextual action a [UiState.Error] offers (see roadmap 1.12 keyboard design). */
    enum class ErrorAction {
        /** No action; the chip auto-clears after a moment. */
        NONE,

        /** Retry the same kept audio (transient failures with retained audio, roadmap 10.3). */
        RESEND,

        /** Open the Dictate provider settings (fixable errors like an invalid/missing API key). */
        OPEN_SETTINGS,

        /**
         * Export the kept recording to Downloads (issue #144): offered when transcription fails for a
         * reason that resending can't fix (too large / unsupported format) so a long recording isn't lost.
         */
        SAVE_AUDIO,

        /**
         * Open the Dictate Cloud screen to buy more credit. Offered only when the server said the
         * balance is spent — the one out-of-quota case this app can actually resolve.
         */
        TOP_UP,

        /** Open the page that explains and sets up rewording ([openRewordingSetup]). */
        SET_UP_REWORDING,
    }

    /**
     * Which one-time nudge is being shown. RATE/DONATE are usage-gated (see [maybePromptForReview]);
     * CHANGELOG is shown right after an app update (see [maybePromptChangelog]) and opens the in-app
     * "What's new" dialog instead of a web page. SAYOVA points at the developer's watch app (see
     * [maybePromptSayova]).
     */
    enum class PromoKind { RATE, DONATE, CHANGELOG, MILESTONE, LOW_CREDIT, SAYOVA, RETIRING_MODEL }

    /**
     * Where the active dictation's output goes: the keyboard editor ([OutputTarget.IME]) or the
     * accessibility-injected field of the floating button ([OutputTarget.OVERLAY], issue #88). Set when a
     * dictation starts (the mic-tap entry points carry their source); the two never drive concurrently.
     */
    enum class OutputTarget { IME, OVERLAY, RECOGNITION_SERVICE }

    /**
     * Temporary debug switch to preview the "Dictate was updated" Smartbar nudge. When true, the nudge
     * is offered on every keyboard open (the real version gate never triggers on debug builds, whose
     * version name carries an unparseable suffix). MUST be false for any committed/shipped build.
     */
    private const val DEBUG_FORCE_CHANGELOG_NUDGE = false

    private val prefs by FlorisPreferenceStore

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val _state = MutableStateFlow<UiState>(UiState.Idle)
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val _prompts = MutableStateFlow<List<PromptModel>>(emptyList())
    /** The user's saved prompts (shared `prompts.db`), refreshed via [refreshPrompts]; drives the Smartbar prompt chips. */
    val prompts: StateFlow<List<PromptModel>> = _prompts.asStateFlow()

    /** When each sleeping self-hosted server was last poked awake (#189), by base URL; see [warmUp]. */
    private val lastWarmUpAtMs = mutableMapOf<String, Long>()

    private val _pendingPrompts = MutableStateFlow<List<PromptModel>>(emptyList())
    /**
     * Prompts queued by tapping the always-on prompt row while recording (ROW layout). They are applied
     * in tap order to the finished transcript before it is committed (see [applyPendingPrompts]); the UI
     * highlights every queued prompt in the accent color. Empty whenever no recording queue is active.
     */
    val pendingPrompts: StateFlow<List<PromptModel>> = _pendingPrompts.asStateFlow()

    private val _livePromptActive = MutableStateFlow(false)
    /**
     * True while a *live-prompt* recording is in progress, so the live-prompt chip can show the same
     * accent highlight the queued prompt chips use. Tapping the chip again stops the recording (toggle),
     * which clears this. Set/cleared alongside the recording lifecycle.
     */
    val livePromptActive: StateFlow<Boolean> = _livePromptActive.asStateFlow()

    // --- Real-time streaming transcription (issue #128) -----------------------------------------
    private val _interimText = MutableStateFlow("")
    /**
     * Live transcript while a real-time recording runs: finalized segments plus the current partial. The
     * Smartbar shows this as a live caption; the field only receives the finished (reworded) text on stop.
     * A long-form dictation from the floating button fills it too, with the segments transcribed so far
     * (#460). Empty outside those two.
     */
    val interimText: StateFlow<String> = _interimText.asStateFlow()

    /**
     * Whether the floating button may caption the running stream next to itself (discussion #453), or the
     * long-form segments transcribed so far (#460): only a dictation the button started, never a live
     * prompt — its words are an instruction, the same reason
     * they stay out of the field — and not for someone who keeps the stream out of sight until stop
     * (`prefs.dictate.realtimeHidePreview`, #345). The field never sees the words before stop, whatever this says.
     */
    fun overlayPreviewWanted(): Boolean =
        outputTarget == OutputTarget.OVERLAY && !livePromptArmed && !prefs.dictate.realtimeHidePreview.get()

    private var realtimeSession: RealtimeSession? = null
    private val realtimeFinal = StringBuilder()      // accumulated finalized segments
    @Volatile private var realtimeFailed = false     // stream errored → fall back to batch on stop
    private var realtimeClosed: CompletableDeferred<Unit>? = null

    /**
     * What the open session was started with. It runs to its end that way, while a tap on the language chip
     * may already have moved the next dictation to another language and with it another provider (#541).
     */
    private class RealtimeRun(val account: ProviderAccount, val model: String, val language: String?)
    private var realtimeRun: RealtimeRun? = null
    private var realtimeContext: Context? = null     // app context to edit the field's provisional text
    private val realtimeShown = StringBuilder()       // text currently committed to the field this session
    /** The transcript [realtimeShown] was last written from: what the user sees, and takes over by editing it. */
    private var realtimeShownTranscript = ""

    /**
     * What the user has taken over of this realtime dictation by editing it in the field (issue #421) —
     * empty until they do. It is theirs from then on: the preview never revises it again and writes only
     * what the transcript says after it ([TranscriptHandover.continuation]), and the finished text at the
     * stop replaces only that rest. See [handOverIfEdited].
     */
    private var realtimeHandedOver = ""

    /** Whether the field has shown the live preview it holds now at least once since its first word (#525). */
    private var previewSeen = false

    /**
     * What the live preview wrote into a field that never showed it (issue #525), or null. Such a field
     * looks exactly as if the user had deleted the text, on every update again: each word was handed over and
     * the next one started afresh, without a space and with a capital (`Okay.JetztMacheIchEs`). From here on
     * the words wait for the stop. The seam needs the text because the field cannot tell what stands in it.
     */
    private var previewUnseen: String? = null

    /**
     * How the dictation currently in the field meets the text in front of it — the separator, a space or
     * nothing (issue #443), and the case of its first letter (#476); see [seamFor]. Decided once, at the
     * dictation's first write: by its second, the text in front of the cursor is our own. While
     * [realtimeShown] holds a preview it begins with the separator, so the diff, the finalize and the
     * cancel all carry it along without knowing about it.
     */
    private var dictationSeam = Seam.NONE

    /**
     * What the last dictation, prompt or snippet wrote into a field and what stood there before, for the
     * floating button's undo ([undoLastInsertion]). In memory only, and only until the next one.
     */
    private val _lastInsertion = MutableStateFlow<LastInsertion?>(null)
    val lastInsertion: StateFlow<LastInsertion?> = _lastInsertion.asStateFlow()

    /**
     * The last dictation as it went into the field, separator included, when its full stop was left off
     * (issue #468) — and that stop. A dictation right behind it puts the stop back ([seamFor]): the setting
     * is for a sentence on its own, and two in a row are two sentences, which keep their marks.
     */
    private var heldFullStop: HeldFullStop? = null

    private class HeldFullStop(val written: String, val mark: Char)

    /**
     * Everything the stream has produced so far, whether or not any of it was put into the field (#345).
     *
     * [realtimeShown] cannot answer that on its own: it means *what is in the field right now*, and the
     * cancel/fallback paths delete exactly that much text — so with the preview hidden it has to stay
     * empty, or stopping would eat the user's own words. This buffer is what gets committed on stop.
     */
    private val realtimeTranscript = StringBuilder()
    /** Hold the streamed words back until stop (`realtimeHidePreview`), instead of typing them live. */
    private var realtimeHidden = false
    /** When the stream last produced text; the tail wait on stop measures the provider's silence from here (#372). */
    @Volatile private var realtimeLastTextAt = 0L
    @Volatile private var realtimeCancelled = false   // block late stream callbacks from re-adding text

    // --- Long-form segmented dictation (issue #170) ---------------------------------------------
    // Segmented mode transcribes cut segments in the background while recording continues, appending raw
    // text to the field as a live preview (reusing [realtimeShown] as the shown-text buffer, since
    // segmented and realtime are mutually exclusive). All formatting/rewording runs ONCE at the end via
    // finalizeAndCommit(finalizeViaComposing=true), which replaces the preview with the finished text.
    private var segmentedActive = false
    private var segmentNextIndex = 0          // next index to assign to a cut segment (cut order)
    private var segmentCommitIndex = 0        // next index expected by the ordered commit drain
    private val segmentResults = HashMap<Int, String>()  // index -> raw text, buffered until in-order
    private val segmentJobs = mutableSetOf<Job>()
    private val segmentMutex = Mutex()        // orders index assignment + rotate + the commit drain
    private var segmentInFlightCount = 0      // segments cut but not yet committed
    private var segmentStopped = false        // stop requested; finish once the queue drains
    // Moves on whenever a session ends or gives up on its pending segments. A segment job carries the
    // value it was cut under, and a result from another one is dropped: it belongs to a dictation that is
    // over, and the maps and the field it would write into now belong to the next one (#172).
    private var segmentGeneration = 0
    private var segmentRecordedSeconds = 0L
    private var segmentVad: LiveSpeechSplitter? = null  // live VAD auto-split, when enabled (Phase 2)
    private val segmentAudioFiles = HashMap<Int, File>()  // every segment's WAV (index -> file) until the end
    private var segmentKeepAudio = false                  // whether a complete dictation keeps its audio (retention on)
    // A segment that never came back with text, or one a stop gave up on: the text has a gap, so the end keeps
    // the whole recording the way a failed single-shot dictation keeps its own, whatever the retention setting
    // says. Before this, the audio of such a segment was deleted with the rest, and a long dictation on a bad
    // connection could vanish without a trace, from the field and from the history alike.
    @Volatile private var segmentIncomplete = false
    private var segmentAbandoned = false                  // the gap is the user's stop (#437), not a failure
    @Volatile private var segmentFailureKind: DictateApiException.Kind? = null  // the last failure, for the message
    // Which engines answered this dictation's segments, for the history to name (#457): the fallback that
    // took some of them — the on-device engine, or since #455 another provider — and whether any came back
    // from the configured one. A connection that drops halfway through a long dictation leaves both set.
    private var segmentFallbackEngine: HistoryEngine? = null
    private var segmentAnsweredAsConfigured = false
    @Volatile private var segmentRefusedBy: RefusedProvider? = null  // whom a fallback stepped in for, and why (#524)
    private val _segmentFlushCount = MutableStateFlow(0)
    /** Monotonic count of segment cuts — the recording bar flashes the Next button on each change (#170). */
    val segmentFlushCount: StateFlow<Int> = _segmentFlushCount.asStateFlow()
    private val _segmentedRecording = MutableStateFlow(false)
    /** True while a long-form segmented recording is active — drives the "Next segment" button (#170). */
    val segmentedRecording: StateFlow<Boolean> = _segmentedRecording.asStateFlow()
    private val _segmentsInFlight = MutableStateFlow(0)
    /** How many cut segments are transcribing in the background — drives the recording-bar badge (#170). */
    val segmentsInFlight: StateFlow<Int> = _segmentsInFlight.asStateFlow()

    private var recorder: RecordingController? = null
    private var startJob: Job? = null

    // --- Push-to-talk (issue #235) ---------------------------------------------------------------

    private fun setPushToTalk(
        phase: PushToTalkPhase = _pushToTalkVisuals.value.phase,
        lockFlash: Boolean = _pushToTalkVisuals.value.lockFlash,
        discard: DiscardMotion = _pushToTalkVisuals.value.discard,
    ) {
        _pushToTalkVisuals.value = PushToTalkVisuals(phase, lockFlash, discard)
        _pushToTalkPhase.value = phase
    }

    private val _pushToTalkPhase = MutableStateFlow(PushToTalkPhase.NONE)
    /**
     * Where a hold-to-record gesture currently stands, so the recording bar can show the matching
     * affordance ("slide to cancel" while it is held, the ordinary bar once locked).
     */
    val pushToTalkPhase: StateFlow<PushToTalkPhase> = _pushToTalkPhase.asStateFlow()

    private val _cancelSlideProgress = MutableStateFlow(0f)
    /** How far the finger has slid towards discarding, 0..1 — the bar slides its content with it. */
    val cancelSlideProgress: StateFlow<Float> = _cancelSlideProgress.asStateFlow()

    private val _lockSlideProgress = MutableStateFlow(0f)
    /** How far the finger has slid towards the lock, 0..1 — the lock target fills with it. */
    val lockSlideProgress: StateFlow<Float> = _lockSlideProgress.asStateFlow()

    /**
     * Set when the finger is lifted before [startRecording]'s job has produced a recorder. Starting is
     * asynchronous (audio focus, and Bluetooth SCO can take seconds), so a short press-and-release
     * regularly outruns it; the job honours this once there is actually something to stop.
     */
    @Volatile private var pttStopPending = false

    /** Whether that pending release sends the recording, or drops it as too short to be a dictation (#422). */
    @Volatile private var pttStopSends = true

    /** Ends the running recording after a pause (issue #541), or null when nothing but the user does. */
    private var pauseListener: PauseListener? = null

    private val _stopCountdown = MutableStateFlow(0f)
    /** How far a stop after a pause has come, 0..1: the microphone shows it, and talking on takes it back. */
    val stopCountdown: StateFlow<Float> = _stopCountdown.asStateFlow()

    /** True while a menu of the recording is open: whoever is choosing something is not done yet. */
    @Volatile var recordingMenuOpen = false

    /** When a pause last ended a recording, as [SystemClock.elapsedRealtime]. */
    private var endedByPauseAtMs = 0L

    private val _audioLevel = MutableStateFlow(0f)
    /**
     * Shared, noise-gated microphone level for lightweight recording visuals. Sampling once here keeps
     * the Smartbar and floating overlay from competing for [RecordingController.maxAmplitude]'s
     * read-and-reset peak. Values are smoothed and normalized to 0..1 at 20 Hz.
     */
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    private val _audioPeak = MutableSharedFlow<Float>(
        replay = 0,
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    /**
     * The same 20 Hz microphone measurement as [audioLevel], but *without* the attack/release smoothing —
     * each value is the gated, curved peak of its own 50 ms window and nothing else (issue #371).
     *
     * A waveform needs this rather than [audioLevel]: the smoother's release of 0.2 per sample takes about
     * half a second to fall back to zero, so a scrolling trace fed from it would still be drawing bars
     * half a second after the speaker went quiet — and "am I quiet yet" is the entire question the
     * waveform exists to answer. The dot keeps the smoothed value, where the damping is what stops it
     * flickering.
     *
     * A stream of events rather than a [StateFlow] on purpose: a state flow conflates equal values, and
     * silence is a run of exact zeros — the trace would stop scrolling at the very moment the user is
     * watching it to see that it has gone flat.
     */
    val audioPeak: SharedFlow<Float> = _audioPeak.asSharedFlow()
    private var audioLevelJob: Job? = null

    // While a recording is active we listen for the screen turning off (device locked / display timeout):
    // that is the reliable "the user has left" signal that finalizes and keeps the recording and releases
    // the mic, instead of depending on IME teardown callbacks that are not always delivered (issue #147).
    // Long recordings stay possible — this never fires while the screen is on. Held at process scope
    // (alongside the recorder) with the context used to register it, so any stop path can unregister.
    private var screenOffReceiver: BroadcastReceiver? = null
    private var screenOffContext: Context? = null

    /** The in-flight transcription coroutine, cancellable via the stop button (see [cancelTranscription]). */
    private var transcribeJob: Job? = null

    // The in-flight manual rewording coroutine (a prompt chip / "Send"), so the stop button can abort it
    // mid-generation (issue #192). The post-transcription rewording chain instead runs inside
    // [transcribeJob]; [cancelRewording] cancels whichever is active.
    private var rewordJob: Job? = null

    private var audioManager: AudioManager? = null
    private var focusRequest: AudioFocusRequest? = null
    private var btRouter: BluetoothMicRouter? = null

    private val _micRoute = MutableStateFlow(MicRoute.None)
    /**
     * Which microphone the latest start (or route handover, #411) settled on. [btRouter] cannot say: it is
     * assigned before the activation is attempted, so it is non-null for a failed attempt as well.
     */
    val micRoute: StateFlow<MicRoute> = _micRoute.asStateFlow()

    private val _micSwitched = MutableSharedFlow<MicRoute>(
        replay = 0,
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    /**
     * Emits the new route once a [swapMicUnderRecording] has handed the recorder over; the bubble labels
     * it. [micRoute] cannot say it: it also moves while the swap is still under way, and the note must
     * come after the new microphone is the one recording.
     */
    val micSwitched: SharedFlow<MicRoute> = _micSwitched.asSharedFlow()

    // The input-device watch that runs for the length of a recording (#411), and the coroutine that
    // answers a lost microphone. Both are torn down by [cleanupAudioRouting], i.e. by every stop path.
    private var deviceWatch: AudioDeviceCallback? = null
    private var deviceWatchManager: AudioManager? = null
    private var routeChangeJob: Job? = null
    // The reopen of the phone's microphone that a Bluetooth input appearing under it asks for, and whether
    // its swap is past the point where it can be rescheduled. Also torn down by [cleanupAudioRouting].
    private var routeReopenJob: Job? = null
    @Volatile private var routeReopenSwapping = false
    // Handovers already done in this dictation. Bounded, because a route that keeps handing back silence
    // would otherwise be answered with a swap every second and a half for the length of the recording.
    private var routeSwaps = 0
    // Bumped when a user's microphone swap begins and again when it ends. A lost-route report remembers
    // the value it was made under, and one made before a swap belongs to the microphone that swap took
    // away: the old recorder's last read error, or the zeros the headset sent while it was being left.
    // Stays 0 for a recording that never uses the switch.
    @Volatile private var swapGeneration = 0

    /** When true, the next finished recording is fed to the rewording model instead of committed. */
    private var livePromptArmed = false

    /**
     * The first rewording failure this dictation swallowed, reported once the text has landed (#284).
     * Set by [rewordOrKeep], cleared at the top of [finalizeAndCommit], read by [reportSwallowedRewording].
     */
    private var swallowedRewording: Throwable? = null

    /**
     * Output destination of the in-flight dictation; see [OutputTarget]. Latched by every start and left
     * alone afterwards — so outside a running dictation it says where the *last* one went, not where the
     * next one will go. Anything reading it to decide ownership therefore has to check for a live
     * dictation as well (see [foreignDictationInFlight]).
     */
    private var outputTarget = OutputTarget.IME

    // Haptic feedback (#166) fires on dictation state transitions. Started lazily on the first dictation
    // (so we have an application context for the vibrator), then it observes for the whole process life.
    private var hapticObserverStarted = false

    /**
     * Whether the tap that drove this transition has already produced a buzz of its own — the floating
     * button's, which follows the keyboard's key feedback, or the keyboard's ordinary key feedback. Read at
     * the moment of the transition, so a user who turns it off starts getting the dictation buzz instead.
     */
    private fun pressAlreadyBuzzed(context: Context): Boolean = when (outputTarget) {
        OutputTarget.OVERLAY -> floatingButtonTapBuzzes(context, prefs)
        OutputTarget.IME -> prefs.inputFeedback.hapticEnabled.get()
        OutputTarget.RECOGNITION_SERVICE -> false
    }

    private fun ensureHapticObserver(context: Context) {
        if (hapticObserverStarted) return
        hapticObserverStarted = true
        val appContext = context.applicationContext
        // Capture the current state synchronously (the caller is about to change it): the launched
        // collector otherwise reads _state.value only after the change and would miss the first transition.
        val initial = _state.value
        scope.launch {
            var prev: UiState = initial
            _state.collect { new ->
                when {
                    // Record started/stopped — but only when the press that did it did not already
                    // buzz. The floating button buzzes on its own tap; on the keyboard the mic is an
                    // ordinary key and the normal key feedback fires for it. Buzzing again a few
                    // milliseconds later is not a second signal, it is a stutter, and it was the one
                    // thing people noticed about this feature. The floating button was already spared;
                    // the keyboard was not, which is why starting a dictation there buzzed twice.
                    //
                    // What is left is what the feature is actually for: the two signals that arrive
                    // while nobody is touching anything (see below). A push-to-talk release loses its
                    // buzz to this rule, which is the accepted cost — the finger was on the button.
                    //
                    // A resend enters at Transcribing, so neither branch matches for it.
                    //
                    // A screen reader's double-tap is no key press and buzzes nothing of ours, and for
                    // its user this buzz is the only sign the recording really started (#159).
                    (new is UiState.Recording && prev !is UiState.Recording) ||
                        (prev is UiState.Recording && new is UiState.Transcribing) -> {
                        if (DictateAccessibility.isScreenReaderOn(appContext) || !pressAlreadyBuzzed(appContext)) {
                            DictateHaptics.short(appContext)
                        }
                    }
                    // Transcription ready (heading to commit/idle or on to a rewording pass) — not on failure.
                    prev is UiState.Transcribing && (new is UiState.Idle || new is UiState.Rewording) ->
                        DictateHaptics.double(appContext)
                    // Rewording / LLM prompt applied.
                    prev is UiState.Rewording && new is UiState.Idle -> DictateHaptics.medium(appContext)
                }
                announceTransition(appContext, prev, new)
                prev = new
            }
        }
    }

    /**
     * The spoken half of the transitions above, for a screen reader (issue #159): the waits and whatever
     * went wrong. Never the way into a recording — see [DictateAccessibility] — and never the finished
     * text, which the screen reader already reads out as it lands in the field.
     */
    private fun announceTransition(context: Context, prev: UiState, new: UiState) {
        val text = when {
            // A retry, the hand-over to the on-device model (#270) and a wait for a connection (#420) are news
            // of their own.
            new is UiState.Transcribing && (prev !is UiState.Transcribing ||
                prev.attempt != new.attempt || prev.onDevice != new.onDevice ||
                prev.waitingForConnection != new.waitingForConnection) -> when {
                new.waitingForConnection -> context.getString(R.string.dictate__status_waiting_for_connection)
                new.attempt > 1 ->
                    context.getString(R.string.dictate__status_retrying).curlyFormat("attempt" to new.attempt)
                new.onDevice -> context.getString(R.string.dictate__status_transcribing_local)
                else -> context.getString(R.string.dictate__status_transcribing)
            }
            new is UiState.Rewording && new != prev ->
                new.label.ifBlank { context.getString(R.string.dictate__status_rewording) }
            new is UiState.Error && new != prev -> new.message
            else -> null
        } ?: return
        DictateAccessibility.announce(context, text)
    }

    /**
     * A single audio file kept for a one-tap re-send, used by both the error-resend chip and the
     * interrupted-recording chip (unified resend path). [reason] distinguishes a failed transcription
     * (kept in cache, in-memory only) from a recording interrupted by the keyboard closing (finalized
     * and persisted to filesDir, mirrored by the `interruptedAudio*` prefs so it survives process death).
     */
    private data class RetainedAudio(
        val file: File,
        val reason: RetainReason,
        val wasLive: Boolean,
        val seconds: Long,
        /**
         * The history row this audio already has (issue #358), so the chip's resend rewrites that entry
         * instead of adding a second one beside it — the same thing the ↻ in the History panel does with
         * the same recording. Null for an interrupted recording, which was never sent and has no row.
         */
        val historyId: Long? = null,
    )

    /** The currently kept audio (failed or interrupted), or null when there is nothing to re-send. */
    private var retained: RetainedAudio? = null

    /**
     * Metadata threaded from a transcription into [finalizeAndCommit] so the finished dictation can be
     * logged to the history store (issue #140). [audioFile] is the (still-present) recorded WAV to retain
     * when audio retention is on. [isReplay] marks a re-transcription of already-counted audio so stats
     * aren't double-counted, and [replayHistoryId] (when set) updates that existing entry's text in place
     * instead of inserting a new row.
     *
     * [pendingHistoryId] is the placeholder row written when this dictation's audio was *sent* (issue
     * #358), waiting to be turned into the finished entry. It is kept apart from [replayHistoryId] even
     * though both name a row to rewrite, because the audio rule differs: a replay is an entry the user
     * already has and whose audio stays whatever it was, while a placeholder force-kept the WAV to
     * survive an answer that might never come, and has to hand it back on success unless retention is on.
     */
    private data class HistoryCapture(
        val audioFile: File?,
        /** The engine whose text this is, which is not always the one the audio was sent to (#457). */
        val engine: HistoryEngine,
        val language: String,
        val source: String,
        val isReplay: Boolean = false,
        val replayHistoryId: Long? = null,
        val pendingHistoryId: Long? = null,
        /** Keep [audioFile] whatever the retention setting says: a long-form text with a gap in it. */
        val forceAudio: Boolean = false,
    )

    /**
     * A previously captured audio segment to prepend to the next finished recording, set when the user
     * chooses to *continue* an interrupted recording (see [continueInterruptedRecording]). The new
     * segment is recorded normally and the two are merged ([AudioConcat]) before transcription. Null
     * unless a continuation is in progress.
     */
    private var carryOverAudio: File? = null

    /** Recorded seconds of [carryOverAudio], so the continued recording's total length stays correct. */
    private var carryOverSeconds = 0L

    /**
     * The recording a cloud request is currently carrying, or null when nothing is in flight (or the
     * request is already the on-device one). It is what holding the stop button hands to the local model
     * when a transcription hangs (#270) — see [cancelAndTranscribeLocal].
     */
    private var inFlightAudio: File? = null

    /**
     * What a tap on the stop button keeps of the transcription in flight (#437), shaped as the resend chip
     * wants it: the recording, whether it was a live prompt, its length, and the history row a resend has to
     * finish, i.e. the entry a replay came from or the row this request wrote when it sent the audio (#358).
     * The on-device engine's recording counts too. There is nothing to rescue it to, but a stop keeps it.
     *
     * Null while nothing would be kept. That is the case for a password or incognito field, which never
     * keeps anything (#383), and also for the first moment of a request, until it has asked the field.
     */
    private var inFlightResend: RetainedAudio? = null

    /**
     * A transcription that was cancelled but may still be unwinding. Cancelling interrupts a network wait at
     * once, but not the audio work around it (speed-up, packing, the on-device engine), which runs on to its
     * end and then deletes its scratch files. Those have fixed names, so the next request waits for it rather
     * than lose its own copies to that cleanup. A resend tapped right after a stop (#437) is the case this
     * exists for.
     */
    private var unwindingTranscribeJob: Job? = null

    /** Recorded seconds of [inFlightAudio], so a rescued dictation still counts for the right length. */
    private var inFlightSeconds = 0L

    /**
     * The history row the in-flight request has already written (issue #358), so a rescue can carry it
     * over instead of opening a second one. Without this the escape to the local model would leave the
     * abandoned cloud attempt behind as a permanent red entry beside the dictation that succeeded.
     */
    private var inFlightHistoryId: Long? = null

    /** Cache file name for the merged audio when a continued interrupted recording is stitched together. */
    private const val MERGED_AUDIO_NAME = "dictate_merged.wav"
    // Silence trimming (issue #232): cache file for the trimmed upload, plus the gap thresholds — a silence
    // gap longer than TRIM_MAX_SILENCE_MS is collapsed down to TRIM_KEEP_SILENCE_MS (a short pad on each
    // side of the cut); shorter, natural pauses are left untouched.
    private const val TRIMMED_AUDIO_NAME = "dictate_trimmed.wav"
    private const val TRIM_MAX_SILENCE_MS = 2_000
    private const val TRIM_KEEP_SILENCE_MS = 400
    /** Cache file for the sped-up upload copy (issue #272); the recording itself is never overwritten. */
    private const val SPED_UP_AUDIO_NAME = "dictate_speedup.wav"
    private const val PACKED_AUDIO_NAME = "dictate_upload.m4a"

    /**
     * From which recording size on the upload is packed into AAC (#281). 16 MiB of 16 kHz mono WAV is
     * about 8 minutes 45 seconds of speech.
     *
     * Measured on a Galaxy A55: packing runs at 73–83× realtime and shrinks the file by 3.96×, so at
     * this size it costs ~7 s and removes ~12 MB from the upload. Below it the sums invert — a 2.5 s
     * dictation spent 113 ms encoding to save 58 kB, which on a fast connection is 15 ms of upload —
     * so short dictations are left exactly as they were.
     *
     * Deliberately well under the 25 MiB that OpenAI and Groq allow, because [ProviderRegistry
     * .maxUploadBytes] returns 0 for every other provider and 0 means "unknown", not "unlimited". A
     * threshold sitting on the known limit would never rescue a provider whose real limit is lower.
     */
    private const val PACK_ABOVE_BYTES = 16L * 1024 * 1024

    /**
     * Whether a [wavBytes] upload is worth packing for a provider that allows [limitBytes] (0 =
     * unknown). Above [PACK_ABOVE_BYTES] always; below it only when the provider's own limit is close
     * enough that the WAV would otherwise be refused — three quarters of it, so the decision is made
     * before the edge rather than at it.
     *
     * Never into a container the provider is known to refuse: packing makes M4A, and where [accepted]
     * lacks it the upload was refused, or converted straight back to WAV (Azure's MAI models, measured
     * 2026-11-03). An empty [accepted] is unknown and packs as before.
     */
    internal fun shouldPack(wavBytes: Long, limitBytes: Long, accepted: Set<AudioContainer> = emptySet()): Boolean =
        (accepted.isEmpty() || AudioContainer.M4A in accepted) &&
            (wavBytes > PACK_ABOVE_BYTES || (limitBytes > 0L && wavBytes > limitBytes / 4 * 3))
    /** Cache file for a recording taken back from a hanging cloud request to finish on-device (#270). */
    private const val RESCUED_AUDIO_NAME = "dictate_rescued.wav"
    /** The recording handed to the fallback provider (#455), with the original's extension appended. */
    private const val FALLBACK_AUDIO_BASENAME = "dictate_fallback"

    /** How a [transcribe] ended that passed its dictation on to the fallback provider: not at all, yet. */
    private const val OUTCOME_HANDED_OVER = "fallback"

    // "No speech detected" on the screen, told apart in the problem report (#541): the app's own check found the
    // recording silent and sent nothing, or it was sent and nothing came back.
    private const val PROBLEM_SILENT_RECORDING = "no speech found in the recording, nothing sent"
    private const val PROBLEM_EMPTY_ANSWER = "sent, but the answer was empty"
    // Realtime (#128, #372, #447): how often the wait after finish() reads the session's backlog and the
    // time of the last text. The rules themselves are RealtimeTailWatch's; the session's own close wakes
    // the wait at once, so this only sets how promptly silence and a drained queue are noticed.
    private const val REALTIME_TAIL_POLL_MS = 50L

    // How long a lost microphone (#411) is left to settle before the route is decided again. A single
    // disconnect arrives as a burst of removals and the audio service needs a moment to agree on what is
    // left, so re-routing on the first event would only mean re-routing again on the third.
    private const val ROUTE_SETTLE_MS = 250L

    // At most this many handovers per dictation. A route that answers every swap with more silence is
    // not going to be fixed by a fourth attempt, and repeating it would cut the recording to pieces.
    private const val MAX_ROUTE_SWAPS = 3

    /** The reason of a lost route whose device is gone, as opposed to one that has fallen silent. */
    private const val ROUTE_LOST_REMOVED = "deviceRemoved"

    /**
     * 20 Hz is responsive for a voice indicator while avoiding a display-rate UI loop. Internal because
     * the waveform (#371) draws one bar per sample and has to scroll at exactly this rate; a copy of the
     * number in the renderer would eventually drift from this one.
     */
    internal const val AUDIO_LEVEL_SAMPLE_MS = 50L

    /** Shortest gap between two wake-up pokes at the same sleeping server (#189). */
    private const val WARM_UP_THROTTLE_MS = 60_000L

    /**
     * How much of the last dictation the field must still end in for its full stop to be put back (#468).
     * Enough that typing, a moved cursor or another field never matches by chance; the keyboard's own
     * view of the text before the cursor is a window, not the whole field.
     */
    private const val HELD_STOP_MATCH_CHARS = 64

    /** How long after a stop by itself a tap still counts as meant for the recording; see [hasJustStoppedItself]. */
    private const val STOPPED_ITSELF_GRACE_MS = 800L

    /** How long the key shows a lock after latching, before dissolving into its ordinary icon. */
    private const val PUSH_TO_TALK_LOCK_FLASH_MS = 750L

    // Cumulative recorded audio after which the rate / donate nudges appear (roadmap 9.7/9.8).
    // Jannis, 2026-11-05: 3 and 5 minutes put the two asks a couple of dictations apart in somebody's
    // first days, so they now leave a real stretch of use between them.
    private const val RATE_THRESHOLD_SECONDS = 300L    // 5 min
    private const val DONATE_THRESHOLD_SECONDS = 600L  // 10 min

    /**
     * Hold-to-record (issue #235), the walkie-talkie alternative to the tap-toggle [onMicClick]. The
     * gesture layer calls [onPushToTalkPress] when the finger lands, [onPushToTalkHold] once the press is
     * too long for a tap, [onPushToTalkSlide] as the finger moves, [lockPushToTalk] when it is slid far
     * enough up, and [onPushToTalkUp] or [onPushToTalkTap] on release.
     *
     * Works for plain and real-time recordings alike — both are a start/stop pair, and real-time even
     * suits it better because text appears while the finger is still down. Long-form segmented is
     * excluded by the caller: holding a finger down for a ten-minute dictation defeats the point.
     *
     * The recording starts here and not once the press has proved to be a hold. The mic answers the finger
     * at once now, and whoever sees it answer begins to speak: waiting out the hold delay lost the first
     * 300 ms of that. A tap keeps the recording it finds running, so nothing is started twice.
     *
     * Returns whether the press has been answered, by a recording or by the message that says why there is
     * none. If not, a tap still has to be delivered as the ordinary key press.
     */
    fun onPushToTalkPress(context: Context): Boolean {
        endDiscard()
        // Idempotent: the gesture layer can be torn down and restarted mid-press (a recomposition with a
        // new pointerInput key), and re-entering here would otherwise start a second recording.
        if (_pushToTalkPhase.value.fingerDown || !canStartRecording() || hasJustStoppedItself()) return false
        pttStopPending = false
        clearSlide()
        setPushToTalk(phase = PushToTalkPhase.PRESSED, lockFlash = false)
        // Starting a recording gives up the audio an offer on the bar still holds (an interrupted or failed
        // dictation), and a finger that merely brushed the mic must not do that. There the start waits
        // until the press is a tap or a hold, as it always did.
        if (_state.value !is UiState.Idle) return false
        startHeldRecording(context)
        return true
    }

    /**
     * The press is a hold. Returns false when there is nothing to hold, because the recording was refused
     * or has already failed, so the gesture layer lets go of the finger.
     */
    fun onPushToTalkHold(context: Context): Boolean {
        if (_pushToTalkPhase.value == PushToTalkPhase.HOLDING) return true
        if (_pushToTalkPhase.value != PushToTalkPhase.PRESSED) return false
        if (!isRecordingOrStarting() && !startHeldRecording(context)) return false
        setPushToTalk(phase = PushToTalkPhase.HOLDING)
        return true
    }

    /** Lifted before it became a hold: an ordinary tap, so the recording the press started runs on its own. */
    fun onPushToTalkTap() {
        if (!_pushToTalkPhase.value.fingerDown) return
        setPushToTalk(phase = PushToTalkPhase.NONE)
        clearSlide()
    }

    /**
     * Puts the slide back to where the key is: for every new recording, and for one that runs on without the
     * finger. Not when the recording ends with the gesture. The bar draws from these directly and is still
     * being shown out then, and it would be seen with its bin shut and its hint back for one frame.
     */
    private fun clearSlide() {
        _cancelSlideProgress.value = 0f
        _lockSlideProgress.value = 0f
    }

    /** The system took the press away before it became anything: whatever it started is dropped. */
    fun onPushToTalkAborted(context: Context) {
        if (isRecordingOrStarting()) onPushToTalkUp(context, send = false) else onPushToTalkTap()
    }

    /** Starts the recording under the finger; false when it was refused, which leaves nothing to hold. */
    private fun startHeldRecording(context: Context): Boolean {
        outputTarget = OutputTarget.IME
        startRecording(context)
        if (isRecordingOrStarting()) return true
        setPushToTalk(phase = PushToTalkPhase.NONE)
        return false
    }

    private fun isRecordingOrStarting(): Boolean =
        startJob?.isCompleted == false || (_state.value is UiState.Recording && !discardingBar)

    /**
     * Reports how far the finger has slid towards the cancel target: [progress] 0..1, where 1 means it
     * reached it. Crossing it discards the recording immediately rather than waiting for the release —
     * that is what voice-message UIs do, and waiting would leave the user holding a recording they have
     * already thrown away. Returns true once the gesture is over so the caller can stop tracking.
     */
    fun onPushToTalkSlide(progress: Float): Boolean {
        if (!_pushToTalkPhase.value.fingerDown) return _pushToTalkPhase.value != PushToTalkPhase.LOCKED
        _cancelSlideProgress.value = progress.coerceIn(0f, 1f)
        if (progress >= 1f) {
            cancelRecording(DiscardMotion.THROWN)
            return true
        }
        return false
    }

    /** Slide-up progress towards the lock, 0..1 — drives how far the lock target closes. */
    fun onPushToTalkLockSlide(progress: Float) {
        if (_pushToTalkPhase.value.fingerDown) _lockSlideProgress.value = progress.coerceIn(0f, 1f)
    }

    /** Latches the recording so it keeps running after the finger lifts (slide up into the lock). */
    fun lockPushToTalk() {
        if (_pushToTalkPhase.value == PushToTalkPhase.HOLDING) {
            // Latched *and* flashing in the same emission: as two flows the key was drawn once with
            // its ordinary icon in between, which is exactly the frame this replaces.
            setPushToTalk(phase = PushToTalkPhase.LOCKED, lockFlash = true)
            clearSlide()
            scope.launch {
                delay(PUSH_TO_TALK_LOCK_FLASH_MS)
                setPushToTalk(lockFlash = false)
            }
        }
    }

    private val _pushToTalkVisuals = MutableStateFlow(PushToTalkVisuals())
    /** Phase, lock confirmation and discard flight as one value — see [PushToTalkVisuals]. */
    val pushToTalkVisuals: StateFlow<PushToTalkVisuals> = _pushToTalkVisuals.asStateFlow()

    /**
     * Finger lifted: send, or — when [send] is false because the hold was too short to be a dictation —
     * silently drop it. The gesture layer decides which, since only it knows when the finger landed.
     */
    fun onPushToTalkUp(context: Context, send: Boolean) {
        // Locked: the recording carries on and is ended by the stop button, exactly like tap-toggle.
        if (!_pushToTalkPhase.value.fingerDown) return
        setPushToTalk(phase = PushToTalkPhase.NONE)
        // Still starting up — let the start job end it the moment the recorder exists, whichever way it is
        // to end. Cancelling the job part way instead would be taken by its own catch for a recording that
        // failed, and a release just past the tap window lands in exactly that stretch.
        if (_state.value !is UiState.Recording && startJob?.isActive == true) {
            pttStopSends = send
            pttStopPending = true
            return
        }
        // Let go after the tap window but before a dictation could have happened (#422): a slow tap or a
        // hold given up on. Neither is worth a request, and latching instead would leave the mic open for
        // someone who believes they let go of it — so nothing happens, and the next tap simply works. No
        // flight to the bin either: that is the answer to a discard the user chose, not to a press that
        // came to nothing.
        //
        // This is not the 400 ms latch that was taken out after #235. That one papered over releases
        // nobody made — Compose ended real-time holds about 100 ms in — and it kept the recording; releases
        // come from the window's own touch stream now (see DictateHoldTouch), so a short one is a short one.
        if (send && _state.value is UiState.Recording) stopAndTranscribe(context) else cancelRecording()
    }

    /**
     * True when the mic should behave as hold-to-record: the user enabled it and the upcoming recording
     * is not long-form segmented, which cannot sensibly be held down for its whole duration.
     */
    fun isPushToTalkActive(context: Context): Boolean =
        prefs.dictate.pushToTalk.get() && !isSegmentedMode(context.applicationContext)

    /**
     * True when a tap on the mic would start a fresh recording — everything except a recording already
     * running or a request in flight. Notably that includes the interrupted-recording chip (issue #111):
     * it is a resting state with an offer on it, so holding the mic there has to work exactly as it does
     * on a plain idle keyboard, which it did not while this was an `is UiState.Idle` check.
     */
    fun canStartRecording(): Boolean = when {
        // A start still under way already owns the next recording; see [startRecording] (#147).
        startJob?.isCompleted == false -> false
        // Only a bar that is being shown out; see [endDiscard].
        discardingBar -> true
        else -> when (_state.value) {
            is UiState.Recording, is UiState.Transcribing, is UiState.Rewording -> false
            else -> true
        }
    }

    /**
     * True while the recording bar is only still on screen so a discarded recording has a bin to land in.
     * Nothing is being captured any more, so every entry point has to call [endDiscard] first rather than
     * act on a state that looks like a live recording but is not one.
     */
    @Volatile private var discardingBar = false

    /** Takes that bar away once its [DiscardMotion] has played. */
    private var discardJob: Job? = null

    /**
     * Ends the farewell of a discarded recording right now. Whoever throws one away and presses the mic
     * again wants the next recording, not the rest of an animation; that press used to do nothing at all.
     */
    private fun endDiscard() {
        if (!discardingBar) return
        discardJob?.cancel()
        discardJob = null
        discardingBar = false
        setPushToTalk(discard = DiscardMotion.NONE)
        if (_state.value is UiState.Recording) _state.value = UiState.Idle
    }

    /**
     * Single entry point for the mic button: starts recording, or stops and transcribes. [target]
     * selects where the finished text goes — the keyboard editor for the in-keyboard mic (default), or
     * the accessibility-injected field for the floating button (issue #88). It is latched when a fresh
     * recording starts, so the stop tap from the same source uses the same destination.
     */
    fun onMicClick(context: Context, target: OutputTarget = OutputTarget.IME) {
        endDiscard()
        if (hasJustStoppedItself()) return
        when (_state.value) {
            is UiState.Recording -> stopAndTranscribe(context)
            // Tapping the mic while transcribing or rewording aborts it (the button shows a stop icon,
            // see the ComputingEvaluator) — e.g. after accidentally sending a prompt (issue #192). A
            // transcription keeps its recording for a resend (#437).
            is UiState.Transcribing -> stopTranscription(context)
            is UiState.Rewording -> cancelRewording()
            else -> {
                outputTarget = target
                startRecording(context)
            }
        }
    }

    /** Returns once a start that is under way has become a recording or come to nothing; at once without one. */
    suspend fun awaitStart() {
        startJob?.join()
    }

    /** How far the current dictation is, for a command from another app (#540), whoever started it. */
    fun dictationForAutomation(): AutomationRoute.Dictation = when {
        startJob?.isCompleted == false && _state.value !is UiState.Recording -> AutomationRoute.Dictation.STARTING
        else -> when (_state.value) {
            is UiState.Recording ->
                if (discardingBar) AutomationRoute.Dictation.NONE else AutomationRoute.Dictation.RECORDING
            is UiState.Transcribing, is UiState.Rewording -> AutomationRoute.Dictation.SENDING
            else -> AutomationRoute.Dictation.NONE
        }
    }

    /**
     * The stop command of another app (#540). One that outruns the recorder is kept until there is something to
     * stop, like a finger lifted early: with a start on pressing a key and a stop on letting go of it, dropping it
     * would leave the microphone open for someone who believes they closed it.
     */
    fun stopFromAutomation(context: Context) {
        if (dictationForAutomation() == AutomationRoute.Dictation.STARTING) {
            pttStopSends = true
            pttStopPending = true
        } else if (_state.value is UiState.Recording && !discardingBar) {
            stopAndTranscribe(context)
        }
    }

    /** The cancel command of another app (#540): the bin while recording, the stop button after it. */
    fun cancelFromAutomation(context: Context) {
        when (_state.value) {
            is UiState.Transcribing -> stopTranscription(context)
            is UiState.Rewording -> cancelRewording()
            else -> cancelOrDiscardSegment(context)
        }
    }

    /**
     * Toggles a prompt in the recording-time queue (ROW layout): while a recording/transcription is in
     * flight, tapping a prompt chip enqueues it (or removes it if already queued) instead of applying it
     * immediately. The queue is applied in tap order to the finished transcript (see [applyPendingPrompts]).
     * No-op outside the recording/transcribing states or for non-persisted prompts.
     */
    fun togglePendingPrompt(prompt: PromptModel) {
        if (_state.value !is UiState.Recording && _state.value !is UiState.Transcribing) return
        if (!prompt.isPersisted()) return
        restartPause()
        val current = _pendingPrompts.value
        _pendingPrompts.value = if (current.any { it.id == prompt.id }) {
            current.filterNot { it.id == prompt.id }
        } else {
            current + prompt
        }
    }

    /** Toggles pause/resume of the in-progress recording. No-op outside the recording state. */
    fun togglePause() {
        val current = _state.value as? UiState.Recording ?: return
        val rec = recorder ?: return
        restartPause()
        if (current.paused) {
            rec.resume()
            _state.value = current.copy(startedAtMs = SystemClock.elapsedRealtime(), paused = false)
        } else {
            rec.pause()
            val segment = SystemClock.elapsedRealtime() - current.startedAtMs
            _state.value = current.copy(accumulatedMs = current.accumulatedMs + segment, paused = true)
        }
    }

    /** The active dictation language (defaults to auto-detect); read live from the JetPref store. */
    fun activeLanguage(): DictateLanguage = DictateLanguages.of(prefs.dictate.activeInputLanguage.get())

    /** Advances the active language to the next entry in the user's selected subset (no-op if ≤1). */
    fun cycleLanguage() {
        val selection = DictateLanguages.parseSelection(prefs.dictate.inputLanguages.get())
        if (selection.size <= 1) return
        val currentCode = prefs.dictate.activeInputLanguage.get()
        val idx = selection.indexOfFirst { it.code == currentCode }
        val next = selection[(idx + 1) % selection.size] // idx == -1 (unknown) → starts at index 0
        restartPause()
        scope.launch { prefs.dictate.activeInputLanguage.set(next.code) }
    }

    /** Sets the active dictation language explicitly (from the recording bar's language picker). */
    fun setLanguage(code: String) {
        scope.launch { prefs.dictate.activeInputLanguage.set(code) }
    }

    /**
     * Has [id] transcribe from now on, from the keyboard's own picker (issue #431). On this scope rather than
     * the panel's, which leaves composition the moment the choice closes it.
     *
     * While the active language has a provider of its own (issue #541), the pick changes that one. Setting the
     * active provider instead would leave this language where it is, so the tap would seem to do nothing, and
     * would move every other language.
     */
    fun setTranscriptionProvider(context: Context, id: String) {
        val language = prefs.dictate.activeInputLanguage.get()
        val ownProvider = ActiveTranscription.providers(context.applicationContext, prefs).ownIdFor(language) != null
        scope.launch {
            if (ownProvider) {
                prefs.dictate.languageProviders.set(
                    LanguageProviders.with(prefs.dictate.languageProviders.get(), language, id),
                )
            } else {
                prefs.dictate.transcriptionProviderId.set(id)
            }
        }
    }

    /**
     * The keyboard's language was just switched from [previous] to [locale] — or, with no [previous], the
     * setting that follows it was just turned on (issue #431). With [prefs.dictate.languageFollowsKeyboard]
     * on, dictation follows, if the language is one the user dictates in ([DictateLanguages.forKeyboard]).
     *
     * Called from the switch itself and never from a subtype flow: that flow also answers when the keyboard
     * starts, first with the default subtype and then with the stored one, and following *that* would undo
     * a hand-picked language every time the process comes back. For the same reason a switch that lands on
     * the same language — the only subtype, or a second layout for it — changes nothing. Mid-dictation it
     * behaves like the language chip on the recording bar: a batch dictation is sent in the new language, a
     * live one keeps its own.
     */
    fun followKeyboardLanguage(locale: Locale, previous: Locale? = null) {
        if (!prefs.dictate.languageFollowsKeyboard.get()) return
        val selectionRaw = prefs.dictate.inputLanguages.get()
        val match = DictateLanguages.forKeyboard(locale, selectionRaw) ?: return
        // Compared as the dictation language each side implies, not as locales: Hindi's varnamala and
        // transliteration layouts carry different tags and are still one spoken language.
        if (previous != null && DictateLanguages.forKeyboard(previous, selectionRaw) == match) return
        if (match.code != prefs.dictate.activeInputLanguage.get()) setLanguage(match.code)
    }

    /**
     * The languages to hand to a model whose language field takes a *list* (OpenAI's gpt-transcribe
     * generation, Soniox, Gemini) — the user's own selection while auto-detect is active, nothing
     * otherwise. See [DictateLanguages.expectedLanguages] (issue #99).
     */
    private fun expectedLanguages(
        language: String = prefs.dictate.activeInputLanguage.get(),
    ): List<String> = DictateLanguages.expectedLanguages(
        activeCode = language,
        selectionRaw = prefs.dictate.inputLanguages.get(),
    )

    /**
     * Snaps [activeInputLanguage] back into the current [inputLanguages] selection. A stale active
     * code — most importantly "detect" left over after the user disabled auto-detect — would otherwise
     * keep the transcription request on auto-detect (language = null, so e.g. Portuguese gets detected
     * as English) and show a phantom globe on the recording bar. Falls back to the first selected
     * language and persists the correction. No-op when the active code is already selected.
     */
    private suspend fun reconcileActiveLanguage() {
        val selection = DictateLanguages.parseSelection(prefs.dictate.inputLanguages.get())
        if (selection.isEmpty()) return
        val current = prefs.dictate.activeInputLanguage.get()
        if (selection.none { it.code == current }) {
            prefs.dictate.activeInputLanguage.set(selection.first().code)
        }
    }

    /**
     * Reloads the prompt list from the shared `prompts.db` into [prompts]. Cheap and idempotent;
     * called when the keyboard (re-)appears so the chip strip reflects edits made in the settings.
     */
    fun refreshPrompts(context: Context) {
        val appContext = context.applicationContext
        scope.launch {
            val loaded = withContext(Dispatchers.IO) { promptsDb(appContext).getAll() }
            _prompts.value = loaded
            // The same read also feeds the typed snippet triggers (issue #283), so an edit made in the
            // settings is live on the very next keystroke.
            SnippetTriggers.update(loaded)
        }
    }

    /** Clears a transient error back to idle (the Smartbar UI calls this after showing it briefly). */
    fun clearError() {
        if (_state.value is UiState.Error) _state.value = UiState.Idle
    }

    /**
     * Opens the Dictate provider settings from the keyboard, used by the "fixable" errors (e.g. an
     * invalid or missing API key, roadmap 1.12). Launched as a new task since an IME has no activity of
     * its own; clears the error afterwards so the Smartbar returns to normal, unless it holds a recording
     * that can be sent again once the setting is right ([UiState.Error.canResend]). [addNew] lands on the
     * add-a-provider list instead, for the keyboard's provider picker (issue #431).
     */
    fun openProviderSettings(context: Context, addNew: Boolean = false) {
        val route = if (addNew) "settings/dictate/providers/add" else "settings/dictate/providers"
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("ui://florisboard/$route"))
                    // BROWSABLE is required: FlorisAppActivity.onNewIntent only routes a VIEW intent to the
                    // nav-graph deep-link handler when it carries this category, otherwise it treats the
                    // intent as an extension-import and lands on the wrong screen.
                    .addCategory(Intent.CATEGORY_BROWSABLE)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
        clearErrorUnlessResendable()
    }

    /**
     * Opens the Dictate Cloud screen from the keyboard so credit can be topped up without losing the
     * place in whatever was being written. Same new-task launch as [openProviderSettings].
     */
    fun openCloudSettings(context: Context) {
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("ui://florisboard/settings/dictate/cloud"))
                    .addCategory(Intent.CATEGORY_BROWSABLE)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
        clearErrorUnlessResendable()
    }

    /**
     * Opens the page that sets rewording up, for someone who dictates without an online service and has just
     * asked for something that needs one. Same new-task launch as [openProviderSettings].
     *
     * CLEAR_TASK on top of it, because without that the navigation library restarts the task itself, and does it
     * on top of the home screen. The page closes when it is done, and that has to lead back to the text the user
     * wanted reworded. If that text is in this very app, there is no task to clear: the page opens on top of it.
     */
    fun openRewordingSetup(context: Context) {
        val onTop = FlorisAppActivity.isInFront
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("ui://florisboard/settings/dictate/rewording/setup"))
                    .addCategory(Intent.CATEGORY_BROWSABLE)
                    .putExtra(FlorisAppActivity.EXTRA_REWORDING_SETUP_ON_TOP, onTop)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    .addFlags(if (onTop) 0 else Intent.FLAG_ACTIVITY_CLEAR_TASK),
            )
        }
        clearError()
    }

    /** [clearError] for a chip whose button was used, except one that still has a recording to send. */
    private fun clearErrorUnlessResendable() {
        if ((_state.value as? UiState.Error)?.canResend != true) clearError()
    }

    /**
     * Which half of a dictation a failure came from. The messages have to name the right one: a rewording
     * that died used to report "Unknown error during transcription", which cost a reporter the time to
     * rule out his key, his model and his reasoning setting before writing in (issue #284).
     */
    private enum class Stage { TRANSCRIPTION, REWORDING }

    /**
     * The stage a failure belongs to, read from what was running when it was thrown: only the code that
     * starts a rewording sets [UiState.Rewording], so the state *is* the record of which half was busy.
     * Deliberately not a field of its own — one left set by a previous dictation would mislabel the next.
     */
    private fun stageOf(state: UiState): Stage =
        if (state is UiState.Rewording) Stage.REWORDING else Stage.TRANSCRIPTION

    /** Where the current dictation was started, the way the problem report calls it (issue #541). */
    private fun surfaceForReport(): String = when (outputTarget) {
        OutputTarget.IME -> "keyboard"
        OutputTarget.OVERLAY -> "floating button"
        OutputTarget.RECOGNITION_SERVICE -> "voice input for another app"
    }

    /**
     * Remembers a failure for the problem report (issue #541): when, what kind, and with which engine. Nothing the
     * provider wrote is kept, see [dev.patrickgold.florisboard.dictate.report.ProblemEvent].
     */
    private fun noteProblem(step: String, problem: String, engine: String? = null, outcome: String? = null) =
        ProblemLog.add("$step, ${surfaceForReport()}", problem, engine, outcome)

    private fun noteProblem(step: String, failure: Throwable, engine: String?, outcome: String? = null) =
        ProblemLog.add("$step, ${surfaceForReport()}", failure, engine, outcome)

    /** [account] and [model] are those of the transcription; a rewording has its own. */
    private fun noteProblem(
        stage: Stage,
        failure: Throwable,
        account: ProviderAccount? = null,
        model: String = "",
        onDevice: Boolean = false,
        outcome: String? = null,
    ) {
        val engine = when {
            stage == Stage.REWORDING -> rewordingAccount().let { engineForReport(it, chatModelFor(it, presetFor(it))) }
            onDevice -> engineForReport(localTranscriptionAccount(), model)
            else -> account?.let { engineForReport(it, model) }
        }
        noteProblem(stage.name.lowercase(), failure, engine, outcome)
    }

    /** How dictation is set up right now, for the problem report (issue #541): names and switches, no contents. */
    fun setupForReport(context: Context): List<String> {
        val account = transcriptionAccount(context)
        val providers = ActiveTranscription.providers(context, prefs)
        val ownProviders = DictateLanguages.parseSelection(prefs.dictate.inputLanguages.get()).mapNotNull { language ->
            val own = providers.ownIdFor(language.code) ?: return@mapNotNull null
            "${language.code}: ${engineForReport(prefs.dictate.providerAccounts.get().getOrEmpty(own), "")}"
        }
        val rewording = rewordingAccount()
        val fallback = fallbackIdFor(context, account)?.let { prefs.dictate.providerAccounts.get().getOrEmpty(it) }
        fun transcriber(of: ProviderAccount) = engineForReport(of, transcriptionModelFor(context, of, presetFor(of)))
        return listOf(
            "Transcription: ${transcriber(account)}" +
                (if (account.apiKey.isBlank() && requiresKey(account)) " (no API key)" else "") +
                (if (account.transcriptionViaChat) " (as a chat request)" else ""),
            "Fallback: ${fallback?.let(::transcriber) ?: "none"}",
            "Rewording: " + if (!prefs.dictate.rewordingEnabled.get()) "off" else {
                engineForReport(rewording, chatModelFor(rewording, presetFor(rewording))) +
                    when (currentRewordingBlocker()) {
                        RewordingBlocker.NO_KEY -> " (no API key)"
                        RewordingBlocker.NO_MODEL -> " (no model)"
                        null -> ""
                    }
            },
            "Language: " + prefs.dictate.activeInputLanguage.get()
                .let { if (it == DictateLanguages.DETECT) "detected by the model" else it },
            "Languages with a provider of their own: " + ownProviders.joinToString(", ").ifEmpty { "none" },
            "Real-time: " + if (isRealtimeActive(context)) "on, ${realtimeEngineForReport(context)}" else "off",
            "Long-form: " + when (prefs.dictate.longformMode.get()) {
                DictateLongformMode.OFF -> "off"
                DictateLongformMode.MANUAL -> "split by hand"
                DictateLongformMode.AUTO -> "split after ${prefs.dictate.longformAutoSplitSeconds.get()} s of silence"
            },
            "Stops after a pause: " + prefs.dictate.stopAfterPauseSeconds.get().let { if (it > 0) "of $it s" else "no" },
            "Automatic formatting: " + if (prefs.dictate.autoFormattingEnabled.get()) "on" else "off",
            "Prompts applied by themselves: ${promptsDb(context.applicationContext).getAll().count { it.autoApply }}",
        )
    }

    /** The provider and model a real-time dictation runs on, for the problem report. */
    private fun realtimeEngineForReport(context: Context): String {
        val account = transcriptionAccount(context)
        val model = localStreamingModelDir(context)?.name
            ?: account.realtimeModel.ifBlank { presetFor(account).defaultRealtimeModel.orEmpty() }
        return engineForReport(account, model)
    }

    /**
     * Enters (or updates) [UiState.Transcribing], keeping the clock that the wait actually started with
     * (issue #355).
     *
     * A retry and the handover to the on-device fallback both publish a fresh state object, but neither
     * is a fresh wait — the person watching has been waiting since the recording stopped, and that total
     * is the number worth showing. So the stamp is inherited whenever we are already transcribing, and
     * only a transition from another state (Recording, Idle) starts a new one. A hand-over to a fallback
     * provider (#455) is the same wait continued, and keeps the stamp the same way.
     */
    private fun setTranscribing(attempt: Int = 1, localModel: String? = null, via: String? = null) {
        val startedAtMs = (_state.value as? UiState.Transcribing)?.startedAtMs
            ?: SystemClock.elapsedRealtime()
        _state.value = UiState.Transcribing(attempt, localModel, startedAtMs, via)
    }

    /** Localized one-line headline for an API error [kind] (roadmap 1.12 specific error messages). */
    private fun errorMessageRes(kind: DictateApiException.Kind, stage: Stage): Int = when (kind) {
        DictateApiException.Kind.INVALID_API_KEY -> R.string.dictate__error_invalid_api_key
        DictateApiException.Kind.QUOTA_EXCEEDED -> R.string.dictate__error_quota_exceeded
        DictateApiException.Kind.CONTENT_SIZE_LIMIT -> R.string.dictate__error_content_size_limit
        DictateApiException.Kind.TEXT_SIZE_LIMIT -> R.string.dictate__error_text_size_limit
        DictateApiException.Kind.FORMAT_NOT_SUPPORTED -> R.string.dictate__error_format_not_supported
        DictateApiException.Kind.MODEL_UNAVAILABLE -> R.string.dictate__error_model_unavailable
        DictateApiException.Kind.TIMEOUT -> R.string.dictate__error_timeout
        DictateApiException.Kind.NETWORK -> R.string.dictate__error_network
        DictateApiException.Kind.SERVER_ERROR -> R.string.dictate__error_server
        // Only the catch-all needs to know the stage. Every other kind either reads correctly for both
        // ("Check your API key", "Request timed out") or can only happen in one of them at all — an
        // over-long recording is never a rewording, a text too long to reword is never a transcription.
        DictateApiException.Kind.UNKNOWN -> when (stage) {
            Stage.TRANSCRIPTION -> R.string.dictate__error_unknown
            Stage.REWORDING -> R.string.dictate__error_rewording_failed
        }
    }

    /**
     * Builds an [UiState.Error] from an API exception: a localized headline (per [DictateApiException.Kind]),
     * the raw provider text kept as the tappable detail, and the contextual action — resend the kept audio
     * for retryable failures, open settings for a bad/missing key, otherwise none.
     */
    /** Failures where resending is pointless but the recording is worth saving instead (issue #144). */
    private val EXPORTABLE_ERROR_KINDS = setOf(
        DictateApiException.Kind.CONTENT_SIZE_LIMIT,
        DictateApiException.Kind.FORMAT_NOT_SUPPORTED,
    )

    /**
     * Whether a failed *transcription* should be answered with "the on-device engine needs no network"
     * (issue #262).
     *
     * The reporter there is in mainland China, where every cloud provider is blocked and the app said
     * nothing more useful than "request timed out" — while the one path that does work was sitting in
     * the settings, undiscovered. Rather than guessing at censorship from the device region, this asks a
     * question that is worth answering in every case where it is true: the recording did not reach a
     * provider, and this phone is not set up to fall back to transcribing it itself. Whether the cause
     * is a firewall, a tunnel or an airplane, the advice is the same and it is correct.
     *
     * False once the fallback is armed *and* a model is installed, because then it already took over
     * silently and the failure the user is looking at is something else.
     */
    private fun shouldSuggestOnDevice(
        context: Context,
        kind: DictateApiException.Kind,
        preset: ProviderPreset,
    ): Boolean {
        if (kind != DictateApiException.Kind.NETWORK && kind != DictateApiException.Kind.TIMEOUT) return false
        if (preset.transcriptionApi == TranscriptionApi.LOCAL_ONDEVICE) return false
        val localAccount = prefs.dictate.providerAccounts.get().getOrEmpty(ProviderRegistry.LOCAL.id)
        val localModel = transcriptionModelFor(context, localAccount, ProviderRegistry.LOCAL)
        val ready = localModel.isNotBlank() && LocalModelManager.isInstalled(context, localModel)
        return !(ready && fallbackIdFor(context, transcriptionAccount(context)) == ProviderRegistry.LOCAL.id)
    }

    /**
     * A sentence saying where the failing model came from, when the provider complained about a model
     * the user never chose (issue #313).
     *
     * An empty stored model means "follow the preset", which is what lets an app update move a provider
     * off a retired model — but when nobody moves it, the user is shown a provider error naming a model
     * they have never seen in their settings. That reads as the app sending the wrong thing, and it was
     * reported as exactly that, at length.
     *
     * Deliberately narrow. It is attached only when the provider's own text mentions the very model that
     * was sent, so an unrelated failure never grows advice about model settings, and only when nothing in
     * the account chose that model — a model the user picked needs no explanation of where it came from.
     */
    private fun defaultModelNote(context: Context, stage: Stage, providerText: String?): String? {
        if (stage != Stage.REWORDING || providerText.isNullOrBlank()) return null
        val account = rewordingAccount()
        val preset = presetFor(account)
        if (!chatModelIsPresetDefault(account, preset)) return null
        val model = chatModelFor(account, preset)
        if (model.isBlank() || !providerText.contains(model)) return null
        return context.getString(
            R.string.dictate__error_rewording_default_model, model, preset.displayName,
        )
    }

    /**
     * The headline, and the replacement the provider names, for a request refused because its model was
     * switched off (#503); null for every other refusal, which keeps "Model not available for this key".
     *
     * Either the catalog's date for the model in use has passed, or the provider's own words say it was
     * retired and name that very model — the second covers ids the catalog never knew, such as a Gemini model
     * picked under 5.x. The model is the one the stage ran with: a fallback or streaming model that failed
     * instead is not named, because the provider's text then names a different one.
     */
    private fun retiredModelError(context: Context, e: DictateApiException, stage: Stage): Pair<String, String?>? {
        if (e.kind != DictateApiException.Kind.MODEL_UNAVAILABLE) return null
        val account = if (stage == Stage.REWORDING) rewordingAccount() else transcriptionAccount(context)
        val preset = presetFor(account)
        val model = if (stage == Stage.REWORDING) {
            chatModelFor(account, preset)
        } else {
            transcriptionModelFor(context, account, preset)
        }.trim()
        if (model.isEmpty()) return null
        val dated = ModelCatalog.retirement(preset.id, model)?.takeIf { !java.time.LocalDate.now().isBefore(it.on) }
        val said = e.isModelRetired && e.message.orEmpty().contains(model)
        if (dated == null && !said) return null
        return ModelRetirementText.retired(context, preset.displayName, model) to
            dated?.let { ModelRetirementText.replacement(context, it) }
    }

    private fun apiError(
        e: DictateApiException,
        context: Context,
        canResend: Boolean,
        suggestOnDevice: Boolean = false,
        stage: Stage = Stage.TRANSCRIPTION,
        // True when the local engine did the work (#354). Only a timeout reads differently for it:
        // "Request timed out" is a sentence about a server, and nothing was requested from one.
        onDevice: Boolean = false,
        // The provider the failing one had stepped in for. The details then hold both answers, by name.
        refusedBy: RefusedProvider? = null,
    ): UiState.Error {
        // Dictate Cloud running out of credit is checked first, and before the resend branches: it is
        // classified as QUOTA_EXCEEDED like every other provider's rate limit, but unlike those it is
        // neither worth retrying nor something to go and fix at a provider. Buying more is a button.
        val outOfCredit = e.code == DictateCloudApi.ErrorCode.INSUFFICIENT_CREDITS
        val action = when {
            outOfCredit -> ErrorAction.TOP_UP
            canResend && e.kind in EXPORTABLE_ERROR_KINDS -> ErrorAction.SAVE_AUDIO
            // A limit too: many are per minute, and after that the same recording goes through. So does it
            // once another provider is picked. Without the button the recording was only to be found in the
            // history, and nothing said so (#524).
            canResend && (e.kind.isRetryable || e.kind == DictateApiException.Kind.QUOTA_EXCEEDED) ->
                ErrorAction.RESEND
            // A model the key may not use is changed where the key is: the provider's settings.
            e.kind == DictateApiException.Kind.INVALID_API_KEY ||
                e.kind == DictateApiException.Kind.MODEL_UNAVAILABLE -> ErrorAction.OPEN_SETTINGS
            else -> ErrorAction.NONE
        }
        // The chip fits one short line, so the hint replaces the headline rather than being appended to
        // it — "try on-device" is more use than repeating that there is no connection. The full sentence
        // goes into the detail popup, where there is room and where the raw provider text for a network
        // failure ("timeout") is next to useless on its own.
        val hint = suggestOnDevice && !outOfCredit
        // Asks about the active provider's model, which is not the one that failed once a fallback ran.
        val retired = if (refusedBy == null) retiredModelError(context, e, stage) else null
        val own = e.message?.takeIf { it.isNotBlank() }
        val withoutText = promptWithoutTextNote(context, e)
        val detail = listOfNotNull(
            // Ahead of the technical line, which on its own sent people to the reasoning settings.
            withoutText,
            refusedBy?.let {
                val answer = it.error.message?.takeIf { text -> text.isNotBlank() }
                    ?: context.getString(errorMessageRes(it.error.kind, stage))
                "${providerName(it.account)}: $answer"
            },
            own?.let { if (refusedBy != null) "${context.getString(R.string.dictate__fallback_title)}: $it" else it },
            retired?.second,
            defaultModelNote(context, stage, e.message),
        ).joinToString("\n\n").takeIf { it.isNotBlank() }
        return UiState.Error(
            message = when {
                outOfCredit -> context.getString(R.string.dictate__error_out_of_credit)
                retired != null -> retired.first
                withoutText != null -> context.getString(R.string.dictate__error_prompt_without_text)
                hint -> context.getString(R.string.dictate__error_try_on_device)
                onDevice && e.kind == DictateApiException.Kind.TIMEOUT ->
                    context.getString(R.string.dictate__error_timeout_on_device)
                else -> context.getString(errorMessageRes(e.kind, stage))
            },
            kind = e.kind,
            action = action,
            canResend = canResend && (action == ErrorAction.OPEN_SETTINGS || action == ErrorAction.TOP_UP),
            detail = if (hint) {
                listOfNotNull(detail, context.getString(R.string.dictate__error_try_on_device_detail))
                    .joinToString("\n\n")
            } else {
                detail
            },
        )
    }

    /**
     * Declines the kept audio (whether from a failed transcription or an interrupted recording): drops
     * the audio and returns the Smartbar to idle. Shared dismiss (✗) for both resend chips.
     */
    fun dismissRetainedAudio() {
        discardRetainedAudio()
        if (_state.value is UiState.Error || _state.value is UiState.Interrupted) {
            _state.value = UiState.Idle
        }
    }

    /**
     * System voice input entry points (issue #67), driven by [DictateRecognitionService]. They record via
     * the normal pipeline but latch [OutputTarget.RECOGNITION_SERVICE], so the finished text is handed back
     * to the calling app through the recognition callback instead of being written into a field. Always
     * plain batch (no realtime/segmented) — see [openRealtimeSession] / [isSegmentedMode].
     *
     * [sensitiveField] keeps the dictation out of the history (#383). Only the voice IME can say so, because
     * it is the one entry point that sees the caller's field.
     *
     * Returns what became of the request, because only a [RecognitionStart.STARTED] one will ever produce an
     * outcome, and the session has to end the others itself.
     */
    fun startRecognition(context: Context, sensitiveField: Boolean = false): RecognitionStart {
        // Another dictation owns the controller. This used to return without a word, and the session waited
        // for an outcome that never came. It stayed registered for as long as the calling app kept its
        // recognizer, and that hid the floating button in every app until the process died: switching the
        // accessibility service off and on did not bring it back, only a restart did (mail 2026-12-15).
        // Worse, the session's later stop or timeout reached the other dictation and stopped or discarded it.
        if (isBusyForRecognition()) return RecognitionStart.BUSY
        val previousTarget = outputTarget
        val previousSensitive = recognitionFieldSensitive
        outputTarget = OutputTarget.RECOGNITION_SERVICE
        recognitionFieldSensitive = sensitiveField
        pttStopPending = false
        val jobBefore = startJob
        startRecording(context)
        if (startJob !== jobBefore) return RecognitionStart.STARTED
        // startRecording refused it (no key for the provider) and reports that on its own surfaces. Nothing will
        // answer the caller, so nothing of the request may stay latched either.
        outputTarget = previousTarget
        recognitionFieldSensitive = previousSensitive
        return RecognitionStart.REFUSED
    }

    /** What [startRecognition] did with a voice-input request. */
    enum class RecognitionStart { STARTED, BUSY, REFUSED }

    /**
     * Whether a keyboard or floating-button dictation owns the controller, so a system voice-input request
     * cannot have it: recording, being sent or reworded, or still starting (audio focus, Bluetooth).
     */
    fun isBusyForRecognition(): Boolean =
        (_state.value is UiState.Recording && !discardingBar) ||
            _state.value is UiState.Transcribing ||
            _state.value is UiState.Rewording ||
            startJob?.isCompleted == false

    /**
     * Whether the field the current voice-input request is for must stay out of the history: set by
     * [startRecognition], kept for a resend of the same request.
     */
    @Volatile
    private var recognitionFieldSensitive = false

    /**
     * Stops the recognition recording and transcribes it; the result flows to the recognition callback.
     *
     * Returns whether an outcome will still follow. False means nothing of the request is left, and the
     * session has to end itself rather than wait.
     */
    fun stopRecognition(context: Context): Boolean {
        // Only the request's own dictation. Another target means a keyboard or floating-button dictation owns
        // the controller, and a voice-input request must never stop it.
        if (outputTarget != OutputTarget.RECOGNITION_SERVICE) return false
        return when {
            _state.value is UiState.Recording -> {
                stopAndTranscribe(context)
                true
            }
            startJob?.isActive == true -> {
                // Still starting (audio focus, Bluetooth): end it the moment the recorder exists, as a released
                // push-to-talk does (#489). Dropped here, the recording ran on until the silence timer ended it.
                pttStopSends = true
                pttStopPending = true
                true
            }
            // Already on its way: the outcome hook answers once the transcription or the rewording ends.
            _state.value is UiState.Transcribing || _state.value is UiState.Rewording -> true
            else -> false
        }
    }

    /** Aborts a recognition recording without transcribing (the caller cancelled). */
    fun cancelRecognition() {
        // Never another surface's dictation, for the reason in [stopRecognition].
        if (outputTarget != OutputTarget.RECOGNITION_SERVICE) return
        // A resend (#409) has no recording left to stop — what is in flight is the request itself, and
        // leaving the voice-input view has to take it with it rather than pay for an answer nobody is
        // registered to receive any more (issue #192's rule). Both calls no-op outside their own state.
        cancelTranscription()
        cancelRecording()
    }

    /**
     * Re-sends the audio kept from a failed voice-input dictation (issue #409), so the minimal voice-input
     * view can offer the same one-tap retry the keyboard's error chip has. The output latch is re-claimed
     * first: the failure left it on [OutputTarget.RECOGNITION_SERVICE], but a keyboard action in between
     * may have moved it, and the retried transcript has to reach the caller through the bridge like the
     * first attempt did. Returns whether a resend was started.
     */
    fun resendRecognition(context: Context): Boolean {
        if (!hasRetainedAudio()) return false
        sendRetainedAudio(context, OutputTarget.RECOGNITION_SERVICE)
        return true
    }

    /** Whether a usable recording is being kept for a one-tap resend (drives the retry affordances). */
    fun hasRetainedAudio(): Boolean = retained?.file?.let { it.exists() && it.length() > 0L } == true

    /**
     * Moves the running recording to the other microphone without stopping it, in every mode: text already
     * typed into the field, the realtime session, the segments already transcribed and a continued
     * recording's carried audio stay, what the old microphone caught stays in the file, and the counter
     * does not restart. The choice is kept in `useBluetoothMic`, the existing setting, so it applies to the
     * keyboard and to system voice input too; a headset that did not answer is not kept. Returns whether a
     * swap began; the outcome comes through [micSwitched] and [micRoute].
     *
     * It is the handover of #411 started by the user, in the same order: the route is cleared, given
     * [ROUTE_SETTLE_MS] to settle when it was Bluetooth, set up again, and the recorder swapped. It runs as
     * [routeChangeJob], so a lost route or a reopen that arrives meanwhile is declined and a second tap is
     * refused, and it does not count against [MAX_ROUTE_SWAPS]: a user's tap must not use up the budget for
     * real failures. Not [cleanupAudioRouting], which would cancel this very job and drop the audio focus
     * and the device watch.
     *
     * Refused outside a recording that is up (a start under way has no state of Recording yet), under
     * push-to-talk (the finger is on the bubble), while the cancel bar fades out of a dictation that is
     * already over, and while another swap or reopen owns the recorder.
     */
    fun swapMicUnderRecording(context: Context): Boolean {
        val activeRecorder = recorder
        if (activeRecorder == null || _state.value !is UiState.Recording || discardingBar ||
            _pushToTalkPhase.value != PushToTalkPhase.NONE || routeSwapInFlight()
        ) {
            return false
        }
        val appContext = context.applicationContext
        val from = _micRoute.value
        val toBluetooth = !from.bluetoothActive
        // A reopen still waiting out its settle time is moot: this swap opens the microphone anyway.
        routeReopenJob?.cancel()
        swapGeneration++
        routeChangeJob = scope.launch {
            val startedAt = SystemClock.elapsedRealtime()
            // A stop, a cancel or a screen-off that began while this job was suspended has changed the
            // state already, though the routing is only torn down once its own awaits are over.
            fun stillThisRecording() = _state.value is UiState.Recording && recorder === activeRecorder
            try {
                if (from.bluetoothActive) {
                    // Before the settle time, so the device watch does not take leaving Bluetooth for a lost route.
                    btRouter?.deactivate()
                    btRouter = null
                    delay(ROUTE_SETTLE_MS)
                    if (!stillThisRecording()) return@launch
                }
                // Leaving the headset always works, so it is kept at once. Moving to it is kept below, when it
                // worked: a headset that does not answer would otherwise hold up every dictation after this one.
                if (!toBluetooth) prefs.dictate.useBluetoothMic.set(false)
                if (!stillThisRecording()) return@launch
                // The wait for the SCO link (API 26-30) is a suspension point: a cancel arriving in it is
                // the end of this job, not a failed route.
                val source = try {
                    setupBluetoothIfEnabled(appContext, wanted = toBluetooth)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                if (!stillThisRecording()) return@launch
                val requested = _micRoute.value
                val continued = when {
                    source == null -> false
                    !MicSwap.swapNeeded(from, requested) -> true
                    else -> activeRecorder.swapSource(source)
                }
                // A stop that landed while the microphone was being opened has finalized this dictation already.
                if (!stillThisRecording()) return@launch
                // `swapSource` falls back to the old source without saying so: report what actually records.
                val route = if (continued && source != null) {
                    MicSwap.routeAfter(requested, source, activeRecorder.currentSource())
                } else {
                    requested
                }
                // Left on a phone microphone, the call route must not stay up: it would keep the system on the
                // headset, and the device watch would take its removal for a lost route.
                if (!route.bluetoothActive) {
                    btRouter?.deactivate()
                    btRouter = null
                }
                _micRoute.value = route
                if (route.bluetoothActive) prefs.dictate.useBluetoothMic.set(true)
                Log.i(
                    LATENCY_LOG_TAG,
                    "phase=micSwitch from=${MicSwitch.logSource(from)} to=${MicSwitch.logTarget(route)} " +
                        "outcome=${if (continued) "continued" else "ended"} " +
                        "phaseMs=${SystemClock.elapsedRealtime() - startedAt}",
                )
                if (continued) {
                    _micSwitched.tryEmit(route)
                } else {
                    // No microphone left: end it as a lost route does, keeping everything captured so far.
                    stopAndTranscribe(appContext)
                }
            } finally {
                swapGeneration++
            }
        }
        return true
    }

    /**
     * Aborts an in-progress recording and returns to idle (cancel button / leaving the keyboard).
     * [discard] is how the recording bar shows it, for the discards the user made there.
     */
    fun cancelRecording(discard: DiscardMotion = DiscardMotion.NONE) {
        pttStopPending = false
        // The bar has to be there for something to land in it, and with the system's animations off it would
        // just stand still for that long.
        val motion = discard.takeIf {
            _state.value is UiState.Recording && !discardingBar && ValueAnimator.areAnimatorsEnabled()
        } ?: DiscardMotion.NONE
        discardJob?.cancel()
        discardJob = null
        // One emission from held to thrown: a state in between, neither held nor flying, would be a frame
        // without the mic on screen.
        // The slide stays where the finger took it, see [clearSlide].
        setPushToTalk(phase = PushToTalkPhase.NONE, lockFlash = false, discard = motion)
        // Cancelled, not forgotten: until the job has finished unwinding it still counts as a start under
        // way, and [startRecording] waits for it (#147).
        startJob?.cancel()
        recorder?.cancel()
        recorder = null
        // Long-form segmented (#170): abort the background segment transcriptions; the realtime cleanup
        // below removes the progressively-shown preview text (segmented reuses realtimeShown/Context).
        if (segmentedActive) {
            segmentJobs.forEach { it.cancel() }
            segmentJobs.clear()
            segmentAudioFiles.values.forEach { runCatching { it.delete() } }
            resetSegmentedState()
        }
        // Tear down any realtime stream (#128) and remove the live provisional text from the field. Set the
        // cancelled flag first so any stream callback still queued on the main thread can't re-add the text.
        realtimeCancelled = true
        realtimeSession?.cancel()
        realtimeSession = null
        realtimeClosed = null
        _interimText.value = ""
        realtimeContext?.let { ctx -> runCatching { sink(ctx).clearDictationPreview(realtimeShown.toString()) } }
        realtimeShown.setLength(0)
        previewUnseen = null
        realtimeTranscript.setLength(0)
        realtimeContext = null
        unregisterScreenOffReceiver()
        cleanupAudioRouting()
        livePromptArmed = false
        _livePromptActive.value = false
        _pendingPrompts.value = emptyList()
        // Cancelling a continued recording also throws away the carried-over interrupted segment.
        discardCarryOver()
        if (_state.value is UiState.Recording) {
            if (motion != DiscardMotion.NONE) {
                // Capture has already stopped; only the bar stays, so the mic being thrown has a bin to
                // land in. Dropping straight to Idle made the target vanish mid-flight.
                discardingBar = true
                discardJob = scope.launch {
                    delay(motion.barMs)
                    endDiscard()
                }
            } else {
                discardingBar = false
                _state.value = UiState.Idle
            }
        }
    }

    /** Kept for the legacy in-keyboard panel; identical to [cancelRecording]. */
    fun abortRecording() = cancelRecording()

    /**
     * Starts listening for [Intent.ACTION_SCREEN_OFF] while a recording is in progress (issue #147). When
     * the screen turns off we treat it exactly like the keyboard being hidden ([stashRecording]): the
     * audio is finalized and kept, and the mic is released. This is the dependable catch-all for
     * recordings that would otherwise be orphaned when no IME teardown callback is delivered (abrupt app
     * switch, IME switch, lock). It never fires while the screen is on, so long recordings are unaffected.
     *
     * Unlike the keyboard's own teardown this applies to *every* dictation, whoever owns it: a dark screen
     * means the user has left, and that is as true for the floating button as for the keyboard (#293).
     */
    private fun registerScreenOffReceiver(appContext: Context) {
        if (screenOffReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == Intent.ACTION_SCREEN_OFF) {
                    stashRecording(appContext)
                }
            }
        }
        val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
        val registered = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                appContext.registerReceiver(receiver, filter)
            }
        }.isSuccess
        if (registered) {
            screenOffReceiver = receiver
            screenOffContext = appContext
        }
    }

    /** Stops listening for screen-off. Called from every path that stops a recording. Idempotent. */
    private fun unregisterScreenOffReceiver() {
        val receiver = screenOffReceiver ?: return
        val ctx = screenOffContext
        screenOffReceiver = null
        screenOffContext = null
        if (ctx != null) runCatching { ctx.unregisterReceiver(receiver) }
    }

    /**
     * Abandons an in-flight transcription and returns to idle, without keeping its recording: for callers
     * that hand the recording on themselves ([cancelAndTranscribeLocal]) or have nobody left to give it to
     * ([cancelRecognition]). The stop button is [stopTranscription]. The audio is dropped in the job's
     * finally, but the history row written when it was sent (#358) stays. No-op outside the transcribing
     * state, so this can never interrupt a rewording request.
     */
    fun cancelTranscription() {
        if (_state.value !is UiState.Transcribing) return
        // A stopped long-form dictation has no transcribeJob to cancel; its work is the segment jobs.
        val segmentContext = realtimeContext
        if (segmentedActive && segmentContext != null) {
            abandonPendingSegments(segmentContext)
            return
        }
        abandonTranscribeJob()
        _state.value = UiState.Idle
    }

    /** Cancels the transcription job and forgets what it was carrying. Leaves the state to the caller. */
    private fun abandonTranscribeJob() {
        transcribeJob?.cancel()
        unwindingTranscribeJob = transcribeJob
        transcribeJob = null
        // Cleared here, not left to the job's finally: that runs only once the job has unwound, and by then a
        // request started in the meantime may have set them for itself.
        inFlightAudio = null
        inFlightHistoryId = null
        inFlightResend = null
        _pendingPrompts.value = emptyList()
    }

    /**
     * The stop button while a transcription is in flight (#437). The request is given up, the recording is
     * not: it stays on a chip that sends it again, the same resend chip a failure gets, and with the same
     * history row behind it, so a resend finishes that entry instead of adding a second one.
     *
     * Stopping used to end in plain idle. The row written when the audio was sent (#358) did survive, but
     * nothing said so, and with the history off nothing survived at all. A stop looked exactly like a
     * discard, and someone who stopped a request that hung through a phone call took it for one.
     *
     * The recording is not kept when the field is a password or incognito field, which never keeps anything
     * (#383), or when the resend button is switched off. That switch hides the chip, so with it off a
     * recording that is in the history gets a notice pointing there, and one that is not is dropped as before.
     */
    fun stopTranscription(context: Context) {
        if (_state.value !is UiState.Transcribing) return
        if (segmentedActive && realtimeContext != null) {
            cancelTranscription()
            return
        }
        // Read before the cancel, which clears it.
        val resend = inFlightResend?.takeIf { it.file.exists() && it.file.length() > 0L }
        val kept = resend?.takeIf { prefs.dictate.resendButton.get() }
        // Claimed before the cancel. The job's finally deletes its recording unless the resend chip holds it,
        // and this is what makes the chip hold it. A rename or a copy would do the same, but a copy of a long
        // dictation is tens of megabytes on the main thread.
        if (kept != null) {
            if (retained?.file != kept.file) discardRetainedAudio()
            retained = kept
        }
        abandonTranscribeJob()
        // Straight from Transcribing to where the stop ends, never through Idle. An observer that sees
        // Transcribing → Idle reads a finished dictation: the floating button flashed its green check and then
        // no longer counted the chip as its own (seen on the emulator). The success buzz listens for the same
        // transition.
        val appContext = context.applicationContext
        _state.value = when {
            kept != null -> UiState.Error(
                message = appContext.getString(R.string.dictate__transcription_stopped),
                action = ErrorAction.RESEND,
                // The user's own decision, not a failure: themed like "no speech detected", not red.
                neutral = true,
            )
            resend?.historyId != null -> UiState.Error(
                message = appContext.getString(R.string.dictate__transcription_stopped_in_history),
                neutral = true,
            )
            else -> UiState.Idle
        }
    }

    /**
     * Aborts an in-flight rewording (the stop button shown on the mic while rewording, issue #192).
     * Covers both a manually applied prompt ([rewordJob]) and the post-transcription / live-prompt
     * rewording chain that runs inside [transcribeJob]. Cancelling before the model answer is committed
     * leaves the field untouched — for a "reword the selection" prompt the original text stays selected
     * and intact. No-op outside the rewording state.
     */
    fun cancelRewording() {
        if (_state.value !is UiState.Rewording) return
        rewordJob?.cancel()
        rewordJob = null
        transcribeJob?.cancel()
        transcribeJob = null
        _pendingPrompts.value = emptyList()
        _state.value = UiState.Idle
    }

    /**
     * Starts a recording. [seedAccumulatedMs] pre-fills the elapsed timer (and the credited length) with
     * already-captured audio when continuing an interrupted recording, so the bar shows the running
     * total; it is 0 for a normal recording.
     */
    private fun startRecording(context: Context, seedAccumulatedMs: Long = 0L) {
        endDiscard()
        if (!_pushToTalkPhase.value.fingerDown) clearSlide()
        if (_state.value is UiState.Recording) return
        // The state only turns to Recording at the very end of [startJob], after audio focus, Bluetooth SCO
        // and the realtime socket. A second start inside that window (a second tap on a mic that has not
        // visibly reacted yet, the bubble and the keyboard at once) used to launch a second job, and both
        // opened a microphone: the later one took [recorder], and the earlier one was left with nothing that
        // would ever stop it. It captured until the process died, into the same cache file (#147). A job
        // that was cancelled but is still unwinding counts as well, because its cleanup would otherwise reach
        // the recorder of the start that followed it.
        if (startJob?.isCompleted == false) return
        // A stop meant for a start that then failed is not one for this recording.
        pttStopPending = false
        val appContext = context.applicationContext
        // Before the credential check, not after: a missing key on the very first dictation is an error
        // a screen reader has to speak (#159), and the observer only hears what happens once it runs.
        ensureHapticObserver(appContext)
        if (refuseIfNoCredential(context)) return
        // Measured from here to the recorder running and to its first frame (#447): whatever is said
        // before that frame is not in the recording at all.
        val startRequestedAt = SystemClock.elapsedRealtime()
        // Starting a fresh recording supersedes any kept audio (a failed retry or an interrupted
        // recording the user chose not to send), so drop it instead of leaving a stale offer behind.
        // A continuation keeps its carry-over (seeded above), so only drop it for a normal start.
        if (seedAccumulatedMs == 0L) {
            discardRetainedAudio()
            discardCarryOver()
        }
        // A server that has to be woken (#189) gets the length of this dictation to do it in: the
        // transcription server whenever its own switch is on, the rewording server when a rewording
        // will follow.
        warmUp(transcriptionAccount(appContext))
        if (rewordingWillFollow()) warmUpRewordingServer()
        // The same head start for the on-device engine (#449): its model loads while the user speaks.
        preloadLocalModel(appContext)
        startJob = scope.launch {
            try {
                // Correct any stale active language (e.g. leftover "detect" after auto-detect was
                // disabled) before the realtime session / request reads it.
                reconcileActiveLanguage()
                requestAudioFocusIfEnabled(appContext)
                val audioSource = setupBluetoothIfEnabled(appContext)
                // Long-form segmented dictation (#170): transcribe cut segments in the background while
                // recording continues. Off for realtime / live-prompt / system voice input / multimodal (see the gate).
                val segmented = isSegmentedMode(appContext)
                // Auto-split: Silero VAD finds candidate pauses, then Smart Turn v3 decides whether the
                // thought is complete; the configured pause remains the Pipecat-style safety fallback.
                segmentVad?.release()
                segmentVad = if (segmented && prefs.dictate.longformMode.get() == DictateLongformMode.AUTO) {
                    LiveSpeechSplitter(
                        appContext,
                        prefs.dictate.longformAutoSplitSeconds.get() * 1000,
                        useSmartTurn = prefs.dictate.smartTurnEnabled.get() &&
                            SmartTurnModel.isModelAvailable(appContext),
                    ) { cutAt -> flushSegment(appContext, splitterAlreadyReset = true, cutAtSample = cutAt) }
                        .also { it.start() }
                } else null
                // The mic PCM tap: the realtime session (batch mode), the VAD splitter (auto-split), or none.
                val sink: ((ByteArray, Int) -> Unit)? = when {
                    // Off the main thread: opening the stream builds an HTTP client and a WebSocket, and
                    // doing that inline stalled the UI thread long enough for Android to cancel the
                    // in-flight touch — which killed push-to-talk ~90 ms into a hold (#235).
                    !segmented -> withContext(Dispatchers.IO) { openRealtimeSession(appContext) }
                    segmentVad != null -> { val v = segmentVad!!; { pcm, len -> v.feed(pcm, len) } }
                    else -> null
                }
                val pause = listenForPause(appContext, segmented)
                val pcmSink: ((ByteArray, Int) -> Unit)? = if (pause == null) sink else { pcm, len ->
                    pause.feed(pcm, len)
                    sink?.invoke(pcm, len)
                }
                routeSwaps = 0
                // Nothing should be left here by now. If anything ever is, it is a microphone that nobody
                // would stop again once it is overwritten, so it is stopped instead (#147).
                recorder?.let { stale ->
                    Log.w(LATENCY_LOG_TAG, "phase=staleRecorder released")
                    stale.cancel()
                }
                recorder = RecordingController(appContext).also {
                    it.start(audioSource, pcmSink, onCaptureLost = { reason ->
                        onCaptureRouteLost(appContext, reason)
                    }, startRequestedAt = startRequestedAt)
                }
                Log.i(
                    LATENCY_LOG_TAG,
                    "phase=captureStarted phaseMs=${SystemClock.elapsedRealtime() - startRequestedAt} " +
                        "realtime=${realtimeSession != null} segmented=$segmented",
                )
                if (prefs.dictate.skipSilentRecordings.get()) {
                    // Hide the one-time native VAD/session setup behind the user's recording time.
                    scope.launch { SpeechGate.prewarm(appContext) }
                }
                _state.value = UiState.Recording(SystemClock.elapsedRealtime(), accumulatedMs = seedAccumulatedMs)
                ProblemLog.lastDictation = System.currentTimeMillis() to surfaceForReport()
                startAudioLevelSampling()
                // Highlight the live-prompt chip for the duration of a live-prompt recording.
                _livePromptActive.value = livePromptArmed
                if (segmented) {
                    initSegmented(appContext)
                    queueCarryOverAsFirstSegment(appContext)
                }
                registerScreenOffReceiver(appContext)
                registerInputDeviceWatch(appContext)
                // Push-to-talk (#235): the finger came back up while this job was still acquiring audio
                // focus / Bluetooth SCO. Now that a recorder exists, honour that release.
                if (pttStopPending) {
                    pttStopPending = false
                    if (pttStopSends) stopAndTranscribe(appContext) else cancelRecording()
                }
            } catch (t: Throwable) {
                // Whatever this start had already opened goes with it. Only nulling [recorder] left the
                // microphone running whenever something after `start` threw, and a realtime socket opened
                // ahead of a busy microphone stayed connected with nothing to send (#147).
                recorder?.cancel()
                recorder = null
                realtimeCancelled = true
                realtimeSession?.cancel()
                realtimeSession = null
                realtimeClosed = null
                segmentVad?.release()
                segmentVad = null
                releasePauseListener()
                _livePromptActive.value = false
                cleanupAudioRouting()
                // Cancelled by [cancelRecording] rather than failed: the user ended the start, and that is
                // not a failure to report back to them.
                if (!isActive) return@launch
                // The finger may still be on the mic, but there is nothing under it any more.
                onPushToTalkTap()
                noteProblem("recording", "could not start, ${ProblemReport.scrub(t.message.orEmpty())}")
                _state.value = UiState.Error(
                    // Most common cause is the missing RECORD_AUDIO permission (granted in onboarding).
                    appContext.getString(R.string.dictate__error_recording_failed, t.message ?: ""),
                )
                endRecognitionWithout("recordingFailed")
            }
        }
    }

    /**
     * Ends a system voice-input request that never reached [transcribe], whose outcome hook is the only one
     * the caller hears (#489). Without it a request whose microphone failed, or that was stopped before a
     * single sample, left the calling keyboard waiting for a result that never came.
     */
    private fun endRecognitionWithout(outcome: String) {
        if (outputTarget == OutputTarget.RECOGNITION_SERVICE) {
            dev.patrickgold.florisboard.dictate.recognition.RecognitionBridge.completeOutcome(outcome)
        }
    }

    /** Samples the recorder once for all UI consumers; the job ends itself with the recording state. */
    private fun startAudioLevelSampling() {
        audioLevelJob?.cancel()
        val smoother = AudioLevelSmoother()
        // This recording's own: the next one may already have begun when the loop below finds out that it is over.
        val listener = pauseListener
        audioLevelJob = scope.launch {
            while (_state.value is UiState.Recording) {
                val recording = _state.value as UiState.Recording
                _audioLevel.value = if (recording.paused) {
                    smoother.reset()
                } else {
                    smoother.update(recorder?.maxAmplitude() ?: 0)
                }
                _audioPeak.tryEmit(smoother.peak)
                delay(AUDIO_LEVEL_SAMPLE_MS)
            }
            _audioLevel.value = smoother.reset()
            _audioPeak.tryEmit(smoother.peak)
            if (pauseListener === listener) releasePauseListener()
        }
    }

    /**
     * Starts listening for the pause that ends this recording (issue #541), or returns null when nothing but the user
     * is to end it. Not in long-form, where a pause ends a part and not the dictation, and not for another app's voice
     * input, which has a rule of its own ([dev.patrickgold.florisboard.dictate.recognition.RecognitionSession]).
     */
    private fun listenForPause(appContext: Context, segmented: Boolean): PauseListener? {
        releasePauseListener()
        val seconds = prefs.dictate.stopAfterPauseSeconds.get()
        if (seconds <= 0 || segmented || outputTarget == OutputTarget.RECOGNITION_SERVICE) return null
        lateinit var listener: PauseListener
        listener = PauseListener(
            context = appContext,
            pauseMs = seconds * 1000,
            isHeld = ::isPauseHeld,
            onCountdown = { progress ->
                scope.launch {
                    if (pauseListener === listener) _stopCountdown.value = if (isPauseHeld()) 0f else progress
                }
            },
            onPause = { scope.launch { if (pauseListener === listener) stopAfterPause(appContext) } },
        )
        pauseListener = listener
        return listener
    }

    /** Silence that means something else: a finger on the microphone, a paused recording, a menu being read. */
    private fun isPauseHeld(): Boolean =
        _pushToTalkPhase.value.fingerDown || recordingMenuOpen || (_state.value as? UiState.Recording)?.paused == true

    private fun stopAfterPause(appContext: Context) {
        if (_state.value !is UiState.Recording || discardingBar) return
        // Held at the very last moment, after the listener had decided: the recording goes on, and is ended by hand.
        if (isPauseHeld()) {
            _stopCountdown.value = 0f
            return
        }
        Log.i(LATENCY_LOG_TAG, "phase=pauseStop afterSeconds=${prefs.dictate.stopAfterPauseSeconds.get()}")
        endedByPauseAtMs = SystemClock.elapsedRealtime()
        stopAndTranscribe(appContext)
    }

    /**
     * Whether a pause has ended a recording this very moment. A tap that arrives now was meant to do the same. Taken
     * at its word it would be a tap on the stop button of the transcription, and throw away what was just said.
     */
    fun hasJustStoppedItself(): Boolean =
        endedByPauseAtMs != 0L && SystemClock.elapsedRealtime() - endedByPauseAtMs < STOPPED_ITSELF_GRACE_MS

    private fun releasePauseListener() {
        pauseListener?.release()
        pauseListener = null
        recordingMenuOpen = false
        _stopCountdown.value = 0f
    }

    /** The user did something with the running recording, so the pause begins anew. */
    private fun restartPause() {
        pauseListener?.restart()
        _stopCountdown.value = 0f
    }

    /**
     * Long-press "send with the local model" (#228): stop the current plain recording and transcribe it
     * on-device instead of the configured cloud provider. No-op unless a plain recording is active — in
     * long-form / realtime there is no plain send button to hold, so the shortcut doesn't apply.
     */
    fun stopAndTranscribeLocal(context: Context) {
        if (!canLongPressSendLocal()) return
        stopAndTranscribe(context, forceLocal = true)
    }

    /**
     * True while a plain (non-segmented, non-realtime) recording is in progress — the state where the mic
     * doubles as a "send" button, so its long-press can force a local-model transcription (#228). If no
     * on-device model is downloaded yet, the shortcut still fires and [transcribe] surfaces the "model not
     * installed → open settings" feedback (it never crashes), which is friendlier than silently ignoring.
     */
    fun canLongPressSendLocal(): Boolean =
        _state.value is UiState.Recording && !segmentedActive && realtimeSession == null

    /**
     * True while a cloud transcription is in flight that could still be handed to the on-device model
     * (issue #270): the request is waiting on a network we cannot hurry, and its recording is still here.
     *
     * The stop button's ordinary tap gives up on the request and keeps the recording for later (#437). This
     * is the same button, held, finishing the dictation here and now instead.
     */
    fun canCancelToLocalModel(): Boolean =
        _state.value is UiState.Transcribing && inFlightAudio != null

    /** Whether holding the Dictate button right now would run the on-device model (#228 or #270). */
    fun canLongPressLocal(): Boolean = canLongPressSendLocal() || canCancelToLocalModel()

    /**
     * What holding the Dictate button does when the on-device shortcut is enabled: send this recording to
     * the local model instead of the cloud ([stopAndTranscribeLocal], #228), or take a cloud request that
     * is still running away from it ([cancelAndTranscribeLocal], #270). One entry point, so the keyboard
     * and the floating button cannot end up disagreeing about which of the two applies.
     */
    fun holdForLocalModel(context: Context) {
        when {
            canLongPressSendLocal() -> stopAndTranscribeLocal(context)
            canCancelToLocalModel() -> cancelAndTranscribeLocal(context)
        }
    }

    /**
     * Aborts the in-flight cloud transcription and transcribes the same recording on this device (#270).
     *
     * The audio is copied first: cancelling the job runs its `finally`, which deletes the file it was
     * uploading. Copying is a few hundred kilobytes and removes the race entirely — no flag the cancelled
     * coroutine has to notice, no ordering to get right.
     */
    fun cancelAndTranscribeLocal(context: Context) {
        val audio = inFlightAudio?.takeIf { it.exists() && it.length() > 0L } ?: return
        if (_state.value !is UiState.Transcribing) return
        val seconds = inFlightSeconds
        // Read before the cancel, whose teardown clears it: this is the same dictation continuing on a
        // different engine, so it keeps the history row the cloud attempt opened (#358) rather than
        // stranding it as a failure next to the entry that is about to succeed.
        val handedOverHistoryId = inFlightHistoryId
        val rescued = File(context.applicationContext.cacheDir, RESCUED_AUDIO_NAME)
        runCatching { audio.copyTo(rescued, overwrite = true) }.getOrElse { return }
        cancelTranscription()
        // gate=false: this recording has already passed the silence gate once — running it again would
        // only spend the time twice, and a second opinion on the same audio is not the point here.
        transcribe(
            context, rescued, seconds, gate = false, forceLocal = true,
            adoptHistoryId = handedOverHistoryId,
        )
    }

    private fun stopAndTranscribe(context: Context, forceLocal: Boolean = false) {
        setPushToTalk(phase = PushToTalkPhase.NONE)
        // Long-form segmented (#170): finish the segment queue instead of uploading one big file.
        if (segmentedActive) {
            stopSegmentedAndFinalize(context)
            return
        }
        // Real-time recording (#128): finalize the stream instead of uploading the whole file.
        if (realtimeSession != null) {
            stopRealtimeAndFinalize(context)
            return
        }
        val latencyTrace = BatchLatencyTrace()
        logLatency(latencyTrace, "stopTapped")
        val activeRecorder = recorder
        recorder = null
        _livePromptActive.value = false
        unregisterScreenOffReceiver()
        // Capture the recorded length before leaving the Recording state, to credit the usage counter
        // that gates the rate/donate nudges (roadmap 9.7/9.8). Includes any carried-over seconds.
        val recordedSeconds = recordedSecondsOf(_state.value)
        val recorderStopStartedNanos = SystemClock.elapsedRealtimeNanos()
        val audioFile = activeRecorder?.stop()
        logLatency(latencyTrace, "recorderStopped", recorderStopStartedNanos)
        val routingCleanupStartedNanos = SystemClock.elapsedRealtimeNanos()
        cleanupAudioRouting()
        logLatency(latencyTrace, "audioRoutingCleaned", routingCleanupStartedNanos)
        val carry = carryOverAudio
        carryOverAudio = null
        if (audioFile == null || !audioFile.exists() || audioFile.length() == 0L) {
            // The new segment is unusable. If we were continuing an interrupted recording, fall back to
            // transcribing the carried-over segment alone rather than losing it.
            if (carry != null && carry.exists() && carry.length() > 0L) {
                scope.launch { clearInterruptedAudioPref() }
                transcribe(context, carry, carryOverSeconds, forceLocal = forceLocal, latencyTrace = latencyTrace)
            } else {
                carry?.delete()
                noteProblem("recording", "no audio recorded")
                _state.value = UiState.Error(context.getString(R.string.dictate__error_no_audio))
                endRecognitionWithout("noSpeech")
            }
            return
        }
        if (carry == null) {
            transcribe(context, audioFile, recordedSeconds, forceLocal = forceLocal, latencyTrace = latencyTrace)
            return
        }
        // Continuation: stitch the carried-over segment and the new one into a single audio so the whole
        // dictation is transcribed as one. The interrupted marker was already claimed when continuing.
        scope.launch { clearInterruptedAudioPref() }
        val merged = File(context.applicationContext.cacheDir, MERGED_AUDIO_NAME)
        val ok = AudioConcat.concat(listOf(carry, audioFile), merged)
        carry.delete()
        if (ok && merged.exists() && merged.length() > 0L) {
            audioFile.delete()
            transcribe(context, merged, recordedSeconds, forceLocal = forceLocal, latencyTrace = latencyTrace)
        } else {
            // Merge failed (rare): transcribe at least the newly recorded segment.
            merged.delete()
            transcribe(context, audioFile, recordedSeconds, forceLocal = forceLocal, latencyTrace = latencyTrace)
        }
    }

    /** Elapsed recorded seconds of a [UiState.Recording] (running + accumulated), else 0. */
    private fun recordedSecondsOf(state: UiState): Long {
        val rec = state as? UiState.Recording ?: return 0L
        val running = if (rec.paused) 0L else SystemClock.elapsedRealtime() - rec.startedAtMs
        return ((rec.accumulatedMs + running) / 1000L).coerceAtLeast(0L)
    }

    /**
     * Long-press entry point for the mic: hands off to [FileTranscriptionActivity] so the user can
     * pick an existing audio/video file to transcribe instead of recording. The activity stashes the
     * picked file and a pref; [consumePendingFileTranscription] finishes the job once the keyboard
     * regains focus. No-op unless we are idle.
     */
    fun startFileTranscription(context: Context) {
        if (_state.value !is UiState.Idle) return
        val intent = Intent(context, FileTranscriptionActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    /**
     * Cache directory where [FileTranscriptionActivity] drops a picked file for the IME to pick up.
     * A dedicated directory keeps the handoff file-based (survives the IME process being killed while
     * the file picker is foreground) and unambiguous.
     */
    fun pendingTranscriptionDir(context: Context): File = File(context.cacheDir, "dictate_pending")

    /**
     * Called by the IME when the keyboard (re-)appears on a field: if [FileTranscriptionActivity]
     * stashed a picked file, transcribe it now and commit into the focused field. Returns true if a
     * transcription was started, so the caller can skip instant-recording.
     *
     * Safe to call from multiple lifecycle hooks: the pending file is *claimed* (moved out of the
     * pending dir) before transcription starts, so a second call finds nothing and is a no-op.
     */
    fun consumePendingFileTranscription(context: Context): Boolean {
        if (_state.value !is UiState.Idle) return false
        val pending = pendingTranscriptionDir(context).listFiles()?.firstOrNull { it.isFile && it.length() > 0L }
            ?: return false
        // Claim it: move out of the pending dir so it cannot be picked up twice, then clean the dir.
        val claimed = File(context.cacheDir, "dictate_import_${pending.name}")
        claimed.delete()
        if (!pending.renameTo(claimed)) {
            pending.copyTo(claimed, overwrite = true)
            pending.delete()
        }
        pendingTranscriptionDir(context).deleteRecursively()
        if (!claimed.exists() || claimed.length() == 0L) return false
        // The keyboard is the one picking this file up, on its own field (issue #409).
        claimKeyboardOutput()
        // A deliberately picked file is transcribed as-is (no silence gate — see issue #93).
        transcribe(context, claimed, gate = false, source = DictateHistorySource.IMPORT)
        return true
    }

    /**
     * Shared transcription path for both recorded and picked audio: resolves provider/key/model,
     * uploads [audioFile], commits the result and deletes the file afterwards.
     */
    private fun transcribe(
        context: Context,
        audioFile: File,
        recordedSeconds: Long = 0L,
        gate: Boolean = true,
        // Long-press "send with local model" (#228): force this one transcription onto the on-device
        // provider regardless of the configured active provider.
        forceLocal: Boolean = false,
        // History (issue #140): [isReplay] re-transcribes already-counted audio (skip stats),
        // [replayHistoryId] updates that stored entry's text in place, [source] tags the origin.
        isReplay: Boolean = false,
        source: String = DictateHistorySource.KEYBOARD,
        replayHistoryId: Long? = null,
        // The placeholder row a previous attempt at THIS dictation already opened (#358), continued here
        // instead of opened again — see [cancelAndTranscribeLocal], the one place a dictation changes
        // engine mid-flight.
        adoptHistoryId: Long? = null,
        latencyTrace: BatchLatencyTrace = BatchLatencyTrace(),
        // A realtime dictation falling back to batch: what the user took over of its preview (#421).
        handedOver: String = "",
        // The fallback provider this dictation was handed to because the active one could not be reached
        // (#455) or refused it (#524). It runs exactly as if it were the active provider, with its own model,
        // key and formats, and is never handed on again.
        fallbackAccount: ProviderAccount? = null,
        // The provider [fallbackAccount] takes over from, and what it said.
        refusedBy: RefusedProvider? = null,
        // The wait for a connection that an earlier attempt at this dictation began (#420).
        heldBefore: HeldDictation? = null,
    ) {
        logLatency(latencyTrace, "transcribeEntered")
        val appContext = context.applicationContext
        // Read once, because it picks the provider (#541): switched while the audio is still being prepared,
        // it would otherwise go out as the hint for one language to the provider of another.
        val languageCode = prefs.dictate.activeInputLanguage.get()
        val account = fallbackAccount
            ?: if (forceLocal) localTranscriptionAccount() else transcriptionAccount(appContext, languageCode)
        val apiKey = account.apiKey
        val preset = presetFor(account)
        val model = transcriptionModelFor(
            appContext, account, preset, ProviderRegistry.OPENAI.defaultTranscriptionModel.orEmpty(),
        )
        // History metadata (issue #140), resolved once so the success (capture) and EVERY failure path —
        // including the early returns below (no key / model not downloaded) — log the same info.
        val historyProviderName = account.displayName.ifBlank { preset.displayName }
        val historyLanguage = languageCode.takeIf { it != DictateLanguages.DETECT } ?: ""
        val historySource = if (outputTarget == OutputTarget.OVERLAY) DictateHistorySource.OVERLAY else source
        // Logs the failed dictation with its audio (safety net, issue #140) unless this is a replay, then
        // drops the cache file. Async so the early-return callers don't block.
        fun logFailureAndDrop() {
            if (replayHistoryId != null) {
                audioFile.delete()
                return
            }
            scope.launch {
                recordFailedHistory(
                    appContext, audioFile, account.providerId, historyProviderName, model, historyLanguage,
                    recordedSeconds, historySource, sensitive = isSensitiveDictationField(appContext),
                )
                if (audioFile.exists()) audioFile.delete()
            }
        }

        if (apiKey.isBlank() && requiresKey(account)) {
            noteProblem("transcription", "no API key", engineForReport(account, model))
            _state.value = missingCredentialError(context, account)
            logFailureAndDrop()
            return
        }

        // On-device (#104): guide the user to download a model instead of failing mid-transcription.
        if (preset.transcriptionApi == TranscriptionApi.LOCAL_ONDEVICE &&
            !LocalModelManager.isInstalled(appContext, model)
        ) {
            noteProblem("transcription", "model not downloaded", engineForReport(account, model))
            _state.value = UiState.Error(
                message = context.getString(R.string.dictate__local_model_not_installed_error),
                kind = DictateApiException.Kind.UNKNOWN,
                action = ErrorAction.OPEN_SETTINGS,
            )
            logFailureAndDrop()
            return
        }

        ensureHapticObserver(appContext)
        val localEngine = preset.transcriptionApi == TranscriptionApi.LOCAL_ONDEVICE
        // Who takes over if this provider cannot do it (#104, #455). Nobody for the on-device engine, for a
        // dictation already handed over, or for one the user sent to the phone on purpose (#228/#270).
        val fallbackId = if (localEngine || fallbackAccount != null) null else fallbackIdFor(appContext, account)
        // Named on the bar while a fallback provider transcribes, so the hand-over is not invisible — by the
        // name the Fallback drop-down showed for it, so the two read the same.
        val via = fallbackAccount?.let {
            ProviderListing.displayNameOf(it.providerId, prefs.dictate.providerAccounts.get())
        }
        setTranscribing(localModel = model.takeIf { localEngine }, via = via)
        // What a held button can still rescue (#270): the recording this request is carrying, for as long
        // as it is in flight. Cleared in the finally below, so the offer disappears with the request.
        inFlightAudio = if (localEngine) null else audioFile
        inFlightSeconds = recordedSeconds
        // Cleared here rather than left to the previous job's teardown, which has not necessarily run yet:
        // this attempt has no row until it writes one, and a rescue in the meantime must not be handed the
        // last dictation's (#358).
        inFlightHistoryId = adoptHistoryId
        // Nothing for a stop to keep until the job has asked the field (#437).
        inFlightResend = null
        // Live prompt is consumed by this transcription only (the next recording is normal again).
        val live = livePromptArmed
        livePromptArmed = false
        val unwinding = unwindingTranscribeJob
        unwindingTranscribeJob = null
        val coroutineScheduledNanos = SystemClock.elapsedRealtimeNanos()
        transcribeJob = scope.launch {
            var keepAudio = false
            var outcome = "failed"
            // The history row written when the audio went out (#358), waiting to become the finished
            // dictation. Null while there is none: history off, a sensitive field, or a replay.
            var pendingHistoryId: Long? = adoptHistoryId
            // A password or incognito field (#383), asked once below. True until then, so nothing is kept
            // for a field nobody has asked about.
            var sensitiveField = true
            // Which engine a failure belongs to (#354). Starts as the configured one and flips when the
            // offline fallback takes over, so an error can name where it actually happened.
            var ranOnDevice = localEngine
            // The on-device model that offline fallback ran, for the history to name instead of the
            // provider that failed (#457). Null while the configured engine is the one answering.
            var fallbackModel: String? = null
            // The provider a fallback has stepped in for, and why, for the notice and the error details.
            var steppedInFor: RefusedProvider? = refusedBy
            // What this dictation does when the phone has no network (#420). Null fails it, as before.
            var held: HeldDictation? = heldBefore
            // The file actually uploaded. Normally the original recording; the silence trimmer (#232) may
            // swap in a shorter copy, while history/retention/cleanup keep referencing the original audioFile.
            var uploadFile = audioFile
            // Set only when the audio was sped up (#272): the same audio *before* that, which is what the
            // on-device fallback (#104) transcribes — the local engine is deliberately never fed sped-up
            // audio, since there is no bill to shorten there. Null means "the upload file is fine".
            var localFallbackFile: File? = null
            // Set only when the upload was packed into m4a (#281): the WAV it was packed from, so the
            // finally block can drop it once the on-device fallback no longer needs it.
            var packedFrom: File? = null
            // Set only when the container had to be changed for this provider (#322) — same bookkeeping
            // as packedFrom, kept separate because the two can in principle both run.
            var convertedFrom: File? = null
            try {
                logLatency(latencyTrace, "coroutineStarted", coroutineScheduledNanos)
                // A request that was stopped may still be unwinding its audio work; see [unwindingTranscribeJob].
                unwinding?.join()
                // Asked once, before anything leaves the phone, and by the field the dictation is for. A stop
                // comes later, often from another app (#437), and the history rows below are decided now too.
                sensitiveField = isSensitiveDictationField(appContext)
                if (!sensitiveField) {
                    inFlightResend = RetainedAudio(
                        audioFile, RetainReason.FAILED, live, recordedSeconds,
                        historyId = pendingHistoryId ?: replayHistoryId,
                    )
                }
                // Waiting for a network (#420) is for a dictation with a field to come back to and nobody to step
                // in. The phone's own model needs no network, so as a fallback it takes over at once; another
                // provider is as unreachable as this one. The app behind a system voice input has its own patience,
                // and what is said into a password field is not kept around for minutes, nor put on the clipboard.
                if (held == null && prefs.dictate.connectionWaitMinutes.get() > 0 && !sensitiveField &&
                    fallbackId != ProviderRegistry.LOCAL.id && outputTarget != OutputTarget.RECOGNITION_SERVICE
                ) {
                    held = HeldDictation(appContext)
                }
                reconcileActiveLanguage() // correct a stale active language before it's read for the request
                // Local Silero VAD pass before spending an upload. Two purposes, both skipped for picked
                // files / resends (gate=false) and while long-form dictation runs its own segment-cutting:
                //   • Silence gate (#93): a recording with no speech is dropped so silent clips can't produce
                //     "ghost text" hallucinations or waste API credits.
                //   • Silence trimming (#232): long internal pauses are cut out so a gappy dictation uploads
                //     less audio (less cost/latency) without losing a word.
                // Both fail open (treated as speech, left untrimmed) if the check can't run.
                val skipSilent = prefs.dictate.skipSilentRecordings.get()
                val trimGaps = prefs.dictate.trimSilentGaps.get()
                val longform = prefs.dictate.longformMode.get().isEnabled
                if (gate && !longform && (skipSilent || trimGaps)) {
                    val gateStartedNanos = SystemClock.elapsedRealtimeNanos()
                    if (trimGaps) {
                        // One VAD pass yields both the speech decision and the segment map for trimming.
                        val analysis = SpeechGate.analyze(appContext, audioFile)
                        logLatency(latencyTrace, "speechGateCompleted", gateStartedNanos)
                        val hasSpeech = analysis?.use {
                            if (it.hasSpeech) {
                                SpeechGate.writeTrimmedWav(
                                    it,
                                    File(appContext.cacheDir, TRIMMED_AUDIO_NAME),
                                    TRIM_MAX_SILENCE_MS,
                                    TRIM_KEEP_SILENCE_MS,
                                )?.let { trimmed -> uploadFile = trimmed }
                            }
                            it.hasSpeech
                        }
                        if (skipSilent && hasSpeech == false) {
                            outcome = "noSpeech"
                            noteProblem("transcription", PROBLEM_SILENT_RECORDING)
                            _state.value = UiState.Error(
                                message = appContext.getString(R.string.dictate__no_speech_detected),
                                action = ErrorAction.NONE,
                                neutral = true, // informational, not a failure → white/themed, not red
                            )
                            return@launch // audio is dropped by the finally block
                        }
                    } else {
                        // Gate only: the cheaper early-exit check (returns as soon as the first speech closes).
                        val hasSpeech = SpeechGate.hasSpeech(appContext, audioFile)
                        logLatency(latencyTrace, "speechGateCompleted", gateStartedNanos)
                        if (!hasSpeech) {
                            outcome = "noSpeech"
                            noteProblem("transcription", PROBLEM_SILENT_RECORDING)
                            _state.value = UiState.Error(
                                message = appContext.getString(R.string.dictate__no_speech_detected),
                                action = ErrorAction.NONE,
                                neutral = true, // informational, not a failure → white/themed, not red
                            )
                            return@launch // audio is dropped by the finally block
                        }
                    }
                }
                // Log the dictation now, before a byte of it leaves the phone (issue #358). Until the
                // transcript comes back the row is the ordinary failed one — a recording, a red "try
                // again", its audio force-kept — because that is exactly what this is until proven
                // otherwise, and because it means the entry is already correct if nothing ever gets the
                // chance to rewrite it: a request that hangs (#350), a process killed mid-upload, or the
                // user tapping the mic to escape a wait. It sits after the silence gate on purpose, so a
                // recording that was never sent leaves no trace of having been.
                //
                // A replay already has its row, and re-logging one would fork the entry it came from; so
                // does an attempt handed over from another engine.
                if (replayHistoryId == null && pendingHistoryId == null) {
                    pendingHistoryId = recordFailedHistory(
                        appContext, audioFile, account.providerId, historyProviderName,
                        model, historyLanguage, recordedSeconds, historySource, sensitiveField,
                    )
                }
                inFlightHistoryId = pendingHistoryId
                // A stop from here on hands the resend chip this row, so a resend finishes it.
                inFlightResend = inFlightResend?.copy(historyId = pendingHistoryId ?: replayHistoryId)
                // Time compression (issue #272): send the speech faster than it was spoken, at unchanged
                // pitch, so a provider that bills by duration bills less. Whatever the file was before —
                // the recording or the trimmed copy — is what gets sped up.
                //
                // Not for picked files (they would be rewritten as 16 kHz WAV, which for a long compressed
                // source is *more* bytes than the original) and not for the on-device engine (nothing is
                // billed there — it would be accuracy traded for nothing but speed).
                val speedPercent = prefs.dictate.audioSpeedUpPercent.get()
                if (speedPercent > AudioSpeedUp.MIN_PERCENT &&
                    source != DictateHistorySource.IMPORT &&
                    preset.transcriptionApi != TranscriptionApi.LOCAL_ONDEVICE
                ) {
                    val spedUp = AudioSpeedUp.process(
                        uploadFile,
                        File(appContext.cacheDir, SPED_UP_AUDIO_NAME),
                        speedPercent / 100f,
                    )
                    if (spedUp != null) {
                        // The un-sped copy stays on disk for the on-device fallback below; the finally
                        // block knows about both files and removes whichever of them isn't the original.
                        localFallbackFile = uploadFile
                        uploadFile = spedUp
                    }
                }
                // Single-call multimodal (issue #130): one chat/completions+input_audio request transcribes
                // and formats together. The conditions live in [singleCallApplies] because the rewording
                // path has to ask the same question — that is what tells it whether this model is also the
                // rewording model (issue #313).
                val chatAudio = singleCallApplies(account.transcriptionViaChat, preset, model)
                // Pack it for the wire (issue #281). Recording stays WAV — the raw PCM is what feeds
                // realtime, the silence gate and Smart Turn — but WAV is 32 kB per second, so a 25 MB
                // provider limit arrives after 13½ minutes and a 14-minute dictation is simply refused.
                // Skipped where WAV is the point (chat-audio only accepts wav/mp3) and where nothing is
                // uploaded (on-device). Picked files are the user's own and stay untouched, unless they are
                // certain to be refused for their size (#537): speech at our bitrate is usually much smaller.
                val uploadLimit = ProviderRegistry.maxUploadBytes(preset.id)
                val picked = source == DictateHistorySource.IMPORT
                if (!chatAudio &&
                    preset.transcriptionApi != TranscriptionApi.LOCAL_ONDEVICE &&
                    (!picked || (uploadLimit > 0L && uploadFile.length() > uploadLimit)) &&
                    shouldPack(uploadFile.length(), uploadLimit, preset.acceptedAudioContainersFor(model))
                ) {
                    val target = File(appContext.cacheDir, PACKED_AUDIO_NAME)
                    val packed =
                        if (picked) AudioEncode.transcodeToM4a(uploadFile, target) else AudioEncode.toM4a(uploadFile, target)
                    if (packed != null) {
                        packedFrom = uploadFile
                        // The on-device fallback below wants PCM, not a re-decode of what we just encoded.
                        if (localFallbackFile == null) localFallbackFile = uploadFile
                        uploadFile = packed
                        logLatency(latencyTrace, "audioPacked")
                    }
                }
                // Does this provider even take this container (issue #322)? Recordings are WAV and every
                // provider takes WAV, so this fires on the files the user brought: a shared voice note is
                // Ogg/Opus, which OpenAI does not accept and which used to be found out only from the
                // provider's refusal. The model's own list is the authority where the catalog has one (#511),
                // otherwise the preset's; an empty one converts nothing.
                // The single-call route has a narrower list of its own — wav or mp3 and nothing else.
                if (preset.transcriptionApi != TranscriptionApi.LOCAL_ONDEVICE) {
                    val accepted =
                        if (chatAudio) AudioContainer.CHAT_AUDIO_INPUT else preset.acceptedAudioContainersFor(model)
                    AudioConvert.toAccepted(appContext.cacheDir, uploadFile, accepted)?.let { converted ->
                        convertedFrom = uploadFile
                        // The on-device fallback wants the original, not a re-decode of our own encode.
                        if (localFallbackFile == null) localFallbackFile = uploadFile
                        uploadFile = converted
                        logLatency(latencyTrace, "audioConverted")
                    }
                }
                // Null for "detect" so the provider auto-detects; otherwise the chosen code.
                val pinnedLanguage = languageCode.takeIf { it != DictateLanguages.DETECT }
                val request = TranscriptionRequest(
                    audioFile = uploadFile,
                    model = model,
                    // For the chat-audio path the language goes into the instruction (readable name) instead.
                    language = if (chatAudio) null else pinnedLanguage,
                    // Auto-detect on a model that hints a list of languages: name the user's own instead
                    // of detecting from the whole world (#99). Everything else ignores this.
                    expectedLanguages = if (chatAudio) emptyList() else expectedLanguages(languageCode),
                    // Non-chat: style/punctuation prompt biases recognition (roadmap 2.4 / 4.11).
                    // Chat-audio: the full instruction (language + style + all auto-formatting) in one go.
                    prompt = if (chatAudio) {
                        buildChatAudioInstruction(appContext, languageCode)
                    } else {
                        transcriptionStylePrompt(prefs, languageCode)
                    },
                    // The same words one by one, for the providers that take a list (#466). Single-call has
                    // them in its instruction already.
                    vocabulary = if (chatAudio) emptyList() else customWordList(prefs),
                    reasoningEffort = transcriptionReasoningWire(account, preset, model, chatAudio),
                )
                val providerStartedNanos = SystemClock.elapsedRealtimeNanos()
                val result = if (preset.transcriptionApi == TranscriptionApi.LOCAL_ONDEVICE) {
                    // On-device (issue #104): no HTTP client, no key; transcribe locally via sherpa-onnx.
                    // Tell the recognizer cache how long it may stay resident once idle (RAM unload).
                    LocalTranscriptionProvider.setIdleUnloadMillis(
                        prefs.dictate.localModelUnloadMinutes.get() * 60_000L,
                    )
                    LocalTranscriptionProvider(
                        LocalTranscriptionProvider.modelDir(appContext, model),
                        timeoutMillis = localTimeoutMillis(),
                        tighteningSymbols = appContext.transcriptTighteningSymbols(),
                    ).transcribe(request)
                } else {
                    try {
                        val client = OpenAiCompatibleClient.from(
                            preset, apiKey,
                            baseUrlOverride = baseUrlOverrideFor(account),
                            proxy = prefs.dictate.dictateProxyConfig(),
                            // Single-call multimodal (issue #130): route audio through chat/completions.
                            useChatAudio = chatAudio,
                            trustUserCerts = account.trustUserCerts,
                            clientCertAlias = account.clientCertAlias,
                            timeoutSeconds = prefs.dictate.requestTimeout.get().toLong(),
                            fallbackWaiting = fallbackId != null,
                            connectionHold = held?.connection,
                        )
                        val onRetry = { attempt: Int -> setTranscribing(attempt, via = via) }
                        try {
                            client.transcribe(request, onRetry = onRetry)
                        } catch (e: DictateApiException) {
                            // A provider that will not take the m4a gets the WAV instead (#281). Three of the
                            // supported providers were added after recording became WAV and have never been
                            // sent anything else, so this costs one wasted request rather than a broken
                            // provider — and only ever runs for one that actually rejected the format.
                            val wav = packedFrom?.takeIf { e.kind == DictateApiException.Kind.FORMAT_NOT_SUPPORTED }
                                ?: throw e
                            client.transcribe(request.copy(audioFile = wav), onRetry = onRetry)
                        }
                    } catch (e: DictateApiException) {
                        // Another provider takes over from one that could not be reached (#455) or that refused
                        // (#524). It gets the recording as it was, not this provider's packed or sped-up copy,
                        // and runs through this same path from the top, so its own model, formats and limits
                        // apply. Not when the phone stayed offline to the end of the wait (#420).
                        if (fallbackId != null && fallbackId != ProviderRegistry.LOCAL.id &&
                            TranscriptionFallback.takesOver(fallbackId, e) && held?.connection?.gaveUp != true
                        ) {
                            fallbackCopyOf(appContext, audioFile)?.let { copy ->
                                throw FallbackHandOver(prefs.dictate.providerAccounts.get().getOrEmpty(fallbackId), copy, e)
                            }
                        }
                        // Offline fallback (#104): the cloud call failed because we're offline (after its
                        // retries), or was refused — transcribe on-device with the downloaded model instead
                        // of erroring.
                        val fallback = (if (fallbackId == ProviderRegistry.LOCAL.id) localFallbackProvider(appContext, e) else null)
                            ?: throw e
                        LocalTranscriptionProvider.setIdleUnloadMillis(
                            prefs.dictate.localModelUnloadMinutes.get() * 60_000L,
                        )
                        // Sped-up audio (#272) is for the provider that charges by the second, not for the
                        // engine on this phone: the fallback gets the recording as it was.
                        setTranscribing(localModel = fallback.model)
                        // From here on any failure is the local engine's, not the provider's — which
                        // decides both the wording of a timeout and whether offering "try on-device"
                        // would be advice to do the thing that just ran out of time (#354).
                        ranOnDevice = true
                        fallbackModel = fallback.model
                        steppedInFor = RefusedProvider(account, e)
                        Log.i(LATENCY_LOG_TAG, "phase=fallback to=local kind=${e.kind} http=${e.httpStatus}")
                        noteProblem(
                            "transcription", e, engineForReport(account, model),
                            outcome = "on-device, ${fallback.model} took over",
                        )
                        // The language as a field of its own: a single-call request carries it in its
                        // instruction, which the engine on the phone does not read.
                        fallback.provider.transcribe(
                            request.copy(audioFile = localFallbackFile ?: uploadFile, language = pinnedLanguage),
                        )
                    }
                }
                logLatency(latencyTrace, "providerCompleted", providerStartedNanos)
                // Prompt-echo guard (issue #77): on silent/unclear audio, Whisper-style models echo the
                // transcription style prompt back verbatim (the old default was infamously returned as
                // "This sentence has capitalization and punctuation."). If the result is just that prompt
                // echoed, treat it as no speech and drop it instead of dumping the prompt into the field.
                // Skipped for the chat-audio path, whose prompt is an instruction, not a Whisper style hint.
                //
                // An empty transcript is the same answer without the echo, and used to end as a success: the
                // floating button showed its tick, nothing was written, and the history had no trace of it
                // (#448). Not when the user took over the live preview: then the words are in the field.
                val nothingHeard = result.text.isBlank() && handedOver.isEmpty()
                if (nothingHeard ||
                    !chatAudio && DictatePromptDefaults.looksLikeStylePromptEcho(result.text, transcriptionStyleBasePrompt(prefs))
                ) {
                    outcome = if (nothingHeard) "noSpeech" else "promptEcho"
                    noteProblem(
                        "transcription",
                        if (nothingHeard) PROBLEM_EMPTY_ANSWER else "the answer was only the style prompt",
                        engineForReport(account, model),
                    )
                    // Nothing was said, so nothing failed: take the placeholder (#358) back out rather
                    // than leaving a red row offering to re-transcribe silence.
                    pendingHistoryId?.let { DictateHistoryStore.deleteById(appContext, it) }
                    _state.value = UiState.Error(
                        message = appContext.getString(R.string.dictate__no_speech_detected),
                        action = ErrorAction.NONE,
                        neutral = true,
                    )
                    return@launch // audio is dropped by the finally block
                }
                // Shared finalize: rewording/formatting + mappings + commit + stats. Reused by the
                // realtime path (issue #128), which supplies its own already-streamed transcript.
                val configured = HistoryEngine(account.providerId, historyProviderName, model)
                val capture = HistoryCapture(
                    audioFile = audioFile,
                    engine = fallbackModel?.let { configured.fellBackTo(onDeviceHistoryEngine(it)) } ?: configured,
                    language = historyLanguage,
                    source = historySource,
                    isReplay = isReplay,
                    replayHistoryId = replayHistoryId,
                    pendingHistoryId = pendingHistoryId,
                )
                val finalizeStartedNanos = SystemClock.elapsedRealtimeNanos()
                finalizeAndCommit(
                    appContext,
                    result.text,
                    recordedSeconds,
                    live,
                    // The single call formats while it transcribes; the engine on the phone only transcribes.
                    alreadyFormatted = chatAudio && fallbackModel == null,
                    capture = capture,
                    latencyTrace = latencyTrace,
                    handedOver = handedOver,
                    endNotice = steppedInFor?.let { fallbackNotice(appContext, it) },
                    held = held,
                )
                logLatency(latencyTrace, "finalizeCompleted", finalizeStartedNanos)
                outcome = "success"
            } catch (c: CancellationException) {
                // Stopped or abandoned: never an error here, the state is the canceller's to set. The row
                // written when the audio was sent (#358) stays, with its own copy, so giving up on a wait
                // is no longer the same as giving up on the dictation. That was the whole reason nobody
                // could use the stop button to escape a hanging request. The stop button also keeps the
                // cache file for its resend chip (#437), which is why the finally asks before deleting it.
                outcome = "cancelled"
                throw c
            } catch (h: FallbackHandOver) {
                // The active provider could not do it and another one takes this dictation (#455). Not
                // an error and not the end of the dictation: the same wait goes on (the bar keeps its clock),
                // the history row this attempt opened is continued rather than left behind as a failure, and
                // a live prompt still applies. The new attempt waits for this one to finish its cleanup,
                // which deletes scratch files whose names the new one is about to use.
                outcome = OUTCOME_HANDED_OVER
                Log.i(
                    LATENCY_LOG_TAG,
                    "phase=fallback to=${presetFor(h.account).id} kind=${h.error.kind} http=${h.error.httpStatus} " +
                        "cause=${h.error.cause?.javaClass?.simpleName}",
                )
                noteProblem(
                    "transcription", h.error, engineForReport(account, model),
                    outcome = "${engineForReport(h.account, "")} took over",
                )
                livePromptArmed = live
                unwindingTranscribeJob = coroutineContext[Job]
                transcribe(
                    appContext, h.audio, recordedSeconds, gate = false,
                    isReplay = isReplay, source = source, replayHistoryId = replayHistoryId,
                    adoptHistoryId = pendingHistoryId, latencyTrace = latencyTrace, handedOver = handedOver,
                    fallbackAccount = h.account, refusedBy = RefusedProvider(account, h.error), heldBefore = held,
                )
            } catch (e: DictateApiException) {
                outcome = "apiError"
                // Diagnostics (#447): which failure it was. Provider error text never carries the transcript.
                Log.i(
                    LATENCY_LOG_TAG,
                    "phase=apiError kind=${e.kind} http=${e.httpStatus} code=${e.code} " +
                        "cause=${e.cause?.javaClass?.simpleName} msg=${e.message?.take(160)?.replace('\n', ' ')}",
                )
                // Read before anything below touches the state: this block catches the provider call as
                // well as the live prompt's rewording inside finalizeAndCommit (issue #284).
                val stage = stageOf(_state.value)
                noteProblem(stage, e, account, fallbackModel ?: model, onDevice = ranOnDevice)
                _pendingPrompts.value = emptyList()
                // Safety net (issue #140): log the failed dictation with its audio so it can be recovered
                // later; not for replays (the entry already exists) and not when the row written at send
                // time (#358) is already saying exactly this — it only ever had to be left alone. Left
                // ahead of the retain below so the chip is handed the row either of them produced.
                if (replayHistoryId == null && pendingHistoryId == null) {
                    pendingHistoryId = recordFailedHistory(appContext, audioFile, account.providerId, historyProviderName, model, historyLanguage, recordedSeconds, historySource, sensitiveField)
                }
                // Exportable failures (too large / bad format) keep the audio regardless of the resend
                // pref, so it can be saved instead of lost (issue #144).
                keepAudio = retainFailedAudio(
                    audioFile, live, recordedSeconds,
                    historyId = pendingHistoryId ?: replayHistoryId,
                    force = e.kind in EXPORTABLE_ERROR_KINDS,
                )
                _state.value = apiError(
                    e, appContext, canResend = keepAudio,
                    suggestOnDevice = !ranOnDevice && shouldSuggestOnDevice(appContext, e.kind, preset),
                    stage = stage,
                    onDevice = ranOnDevice,
                    // Only while transcribing: a rewording that failed afterwards is a story of its own.
                    refusedBy = steppedInFor?.takeIf { stage == Stage.TRANSCRIPTION },
                )
            } catch (t: Throwable) {
                outcome = "unexpectedError"
                val stage = stageOf(_state.value)
                noteProblem(stage, t, account, fallbackModel ?: model, onDevice = ranOnDevice)
                _pendingPrompts.value = emptyList()
                if (replayHistoryId == null && pendingHistoryId == null) {
                    pendingHistoryId = recordFailedHistory(appContext, audioFile, account.providerId, historyProviderName, model, historyLanguage, recordedSeconds, historySource, sensitiveField)
                }
                keepAudio = retainFailedAudio(
                    audioFile, live, recordedSeconds,
                    historyId = pendingHistoryId ?: replayHistoryId,
                )
                _state.value = UiState.Error(
                    message = appContext.getString(errorMessageRes(DictateApiException.Kind.UNKNOWN, stage)),
                    kind = DictateApiException.Kind.UNKNOWN,
                    action = if (keepAudio) ErrorAction.RESEND else ErrorAction.NONE,
                    detail = t.message?.takeIf { it.isNotBlank() },
                )
            } finally {
                // The request is over, however it ended: there is nothing left for a held button to rescue,
                // no row of this attempt left for a next one to continue (#358), and nothing for a stop to
                // keep. Only while they are still this request's, though: a cancel clears them itself, and a
                // request started since then has set them for itself.
                if (transcribeJob == null || transcribeJob === coroutineContext[Job]) {
                    inFlightAudio = null
                    inFlightHistoryId = null
                    inFlightResend = null
                }
                // A recording the resend chip holds is the chip's: a stop handed it over (#437), or this
                // was a resend of it and it stays offered until a resend succeeds or the user drops it.
                if (!keepAudio && retained?.file != audioFile) audioFile.delete()
                // Drop the derived upload copies — trimmed (#232) and/or sped up (#272); the original
                // audioFile is the one history keeps.
                if (uploadFile !== audioFile) runCatching { uploadFile.delete() }
                localFallbackFile?.takeIf { it !== audioFile && it !== uploadFile }
                    ?.let { runCatching { it.delete() } }
                // The WAV the m4a was packed from (#281) — the sped-up copy, when both ran. Kept until
                // here because the on-device fallback may still have needed it.
                packedFrom?.takeIf { it !== audioFile && it !== uploadFile && it !== localFallbackFile }
                    ?.let { runCatching { it.delete() } }
                // The file the container conversion (#322) replaced, on the same terms.
                convertedFrom?.takeIf {
                    it !== audioFile && it !== uploadFile && it !== localFallbackFile && it !== packedFrom
                }?.let { runCatching { it.delete() } }
                // System voice input (#67): hand the terminal outcome back to the RecognitionService so it
                // delivers results / an error to the calling app. One hook covers every path (success,
                // no-speech, prompt-echo, API/unexpected error) since `outcome` is set before each return.
                // Except a hand-over: that is not the end, and reporting it as one told the calling app
                // "client error" and closed the session the fallback was still working for.
                if (outputTarget == OutputTarget.RECOGNITION_SERVICE && outcome != OUTCOME_HANDED_OVER) {
                    dev.patrickgold.florisboard.dictate.recognition.RecognitionBridge.completeOutcome(outcome)
                }
                logLatency(latencyTrace, "terminal:$outcome")
            }
        }
    }

    /**
     * Shared finalize step for a produced transcript, used by both the batch [transcribe] path and the
     * realtime path (issue #128): runs live-prompt rewording or the auto-formatting/auto-apply/pending
     * prompt chain (unless [alreadyFormatted]), applies the deterministic mappings, commits, and records
     * stats. [rawText] is the transcript to process; [live] routes it as a live-prompt instruction.
     *
     * [handedOver] is what the user took over of a live preview by editing it (issue #421). It is in the
     * field as they left it, so only the rest of [rawText] is finished and written.
     */
    private suspend fun finalizeAndCommit(
        appContext: Context,
        rawText: String,
        recordedSeconds: Long,
        live: Boolean,
        alreadyFormatted: Boolean,
        finalizeViaComposing: Boolean = false,
        capture: HistoryCapture? = null,
        latencyTrace: BatchLatencyTrace? = null,
        handedOver: String = "",
        // Where a dictation that landed ends instead of Idle: a long-form one with a gap says so. Set in the
        // same breath as the end, never after an Idle, which the floating button reads as a finished success.
        endNotice: UiState.Error? = null,
        // The wait for a connection this dictation had (#420), which decides whether it may still be written.
        held: HeldDictation? = null,
    ) {
        swallowedRewording = null // this dictation's own slate (issue #284)
        // The spoken command word (#139): a transcript that opens with the user's trigger is an
        // instruction, not something to write down — the same thing the live-prompt chip does, said
        // instead of tapped. Checked here rather than per path so every route into this function is
        // covered by one rule: batch, realtime (which has usually armed it mid-stream already, and
        // re-reads the same transcript here to take the word off), segmented and the on-device model.
        // Always the whole transcript, as the stream judged it: a preview that was handed over was shown,
        // so it never opened with the trigger, whatever the rest of it happens to start with.
        val spokenCommand = commandTrigger().takeIf { it.isNotEmpty() }
            ?.let { CommandTrigger.instructionFor(rawText, it) }
        // A live prompt that cannot be sent — its provider wants a key and has none — becomes a plain
        // dictation, and the notice below says why the text was not reworded. It used to fail after the
        // whole recording, with "Check your API key" right behind "Transcribing…": read by someone on the
        // on-device engine who had taken the unlabelled chip for the dictation button, that said
        // transcription needed a key (e-mail, 2026-10-19). Turning the chip away before the recording was
        // the alternative; it saves the user nothing they wanted, while the transcript is exactly that.
        val wantsLive = live || spokenCommand != null
        val blocker = if (wantsLive) currentRewordingBlocker() else null
        val isLive = wantsLive && blocker == null
        when (blocker) {
            null -> Unit
            RewordingBlocker.NO_KEY -> swallowedRewording = RewordingNotSetUpException()
            RewordingBlocker.NO_MODEL -> swallowedRewording = noRewordingModel(appContext)
        }
        val text = TranscriptHandover.continuation(handedOver, rawText)
        val finalText = if (isLive) {
            // The spoken transcript is an instruction; send it to GPT (optionally operating on the current
            // selection) and insert the answer instead of the transcript.
            //
            // Deliberately unguarded, unlike the chain below (issue #284): there is no raw text worth
            // committing here — the words were "make this a list", not something to write down. So the
            // failure stays fatal and travels to [transcribe]'s catch, which keeps the audio for a resend
            // and, since this ran as UiState.Rewording, now names the rewording rather than transcription.
            _pendingPrompts.value = emptyList() // a live prompt ignores any queued prompts
            // The chip is not lit here, and that is the whole rule: it marks a live-prompt *recording*
            // and nothing else. A tapped live prompt has always gone dark at the stop, so a spoken one
            // that stayed lit through the rewording would be the same state shown two ways. The stage
            // after the stop is what UiState.Rewording is for, and the Smartbar already says it.
            _state.value = UiState.Rewording(appContext.getString(R.string.dictate__status_rewording))
            // After a wait (#420) the selection may be one in another app, which is nobody's to send.
            val selection = if (held?.fieldChanged() == true) {
                null
            } else {
                sink(appContext).selectedText().takeIf { it.isNotEmpty() }
            }
            requestReword(spokenCommand ?: text, selection, live = true)
        } else {
            // Normal dictation: auto-formatting + auto-apply prompts, then the prompts the user queued by
            // tapping the prompt row while recording, in tap order; then commit. [alreadyFormatted] skips
            // the rewording pass (single-call multimodal #130 already returns finished text) except for
            // the automatic snippets, which the single call leaves out.
            val processed = if (alreadyFormatted) {
                appendAutoApplySnippets(appContext, text)
            } else {
                postProcessTranscript(appContext, text)
            }
            applyPendingPrompts(appContext, processed)
        }
        // Paragraph splitting (issue #225): break a long *pure* transcript into paragraphs at sentence
        // boundaries. Only when nothing reworded/auto-formatted the text (a live prompt, single-call
        // multimodal, or an auto-format/prompt pass that actually changed it) — that output already carries
        // its own paragraphing and must not be second-guessed.
        val splitWords = prefs.dictate.paragraphSplitWords.get()
        val isPureTranscript = !isLive && !alreadyFormatted && finalText == text
        // Keep the raw transcript for the history when a prompt actually rewrote it (issue #240), so the
        // original wording stays recoverable without re-running (and paying for) the transcription. Only
        // the prompt chain counts: the deterministic steps below (paragraph splitting, custom mappings)
        // would otherwise store a near-identical copy differing in little more than line breaks.
        val originalForHistory = if (finalText != text) rawText else ""
        val paragraphed = if (isPureTranscript && splitWords > 0) {
            TranscriptParagraphs.split(finalText, splitWords)
        } else {
            finalText
        }
        // A dictation of one sentence without its full stop, when the user asked for that (#468). Before the
        // mappings, so a replacement written with a dot at its end keeps it; not for a live prompt, whose
        // answer is not a dictation. What the user took over of the preview counts toward the sentence.
        val stopLeftOff = !isLive && prefs.dictate.dropFinalFullStop.get() &&
            FinalFullStop.droppable(paragraphed, head = rawText.dropLast(text.length))
        // Deterministic find-and-replace dictionary (issue #129), applied right before insert.
        val outputText = prefs.dictate.customMappings.get().apply(
            if (stopLeftOff) paragraphed.dropLast(1) else paragraphed,
        )
        // A dictation that waited minutes for a connection (#420) may find another chat open, or another app. It
        // is written where it was meant to go or not at all: here it is kept, and put where the user can paste it.
        if (outputText.isNotEmpty() && held?.fieldChanged() == true) {
            // The record is of all that was said, also when the user took a part of it over from the preview (#421).
            val said = if (handedOver.isEmpty()) outputText else rawText
            keepUnwritten(appContext, said, originalForHistory, recordedSeconds, capture, reworded = isLive)
            // Also when the last dictation was the same: something else may have been copied since.
            DictateAccessibilityService.lastClipText = null
            copyToSystemClipboard(appContext, outputText)
            _state.value = UiState.Error(
                message = appContext.getString(R.string.dictate__notice_waited_clipboard),
                neutral = true,
            )
            return
        }
        // The space in front of it, if the field needs one (#443). Kept out of [outputText] on purpose:
        // the history, the re-insert cache and the clipboard copies hold the dictation, not the seam.
        val lead: String
        // [outputText] fitted to where it went (#476): its first letter cased, its full stop gone where the
        // sentence goes on — what the field holds, and so what the undo has to find again. A live prompt's
        // answer is not a dictation and is written as it came. [trail] is the space behind it, if any.
        var casedOutput = outputText
        var trail = ""
        var continues = false
        // What the field now ends in, separator included, when it is this dictation as written (#468).
        var inField = ""
        // A live preview has written over the selection long ago, and what it was is not known any more.
        val replaced = if (realtimeShown.isEmpty()) selectionToReplace(sink(appContext)) else ""
        if (finalizeViaComposing) {
            // Realtime (#128): replace the live-streamed preview with the finished (reworded) result via the
            // minimal diff, then honor auto-enter — instead of committing on top of the preview.
            val outSink = sink(appContext)
            // Edited while it was being finished (#421): what the user saw is theirs, finished or not, so
            // the finished text has nothing left to replace. Only words that never reached the field are
            // still to be written, as they were heard.
            val shownOwn = dictationSeam.own(realtimeShown.toString())
            val edited = handOverIfEdited(outSink)
            val continued = if (edited) TranscriptHandover.continuation(shownOwn, text) else outputText
            // A preview already on screen carries the seam decided at its first word; asking the field now
            // would find our own preview in front of the cursor.
            val seam = when {
                continued.isEmpty() -> Seam.NONE
                realtimeShown.isNotEmpty() -> dictationSeam
                else -> seamFor(appContext, continued)
            }
            lead = seam.lead
            val written = if (isLive) continued else seam.body(continued)
            if (!isLive) trail = seam.trail(written)
            continues = seam.continues
            if (!edited) casedOutput = written
            // The always-copy safety net (#214) before the commit, for the reason the batch branch gives:
            // realtime and long-form dictations from the floating button are inserted here, and this
            // branch used to skip the setting that promises "every dictation".
            if (outputTarget == OutputTarget.OVERLAY && outputText.isNotEmpty() &&
                prefs.dictate.floatingButtonCopyToClipboard.get()
            ) {
                copyToSystemClipboard(appContext, outputText)
            }
            // Off the main thread for the overlay, like every other accessibility write: this one ends
            // in the same resolve-focus-write-verify round trip (see [writeToSink]).
            val landed = if (outputTarget == OutputTarget.OVERLAY) {
                withContext(Dispatchers.IO) {
                    outSink.commitDictationFinal(lead + written + trail, realtimeShown.toString())
                }
            } else {
                outSink.commitDictationFinal(lead + written + trail, realtimeShown.toString())
            }
            realtimeShown.setLength(0)
            realtimeTranscript.setLength(0)
            // This branch never went through commitOutput, so it never saw the insert-failure check
            // either (issue #277) — a swallowed write finished as Idle, i.e. a green check.
            if (reportOverlayInsertFailure(appContext, landed, outputText)) {
                rememberLastDictation(appContext, outputText)
                recordHistory(appContext, outputText, originalForHistory, recordedSeconds, capture, reworded = isLive)
                discardRetainedAudio()
                return
            }
            if (!edited) inField = lead + written + trail
            // Not after an edit at the last moment: the user is in the middle of the text, and auto-enter
            // would send it.
            if (prefs.dictate.autoEnter.get() && outputText.isNotEmpty() && !edited) outSink.performEnter()
        } else {
            // Safety net (#214): for the floating button, optionally copy every dictation to the system
            // clipboard so nothing is lost if the accessibility insert is silently swallowed (the known
            // "green check but no text" case). Done BEFORE the commit on purpose: the paste-fallback captures
            // the current clipboard as "previous" and restores it 400 ms later, so with our text already on
            // the clipboard that restore becomes a no-op instead of wiping the copy.
            if (outputTarget == OutputTarget.OVERLAY && outputText.isNotEmpty() &&
                prefs.dictate.floatingButtonCopyToClipboard.get()
            ) {
                copyToSystemClipboard(appContext, outputText)
            }
            val seam = seamFor(appContext, outputText)
            lead = seam.lead
            if (!isLive) {
                casedOutput = seam.body(outputText)
                trail = seam.trail(casedOutput)
            }
            continues = seam.continues
            val committed = commitOutput(appContext, lead + casedOutput + trail)
            if (committed) latencyTrace?.let { logLatency(it, "outputCommitted") }
            if (committed) inField = lead + casedOutput + trail
            // Floating button (#156): the accessibility insert can be silently swallowed by some app fields
            // (Gemini's Compose box, WebViews). Don't flash a false green check — surface an error, and
            // put the text somewhere the user can actually reach.
            if (!committed && outputTarget == OutputTarget.OVERLAY && outputText.isNotEmpty()) {
                keepUnwritten(appContext, outputText, originalForHistory, recordedSeconds, capture, reworded = isLive)
                // The clipboard is the recovery route, and only here (issue #277). The old message sent
                // people to "Reinsert", which lives in the Dictate keyboard — unreachable for exactly the
                // people who hit this, since they are using the floating button with another keyboard.
                // Copying on failure alone keeps the clipboard (and the Samsung toast) out of the way of
                // everyone whose insert works; the always-copy setting (#214) stays what it is.
                reportOverlayInsertFailure(appContext, committed, outputText)
                return
            }
        }
        // The whole dictation, for what keeps a record of it — the history, the stats, the re-insert cache —
        // while the field gets only the part that was not handed over (#421). [text] is the tail of [rawText].
        val dictated = if (text.length == rawText.length) {
            casedOutput
        } else {
            TranscriptJoin.join(rawText.dropLast(text.length).trimEnd(), outputText, appContext.transcriptTighteningSymbols())
        }
        // Re-insert safety net (issue #111) + lifetime stats (issue #142) + history log (issue #140).
        rememberLastDictation(appContext, dictated)
        // Without the space behind it, and then without the one in front (#443), for a field the user has
        // edited since.
        rememberInsertion(
            appContext, listOf(lead + dictated + trail, lead + dictated, dictated), replaced,
            wanted = prefs.dictate.rememberLastDictation.get(),
        )
        previewUnseen = null
        // For the next dictation to put the stop back (#468), and only where it can: the field ends in this
        // one, and not in a mark of its own, which a mapping may have written. Not inside a sentence that
        // goes on behind the cursor (#476), where no stop belongs.
        heldFullStop = if (stopLeftOff && !continues && trail.isEmpty() && inField.isNotEmpty() &&
            !FinalFullStop.isEnd(inField.last())
        ) {
            HeldFullStop(inField, paragraphed.last())
        } else {
            null
        }
        if (capture?.isReplay != true) {
            DictateStats.recordDictation(prefs, dictated, recordedSeconds)
            if (recordedSeconds > 0L) creditAudioSeconds(recordedSeconds)
        }
        recordHistory(appContext, dictated, originalForHistory, recordedSeconds, capture, reworded = isLive)
        discardRetainedAudio()
        if (reportSwallowedRewording(appContext)) return
        if (endNotice != null) {
            _state.value = endNotice
            return
        }
        _state.value = UiState.Idle
        // Both nudges are Smartbar chips: they can only be seen, tapped and dismissed on the keyboard.
        // Arming one after a dictation that did not come from the keyboard parked the state machine in a
        // state nothing outside the keyboard can clear — which, for the floating button, meant it read
        // "a dictation is running" and stayed on screen over every app for good (#339). The nudges are
        // not lost: the keyboard asks for them again on every open, and a milestone stays pending until
        // it is actually shown.
        if (outputTarget == OutputTarget.IME && !showMilestoneNudge(appContext)) {
            maybePromptForReview(appContext)
        }
    }

    /** Books a finished dictation that is not in any field like every other one: it was made, and it is not lost. */
    private suspend fun keepUnwritten(
        appContext: Context,
        text: String,
        original: String,
        recordedSeconds: Long,
        capture: HistoryCapture?,
        reworded: Boolean,
    ) {
        rememberLastDictation(appContext, text)
        if (capture?.isReplay != true) {
            DictateStats.recordDictation(prefs, text, recordedSeconds)
            if (recordedSeconds > 0L) creditAudioSeconds(recordedSeconds)
        }
        recordHistory(appContext, text, original, recordedSeconds, capture, reworded = reworded)
        discardRetainedAudio()
    }

    /** Copies [text] to the system clipboard — the floating-button always-copy safety net (issue #214). */
    /**
     * A floating-button write the field refused: put the text on the clipboard and say so, instead of
     * flashing a green check over nothing (issue #277).
     *
     * Returns whether it handled a failure, so callers can `if (reportOverlayInsertFailure(...)) return`.
     * Only ever true for [OutputTarget.OVERLAY] — the keyboard writes through its own InputConnection
     * and cannot silently no-op, and the recognition service has no field of its own.
     *
     * Without a field there was nothing to refuse the text (#540): a dictation can be started by a key while no
     * field is selected, and the clipboard is then where it is expected. Said as a notice, not as a failure.
     */
    private suspend fun reportOverlayInsertFailure(context: Context, committed: Boolean, text: String): Boolean {
        if (committed || outputTarget != OutputTarget.OVERLAY || text.isEmpty()) return false
        copyToSystemClipboard(context, text)
        // Off the main thread like every other accessibility round trip (see [writeToSink]).
        val hasField = withContext(Dispatchers.IO) { DictateAccessibilityService.hasField() }
        noteProblem("writing the text", if (hasField) "not accepted by the app" else "no text field", outcome = "copied instead")
        _state.value = UiState.Error(
            message = context.getString(
                if (hasField) {
                    R.string.dictate__error_overlay_insert_clipboard
                } else {
                    R.string.dictate__notice_no_field_clipboard
                },
            ),
            neutral = !hasField,
        )
        return true
    }

    private fun copyToSystemClipboard(context: Context, text: String) {
        // Already there, so writing it again would buy nothing but a second "copied" notice. This is the
        // normal case on the failure route: the paste attempt put the text on the clipboard moments ago,
        // and then the failure handler goes to copy the very same text as the recovery route.
        if (DictateAccessibilityService.lastClipText == text) return
        val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
        val copied = runCatching { clipboard.setPrimaryClip(ClipData.newPlainText("Dictate", text)) }
        // Tell the overlay what is on the clipboard now, so a paste-based insert moments later does not
        // write the identical text a second time either.
        if (copied.isSuccess) DictateAccessibilityService.lastClipText = text
    }

    // --- Real-time streaming (issue #128) -------------------------------------------------------

    /** The realtime wire API to use for the active transcription account, or null if realtime shouldn't run. */
    private fun realtimeApiForActiveAccount(context: Context): RealtimeApi? {
        if (!prefs.dictate.realtimeTranscription.get()) return null
        val account = transcriptionAccount(context)
        val preset = presetFor(account)
        // A server of the user's own usually has no key at all (#249), so requiring one here would switch
        // streaming off for exactly the case it was asked for. Cloud providers still need theirs.
        if (account.apiKey.isBlank() && !preset.isCustom) return null
        return if (preset.supportsRealtime) preset.realtimeApi else null
    }

    /**
     * The installed on-device **streaming** model to run live (issue #233), or null if local live
     * transcription doesn't apply. Checked before [realtimeApiForActiveAccount] because that one bails
     * out on a blank API key, which the on-device provider always has.
     */
    private fun localStreamingModelDir(context: Context): File? {
        if (!prefs.dictate.realtimeTranscription.get()) return null
        val account = transcriptionAccount(context)
        if (presetFor(account).transcriptionApi != TranscriptionApi.LOCAL_ONDEVICE) return null
        // The live model has its own slot on the local account (#233) — `realtimeModel`, which for this
        // provider means the streaming model rather than a remote model id. The one-shot slot is also
        // accepted as a source: before the two slots existed a streaming model could only be picked
        // there, and such a setup should keep working instead of silently dropping back to batch.
        val modelId = account.realtimeModel.takeIf { LocalModelCatalog.isStreaming(it) }
            ?: account.transcriptionModel.takeIf { LocalModelCatalog.isStreaming(it) }
            ?: return null
        if (!LocalModelManager.isInstalled(context, modelId)) return null
        return LocalTranscriptionProvider.modelDir(context, modelId)
    }

    /**
     * True if the next recording should stream in real time: the global toggle is on and either the cloud
     * provider of the active language supports realtime or an on-device streaming model is installed.
     */
    fun isRealtimeActive(context: Context): Boolean =
        realtimeApiForActiveAccount(context.applicationContext) != null ||
            localStreamingModelDir(context.applicationContext) != null

    /** True while a real-time streaming recording is actually in progress (a session is open). */
    fun isRealtimeRecording(): Boolean = realtimeSession != null

    /**
     * Opens a realtime session for the active account and returns a PCM sink to hand [RecordingController]
     * (which feeds captured 16 kHz frames, resampled per provider). Returns null when realtime does not
     * apply or the session can't be created — the caller then records normally (batch).
     */
    private fun openRealtimeSession(appContext: Context): ((ByteArray, Int) -> Unit)? {
        realtimeHidden = false
        previewSeen = false
        previewUnseen = null
        // System voice input (#67) always records in plain batch mode — the RecognitionService callback
        // returns one final result, so there's no realtime streaming/composing to wire up here.
        if (outputTarget == OutputTarget.RECOGNITION_SERVICE) return null
        // On-device live model (#233) wins over the cloud lookup: the local provider has no API key, so
        // realtimeApiForActiveAccount() would reject it before ever getting here.
        val localModelDir = localStreamingModelDir(appContext)
        val api = if (localModelDir != null) null else realtimeApiForActiveAccount(appContext) ?: return null
        val account = transcriptionAccount(appContext)
        val preset = presetFor(account)
        val model = if (localModelDir != null) {
            localModelDir.name
        } else {
            // A self-hosted server (#249) has no catalog to default from and usually serves whatever model
            // it was started with, so an empty name is allowed to mean exactly that.
            account.realtimeModel.takeIf { it.isNotBlank() }
                ?: preset.defaultRealtimeModel
                ?: if (preset.isCustom) "" else return null
        }
        val language = prefs.dictate.activeInputLanguage.get().takeIf { it != DictateLanguages.DETECT }
        realtimeRun = RealtimeRun(account, model, language)
        realtimeFinal.setLength(0)
        realtimeFailed = false
        realtimeCancelled = false
        _interimText.value = ""
        realtimeContext = appContext
        realtimeShown.setLength(0)
        realtimeShownTranscript = ""
        realtimeHandedOver = ""
        realtimeTranscript.setLength(0)
        // The floating button always holds the words back, whatever the preference says (#357).
        //
        // Live typing rewrites the field several times a second, and outside our own keyboard that goes
        // through the accessibility route: every update is a diff against what we *believe* is in the
        // field, and the moment one write is refused or the app edits the field itself, the rest of the
        // dictation is computed against a fiction — which shows up as the text stopping mid-sentence and
        // never catching up. Inside the keyboard there is a real InputConnection and the same updates are
        // cheap and exact; over the overlay they are neither.
        //
        // The stream itself still runs, so this costs nothing: the transcript is already there when the
        // button is tapped and lands in one commit — the same verified insert a batch dictation does, and
        // without the provider round trip a batch dictation would still be waiting for.
        //
        // A live prompt holds them back too, whatever the preference says: those words are an
        // instruction, and typing "make this more formal" into the field only to replace it a moment
        // later shows the user a sentence they never asked to write.
        realtimeHidden = prefs.dictate.realtimeHidePreview.get() ||
            outputTarget == OutputTarget.OVERLAY ||
            livePromptArmed
        // Read once for the session: a trigger word changed mid-dictation would judge its own first
        // words by one rule and the rest by another.
        val commandWord = commandTrigger()
        val closed = CompletableDeferred<Unit>()
        realtimeClosed = closed
        // Type the growing transcript live into the field, applying only the minimal diff each time (#128) —
        // unless the preview is held back (#345), in which case the words are only remembered and the field
        // sees nothing until stop. The stream itself runs identically either way; this is purely what the
        // user is shown, so hiding it costs no speed and removes the word-by-word churn.
        suspend fun showLive(full: String) {
            if (realtimeCancelled) return   // a late callback must not re-add text after a cancel or a finalize
            _interimText.value = full
            realtimeTranscript.setLength(0)
            realtimeTranscript.append(full)
            // The spoken command word (#139). Unlike batch, streaming can act on it while the user is
            // still talking — which is also why it has to: the words are being typed into the field as
            // they arrive, so the decision has to be made before the first of them lands there.
            //
            // PARTIAL is the whole reason this is not a plain prefix check. "Ja" is either the start of
            // "Jarvis" or the start of "Ja, das passt", and nothing yet says which, so the preview waits
            // — a fraction of a second, until the next piece of text settles it. Without that wait a
            // command would type its own trigger word into the field and take it back out again.
            //
            // Only while the recording actually runs. A finished stream keeps delivering for a moment —
            // that is the tail wait (#372), and those late callbacks land here with the *whole*
            // transcript, trigger word and all. [stopRealtimeAndFinalize] has by then read
            // livePromptArmed and cleared it, so arming again from one of them set a flag nothing was
            // going to read: the next recording started with the chip lit and ran as a rewording,
            // without a command word having been said.
            if (commandWord.isNotEmpty() && !livePromptArmed && _state.value is UiState.Recording) {
                when (CommandTrigger.match(full, commandWord)) {
                    CommandTrigger.Match.PARTIAL -> return
                    CommandTrigger.Match.MATCHED -> {
                        // From here this recording is a live prompt: [stopRealtimeAndFinalize] reads
                        // livePromptArmed, and finalizeAndCommit takes the trigger off the transcript.
                        livePromptArmed = true
                        _livePromptActive.value = true // the chip lights up as if it had been tapped
                        realtimeHidden = true
                        if (realtimeShown.isNotEmpty()) {
                            runCatching { sink(appContext).clearDictationPreview(realtimeShown.toString()) }
                            realtimeShown.setLength(0)
                        }
                        return
                    }
                    CommandTrigger.Match.NONE -> Unit
                }
            }
            if (realtimeHidden) return
            val outSink = sink(appContext)
            // Text the user has marked mid-dictation is theirs to act on, and a write now would type over
            // it (#421). Waiting loses nothing: the next update brings the whole transcript again. A
            // selection from before the first word is the opposite — dictating over it is the point.
            if (realtimeShown.isNotEmpty() && outSink.selectedText().isNotEmpty()) return
            writePreview(appContext, outSink, full)
        }
        // Read once for the whole session rather than per piece, so a subtype switch mid-dictation cannot
        // leave one transcript joined by two different conventions.
        val tightening = appContext.transcriptTighteningSymbols()
        val callbacks = object : RealtimeCallbacks {
            override fun onPartial(text: String) {
                // Stamped here rather than in showLive: this is when the provider spoke, which is what the
                // tail wait on stop is measuring — not when a queued coroutine got around to the field.
                realtimeLastTextAt = SystemClock.elapsedRealtime()
                scope.launch {
                    showLive(TranscriptJoin.join(realtimeFinal.toString(), text, tightening))
                }
            }
            override fun onFinalSegment(text: String) {
                realtimeLastTextAt = SystemClock.elapsedRealtime()
                scope.launch {
                    TranscriptJoin.appendPiece(realtimeFinal, text, tightening)
                    showLive(realtimeFinal.toString())
                }
            }
            // The provider's whole transcript so far (Gemini Live, #488). showLive already works from the
            // whole text, so the preview follows an edit to earlier words like it follows any other change.
            override fun onTranscriptReplaced(text: String) {
                realtimeLastTextAt = SystemClock.elapsedRealtime()
                scope.launch {
                    realtimeFinal.setLength(0)
                    realtimeFinal.append(text.trim())
                    showLive(realtimeFinal.toString())
                }
            }
            override fun onError(t: Throwable) { realtimeFailed = true }
            override fun onClosed() { closed.complete(Unit) }
        }
        val session = runCatching {
            if (localModelDir != null) {
                // Same idle-unload budget the batch path uses, so a live model doesn't sit in RAM either.
                LocalTranscriptionProvider.setIdleUnloadMillis(
                    prefs.dictate.localModelUnloadMinutes.get() * 60_000L,
                )
                // The model is language-specific, so the input-language pref is irrelevant here.
                LocalRealtimeSession(localModelDir, callbacks)
            } else {
                // Where the socket goes when it is not the vendor's default address: a custom endpoint's
                // own base URL (#249), or the streaming host of the account's data-residency region
                // (#403). Null for everyone else, and each keeps its fixed address.
                RealtimeClient.open(
                    api!!, account.apiKey, model, language, callbacks,
                    baseUrl = realtimeEndpointFor(account),
                    // Same as the batch path: the providers with a list-shaped language field hear
                    // which languages to expect instead of nothing at all (#99).
                    expectedLanguages = expectedLanguages(),
                    // Real-time sends no style prompt, only the custom words, as a list (#466).
                    vocabulary = customWordList(prefs),
                    proxy = prefs.dictate.dictateProxyConfig(),
                    trustUserCerts = account.trustUserCerts,
                    clientCertAlias = account.clientCertAlias,
                )
            }
        }.getOrElse { realtimeFailed = true; null } ?: return null
        realtimeSession = session
        // On-device runs at the recorder's native rate, so no resampling step is needed.
        val targetRate = if (api == null) AudioDecode.TARGET_SAMPLE_RATE else RealtimeClient.sampleRateFor(api)
        if (targetRate == AudioDecode.TARGET_SAMPLE_RATE) {
            return { pcm, len ->
                runCatching { session.sendAudio(pcm, len) }
            }
        }
        return { pcm, len ->
            val out = Pcm16Resampler.resample(pcm, len, AudioDecode.TARGET_SAMPLE_RATE, targetRate)
            runCatching { session.sendAudio(out, out.size) }
        }
    }

    /**
     * Waits out the tail of a finished stream (#372, #447) and says how it ended. The rules are
     * [RealtimeTailWatch]'s: on a link that kept up, the session's own end answer, or silence after the
     * last text, or a cap; on one that fell behind, for as long as the backlog still leaves the phone.
     *
     * The answer is [RealtimeTailWatch.Outcome.complete] false where the stream was cut rather than
     * finished. The transcript is then known to be missing its end, and the caller has a complete
     * recording to transcribe instead.
     */
    private suspend fun awaitRealtimeTail(
        session: RealtimeSession?,
        closed: CompletableDeferred<Unit>?,
    ): RealtimeTailWatch.Outcome {
        val startedAt = SystemClock.elapsedRealtime()
        // Whatever the provider said while the microphone was open says nothing about how long its closing
        // words will take, so the idle window starts fresh at the stop.
        realtimeLastTextAt = startedAt
        val pending = { runCatching { session?.pendingUploadBytes() }.getOrNull() ?: 0L }
        val watch = RealtimeTailWatch(
            startedAt,
            pending(),
            endsWithAnswer = session?.endsWithAnswer == true,
            answersAfterPause = session?.answersAfterPause == true,
        )
        val outcome = pollRealtimeTail(watch, pending, closed)
        Log.i(
            LATENCY_LOG_TAG,
            "phase=realtimeTail endedBy=${outcome.name.lowercase()} " +
                "phaseMs=${SystemClock.elapsedRealtime() - startedAt} behind=${watch.behind} " +
                "pendingAtStop=${watch.pendingAtStop} " +
                "drainMs=${if (watch.drainedAt >= 0L) watch.drainedAt - startedAt else -1} " +
                "inFlightMs=${watch.inFlightMs}",
        )
        return outcome
    }

    /** Feeds [watch] until it answers. The close wakes the loop at once; the rest is read every few dozen ms. */
    private suspend fun pollRealtimeTail(
        watch: RealtimeTailWatch,
        pending: () -> Long,
        closed: CompletableDeferred<Unit>?,
    ): RealtimeTailWatch.Outcome {
        while (true) {
            watch.check(SystemClock.elapsedRealtime(), pending(), realtimeLastTextAt, closed?.isCompleted == true)
                ?.let { return it }
            if (closed == null) {
                delay(REALTIME_TAIL_POLL_MS)
            } else {
                withTimeoutOrNull(REALTIME_TAIL_POLL_MS) { closed.await() }
            }
        }
    }

    /**
     * Stops a realtime recording: finalizes the stream, then commits the accumulated transcript through the
     * shared [finalizeAndCommit]. Keeps the recorded WAV so any stream failure (or an empty transcript)
     * falls back to a normal batch [transcribe] of the audio — the user never loses their dictation.
     */
    private fun stopRealtimeAndFinalize(context: Context) {
        val session = realtimeSession
        realtimeSession = null
        realtimeContext = null
        val run = realtimeRun
        realtimeRun = null
        val activeRecorder = recorder
        recorder = null
        _livePromptActive.value = false
        unregisterScreenOffReceiver()
        val recordedSeconds = recordedSecondsOf(_state.value)
        val wavFile = activeRecorder?.stop()
        cleanupAudioRouting()
        val live = livePromptArmed
        livePromptArmed = false
        val closed = realtimeClosed
        realtimeClosed = null
        setTranscribing()
        val appContext = context.applicationContext
        transcribeJob = scope.launch {
            try {
                runCatching { session?.finish() }
                // Wait for the provider to flush the last words, then force-close the socket — several
                // providers keep it open after finish, which otherwise stalls us until the timeout and
                // later trips a ping/pong failure.
                //
                // The wait ends the moment the session closes itself, which is the normal case and takes a
                // fraction of a second. What it must not do is end while the tail is still arriving: the
                // last word or two of a dictation only reach us in the closing segment, so a fixed budget
                // committed a sentence one word short whenever the stream was running behind (#372). So
                // the clock is restarted by every piece of text and only silence ends it early — and on an
                // uplink that fell behind, not even silence until the backlog has left the phone (#447).
                val tail = awaitRealtimeTail(session, closed)
                val tailComplete = tail.complete
                runCatching { session?.cancel() }
                // From here the transcript is read, and nothing that arrives later may touch the field.
                // `close(1000)` keeps frames coming until the server's own close, and a final that lands
                // after the commit used to go through showLive with an empty realtimeShown, typing the
                // whole dictation in a second time: on a slow connection the provider's ordinary last
                // message is enough, once it misses the silence window (#172). The yield first lets
                // whatever is already queued on the main thread land: a session that closed before the
                // wait began left `closed.await()` with nothing to suspend for, and its last segment can
                // still be waiting behind this coroutine.
                yield()
                realtimeCancelled = true
                // The transcript is everything the stream produced (finals + last partial), which with a
                // hidden preview (#345) is the only place it exists; fall back to the finalized-segments
                // buffer only if the stream produced nothing at all.
                val transcript = realtimeTranscript.toString().trim().ifEmpty { realtimeFinal.toString().trim() }
                _interimText.value = ""
                // A stream cut before its end — still delivering at the cap, or its backlog stuck on the
                // phone — is missing words, and half a dictation is worse than the wait: the recording is
                // complete, so transcribe that instead.
                if (realtimeFailed || !tailComplete || transcript.isEmpty()) {
                    val reason = when {
                        realtimeFailed -> "streamFailed"
                        tail == RealtimeTailWatch.Outcome.STALLED -> "stalled"
                        !tailComplete -> "tailCap"
                        else -> "emptyTranscript"
                    }
                    Log.i(LATENCY_LOG_TAG, "phase=realtimeFallback reason=$reason")
                    noteProblem(
                        "real-time", reason,
                        run?.let { engineForReport(it.account, it.model) } ?: realtimeEngineForReport(appContext),
                        outcome = "transcribed from the recording",
                    )
                    // Drop the live provisional text; the batch path commits fresh from the WAV. With the
                    // preview hidden there is nothing in the field to take back, and realtimeShown says so.
                    // What the user has edited stays, and the batch text leaves out what they took (#421).
                    val handedOver = withdrawPreview(appContext)
                    realtimeTranscript.setLength(0)
                    if (wavFile != null && wavFile.exists() && wavFile.length() > 0L) {
                        livePromptArmed = live
                        transcribe(context, wavFile, recordedSeconds, gate = false, handedOver = handedOver)
                    } else {
                        noteProblem("recording", "no audio recorded")
                        _state.value = UiState.Error(appContext.getString(R.string.dictate__error_no_audio))
                    }
                    return@launch
                }
                // History (issue #140): capture the metadata + WAV before deleting the cache file, so
                // audio retention (if on) can copy it in during finalize; then drop the cache original.
                // Named after the session that produced the words, whatever is picked for the next one.
                val rtAccount = run?.account ?: transcriptionAccount(appContext)
                val rtCapture = HistoryCapture(
                    audioFile = wavFile?.takeIf { it.exists() && it.length() > 0L },
                    engine = HistoryEngine(
                        rtAccount.providerId,
                        rtAccount.displayName.ifBlank { presetFor(rtAccount).displayName },
                        run?.model.orEmpty(),
                    ),
                    language = run?.language.orEmpty(),
                    source = DictateHistorySource.REALTIME,
                )
                finalizeAndCommit(
                    appContext, transcript, recordedSeconds, live, alreadyFormatted = false,
                    finalizeViaComposing = true, capture = rtCapture, handedOver = realtimeHandedOver,
                )
                wavFile?.delete()
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                _interimText.value = ""
                val handedOver = withdrawPreview(appContext)
                realtimeTranscript.setLength(0)
                if (wavFile != null && wavFile.exists() && wavFile.length() > 0L) {
                    livePromptArmed = live
                    transcribe(context, wavFile, recordedSeconds, gate = false, handedOver = handedOver)
                } else {
                    _state.value = UiState.Error(appContext.getString(R.string.dictate__error_unknown))
                }
            }
        }
    }

    // --- Long-form segmented dictation (issue #170) ---------------------------------------------

    /**
     * Whether the next recording should run in segmented mode: the feature is on, it's not a live-prompt
     * recording, realtime streaming is not active, and the provider isn't in single-call multimodal mode
     * (which would format per segment).
     *
     * The keyboard and the floating button both qualify (#460); system voice input does not, since it hands
     * back one result and has no field to show progress in. Over the floating button the segments are held
     * back until stop, see [segmentsHeldBack].
     */
    private fun isSegmentedMode(context: Context): Boolean =
        prefs.dictate.longformMode.get().isEnabled &&
            outputTarget != OutputTarget.RECOGNITION_SERVICE &&
            !livePromptArmed &&
            !isRealtimeActive(context) &&
            !transcriptionAccount(context).transcriptionViaChat

    private fun initSegmented(appContext: Context) {
        segmentedActive = true
        segmentNextIndex = 0
        segmentCommitIndex = 0
        segmentResults.clear()
        segmentAudioFiles.clear()
        segmentInFlightCount = 0
        segmentStopped = false
        segmentRecordedSeconds = 0L
        _segmentFlushCount.value = 0
        // Keep + merge the segment audio of a complete dictation only when the history would store it.
        segmentKeepAudio = prefs.dictate.historyEnabled.get() && prefs.dictate.historyAudioRetention.get()
        segmentIncomplete = false
        segmentAbandoned = false
        segmentFailureKind = null
        realtimeShown.setLength(0)
        realtimeShownTranscript = ""
        realtimeHandedOver = ""
        realtimeTranscript.setLength(0)
        // Segmented dictation has its own rule for holding the text back ([segmentsHeldBack]); the
        // hidden-preview mode belongs to realtime alone, and the two are mutually exclusive (see
        // [isSegmentedMode]).
        realtimeHidden = false
        previewSeen = false
        previewUnseen = null
        // Reuse the realtime shown-text context so the existing cancel/interrupt cleanup clears the preview.
        realtimeContext = appContext
        realtimeCancelled = false
        _segmentsInFlight.value = 0
        _segmentedRecording.value = true
    }

    private fun resetSegmentedState() {
        segmentGeneration++
        segmentedActive = false
        segmentNextIndex = 0
        segmentCommitIndex = 0
        segmentResults.clear()
        segmentAudioFiles.clear() // files themselves are deleted by finalize/cancel, not here
        segmentInFlightCount = 0
        segmentStopped = false
        segmentFallbackEngine = null
        segmentAnsweredAsConfigured = false
        segmentRefusedBy = null
        segmentIncomplete = false
        segmentAbandoned = false
        segmentFailureKind = null
        segmentVad?.release()
        segmentVad = null
        _interimText.value = "" // the floating button's caption of the held-back segments
        _segmentsInFlight.value = 0
        _segmentedRecording.value = false
    }

    /**
     * Whether a segmented dictation keeps its segments out of the field until stop: over the floating button
     * (#460), for the reason realtime holds its words back there (#357) — a field written piece by piece
     * through accessibility drifts out of step with what we believe is in it. The segments go to the
     * button's live caption instead, and the field gets one verified insert at the end.
     */
    private fun segmentsHeldBack(): Boolean = outputTarget == OutputTarget.OVERLAY

    /**
     * Cuts the current segment and keeps recording (the "Next segment" button, issue #170). The cut audio
     * is transcribed in the background and its raw text appended to the field in order. No-op unless a
     * segmented recording is actually in progress.
     */
    fun flushSegment(context: Context) {
        flushSegment(context, splitterAlreadyReset = false)
    }

    /**
     * [cutAtSample] is where an automatic cut belongs, in the recorder's sample count: in the pause the
     * splitter found, which may lie before now when the speaker has already gone on. A manual cut has none
     * and cuts at the moment of the tap.
     */
    private fun flushSegment(context: Context, splitterAlreadyReset: Boolean, cutAtSample: Long? = null) {
        if (!segmentedActive || _state.value !is UiState.Recording) return
        val appContext = context.applicationContext
        val generation = segmentGeneration
        // Manual cuts reset the analyzer at call time so audio queued after this point belongs to the next
        // turn. Automatic cuts already reset atomically inside LiveSpeechSplitter before invoking us.
        if (!splitterAlreadyReset) segmentVad?.notifyCut()
        // The language the segment was spoken in, which the chip may leave before the audio is sent (#541).
        val language = prefs.dictate.activeInputLanguage.get()
        scope.launch {
            val assigned = segmentMutex.withLock {
                if (!segmentedActive || _state.value !is UiState.Recording) return@withLock null
                val i = segmentNextIndex++
                val w = withContext(Dispatchers.IO) { recorder?.rotate(cutAtSample) }
                if (w != null && w.exists() && w.length() > 0L) segmentAudioFiles[i] = w
                segmentInFlightCount++
                _segmentsInFlight.value = segmentInFlightCount
                _segmentFlushCount.value = _segmentFlushCount.value + 1
                i to w
            } ?: return@launch
            val (idx, wav) = assigned
            if (wav != null && wav.exists() && wav.length() > 0L) {
                launchSegmentTranscription(appContext, idx, wav, generation, language)
            } else {
                // Nothing captured since the last cut (e.g. a double tap): keep the index sequence
                // contiguous so the ordered drain never stalls.
                onSegmentResult(appContext, idx, "", generation)
            }
        }
    }

    /**
     * Cancel-button behaviour: in long-form mode, tapping the trash button ends the recording but keeps
     * everything transcribed so far — the already-committed segments are finalized and saved to history as
     * usual; only the current, not-yet-cut chunk is thrown away instead of being transcribed (#183).
     * Outside long-form it aborts the whole recording ([cancelRecording]). Used by the Smartbar, the legacy
     * layout and the floating button's × (#460), so every cancel button behaves the same.
     */
    fun cancelOrDiscardSegment(context: Context, discard: DiscardMotion = DiscardMotion.NONE) {
        if (segmentedActive && _state.value is UiState.Recording) {
            stopSegmentedAndFinalize(context, discardFinal = true)
        } else if (!discardingBar) {
            cancelRecording(discard)
        }
    }

    /**
     * Stops a segmented recording: cuts the final open segment, then finishes once every queued segment
     * has transcribed and been committed in order — at which point the whole assembled transcript runs
     * through the normal post-processing once (auto-format + prompts + mappings) and replaces the preview.
     *
     * [discardFinal] (the cancel button, #183) throws the final open chunk away instead of transcribing it,
     * so the session still finalizes + saves to history with everything captured up to the last cut, but
     * the current unfinished utterance is dropped.
     */
    private fun stopSegmentedAndFinalize(context: Context, discardFinal: Boolean = false) {
        val appContext = context.applicationContext
        _livePromptActive.value = false
        unregisterScreenOffReceiver()
        segmentRecordedSeconds = recordedSecondsOf(_state.value)
        _segmentedRecording.value = false
        setTranscribing()
        val generation = segmentGeneration
        val language = prefs.dictate.activeInputLanguage.get()
        scope.launch {
            val assigned = segmentMutex.withLock {
                val i = segmentNextIndex++
                val activeRecorder = recorder
                recorder = null
                val w = withContext(Dispatchers.IO) { activeRecorder?.stop() }
                cleanupAudioRouting()
                if (discardFinal) {
                    // Deleted chunk: drop its audio so it lands in neither the transcript nor the history WAV.
                    withContext(Dispatchers.IO) { runCatching { w?.delete() } }
                } else if (w != null && w.exists() && w.length() > 0L) {
                    segmentAudioFiles[i] = w
                }
                segmentStopped = true
                segmentInFlightCount++
                _segmentsInFlight.value = segmentInFlightCount
                i to w
            }
            val (idx, wav) = assigned
            if (!discardFinal && wav != null && wav.exists() && wav.length() > 0L) {
                launchSegmentTranscription(appContext, idx, wav, generation, language)
            } else {
                onSegmentResult(appContext, idx, "", generation)
            }
        }
    }

    /**
     * The stop button while a stopped long-form dictation still waits for its last segments (#172). It used
     * to cancel nothing: the state went to Idle, the segment jobs ran on and committed their text anyway,
     * and one still running when the next recording started wrote into that one.
     *
     * Now it keeps what has already landed in the field, gives up on everything still pending, and finishes
     * with that through the normal end (formatting, prompts, history) — the promise the trash button makes
     * during the recording (#183). A segment that finished out of order is dropped with the rest: it sits
     * behind a gap that is never going to close.
     */
    private fun abandonPendingSegments(appContext: Context) {
        scope.launch {
            segmentMutex.withLock {
                segmentGeneration++ // whatever is still in flight now belongs to no dictation
                // What had not landed yet leaves a gap. Its audio used to be deleted here, so a stop during a
                // hanging upload lost the very part it was waiting for; now it stays for the recording the end
                // keeps, as the stop of a single-shot dictation keeps its recording (#437).
                if (segmentInFlightCount > 0) {
                    segmentIncomplete = true
                    segmentAbandoned = true
                }
                segmentJobs.forEach { it.cancel() }
                segmentJobs.clear()
                segmentResults.clear()
                segmentInFlightCount = 0
                _segmentsInFlight.value = 0
                segmentStopped = true
            }
            finalizeSegmentedEnd(appContext)
        }
    }

    /** Sends segment [idx] off, spoken in [language], which decides who gets it and what it is told (#541). */
    private fun launchSegmentTranscription(
        appContext: Context,
        idx: Int,
        wav: File,
        generation: Int,
        language: String = prefs.dictate.activeInputLanguage.get(),
    ) {
        val job = scope.launch {
            // Best-effort cross-segment continuity: bias the recognizer with what's been said so far.
            val continuity = realtimeTranscript.toString()
            // One retry before giving up. A still-failed segment leaves a gap in the text, and marks the
            // dictation incomplete, so the end keeps the whole recording (see [finalizeSegmentedEnd]). The WAV
            // stays until that end either way: it is merged there or deleted with the rest.
            val segment = transcribeSegmentRaw(appContext, wav, continuity, language)
                ?: transcribeSegmentRaw(appContext, wav, continuity, language)
            if (segment == null && generation == segmentGeneration) segmentIncomplete = true
            onSegmentResult(appContext, idx, segment?.text ?: "", generation, segment?.fallbackEngine)
        }
        segmentJobs.add(job)
        job.invokeOnCompletion { segmentJobs.remove(job) }
    }

    /**
     * Buffers a finished segment's raw text and drains the ordered commit queue: appends every now-in-order
     * segment to the field's live preview. When the last segment lands after a stop, runs the end finalize.
     */
    private suspend fun onSegmentResult(
        appContext: Context,
        idx: Int,
        text: String,
        generation: Int,
        fallbackEngine: HistoryEngine? = null,
    ) {
        val tightening = appContext.transcriptTighteningSymbols()
        val shouldFinish = segmentMutex.withLock {
            if (generation != segmentGeneration) return@withLock false
            segmentResults[idx] = text
            if (text.isNotBlank()) {
                if (fallbackEngine != null) segmentFallbackEngine = fallbackEngine else segmentAnsweredAsConfigured = true
            }
            while (segmentResults.containsKey(segmentCommitIndex)) {
                val raw = segmentResults.remove(segmentCommitIndex)!!.trim()
                segmentCommitIndex++
                if (raw.isNotEmpty()) {
                    // A cut the sentence went on through leaves Whisper's "..." at the seam. Only while
                    // nothing is the user's yet: handed-over text is matched against the transcript's head.
                    if (realtimeHandedOver.isEmpty()) TranscriptJoin.dropCutEllipsis(realtimeTranscript, raw)
                    // The whole dictation, whatever happens to it in the field: the finalize records it.
                    TranscriptJoin.appendPiece(realtimeTranscript, raw, tightening)
                    if (segmentsHeldBack()) {
                        // Nothing reaches the field before stop; the caption by the button shows it instead.
                        _interimText.value = realtimeTranscript.toString()
                        continue
                    }
                    // Segments never revise each other, so edited ones simply stay the user's, and the
                    // preview starts afresh at the cursor with this one (#421).
                    writePreview(appContext, sink(appContext), realtimeTranscript.toString())
                }
            }
            segmentInFlightCount--
            _segmentsInFlight.value = segmentInFlightCount.coerceAtLeast(0)
            segmentStopped && segmentInFlightCount <= 0
        }
        if (shouldFinish) finalizeSegmentedEnd(appContext)
    }

    /**
     * All segments are in and committed as a raw preview; run the whole dictation through the normal
     * post-processing once and replace the preview with the finished (formatted/reworded) text. Over the
     * floating button there is no preview ([segmentsHeldBack]), so the replace is the one insert.
     */
    private suspend fun finalizeSegmentedEnd(appContext: Context) {
        val account = transcriptionAccount(appContext)
        val preset = presetFor(account)
        val model = transcriptionModelFor(appContext, account, preset)
        val assembled = realtimeTranscript.toString().trim()
        val handedOver = realtimeHandedOver
        val recordedSeconds = segmentRecordedSeconds
        // Snapshot the kept segment files (in cut order) before resetting; merge them into one WAV so the
        // whole dictation has a single retained-audio file in the history (issue #170 / #140 reuse).
        val keepAudio = segmentKeepAudio
        val incomplete = segmentIncomplete
        val abandoned = segmentAbandoned
        val failureKind = segmentFailureKind ?: DictateApiException.Kind.UNKNOWN
        val audioFiles = segmentAudioFiles.toSortedMap().values.filter { it.exists() && it.length() > 0L }
        val fallbackEngine = segmentFallbackEngine
        val partlyAsConfigured = segmentAnsweredAsConfigured
        val refusedBy = segmentRefusedBy
        resetSegmentedState()
        // A gap keeps the whole recording, retention or not: the text that came through is in the field, and
        // the recording is the only way to the part that did not. A name of its own, because the resend chip
        // may hold on to it while the next long-form dictation merges its own.
        val mergedWav = if ((keepAudio || incomplete) && audioFiles.isNotEmpty()) {
            val merged = File(appContext.cacheDir, "dictate_seg_merged_${SystemClock.elapsedRealtimeNanos()}.wav")
            if (withContext(Dispatchers.IO) { AudioConcat.concat(audioFiles, merged) } && merged.exists() && merged.length() > 0L) {
                merged
            } else {
                merged.delete()
                null
            }
        } else null
        withContext(Dispatchers.IO) { audioFiles.forEach { runCatching { it.delete() } } }
        val configured = HistoryEngine(account.providerId, account.displayName.ifBlank { preset.displayName }, model)
        val language = prefs.dictate.activeInputLanguage.get().takeIf { it != DictateLanguages.DETECT } ?: ""
        val source = if (outputTarget == OutputTarget.OVERLAY) DictateHistorySource.OVERLAY else DictateHistorySource.KEYBOARD
        if (assembled.isEmpty()) {
            runCatching { sink(appContext).clearDictationPreview(realtimeShown.toString()) }
            realtimeShown.setLength(0)
            if (incomplete && mergedWav != null) {
                keepUnansweredLongform(appContext, mergedWav, recordedSeconds, configured, language, source, abandoned, failureKind)
                return
            }
            mergedWav?.delete()
            // Every segment came back empty, which is not a success either (#448).
            if (handedOver.isEmpty()) noteProblem("transcription", PROBLEM_EMPTY_ANSWER)
            _state.value = if (handedOver.isEmpty()) {
                UiState.Error(
                    message = appContext.getString(R.string.dictate__no_speech_detected),
                    action = ErrorAction.NONE,
                    neutral = true,
                )
            } else {
                UiState.Idle
            }
            return
        }
        // Text with a gap in it ends on a notice instead of the plain end, and its entry keeps the recording so
        // the ↻ in the History panel can transcribe the whole of it again. A sensitive field keeps nothing (#383).
        val endNotice = if (incomplete) {
            val inHistory = mergedWav != null && prefs.dictate.historyEnabled.get() &&
                !isSensitiveDictationField(appContext)
            UiState.Error(
                message = appContext.getString(
                    if (inHistory) R.string.dictate__longform_incomplete_in_history else R.string.dictate__longform_incomplete,
                ),
                // A stop is the user's own decision and reads like the single-shot stop; a failure does not.
                neutral = abandoned,
            )
        } else {
            refusedBy?.let { fallbackNotice(appContext, it) }
        }
        val capture = HistoryCapture(
            audioFile = mergedWav, // the merged segment audio, or null when retention is off and nothing is missing
            engine = fallbackEngine?.let { configured.fellBackTo(it, partly = partlyAsConfigured) } ?: configured,
            language = language,
            source = source,
            forceAudio = incomplete,
        )
        finalizeAndCommit(
            appContext, assembled, recordedSeconds, live = false,
            alreadyFormatted = false, finalizeViaComposing = true, capture = capture, handedOver = handedOver,
            endNotice = endNotice,
        )
        mergedWav?.delete() // history already copied it during finalize
    }

    /**
     * A long-form dictation of which nothing came through, because every segment failed or the user stopped
     * before any landed. It ends the way a single-shot dictation ends in the same situation: a history row with
     * the recording, and the resend chip on the same recording, or the stop's notices (#437).
     */
    private suspend fun keepUnansweredLongform(
        appContext: Context,
        merged: File,
        recordedSeconds: Long,
        engine: HistoryEngine,
        language: String,
        source: String,
        abandoned: Boolean,
        failureKind: DictateApiException.Kind,
    ) {
        val sensitive = isSensitiveDictationField(appContext)
        val historyId = recordFailedHistory(
            appContext, merged, engine.providerId, engine.providerName, engine.model, language, recordedSeconds,
            source, sensitive,
        )
        val kept = !sensitive && retainFailedAudio(merged, wasLive = false, recordedSeconds, historyId = historyId)
        if (!kept) merged.delete()
        // Straight from Transcribing, never through Idle (see [stopTranscription]).
        _state.value = when {
            abandoned && kept -> UiState.Error(
                message = appContext.getString(R.string.dictate__transcription_stopped),
                action = ErrorAction.RESEND,
                neutral = true,
            )
            abandoned && historyId != null -> UiState.Error(
                message = appContext.getString(R.string.dictate__transcription_stopped_in_history),
                neutral = true,
            )
            abandoned -> UiState.Idle
            else -> UiState.Error(
                message = appContext.getString(errorMessageRes(failureKind, Stage.TRANSCRIPTION)),
                kind = failureKind,
                action = if (kept) ErrorAction.RESEND else ErrorAction.NONE,
            )
        }
    }

    /** A segment's raw text, and the fallback that transcribed it when one had to (#457, #455). */
    private class SegmentText(val text: String, val fallbackEngine: HistoryEngine?)

    /**
     * Transcribes one cut segment to RAW text (no formatting/rewording — that runs once at the end). Uses
     * the dedicated STT endpoint (never the multimodal chat path, which would format), with the offline
     * on-device fallback. Returns null on failure (the segment is dropped, keeping the sequence contiguous).
     *
     * [fallbackAccount] is the provider a segment goes to when the active one could not do it (#455):
     * each segment asks the active provider first, so a server that comes back mid-dictation is used again.
     */
    private suspend fun transcribeSegmentRaw(
        appContext: Context,
        wav: File,
        continuity: String,
        languageCode: String,
        fallbackAccount: ProviderAccount? = null,
    ): SegmentText? {
        // Silence gate (issue #93): skip a segment that is just silence — e.g. the trailing pause before a
        // cut/stop — so the model can't hallucinate ghost text ("Vielen Dank" / "Thanks for watching")
        // from it. Fails open (transcribes) if the check can't run, so real speech is never dropped. An empty
        // answer, not null: a silent segment is no failure, and must not mark the dictation incomplete.
        if (prefs.dictate.skipSilentRecordings.get() && !SpeechGate.hasSpeech(appContext, wav)) {
            return SegmentText("", null)
        }
        val account = fallbackAccount ?: transcriptionAccount(appContext, languageCode)
        val apiKey = account.apiKey
        val preset = presetFor(account)
        val model = transcriptionModelFor(
            appContext, account, preset, ProviderRegistry.OPENAI.defaultTranscriptionModel.orEmpty(),
        )
        val fallbackId = if (fallbackAccount != null || preset.transcriptionApi == TranscriptionApi.LOCAL_ONDEVICE) {
            null
        } else {
            fallbackIdFor(appContext, account)
        }
        val language = languageCode.takeIf { it != DictateLanguages.DETECT }
        val style = transcriptionStylePrompt(prefs, languageCode)
        val prompt = continuity.takeLast(200).trim().let { if (it.isEmpty()) style else "$it $style".trim() }
        // Time compression (issue #272): every segment is billed on its own, so the speed-up belongs here
        // too — this is where a long dictation's duration actually adds up. Segments are transcribed
        // concurrently, hence a cache file per segment; the segment itself is left alone because it is
        // merged into the retained history audio afterwards.
        val speedPercent = prefs.dictate.audioSpeedUpPercent.get()
        val spedUp = if (speedPercent > AudioSpeedUp.MIN_PERCENT &&
            preset.transcriptionApi != TranscriptionApi.LOCAL_ONDEVICE
        ) {
            AudioSpeedUp.process(wav, File(appContext.cacheDir, "spd_${wav.name}"), speedPercent / 100f)
        } else {
            null
        }
        // Pack it for the wire (issue #281), same rule as the single-shot path — a long dictation is
        // exactly where the segments add up. The WAV stays on disk: it is merged into the history audio.
        val toUpload = spedUp ?: wav
        val packed = if (preset.transcriptionApi != TranscriptionApi.LOCAL_ONDEVICE &&
            shouldPack(toUpload.length(), ProviderRegistry.maxUploadBytes(preset.id), preset.acceptedAudioContainersFor(model))
        ) {
            AudioEncode.toM4a(toUpload, File(appContext.cacheDir, "pak_${wav.nameWithoutExtension}.m4a"))
        } else {
            null
        }
        val request = TranscriptionRequest(
            audioFile = packed ?: toUpload, model = model, language = language, prompt = prompt,
            expectedLanguages = expectedLanguages(languageCode), vocabulary = customWordList(prefs),
            reasoningEffort = transcriptionReasoningWire(account, preset, model),
        )
        var fallbackEngine: HistoryEngine? = null
        return try {
            val result = if (preset.transcriptionApi == TranscriptionApi.LOCAL_ONDEVICE) {
                if (!LocalModelManager.isInstalled(appContext, model)) return null
                withContext(Dispatchers.IO) {
                    LocalTranscriptionProvider(
                        LocalTranscriptionProvider.modelDir(appContext, model),
                        timeoutMillis = localTimeoutMillis(),
                        tighteningSymbols = appContext.transcriptTighteningSymbols(),
                    ).transcribe(request)
                }
            } else {
                if (apiKey.isBlank() && requiresKey(account)) return null
                try {
                    val client = OpenAiCompatibleClient.from(
                        preset, apiKey,
                        baseUrlOverride = baseUrlOverrideFor(account),
                        proxy = prefs.dictate.dictateProxyConfig(),
                        useChatAudio = false,
                        trustUserCerts = account.trustUserCerts,
                        clientCertAlias = account.clientCertAlias,
                        timeoutSeconds = prefs.dictate.requestTimeout.get().toLong(),
                        fallbackWaiting = fallbackId != null,
                    )
                    try {
                        client.transcribe(request)
                    } catch (e: DictateApiException) {
                        // A provider that will not take the m4a gets the WAV instead (#281); everything else
                        // falls through to the fallback, and so does a refusal of the WAV.
                        if (packed == null || e.kind != DictateApiException.Kind.FORMAT_NOT_SUPPORTED) throw e
                        client.transcribe(request.copy(audioFile = toUpload))
                    }
                } catch (e: DictateApiException) {
                    // Another provider takes a segment the active one could not be reached for (#455) or
                    // refused (#524), from the segment as recorded, with its own model and formats.
                    if (fallbackId != null && fallbackId != ProviderRegistry.LOCAL.id &&
                        TranscriptionFallback.takesOver(fallbackId, e)
                    ) {
                        val other = prefs.dictate.providerAccounts.get().getOrEmpty(fallbackId)
                        Log.i(
                            LATENCY_LOG_TAG,
                            "phase=fallback segment to=${presetFor(other).id} kind=${e.kind} http=${e.httpStatus}",
                        )
                        noteProblem(
                            "transcription of a part", e, engineForReport(account, model),
                            outcome = "${engineForReport(other, "")} took over",
                        )
                        segmentRefusedBy = RefusedProvider(account, e)
                        return transcribeSegmentRaw(appContext, wav, continuity, languageCode, fallbackAccount = other)
                            ?.let { SegmentText(it.text, historyEngineOf(appContext, other)) }
                    }
                    val fallback = (if (fallbackId == ProviderRegistry.LOCAL.id) localFallbackProvider(appContext, e) else null)
                        ?: throw e
                    Log.i(LATENCY_LOG_TAG, "phase=fallback segment to=local kind=${e.kind} http=${e.httpStatus}")
                    noteProblem(
                        "transcription of a part", e, engineForReport(account, model),
                        outcome = "on-device, ${fallback.model} took over",
                    )
                    fallbackEngine = onDeviceHistoryEngine(fallback.model)
                    segmentRefusedBy = RefusedProvider(account, e)
                    // On-device gets the segment as recorded, never the sped-up (#272) or packed copy.
                    fallback.provider.transcribe(request.copy(audioFile = wav))
                }
            }
            SegmentText(result.text, fallbackEngine)
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            // For the message the end shows when nothing at all came through.
            segmentFailureKind = (t as? DictateApiException)?.kind ?: DictateApiException.Kind.UNKNOWN
            noteProblem("transcription of a part", t, engineForReport(account, model))
            null
        } finally {
            spedUp?.let { runCatching { it.delete() } }
            packed?.let { runCatching { it.delete() } }
        }
    }

    // --- Output behavior + resend (roadmap section 10) ------------------------------------------

    /**
     * Resolves the output sink for the current dictation: where the finished text is written and how the
     * focused field is read. The keyboard's own editor ([ImeDictationSink]) for in-keyboard dictation, or
     * an accessibility-backed sink ([dev.patrickgold.florisboard.dictate.overlay.AccessibilitySink]) when
     * the dictation was started from the floating button (issue #88) and must inject into another app.
     * This single seam keeps the rest of the engine editor-agnostic.
     */
    private fun sink(context: Context): DictationSink = when (outputTarget) {
        OutputTarget.IME -> ImeDictationSink(context)
        OutputTarget.OVERLAY -> AccessibilitySink()
        // System voice input (#67): the finished text is handed back to the OS via the RecognitionService
        // callback (the calling app/keyboard inserts it), not written into a field ourselves.
        OutputTarget.RECOGNITION_SERVICE -> RecognitionSink()
    }

    /**
     * Commits [text] into the focused field honoring the output prefs: either all at once
     * ([prefs.dictate.instantOutput]) or "typed" character by character at the configured speed, then
     * an optional auto-enter (10.1). Runs on the caller's (Main) coroutine, so the typewriter delay
     * suspends rather than blocks.
     */
    private suspend fun commitOutput(context: Context, text: String): Boolean {
        // Empty result (e.g. silence): nothing to insert — a no-op is a success, not a failed write.
        if (text.isEmpty()) return true
        val sink = sink(context)
        var committed: Boolean
        // System voice input (#67) returns the whole result at once — no typewriter animation, which only
        // makes sense when we're the one typing into a visible field.
        if (prefs.dictate.instantOutput.get() || outputTarget == OutputTarget.RECOGNITION_SERVICE) {
            committed = writeToSink(sink, text)
        } else {
            val perChar = perCharDelayMs(prefs.dictate.outputSpeed.get())
            val results = ArrayList<Boolean>(text.length)
            // Verify the first character only: it is the one [typedCommitLanded] judges, and a read-back
            // per character would be hundreds of extra round trips into the host app (issue #277).
            text.forEachIndexed { i, ch ->
                results.add(writeToSink(sink, ch.toString(), verify = i == 0))
                delay(perChar)
            }
            committed = typedCommitLanded(results)
        }
        // No auto-enter on an empty result (e.g. silence): don't fire a stray newline into the field (#124),
        // and none when nothing landed either (#278) — an Enter on a swallowed insert sends an empty message.
        if (committed && prefs.dictate.autoEnter.get()) {
            sink.performEnter()
        }
        return committed
    }

    /**
     * Shows [transcript], everything a running dictation has produced so far, as the live preview: the words
     * of a stream (#128) and the segments of a long-form dictation (#170). What the user has taken over stays
     * as it is ([handOverIfEdited]).
     *
     * Nothing where the field does not show its text (#525): the preview is a series of corrections to what
     * stands in the field, and in a terminal they come out as garbage. The words wait for the stop there and
     * go in as one piece, as they do over the floating button.
     */
    private suspend fun writePreview(appContext: Context, outSink: DictationSink, transcript: String) {
        handOverIfEdited(outSink)
        if (previewUnseen != null || (realtimeShown.isEmpty() && !outSink.canShowPreview())) return
        val own = TranscriptHandover.continuation(realtimeHandedOver, transcript)
        // The seam — separator, first letter, end — is settled before the first word goes in (#443, #476) and
        // then travels with the preview, so the finalize replaces like with like, and a provider revising its
        // first word cannot make the capital come and go.
        val starts = realtimeShown.isEmpty()
        if (starts) dictationSeam = seamFor(appContext, own)
        val body = dictationSeam.body(own)
        val shown = if (own.isEmpty()) "" else dictationSeam.lead + body + dictationSeam.trail(body)
        runCatching { outSink.setDictationPreview(shown, realtimeShown.toString()) }
        realtimeShown.setLength(0)
        realtimeShown.append(shown)
        realtimeShownTranscript = transcript
        // Asked at once and not with the next update: a long-form segment stands for many seconds, and one the
        // user has corrected by then would pass for one the field never showed.
        if (starts && shown.isNotEmpty()) previewSeen = runCatching { outSink.holdsPreview(shown) }.getOrDefault(true)
    }

    /**
     * Gives the live preview to the user if they have edited it (issue #421), and says whether it did.
     *
     * [realtimeShown] is what the dictation believes sits in front of the cursor, and every write is a
     * diff against it. Once the user has deleted a word somebody else said, or cleared the field, a write
     * against that belief deletes their own words and types the removed ones back in. So the field as it
     * stands becomes the baseline instead: everything the user saw is theirs ([realtimeHandedOver]) and
     * never revised again, and the dictation goes on at the cursor with what is said after it.
     *
     * Cutting off the provider's revisions at that point is the price, and the right one: a revision of
     * text the user has already corrected by hand could only undo the correction.
     *
     * A field that has never shown the preview since its first word was not edited: it does not show its text
     * at all ([previewUnseen]).
     */
    private fun handOverIfEdited(sink: DictationSink): Boolean {
        if (realtimeShown.isEmpty()) return false
        if (runCatching { sink.holdsPreview(realtimeShown.toString()) }.getOrDefault(true)) {
            previewSeen = true
            return false
        }
        if (!previewSeen) previewUnseen = realtimeShown.toString()
        realtimeHandedOver = realtimeShownTranscript
        realtimeShown.setLength(0)
        return true
    }

    /**
     * Takes the live preview back out of the field for a batch transcription to replace (the stream failed,
     * or ran out of time), and returns what the user had taken over of it (#421). That part stays in the
     * field as they left it, so the batch text has to leave it out. An edit since the last update counts.
     */
    private fun withdrawPreview(appContext: Context): String {
        val outSink = sink(appContext)
        handOverIfEdited(outSink)
        runCatching { outSink.clearDictationPreview(realtimeShown.toString()) }
        realtimeShown.setLength(0)
        return realtimeHandedOver
    }

    /**
     * The separator a dictation of [text] needs against what already sits in front of the cursor: a space,
     * or nothing (issue #443). Two dictations in a row used to be glued — `1, 2, 3.Testing` — on the
     * keyboard as much as over the floating button, because the keyboard only ever spaced a seam it made
     * itself, after a picked suggestion. The rule is [TranscriptJoin.separatorBefore]; this only asks the
     * field, off the main thread for the overlay like every other accessibility call.
     *
     * Nothing for the system voice input: the calling app joins our result into its own field.
     *
     * It also puts back the full stop the last dictation went without (#468), when this one carries on right
     * behind it: one sentence on its own goes without, two in a row are two sentences and keep their marks.
     * Not in front of a mark that binds to the word before it — `Buy tofu` + `, milk` wants no stop.
     *
     * And it decides how the dictation's first word is cased there (#476): a provider capitalises every
     * utterance, so one dictated into the middle of a sentence used to read `We met Again on Tuesday.` See
     * [applySeamCase] for the rules; the dictionaries that keep `Bahnhof` and `Tuesday` capitalised are the
     * keyboard's, and only asked when the dictation does continue a sentence.
     *
     * And the far end, against the text behind the cursor: a provider ends every utterance with a full
     * stop, which landed in the middle of the sentence it was dictated into (`We met again. on Tuesday.`),
     * and a dictation in front of a word was glued to it. Both are punctuation of the seam, like the
     * separator in front, and so not behind the case switch.
     */
    private suspend fun seamFor(appContext: Context, text: String): Seam {
        if (text.isEmpty() || outputTarget == OutputTarget.RECOGNITION_SERVICE) return Seam.NONE
        val sink = sink(appContext)
        val casing = prefs.dictate.seamCase.get()
        // One character is all the separator rule looks at; a held stop needs to see its dictation, and the
        // sentence rules enough to recognise an abbreviation.
        val held = heldFullStop?.takeIf { !TranscriptJoin.DEFAULT_TIGHTENING_SYMBOLS.contains(text.first()) }
        val heldLength = held?.written?.length?.coerceAtMost(HELD_STOP_MATCH_CHARS) ?: 1
        val length = maxOf(heldLength, SEAM_CASE_CONTEXT)
        val before = if (outputTarget == OutputTarget.OVERLAY) {
            withContext(Dispatchers.IO) { sink.textBeforeCursor(length) }
        } else {
            // The start of this very dictation, where the field took it without showing it (#525).
            sink.textBeforeCursor(length).let { shown -> if (shown.isNullOrEmpty()) previewUnseen ?: shown else shown }
        }
        val after = if (outputTarget == OutputTarget.OVERLAY) {
            withContext(Dispatchers.IO) { sink.textAfterCursor(SEAM_CASE_CONTEXT) }
        } else {
            sink.textAfterCursor(SEAM_CASE_CONTEXT)
        }
        val heldMark = held?.takeIf { before != null && before.takeLast(heldLength) == it.written.takeLast(heldLength) }
            ?.mark?.toString()
        val lead = if (heldMark != null) {
            heldMark + appContext.transcriptSeparatorBefore(heldMark, text)
        } else {
            appContext.transcriptSeparatorBefore(before, text)
        }
        // The far side of the seam is spaced by the same rule as the near one, with the dictation in front.
        val trail = { written: String -> appContext.transcriptSeparatorBefore(written, after.orEmpty()) }
        val case = seamCaseOf(if (heldMark != null) before + heldMark else before)
        val continues = continuesSentence(after, case)
        if (!casing) return Seam(lead, SeamCase.AS_WRITTEN, { false }, after, continues, trail)
        // Off the main thread: the first time, a language's dictionary is read from disk. The lookups after
        // that are a map access each.
        val writtenSmall = if (case == SeamCase.MID_SENTENCE) {
            withContext(Dispatchers.IO) { appContext.writtenSmallMidSentence() }
        } else {
            { _: String -> false }
        }
        return Seam(lead, case, writtenSmall, after, continues, trail)
    }

    /**
     * How a dictation meets the text around the cursor ([seamFor]): the separator in front of it, its first
     * letter's case, and its end against the text behind the cursor (#476) — no full stop where the sentence
     * goes on, and a space before a word that follows right away, the mirror of the separator in front
     * (`We met againon Tuesday` before this).
     */
    private class Seam(
        val lead: String,
        private val case: SeamCase,
        private val writtenSmall: (String) -> Boolean,
        /** The text behind the cursor as far as it was read; null when the field could not be read. */
        private val after: String?,
        /** Whether the sentence the dictation goes into carries on behind it ([continuesSentence]). */
        val continues: Boolean,
        private val separatorAfter: (String) -> String,
    ) {
        /** [text] as it goes into the field: first letter cased, full stop gone where the sentence goes on. */
        fun body(text: String): String {
            val cased = applySeamCase(text, case, writtenSmall)
            return if (continues) dropSeamFullStop(cased) else cased
        }

        /** What goes behind [body] — a space before a word that follows right away, or nothing. */
        fun trail(body: String): String = if (after.isNullOrEmpty() || body.isEmpty()) "" else separatorAfter(body)

        /** The dictation's own part of [shown], a preview written as [lead] + [body] + [trail]. */
        fun own(shown: String): String =
            shown.removePrefix(lead).let { if (after.isNullOrEmpty()) it else it.removeSuffix(" ") }

        companion object {
            val NONE = Seam("", SeamCase.AS_WRITTEN, { false }, null, false, { "" })
        }
    }

    /**
     * Writes into the sink, off the main thread when it goes through the accessibility service.
     *
     * A floating-button insert is not a quick call: it resolves the field, focuses it, writes, and then
     * waits — sometimes a few hundred milliseconds — for the field to show the write. On the main thread
     * that is the bubble visibly freezing mid-dictation, which is exactly what it looked like. The
     * keyboard's own sink stays where it is: it talks to the editor through the IME's InputConnection,
     * which belongs to this thread.
     */
    private suspend fun writeToSink(sink: DictationSink, text: String, verify: Boolean = true): Boolean =
        if (outputTarget == OutputTarget.OVERLAY) {
            withContext(Dispatchers.IO) { sink.commitText(text, verify) }
        } else {
            sink.commitText(text, verify)
        }

    /**
     * Whether a character-by-character commit counts as having landed. **The first write decides.**
     *
     * Latching on any single refusal (issue #277) turned one flake out of hundreds into a total failure:
     * a 400-character dictation makes 400 separate calls into the accessibility service, and a scroll, a
     * recomposition or the host app rebuilding its field is enough for one of them to come back false —
     * whereupon the user was told "Couldn't insert into this app" while the text sat visibly in the field.
     * Those false alarms are the reason read-back verification was ruled out for the insert path, so they
     * are worth removing at the source.
     *
     * If the field took the *first* character it accepts our writes; what follows is the app's business.
     * An empty result cannot fail, hence true.
     */
    internal fun typedCommitLanded(writeResults: List<Boolean>): Boolean = writeResults.firstOrNull() ?: true

    /** Per-character delay for the typewriter output: speed 1 → 100 ms … 5 → 20 ms … 10 → 10 ms (legacy mapping). */
    private fun perCharDelayMs(speed: Int): Long = (100L / speed.coerceIn(1, 10)).coerceAtLeast(1L)

    // --- Retained audio + unified resend (failed transcription / interrupted recording) ---------

    /**
     * Retains [audioFile] after a failed transcription so the error chip's resend button can retry it,
     * if the resend button is enabled and the file is usable; returns true when kept. The file stays in
     * the cache (a transient failure does not need to survive process death). Any previously kept audio
     * is discarded first.
     */
    private fun retainFailedAudio(
        audioFile: File,
        wasLive: Boolean,
        recordedSeconds: Long,
        // The history row this failure already wrote (issue #358), carried so a resend can finish it.
        historyId: Long?,
        // Keep even when the resend button is off — used for exportable failures so the recording can be
        // saved (issue #144); otherwise retention is gated on the resend-button preference.
        force: Boolean = false,
    ): Boolean {
        if (!force && !prefs.dictate.resendButton.get()) return false
        if (!audioFile.exists() || audioFile.length() == 0L) return false
        if (retained?.file != audioFile) discardRetainedAudio()
        retained = RetainedAudio(audioFile, RetainReason.FAILED, wasLive, recordedSeconds, historyId)
        return true
    }

    /** Deletes the kept audio (if any), forgets it, and clears the persisted interrupted-audio marker. */
    fun discardRetainedAudio() {
        retained?.file?.takeIf { it.exists() }?.delete()
        retained = null
        scope.launch { clearInterruptedAudioPref() }
    }

    /**
     * Re-sends the currently kept audio — used by *both* the error-resend chip and the interrupted-
     * recording chip (unified path). Repeats the original mode (a kept live-prompt resends as a live
     * prompt) and re-credits the recorded seconds towards the nudges. No-op unless we are idle/showing
     * one of the resend chips and a usable file exists. Interrupted audio is claimed (its persisted
     * marker cleared) up front, so a crash mid-transcription cannot re-offer the same recording.
     *
     * [target] is the surface the tap came from: the floating button passes OVERLAY, the voice-input view
     * RECOGNITION_SERVICE, and the keyboard's chips pass nothing and claim the keyboard (#409). Inheriting
     * the latch was wrong as soon as the floating button could resend a dictation the keyboard had started
     * (#437): its text went to the keyboard's editor, which was not on screen.
     */
    fun sendRetainedAudio(context: Context, target: OutputTarget? = null) {
        if (_state.value !is UiState.Error && _state.value !is UiState.Interrupted &&
            _state.value !is UiState.Idle
        ) return
        val r = retained
        if (r == null || !r.file.exists() || r.file.length() == 0L) {
            discardRetainedAudio()
            _state.value = UiState.Idle
            return
        }
        if (target != null) outputTarget = target else claimKeyboardOutput()
        if (r.reason == RetainReason.INTERRUPTED) scope.launch { clearInterruptedAudioPref() }
        livePromptArmed = r.wasLive
        // A user-initiated resend of already-captured audio is sent as-is (no silence gate — issue #93).
        // The failure it is retrying already has a history row, so this rewrites that one (#358) rather
        // than filing a second entry for the same recording — the chip and the ↻ in the History panel are
        // the same button on the same audio, and they were disagreeing about that.
        transcribe(context, r.file, r.seconds, gate = false, replayHistoryId = r.historyId)
    }

    /**
     * Exports the kept recording to the public Downloads folder (issue #144), so a dictation that failed
     * for a non-retryable reason (too large / unsupported format) can be recovered instead of lost. On
     * success the audio is dropped and a toast confirms the file name; on failure it is kept so the user
     * can try again. No-op unless a usable kept file exists.
     */
    fun saveRetainedAudio(context: Context) {
        val r = retained
        if (r == null || !r.file.exists() || r.file.length() == 0L) {
            discardRetainedAudio()
            _state.value = UiState.Idle
            return
        }
        val appContext = context.applicationContext
        val src = r.file
        scope.launch {
            val savedName = withContext(Dispatchers.IO) { exportAudioToDownloads(appContext, src) }
            val message = if (savedName != null) {
                appContext.getString(R.string.dictate__audio_saved, savedName)
            } else {
                appContext.getString(R.string.dictate__audio_save_failed)
            }
            Toast.makeText(appContext, message, Toast.LENGTH_LONG).show()
            // Keep the audio on failure so the user can retry the export; drop it once safely saved.
            if (savedName != null) discardRetainedAudio()
            _state.value = UiState.Idle
        }
    }

    /**
     * Copies [src] into Downloads/Dictate via MediaStore (API 29+) or the public dir. Returns the file
     * name, or null on failure.
     *
     * Name and MIME follow what is actually in the file (#322). This used to say `.wav` and `audio/wav`
     * unconditionally, which is right for a dictation and wrong for a failed *import* — the retained
     * audio there is the file the user brought, so an Ogg voice note landed in their Downloads folder
     * registered as a WAV, where some players simply refuse it.
     */
    private fun exportAudioToDownloads(context: Context, src: File): String? = runCatching {
        val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.US).format(java.util.Date())
        val container = AudioContainer.of(src)
        val extension = container.extension.ifEmpty { src.extension.lowercase().ifEmpty { "wav" } }
        val name = "dictate-recording-$stamp.$extension"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, container.mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Dictate")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
            resolver.openOutputStream(uri)?.use { out -> src.inputStream().use { it.copyTo(out) } } ?: return null
            resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
        } else {
            @Suppress("DEPRECATION")
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Dictate")
            dir.mkdirs()
            src.inputStream().use { input -> File(dir, name).outputStream().use { input.copyTo(it) } }
        }
        name
    }.getOrNull()

    /**
     * Continues an interrupted recording instead of sending it: the kept audio becomes a carry-over
     * segment and a fresh recording starts, with the timer seeded so it shows the running total. When the
     * user finally stops, the carry-over and the new segment are merged into one audio and transcribed
     * together (see [stopAndTranscribe]); if the keyboard closes again first, both are merged back into
     * the persisted interrupted file (see [stashRecording]). No-op unless the interrupted chip is
     * showing with a usable file.
     */
    fun continueInterruptedRecording(context: Context) {
        if (_state.value !is UiState.Interrupted) return
        val r = retained
        if (r == null || r.reason != RetainReason.INTERRUPTED || !r.file.exists() || r.file.length() == 0L) {
            discardRetainedAudio()
            _state.value = UiState.Idle
            return
        }
        // Claim the interrupted audio as the carry-over and clear the offer/marker, then record on top.
        retained = null
        carryOverAudio = r.file
        carryOverSeconds = r.seconds
        scope.launch { clearInterruptedAudioPref() }
        _state.value = UiState.Idle
        livePromptArmed = r.wasLive
        // coerceAtLeast(1) keeps the "continuation" path (non-zero seed) so the carry-over is not dropped
        // by the normal-start cleanup, even for a sub-second carried-over segment.
        startRecording(context, seedAccumulatedMs = (r.seconds * 1000L).coerceAtLeast(1L))
    }

    /**
     * A continued interrupted recording ([continueInterruptedRecording]) that runs as long-form: the part
     * recorded before the interruption becomes segment 0, so it is transcribed first and stands first in the
     * text. Only the single-shot stop merged the carry-over before; long-form cut and stopped around it, so
     * the first part came out after the second, or not at all. The timer was seeded with its length already.
     */
    private fun queueCarryOverAsFirstSegment(appContext: Context) {
        val carry = carryOverAudio ?: return
        carryOverAudio = null
        carryOverSeconds = 0L
        if (!carry.exists() || carry.length() == 0L) {
            carry.delete()
            return
        }
        // Off the interrupted-recording path, which the next interruption writes to while this one may
        // still be uploading.
        val segment = File(appContext.cacheDir, "dictate_carry_${SystemClock.elapsedRealtimeNanos()}.wav")
            .takeIf { carry.renameTo(it) } ?: carry
        val idx = segmentNextIndex++
        segmentAudioFiles[idx] = segment
        segmentInFlightCount++
        _segmentsInFlight.value = segmentInFlightCount
        launchSegmentTranscription(appContext, idx, segment, segmentGeneration)
    }

    /** Deletes the carry-over recording segment (if any) and forgets it. */
    private fun discardCarryOver() {
        carryOverAudio?.takeIf { it.exists() }?.delete()
        carryOverAudio = null
        carryOverSeconds = 0L
    }

    // --- Interrupted recording (keyboard closed mid-recording) ----------------------------------

    /** Stable on-disk location for an interrupted recording: in filesDir so it survives the cache wipe. */
    private fun interruptedAudioFile(context: Context): File =
        File(context.applicationContext.filesDir, "dictate_interrupted.wav")

    /**
     * Called when the keyboard window is hidden or the IME service is torn down (see
     * [FlorisImeService.onWindowHidden] / [FlorisImeService.onDestroy]) — but only ends a dictation the
     * keyboard actually owns. A recording driven by the floating button or the system voice-input service
     * is none of the keyboard's business and is left running (#293): rotating the device tears the target
     * app's window down and takes the keyboard with it, which used to end a bubble dictation that had
     * nothing to do with any of it. Their teardown signals are their own service going away and the screen
     * turning off.
     */
    fun stashRecordingOnHide(context: Context) {
        if (foreignDictationInFlight()) return
        // Nothing is recorded while a dictation waits for a connection (#420), and the prompts the user has queued
        // for it are still to come.
        if ((_state.value as? UiState.Transcribing)?.waitingForConnection == true) return
        stashRecording(context)
    }

    /**
     * True while a dictation the keyboard does not own is starting or running: the floating button (#88)
     * or the system voice-input service (#67). Both deliberately outlive the keyboard window — that
     * independence is the floating button's whole purpose.
     *
     * The live-dictation half of the check is not optional: [outputTarget] is latched by every start and
     * never reset, so on its own it would also silence the keyboard's ordinary idle teardown for the rest
     * of the process's life after a single bubble dictation. [startJob] covers the gap between the tap and
     * [UiState.Recording], during which audio focus, Bluetooth SCO and the realtime socket are still
     * opening — a rotation landing there would otherwise cancel a dictation that had just begun.
     */
    private fun foreignDictationInFlight(): Boolean =
        outputTarget != OutputTarget.IME && (
            startJob?.isActive == true ||
                _state.value is UiState.Recording ||
                _state.value is UiState.Transcribing ||
                _state.value is UiState.Rewording
            )

    /**
     * Claims the output latch for the keyboard, for an action the *keyboard* started.
     *
     * [outputTarget] is set by every start and never reset (see [foreignDictationInFlight]), so after a
     * single floating-button or system-voice-input dictation it keeps pointing at the accessibility sink
     * or the recognition bridge for the rest of the process's life. A later keyboard action that reads
     * and writes the field through [sink] then works on a surface that is no longer there, and does it
     * silently: [RecognitionSink] reports an empty selection and an empty field, so a prompt sees nothing
     * to rewrite and returns, and a re-insert hands its text to a bridge with no receiver left. Both look
     * exactly like a dead button (issue #409) — the report this fixes described it as "takes no action
     * unless audio was transcribed in that session", which is precisely the moment the latch is IME again.
     *
     * A foreign dictation that is genuinely in flight keeps the latch: it owns the output it is about to
     * produce, and taking it away mid-flight would deliver that text into the keyboard's field instead
     * (the ownership rule from issue #293).
     */
    private fun claimKeyboardOutput() {
        if (foreignDictationInFlight()) return
        outputTarget = OutputTarget.IME
    }

    /**
     * The floating button's service is going away (switched off in the system settings, unbound by the
     * system) while it owns a dictation. Nobody is left to show or inject it, so it is finalized and kept
     * here — the duty the keyboard used to discharge by accident, now carried by the owner (#293). No-op
     * for a keyboard dictation: turning the accessibility service off must not take one of those with it.
     */
    fun stashRecordingOnOverlayGone(context: Context) {
        if (outputTarget != OutputTarget.OVERLAY) return
        if (_state.value !is UiState.Recording && startJob?.isActive != true) return
        stashRecording(context)
    }

    /**
     * Finalizes and keeps an in-progress recording instead of discarding it: the audio is stopped cleanly
     * (so the WAV is valid even if the recorder/process is destroyed afterwards) and moved to
     * [interruptedAudioFile], with its metadata mirrored to prefs. The next keyboard open then offers to
     * send it (see [maybeOfferInterruptedRecording]). Outside the recording state this falls back to the
     * normal teardown ([cancelRecording]).
     *
     * A long-form dictation is finished instead, as if stop had been tapped. Its earlier segments are no
     * longer in the recording — each cut handed them on — so stashing kept only the part since the last cut,
     * while the segments still transcribing ran on into a dictation that was over and never finished it
     * (#460: the floating button's screen-off made this reachable). Finishing keeps all of it: text that can
     * no longer be inserted is kept for re-insert and in the history like any other dictation's, and over
     * the floating button a refused insert puts it on the clipboard.
     */
    private fun stashRecording(context: Context) {
        val current = _state.value
        val activeRecorder = recorder
        if (current !is UiState.Recording || activeRecorder == null) {
            // Not actively recording (e.g. a start that never got going): use the normal teardown.
            cancelRecording()
            return
        }
        if (segmentedActive) {
            stopSegmentedAndFinalize(context)
            return
        }
        recorder = null
        _livePromptActive.value = false
        // Realtime (#128): drop the stream; the WAV is stashed below and recoverable via batch as usual.
        realtimeCancelled = true
        realtimeSession?.cancel()
        realtimeSession = null
        realtimeClosed = null
        _interimText.value = ""
        realtimeContext?.let { ctx -> runCatching { sink(ctx).clearDictationPreview(realtimeShown.toString()) } }
        realtimeShown.setLength(0)
        previewUnseen = null
        realtimeTranscript.setLength(0)
        realtimeContext = null
        unregisterScreenOffReceiver()
        val seconds = recordedSecondsOf(current)
        val wasLive = livePromptArmed
        val audioFile = activeRecorder.stop()
        cleanupAudioRouting()
        livePromptArmed = false
        _pendingPrompts.value = emptyList()
        _state.value = UiState.Idle

        // Interrupted-recording recovery is disabled while instant recording is on (issue #120): every
        // keyboard open auto-starts a recording, so a stashed segment would only block the next open.
        // Discard the finalized audio instead of keeping it (the user is told about this trade-off when
        // enabling instant recording, and the whole feature only applies with instant recording off).
        if (prefs.dictate.instantRecording.get()) {
            audioFile?.takeIf { it.exists() }?.delete()
            discardCarryOver()
            scope.launch { clearInterruptedAudioPref() }
            return
        }

        val carry = carryOverAudio
        carryOverAudio = null
        val dest = interruptedAudioFile(context)
        val newValid = audioFile != null && audioFile.exists() && audioFile.length() > 0L
        // Resolve the audio to keep (and its length). dest == carry for a continuation, so when both
        // segments are present they are merged into a cache temp first and then moved onto dest.
        val keptSeconds: Long? = when {
            carry != null && newValid -> {
                val merged = File(context.applicationContext.cacheDir, MERGED_AUDIO_NAME)
                val ok = AudioConcat.concat(listOf(carry, audioFile!!), merged)
                if (ok && merged.exists() && merged.length() > 0L) {
                    carry.delete()
                    audioFile.delete()
                    runCatching {
                        dest.delete()
                        if (!merged.renameTo(dest)) {
                            merged.copyTo(dest, overwrite = true)
                            merged.delete()
                        }
                    }
                    if (dest.exists() && dest.length() > 0L) seconds else null
                } else {
                    // Merge failed (rare): keep the carry-over (already at dest), drop the new segment.
                    merged.delete()
                    audioFile.delete()
                    if (carry.exists() && carry.length() > 0L) carryOverSeconds else null
                }
            }
            // Continuation, but the new segment is unusable: keep the carried-over segment alone.
            carry != null -> if (carry.exists() && carry.length() > 0L) carryOverSeconds else null
            // Plain recording interrupted: move the finalized segment out of the cache into filesDir.
            newValid -> {
                runCatching {
                    dest.parentFile?.mkdirs()
                    dest.delete()
                    if (!audioFile!!.renameTo(dest)) {
                        audioFile.copyTo(dest, overwrite = true)
                        audioFile.delete()
                    }
                }
                if (dest.exists() && dest.length() > 0L) seconds else null
            }
            else -> null
        }
        carryOverSeconds = 0L
        if (keptSeconds == null) {
            // Nothing usable was kept; make sure no stale offer remains.
            scope.launch { clearInterruptedAudioPref() }
            return
        }
        // Persist the marker + metadata so the offer can be restored even after a process death.
        scope.launch {
            prefs.dictate.interruptedAudioSeconds.set(keptSeconds)
            prefs.dictate.interruptedAudioLive.set(wasLive)
            prefs.dictate.interruptedAudioPending.set(true)
        }
    }

    /**
     * On keyboard open, restores the "recording interrupted — send it?" offer if an interrupted audio
     * file is waiting. Returns true when the offer is now shown, so the caller can skip instant-recording.
     * No-op unless idle. A stale marker without a usable file is cleared.
     */
    fun maybeOfferInterruptedRecording(context: Context): Boolean {
        if (_state.value !is UiState.Idle) return false
        if (!prefs.dictate.interruptedAudioPending.get()) return false
        val file = interruptedAudioFile(context)
        if (!file.exists() || file.length() == 0L) {
            scope.launch { clearInterruptedAudioPref() }
            return false
        }
        val seconds = prefs.dictate.interruptedAudioSeconds.get()
        retained = RetainedAudio(file, RetainReason.INTERRUPTED, prefs.dictate.interruptedAudioLive.get(), seconds)
        _state.value = UiState.Interrupted(seconds)
        return true
    }

    /** Clears the persisted interrupted-audio marker (best-effort; the file itself is handled separately). */
    private suspend fun clearInterruptedAudioPref() {
        if (prefs.dictate.interruptedAudioPending.get()) {
            prefs.dictate.interruptedAudioPending.set(false)
        }
    }

    // --- Re-insert last dictation (issue #111) --------------------------------------------------

    /**
     * Persists [text] as the last successful dictation so the "Re-insert last dictation" Smartbar action
     * can recover it after the field is cleared (rotation, context switch, host app refreshing its
     * state). No-op when the feature is off or the text is blank. Held until the next successful
     * dictation overwrites it; stored to a pref so it survives the IME process being killed.
     *
     * Not for a password or incognito field, for the history's reason (#383): the pref is a file on disk,
     * and it goes into the platform backup with the rest of the settings.
     */
    private suspend fun rememberLastDictation(appContext: Context, text: String) {
        if (!prefs.dictate.rememberLastDictation.get() || text.isBlank()) return
        if (isSensitiveDictationField(appContext)) return
        prefs.dictate.lastDictation.set(text)
    }

    /**
     * The field's selection, which the write that follows takes the place of. Asked of the field and not
     * taken from what a prompt was sent: the user may have selected something else while it was running.
     */
    private suspend fun selectionToReplace(sink: DictationSink): String =
        if (outputTarget == OutputTarget.OVERLAY) {
            withContext(Dispatchers.IO) { sink.selectedText() }
        } else {
            sink.selectedText()
        }

    /**
     * Keeps [forms] and [replaced] for the floating button's undo, see [LastInsertion]. Nothing is kept of a
     * sensitive field, nor when it is not [wanted]; the insertion before it goes either way, as an undo of
     * that one would now take out the wrong text.
     */
    private suspend fun rememberInsertion(
        appContext: Context,
        forms: List<String>,
        replaced: String,
        wanted: Boolean = true,
    ) {
        _lastInsertion.value =
            if (wanted && forms.first().isNotBlank() && !isSensitiveDictationField(appContext)) {
                LastInsertion(forms, replaced)
            } else {
                null
            }
    }

    /** Whether the history feature is enabled — gates the history Smartbar button's enabled state (#140). */
    fun isHistoryEnabled(): Boolean = prefs.dictate.historyEnabled.get()

    /**
     * Re-inserts the last successful dictation into the focused field (issue #111). The cached text is
     * committed verbatim (no auto-formatting/auto-enter, which already ran on the original) and is kept,
     * so it can be re-inserted repeatedly until the next dictation replaces it. No-op while a
     * recording/transcription/rewording is in flight, or when there is nothing cached.
     */
    fun reinsertLastDictation(context: Context) {
        if (_state.value is UiState.Recording || _state.value is UiState.Transcribing ||
            _state.value is UiState.Rewording
        ) return
        if (!prefs.dictate.rememberLastDictation.get()) return
        val text = prefs.dictate.lastDictation.get()
        if (text.isEmpty()) return
        claimKeyboardOutput()
        sink(context).commitText(text)
        clearError()
    }

    /**
     * Undo for the floating button: takes the last dictation (issue #133) or the last prompt's answer (#482)
     * back out of the focused field and puts what it replaced in its place. The keyboard needs none of this,
     * its Undo key asks the app itself.
     *
     * No-op while a recording/transcription/rewording is in flight, or when nothing is kept. Returns true
     * when the field was put back; it is then forgotten, so a second tap can't delete unrelated text.
     */
    suspend fun undoLastInsertion(): Boolean {
        if (_state.value is UiState.Recording || _state.value is UiState.Transcribing ||
            _state.value is UiState.Rewording
        ) return false
        val insertion = _lastInsertion.value ?: return false
        if (!withContext(Dispatchers.IO) { DictateAccessibilityService.takeBack(insertion) }) return false
        _lastInsertion.value = null
        clearError()
        return true
    }

    // --- Transcription history (issue #140) -----------------------------------------------------

    /**
     * Logs a finished dictation to the history store, honoring the opt-in and the privacy gate. Called
     * from [finalizeAndCommit] with the final committed text and the threaded [capture] metadata. A replay
     * with a known entry id overwrites that entry's text in place; otherwise a new row is inserted (and the
     * WAV copied in when audio retention is on). No-op when history is off, the field is sensitive, or
     * there is no capture context (e.g. a plain re-insert).
     */
    private suspend fun recordHistory(
        appContext: Context,
        text: String,
        originalText: String,
        recordedSeconds: Long,
        capture: HistoryCapture?,
        reworded: Boolean,
    ) {
        if (capture == null) return
        // The placeholder row written when the audio was sent (#358) already carries the decision to log
        // this dictation: it passed the gates below at that moment. Finish it instead of asking again —
        // and drop it when the provider answered with nothing at all, since a recording that had no words
        // in it is not a failure and logs nothing today.
        capture.pendingHistoryId?.let { id ->
            if (text.isBlank()) {
                DictateHistoryStore.deleteById(appContext, id)
            } else {
                DictateHistoryStore.completePending(
                    context = appContext,
                    id = id,
                    text = text,
                    originalText = originalText,
                    keepAudio = prefs.dictate.historyAudioRetention.get(),
                    engine = capture.engine,
                )
            }
            return
        }
        if (text.isBlank()) return
        if (!prefs.dictate.historyEnabled.get()) return
        if (isSensitiveDictationField(appContext)) return
        capture.replayHistoryId?.let { id ->
            DictateHistoryStore.updateText(appContext, id, text, originalText, capture.engine)
            return
        }
        DictateHistoryStore.record(
            context = appContext,
            prefs = prefs,
            text = text,
            originalText = originalText,
            providerId = capture.engine.providerId,
            providerName = capture.engine.providerName,
            model = capture.engine.model,
            language = capture.language,
            durationSecs = recordedSeconds,
            source = capture.source,
            reworded = reworded,
            audioFile = capture.audioFile,
            forceAudio = capture.forceAudio,
        )
    }

    /**
     * Logs a *failed* dictation to the history (issue #140 safety net) so its audio can be recovered and
     * re-transcribed later — the resend chip is transient (it disappears; see issue #114). Only when
     * history + audio retention are on (a failure with no kept audio is not recoverable), and never in a
     * sensitive field. The entry carries a placeholder text and `failed=true`.
     *
     * Also writes the placeholder for a dictation that has only just been *sent* (issue #358) — the same
     * row, because until a transcript exists the two are the same thing to the person looking at the
     * list: a recording with no text and a button to try again. Returns the row's id so the success path
     * can finish it instead of inserting a second one.
     */
    private suspend fun recordFailedHistory(
        appContext: Context,
        audioFile: File,
        providerId: String,
        providerName: String,
        model: String,
        language: String,
        recordedSeconds: Long,
        source: String,
        // [isSensitiveDictationField], asked by the caller: the request asks it once for everything it
        // decides, and for the floating button every ask is a round trip to another app.
        sensitive: Boolean,
    ): Long? {
        // Gated only on the master history switch: a failed dictation has no text, so its audio is the ONLY
        // recovery path — we keep it even when "keep audio" (which governs successful dictations) is off.
        if (!prefs.dictate.historyEnabled.get()) return null
        if (sensitive) return null
        if (!audioFile.exists() || audioFile.length() == 0L) return null
        return DictateHistoryStore.record(
            context = appContext,
            prefs = prefs,
            text = appContext.getString(R.string.dictate__history_failed),
            providerId = providerId,
            providerName = providerName,
            model = model,
            language = language,
            durationSecs = recordedSeconds,
            source = source,
            reworded = false,
            audioFile = audioFile,
            failed = true,
            forceAudio = true,
        )
    }

    /** Exports a history entry's retained audio to Downloads/Dictate (issue #140), toasting the result. */
    fun exportHistoryAudio(context: Context, entry: DictateHistoryEntry) {
        val path = entry.audioPath ?: return
        val src = File(path)
        if (!src.exists() || src.length() == 0L) return
        val appContext = context.applicationContext
        scope.launch {
            val savedName = withContext(Dispatchers.IO) { exportAudioToDownloads(appContext, src) }
            val message = if (savedName != null) {
                appContext.getString(R.string.dictate__audio_saved, savedName)
            } else {
                appContext.getString(R.string.dictate__audio_save_failed)
            }
            Toast.makeText(appContext, message, Toast.LENGTH_LONG).show()
        }
    }

    /**
     * True when the dictation is going into a password field or an incognito one, so it must not be
     * logged or kept for re-insert.
     *
     * Every path is asked, because the privacy policy promises it of every path (#383). Until then only
     * the keyboard was; the floating button was assumed to have no signal, though the accessibility node
     * says `isPassword`. The voice IME passes its field's answer in [startRecognition]. An app asking
     * Android's speech recognition says nothing about what the words are for, so that request is logged.
     */
    private suspend fun isSensitiveDictationField(context: Context): Boolean = when (outputTarget) {
        OutputTarget.IME -> runCatching {
            val state = context.keyboardManager().value.activeState
            state.isIncognitoMode || state.keyVariation == KeyVariation.PASSWORD
        }.getOrDefault(false)
        // Off the main thread like every other accessibility round trip (see [writeToSink]).
        OutputTarget.OVERLAY -> withContext(Dispatchers.IO) {
            runCatching { DictateAccessibilityService.focusedFieldIsPassword() }.getOrDefault(false)
        }
        OutputTarget.RECOGNITION_SERVICE -> recognitionFieldSensitive
    }

    /**
     * Commits a stored history entry's text into the focused field (issue #140), verbatim like
     * [reinsertLastDictation] — no auto-formatting/auto-enter (those already ran). Used by the in-keyboard
     * history panel's per-row insert. No-op while a recording/transcription/rewording is in flight.
     */
    fun insertHistoryText(context: Context, text: String) {
        if (_state.value is UiState.Recording || _state.value is UiState.Transcribing ||
            _state.value is UiState.Rewording
        ) return
        if (text.isEmpty()) return
        claimKeyboardOutput()
        sink(context).commitText(text)
        clearError()
    }

    /**
     * Re-transcribes a stored entry's retained audio (issue #140) and commits the fresh result into the
     * field, then overwrites the entry's text in place. The history-owned file is copied to a cache temp
     * first so the shared transcribe path's finally-delete can't remove it. Marked as a replay so stats
     * aren't double-counted. No-op when the entry has no retained audio or a dictation is in flight.
     *
     * The temp copy keeps the stored extension (#322). It used to be `.wav` unconditionally, which for
     * an imported voice note renamed Ogg bytes into a WAV and told the provider so.
     */
    fun retranscribeHistoryEntry(context: Context, entry: DictateHistoryEntry) {
        if (_state.value is UiState.Recording || _state.value is UiState.Transcribing ||
            _state.value is UiState.Rewording
        ) return
        val path = entry.audioPath ?: return
        val src = File(path)
        if (!src.exists() || src.length() == 0L) return
        val temp = File(context.cacheDir, "dictate_history_replay.${src.extension.ifEmpty { "wav" }}")
        runCatching { src.copyTo(temp, overwrite = true) }.getOrElse { return }
        claimKeyboardOutput()
        clearError()
        // A failed entry's first successful re-transcribe SHOULD count stats (it was never counted); an
        // already-successful entry's re-transcribe must not double-count → isReplay only when not failed.
        transcribe(
            context, temp, entry.durationSecs, gate = false,
            isReplay = !entry.failed, source = entry.source, replayHistoryId = entry.id,
        )
    }

    // --- Rate / Donate nudges (roadmap 9.7/9.8) -------------------------------------------------

    /**
     * Shows a one-time rate or donate nudge in the Smartbar once the user has accumulated enough
     * transcribed audio, mirroring the legacy app: rate after [RATE_THRESHOLD_SECONDS], donate after
     * [DONATE_THRESHOLD_SECONDS]. Each is shown until acted on (a flag is then set); accepting or
     * declining donate also marks rate as done, so a donor is never asked to rate. No-op unless idle.
     * Called when the keyboard appears so it never interrupts an in-flight recording/transcription.
     */
    fun maybePromptForReview(context: Context) {
        if (_state.value !is UiState.Idle) return
        // Credit running out and a model being switched off come first: they are the nudges about the app
        // about to stop working, and asking someone to rate Dictate minutes before that is poor timing.
        if (maybeWarnLowCredit(context)) return
        if (maybeWarnRetiringModel(context)) return
        // Before rate/donate: those stay until answered, so somebody who never answers them would never
        // get to see this one.
        if (maybePromptSayova()) return
        val total = prefs.dictate.totalAudioSeconds.get()
        val kind = when {
            total > DONATE_THRESHOLD_SECONDS && !prefs.dictate.hasDonated.get() -> PromoKind.DONATE
            total > RATE_THRESHOLD_SECONDS && total <= DONATE_THRESHOLD_SECONDS && !prefs.dictate.hasRated.get() -> PromoKind.RATE
            else -> return
        }
        _state.value = UiState.Promo(kind)
    }

    /** How long the SayOVA nudge waits after the keyboard open that scheduled it. */
    private const val SAYOVA_NUDGE_DELAY_MS = 3 * 24 * 60 * 60 * 1000L

    /**
     * Points everybody once at SayOVA, the developer's voice assistant for Wear OS watches, and returns true
     * if it did. Not on the day of the update: the first keyboard open that reaches this point — the update
     * notice comes first and holds the Smartbar until answered — only schedules it [SAYOVA_NUDGE_DELAY_MS]
     * later, so the days are counted from that answer, not from the install.
     * Tapping it opens the "More apps" page under About rather than the store, so nobody lands in Play
     * without having read what the app is and that it needs a watch.
     */
    private fun maybePromptSayova(): Boolean {
        if (prefs.dictate.sayovaNudgeDone.get()) return false
        val now = System.currentTimeMillis()
        val dueAt = prefs.dictate.sayovaNudgeDueAt.get()
        if (dueAt == 0L) {
            scope.launch { prefs.dictate.sayovaNudgeDueAt.set(now + SAYOVA_NUDGE_DELAY_MS) }
            return false
        }
        if (now < dueAt) return false
        _state.value = UiState.Promo(PromoKind.SAYOVA)
        return true
    }

    /** The [dev.patrickgold.florisboard.dictate.provider.Retirement.key] of the switch-off notice on show. */
    private var shownRetirementKey: String? = null

    /**
     * Tells whoever has chosen a model its provider is switching off, once per model and date, and returns
     * true if it did (#503). Without it the first sign is a failed dictation on the day, which reads as a
     * broken app: #449's reporter still had a model picked under 5.x that Google had closed long before.
     *
     * Only models the user chose count, and only where they are used: the transcription accounts of the
     * languages in use, their streaming models while real-time is on, the rewording account and the
     * transcription fallback. An empty field follows the preset, and the presets never default to a retiring
     * model (ModelCatalogTest). The notice keeps showing after the date for someone who has not answered it,
     * since by then it explains the failures.
     */
    private fun maybeWarnRetiringModel(context: Context): Boolean {
        val accounts = prefs.dictate.providerAccounts.get()
        val transcribing = transcriptionAccountsInUse(context)
        val rewording = rewordingAccount()
        val fallback = transcribing.firstNotNullOfOrNull { fallbackIdFor(context, it) }
            ?.takeIf { it != ProviderRegistry.LOCAL.id }
            ?.let { accounts.getOrEmpty(it) }
        fun chosen(account: ProviderAccount, model: String) = presetFor(account).id to model
        val inUse = buildList {
            transcribing.forEach { account ->
                add(chosen(account, account.transcriptionModel))
                if (prefs.dictate.realtimeTranscription.get()) add(chosen(account, account.realtimeModel))
            }
            add(chosen(rewording, rewording.chatModel))
            fallback?.let { add(chosen(it, it.transcriptionModel)) }
        }
        val told = prefs.dictate.retiringModelsTold.get().split(',').filter { it.isNotBlank() }.toSet()
        val (providerId, retirement) = ModelCatalog.nextToTell(inUse, told) ?: return false
        val provider = ProviderRegistry.byId(providerId)?.displayName ?: providerId
        val model = inUse.first { (id, chosenModel) ->
            id == providerId && ModelCatalog.retirement(id, chosenModel) == retirement
        }.second.trim()
        shownRetirementKey = retirement.key(providerId)
        _state.value = UiState.Promo(
            PromoKind.RETIRING_MODEL,
            message = ModelRetirementText.short(context, provider, model, retirement),
        )
        return true
    }

    /** Below this much Dictate Cloud credit the Smartbar says so, once per depletion. */
    private const val LOW_CREDIT_MINUTES = 10

    /** How often the balance may be re-fetched in the background. */
    private const val BALANCE_REFRESH_INTERVAL_MS = 15 * 60 * 1000L

    private var lastBalanceRefreshAt = 0L

    /**
     * Warns that Dictate Cloud credit is nearly gone, and returns true if it did.
     *
     * The balance is read from the cached copy rather than fetched here, because this runs on every
     * keyboard open and a network round trip on that path would be felt. A throttled refresh is
     * kicked off alongside instead, so the cache is at most [BALANCE_REFRESH_INTERVAL_MS] stale — the
     * warning may therefore arrive one keyboard open late, which is a fair price for not making the
     * keyboard wait on the network. Running out entirely is caught anyway, by the 402 that follows.
     */
    private fun maybeWarnLowCredit(context: Context): Boolean {
        val account = transcriptionAccountsInUse(context).firstOrNull { it.providerId == ProviderRegistry.CLOUD.id }
            ?: return false
        if (!account.hasWallet) return false

        val now = SystemClock.elapsedRealtime()
        if (now - lastBalanceRefreshAt > BALANCE_REFRESH_INTERVAL_MS) {
            lastBalanceRefreshAt = now
            scope.launch { DictateCloud.refreshBalance() }
        }

        if (prefs.dictate.cloudLowCreditNudged.get()) return false
        // -1 means never fetched; saying "0 minutes left" then would be a lie about a full wallet.
        val minutesLeft = account.balanceSeconds.takeIf { it >= 0 }?.div(60) ?: return false
        if (minutesLeft > LOW_CREDIT_MINUTES) return false

        scope.launch { prefs.dictate.cloudLowCreditNudged.set(true) }
        _state.value = UiState.Promo(PromoKind.LOW_CREDIT)
        return true
    }

    /**
     * If a saved-time / dictation-count milestone is pending (issue #142), shows it as a one-time Smartbar
     * celebration and returns true (consuming the pending marker). Returns false — leaving anything pending
     * intact — when idle-state is not held or nothing is pending / celebrations are off.
     */
    private suspend fun showMilestoneNudge(context: Context): Boolean {
        if (_state.value !is UiState.Idle) return false
        val milestone = DictateStats.consumePendingMilestone(prefs) ?: return false
        _state.value = UiState.Promo(PromoKind.MILESTONE, message = milestoneMessage(context, milestone))
        return true
    }

    /** Short, single-line celebration text for the milestone nudge (kept compact for the Smartbar). */
    private fun milestoneMessage(context: Context, milestone: DictateStats.Milestone): String = when (milestone.kind) {
        DictateStats.Milestone.Kind.TIME_MINUTES ->
            context.getString(R.string.dictate__promo_milestone_time, "${milestone.value / 60}h")
        DictateStats.Milestone.Kind.DICTATIONS ->
            context.getString(R.string.dictate__promo_milestone_count, NumberFormat.getIntegerInstance().format(milestone.value))
    }

    /**
     * Shows a one-time "Dictate was updated" nudge in the Smartbar right after an app update, so users
     * who rarely open the settings still learn about new versions and can jump straight to the changelog.
     * Tapping it opens the app, where the "What's new" dialog appears (it shares the same
     * [AppVersionUtils.shouldShowChangelog] gate). A dedicated per-version flag
     * ([dev.patrickgold.florisboard.app.AppPrefs.Dictate.changelogNudgeVersion]) keeps the keyboard nudge
     * from reappearing without suppressing the in-app dialog, and vice versa. No-op unless idle.
     */
    fun maybePromptChangelog(context: Context) {
        if (_state.value !is UiState.Idle) return
        if (!DEBUG_FORCE_CHANGELOG_NUDGE) {
            if (!AppVersionUtils.shouldShowChangelog(context, prefs)) return
            if (prefs.dictate.changelogNudgeVersion.get() == BuildConfig.VERSION_NAME) return
        }
        _state.value = UiState.Promo(PromoKind.CHANGELOG)
    }

    /**
     * Acts on the active promo and marks it done: RATE/DONATE open the Play Store / PayPal page,
     * CHANGELOG opens the app (which then shows the "What's new" dialog), SAYOVA the "More apps" page
     * under About. No-op otherwise.
     */
    fun acceptPromo(context: Context) {
        val kind = (_state.value as? UiState.Promo)?.kind ?: return
        runCatching {
            val intent = when (kind) {
                PromoKind.RATE -> Intent(Intent.ACTION_VIEW,
                    Uri.parse("https://play.google.com/store/apps/details?id=net.devemperor.dictate"))
                PromoKind.DONATE -> Intent(Intent.ACTION_VIEW, Uri.parse("https://paypal.me/DevEmperor"))
                PromoKind.CHANGELOG -> Intent(context, FlorisAppActivity::class.java)
                PromoKind.MILESTONE -> Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("ui://florisboard/settings/dictate/stats"),
                    context,
                    FlorisAppActivity::class.java,
                ).addCategory(Intent.CATEGORY_BROWSABLE)
                PromoKind.LOW_CREDIT -> Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("ui://florisboard/settings/dictate/cloud"),
                    context,
                    FlorisAppActivity::class.java,
                ).addCategory(Intent.CATEGORY_BROWSABLE)
                PromoKind.SAYOVA -> Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("ui://florisboard/settings/about/more-apps"),
                    context,
                    FlorisAppActivity::class.java,
                ).addCategory(Intent.CATEGORY_BROWSABLE)
                // The providers list rather than a model being swapped in: the replacement may cost
                // something else, and the dialog names it under the field where the choice is made.
                PromoKind.RETIRING_MODEL -> Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("ui://florisboard/settings/dictate/providers"),
                    context,
                    FlorisAppActivity::class.java,
                ).addCategory(Intent.CATEGORY_BROWSABLE)
            }
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        markPromoDone(kind)
        _state.value = UiState.Idle
    }

    /** Dismisses the active promo without opening anything, but still marks it done. No-op otherwise. */
    fun declinePromo() {
        val kind = (_state.value as? UiState.Promo)?.kind ?: return
        markPromoDone(kind)
        _state.value = UiState.Idle
    }

    /** Persists the "handled" flags: declining/accepting donate also marks rate as done. */
    private fun markPromoDone(kind: PromoKind) {
        scope.launch {
            when (kind) {
                PromoKind.RATE -> prefs.dictate.hasRated.set(true)
                PromoKind.DONATE -> {
                    prefs.dictate.hasDonated.set(true)
                    prefs.dictate.hasRated.set(true)
                }
                // Remember this version so the keyboard nudge shows only once per update. The in-app
                // dialog stays governed by versionLastChangelog, so tapping/dismissing here never hides it.
                PromoKind.CHANGELOG -> prefs.dictate.changelogNudgeVersion.set(BuildConfig.VERSION_NAME)
                // The milestone was already consumed when shown; nothing further to persist.
                PromoKind.MILESTONE -> Unit
                // The flag was already set when shown, so the nudge cannot come back on the next
                // keyboard open whether it was acted on or waved away. A purchase clears it again.
                PromoKind.LOW_CREDIT -> Unit
                PromoKind.SAYOVA -> prefs.dictate.sayovaNudgeDone.set(true)
                PromoKind.RETIRING_MODEL -> shownRetirementKey?.let { key ->
                    val told = prefs.dictate.retiringModelsTold.get().split(',').filter { it.isNotBlank() }
                    prefs.dictate.retiringModelsTold.set((told + key).distinct().joinToString(","))
                }
            }
        }
    }

    /**
     * Adds [seconds] to the cumulative audio counter that gates the nudges. Suspends until the new value
     * is written to the in-memory cache, so a [maybePromptForReview] called right after sees the update.
     */
    private suspend fun creditAudioSeconds(seconds: Long) {
        prefs.dictate.totalAudioSeconds.set(prefs.dictate.totalAudioSeconds.get() + seconds)
    }

    // --- Rewording / GPT engine (roadmap section 4) ---------------------------------------------

    /**
     * Applies a rewording [prompt] and commits the result. Used by the prompt chips (Phase 3):
     *  - a `[snippet]` prompt (text wrapped in brackets) is inserted literally, no API call;
     *  - a `requiresSelection` prompt operates on [selectionOverride] (or the current selection) and
     *    replaces it with the reworded result;
     *  - a free prompt generates from the instruction alone and inserts at the cursor.
     * No-op unless nothing is in flight: idle, recovering from a transient error, or holding a nudge.
     */
    fun applyPrompt(
        context: Context,
        prompt: PromptModel,
        selectionOverride: String? = null,
        target: OutputTarget? = null,
    ) {
        // A nudge is a notice, not work: it must not swallow an action the user asked for. Left over from
        // #339, where a rate/donate chip parked the state machine and the floating button's long-press
        // menu quietly did nothing. Interrupted stays out — an offer of kept audio hangs on it.
        if (_state.value !is UiState.Idle && _state.value !is UiState.Error &&
            _state.value !is UiState.Promo
        ) {
            return
        }
        // Tapping a prompt is the other moment a rewording is certain (#189). The head start is only the
        // selection read and the request build, but if the server was asleep it means the retry lands on a
        // machine that is already coming up instead of one that has not been told yet.
        warmUpRewordingServer()
        // The floating overlay passes OVERLAY so the result is injected into the focused field via the
        // accessibility sink rather than the keyboard's editor. Every other caller is a keyboard surface
        // (the Smartbar strip, the always-on row, the prompt panel) and says so, rather than inheriting
        // whichever surface dictated last — see [claimKeyboardOutput].
        if (target != null) outputTarget = target else claimKeyboardOutput()
        val appContext = context.applicationContext
        val sink = sink(appContext)
        val raw = prompt.prompt.orEmpty()

        // Snippet shortcut: text wrapped in [...] is inserted literally (no network call).
        val snippet = prompt.snippetBody()
        if (snippet != null) {
            // A refused write here used to end in a green check as well (issue #277). Launched rather
            // than called: for the overlay the write goes off the main thread (see [writeToSink]).
            scope.launch {
                val replaced = selectionToReplace(sink)
                val committed = writeToSink(sink, snippet)
                if (!reportOverlayInsertFailure(appContext, committed, snippet)) {
                    rememberInsertion(appContext, listOf(snippet), replaced)
                }
            }
            return
        }

        var wholeField = false
        val input: String? = when {
            selectionOverride != null -> selectionOverride
            !prompt.requiresSelection -> null
            else -> {
                val selected = sink.selectedText()
                if (selected.isNotEmpty()) {
                    selected
                } else {
                    // Nothing selected: the prompt works on the whole field, which is selected (so the
                    // user sees what gets reworded) and read in the job below, once the request may go.
                    // The read waits for the app (issue #473), and selecting before the check below left
                    // a refused prompt's whole text selected under its error, for the next key to replace.
                    if (sink.fullText().isBlank()) return // empty field – nothing to operate on
                    wholeField = true
                    null
                }
            }
        }

        // Asked of what the provider needs, not of whether a key is stored: a keyless Ollama server or a
        // server of the user's own used to be refused here with "No API key set".
        when (currentRewordingBlocker()) {
            null -> Unit
            RewordingBlocker.NO_KEY -> {
                val notice = rewordingNotSetUp(appContext)
                // The floating button has no bar to offer the page on, only a toast, so it opens it outright.
                if (outputTarget == OutputTarget.OVERLAY && notice.action == ErrorAction.SET_UP_REWORDING) {
                    openRewordingSetup(appContext)
                } else {
                    _state.value = notice
                }
                return
            }
            RewordingBlocker.NO_MODEL -> {
                _state.value = UiState.Error(
                    message = noRewordingModelMessage(appContext),
                    kind = DictateApiException.Kind.UNKNOWN,
                    action = ErrorAction.OPEN_SETTINGS,
                )
                return
            }
        }

        _state.value = UiState.Rewording(prompt.name ?: appContext.getString(R.string.dictate__status_rewording))
        // Store the job so the stop button can abort this reword mid-generation (issue #192). Started on the
        // spot, so a whole field is selected while the finger is still on the chip, as it always was, and
        // not only once the keyboard has redrawn itself for the new state (issue #473).
        rewordJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                // A field that cannot be read in full is refused rather than reworded in part: the result
                // replaces the whole selection, so a part sent for the whole deleted the rest (issue #473).
                val source = if (wholeField) {
                    sink.selectWholeField() ?: run {
                        _state.value = UiState.Error(
                            message = appContext.getString(R.string.dictate__error_prompt_field_unreadable),
                        )
                        return@launch
                    }
                } else {
                    input
                }
                val text = requestReword(raw, source, prompt.reasoning)
                // commitText replaces the active selection if any, else inserts at the cursor.
                val replaced = selectionToReplace(sink)
                val committed = writeToSink(sink, text)
                // Don't declare success over a write the field refused (issue #277) — the reworded text
                // is the expensive part, and it goes to the clipboard rather than nowhere.
                if (!reportOverlayInsertFailure(appContext, committed, text)) {
                    rememberInsertion(appContext, listOf(text), replaced)
                    _state.value = UiState.Idle
                }
            } catch (e: CancellationException) {
                throw e // stop button pressed: cancelRewording already reset the state, leave the field as-is
            } catch (e: DictateApiException) {
                noteProblem(Stage.REWORDING, e)
                _state.value = apiError(e, appContext, canResend = false, stage = Stage.REWORDING)
            } catch (t: Throwable) {
                noteProblem(Stage.REWORDING, t)
                _state.value = UiState.Error(
                    message = appContext.getString(R.string.dictate__error_rewording_failed),
                    kind = DictateApiException.Kind.UNKNOWN,
                    detail = t.message?.takeIf { it.isNotBlank() },
                )
            } finally {
                rewordJob = null
            }
        }
    }

    /**
     * Starts (or stops) a *live prompt* recording: the spoken transcript is sent to the rewording
     * model as an instruction instead of being inserted verbatim. Toggles like the mic button.
     */
    fun startLivePrompt(context: Context, target: OutputTarget = OutputTarget.IME) {
        when (_state.value) {
            is UiState.Recording -> {
                livePromptArmed = true
                stopAndTranscribe(context)
            }
            is UiState.Transcribing, is UiState.Rewording -> Unit
            else -> {
                // Latch where the reworded result goes — the keyboard editor, or the accessibility-injected
                // field for the floating button's freeform voice command (issue #230). Same as onMicClick.
                outputTarget = target
                livePromptArmed = true
                startRecording(context)
            }
        }
    }

    /**
     * One best-effort step of the rewording chain: if [block] fails, the text so far is kept, so a user
     * never loses their dictation to a rewording that did not work out.
     *
     * The failure itself is remembered rather than dropped (issue #284). Keeping the raw text is right;
     * doing it without a word is what made the report this comes from unreportable — the raw transcript
     * appeared with no hint that the AI pass had been attempted at all, and the reporter read that as
     * "rewording is being skipped entirely". [reportSwallowedRewording] says so once the text has landed.
     *
     * A blank result counts as "did not work out" and keeps the text too (issue #304). **A rewording step
     * must never be able to replace a dictation with nothing**, and this is the one place all three loops
     * — auto-formatting, auto-apply prompts, [applyPendingPrompts] — pass through, so it is the one place
     * the rule belongs. It held before only because the provider client throws on an empty completion:
     * a guard at the far end of the chain, protecting against damage that happens here.
     */
    private suspend fun rewordOrKeep(text: String, block: suspend () -> String): String =
        try {
            block().ifBlank { text }
        } catch (c: CancellationException) {
            throw c // the stop button (issue #192) is not a failure and has nothing to report
        } catch (t: Throwable) {
            if (swallowedRewording == null) swallowedRewording = t
            noteProblem(Stage.REWORDING, t, outcome = "text kept as dictated")
            text
        }

    /**
     * Surfaces a rewording failure that [rewordOrKeep] swallowed, *after* the text was committed — the
     * dictation is safe in the field, so this is a notice and not a failure: themed rather than red, no
     * action, gone by itself after a moment, and carrying the provider's own message for anyone who taps
     * it. Returns whether it took over the state (the caller then skips the idle nudges: a dictation that
     * half-worked is not the moment to ask for a Play rating).
     *
     * Not shown for the system voice input (issue #67): there is no Smartbar in front of that user, and
     * the calling app already has its text.
     */
    private fun reportSwallowedRewording(context: Context): Boolean {
        val failure = swallowedRewording ?: return false
        swallowedRewording = null
        if (outputTarget == OutputTarget.RECOGNITION_SERVICE) return false
        if (failure is RewordingNotSetUpException) {
            _state.value = rewordingNotSetUp(context).copy(neutral = true)
            return true
        }
        _state.value = UiState.Error(
            message = context.getString(R.string.dictate__notice_rewording_failed),
            kind = (failure as? DictateApiException)?.kind,
            action = ErrorAction.NONE,
            detail = listOfNotNull(promptWithoutTextNote(context, failure), failure.message)
                .joinToString("\n\n").takeIf { it.isNotBlank() },
            neutral = true,
        )
        return true
    }

    /**
     * Runs the post-transcription rewording chain on [transcript]: optional auto-formatting, then the
     * user's auto-apply prompts in order. Each step is best-effort – a failing step keeps the text so
     * far so the user never loses their dictation. Returns the text to commit.
     */
    private suspend fun postProcessTranscript(context: Context, transcript: String): String {
        if (!prefs.dictate.rewordingEnabled.get() || transcript.isBlank()) return transcript
        // Punctuation-only transcripts ("...") are not blank but hold nothing to reword, and a model
        // asked to format them answers the *request* instead of the text. See [hasNoWords].
        if (DictatePromptDefaults.hasNoWords(transcript)) return transcript
        // A provider that wants a key and has none, or no model to ask → no request here can run; skip them
        // instead of flashing "Formatting…" and looping through doomed throw/catch calls. Snippets need no
        // request and are still appended.
        val canReword = rewordingCanRun()
        var text = transcript

        // 1) Auto-formatting (spoken cues → Markdown). Low-level prompt, no be-precise suffix.
        if (prefs.dictate.autoFormattingEnabled.get() && !canReword) noteSkippedRewording(context)
        if (canReword && prefs.dictate.autoFormattingEnabled.get()) {
            _state.value = UiState.Rewording(context.getString(R.string.dictate__status_formatting))
            // Hint the model with the readable language name ("German"), or "unknown" for auto-detect.
            val languageName = DictateLanguages.englishNameFor(prefs.dictate.activeInputLanguage.get())
            val formatPrompt = DictatePromptDefaults.buildAutoFormattingPrompt(
                languageName, text, DictatePromptDefaults.userInstructionOf(systemPrompt()),
            )
            val formatted = rewordOrKeep(text) { requestRewordRaw(formatPrompt) }
            // Safety net (#124): on (near-)empty input the model sometimes echoes the formatting prompt
            // itself instead of returning nothing. If the result looks like that prompt, discard it and keep
            // the original text — the master prompt must never land in the field.
            text = if (formatted.isBlank() || DictatePromptDefaults.looksLikeAutoFormattingPrompt(formatted)) {
                text
            } else {
                formatted
            }
        }

        // 2) Auto-apply prompts, in POS order, each on the running text whatever its stored "requires
        // selection" says (see promptRequiresSelection). A snippet is no instruction: it is appended, as one
        // tapped while recording is, with the space two dictations get between them, and the next prompt
        // sees it as part of the text.
        val autoApply = withContext(Dispatchers.IO) {
            promptsDb(context).getAll().filter { it.autoApply }
        }
        for (p in autoApply) {
            val instruction = p.prompt.orEmpty()
            if (instruction.isBlank()) continue
            val snippet = p.snippetBody()
            if (snippet != null) {
                text += context.transcriptSeparatorBefore(text, snippet) + snippet
                continue
            }
            if (!canReword) { noteSkippedRewording(context); continue }
            _state.value = UiState.Rewording(p.name ?: context.getString(R.string.dictate__status_rewording))
            text = rewordOrKeep(text) {
                requestReword(instruction, text, p.reasoning)
            }
        }
        return text
    }

    /**
     * The automatic snippets, appended in order to a transcript the single call (#130) already finished.
     * That call takes the automatic prompts as instructions, and a snippet is none, so it is left out there
     * ([buildChatAudioInstruction]) and added here — what [postProcessTranscript] does on the two-call path.
     */
    private suspend fun appendAutoApplySnippets(context: Context, text: String): String {
        if (!prefs.dictate.rewordingEnabled.get() || text.isBlank()) return text
        val snippets = withContext(Dispatchers.IO) {
            promptsDb(context).getAll().filter { it.autoApply }.mapNotNull { it.snippetBody() }
        }
        return snippets.fold(text) { acc, snippet -> acc + context.transcriptSeparatorBefore(acc, snippet) + snippet }
    }

    /**
     * Applies the prompts the user queued by tapping the always-on prompt row while recording (ROW
     * layout), in tap order, to the finished [text]. Each step is best-effort (a failing prompt keeps
     * the text so far). `[snippet]` prompts are appended as written, behind a space where two dictations
     * would get one ([TranscriptJoin.separatorBefore]); everything else runs through the
     * rewording model (operating on the running text when the prompt requires a selection). Clears the
     * queue (so the highlights disappear) regardless of outcome.
     */
    private suspend fun applyPendingPrompts(context: Context, text: String): String {
        val queued = _pendingPrompts.value
        _pendingPrompts.value = emptyList()
        // Nothing left to rework: the user took the whole live preview over and said nothing after (#421).
        if (queued.isEmpty() || text.isBlank()) return text
        val canReword = rewordingCanRun()
        var result = text
        for (p in queued) {
            val raw = p.prompt.orEmpty()
            if (raw.isBlank()) continue
            // Snippet shortcut: text wrapped in [...] is appended literally (no network call), with the
            // space two dictations get between them.
            val snippet = p.snippetBody()
            if (snippet != null) {
                result += context.transcriptSeparatorBefore(result, snippet) + snippet
                continue
            }
            if (!canReword) { noteSkippedRewording(context, tapped = true); continue }
            _state.value = UiState.Rewording(p.name ?: context.getString(R.string.dictate__status_rewording))
            result = rewordOrKeep(result) {
                requestReword(raw, if (p.requiresSelection) result else null, p.reasoning)
            }
        }
        return result
    }

    /**
     * Wake-on-demand for a self-hosted backend (issue #189).
     *
     * The self-hosting shape this exists for: a small always-on box in front of a GPU machine that sleeps
     * between jobs and is woken by the first packet that reaches it. Waking takes tens of seconds, and
     * since the app only ever spoke to the server when it had something to send, that wait landed on the
     * request the user was already waiting for — or timed out.
     *
     * So the moment a server is *known to be needed*, an empty `/models` goes out: free, side-effect
     * free, and every OpenAI-compatible server answers it. From there the machine has the whole dictation
     * to boot in. It is fire-and-forget by design — a failure is exactly the case this is for, and nothing
     * about it may reach the user or hold up a recording.
     *
     * The switch belongs to each account, and each account is only woken for its own job: the rewording
     * server when a rewording is certain, the transcription server when a recording starts. That keeps
     * the reporter's shape intact — a cloud STT in front of a local GPU leaves the GPU asleep through
     * dictations that end without a rewording, since the cloud account has no switch to turn on — while
     * a self-hosted transcription server that sleeps between jobs (or unloads its model when idle) gets
     * the same head start. One account doing both jobs is woken once.
     */
    private fun warmUpRewordingServer() = warmUp(rewordingAccount(), apiKey = rewordingApiKey())

    /**
     * Loads the on-device model while a recording runs (#449), so the stop finds it in memory instead of
     * starting the load. The model is freed after the idle window ("Unload idle model after", 5 min by
     * default), and reloading Parakeet's 670 MB after the stop is what made the first dictation after a
     * pause slow. Same model and language as [transcribe] will use, so it fills the very cache entry the
     * transcription reads. Only for the batch path: a live on-device session loads its streaming model
     * when it opens, and a cloud account has nothing to load. Fire-and-forget like [warmUp] — a model that
     * fails to load here is loaded, and reported, by the transcription itself.
     */
    private fun preloadLocalModel(appContext: Context) {
        val account = transcriptionAccount(appContext)
        val preset = presetFor(account)
        if (preset.transcriptionApi != TranscriptionApi.LOCAL_ONDEVICE) return
        if (localStreamingModelDir(appContext) != null) return
        val model = transcriptionModelFor(appContext, account, preset)
        if (!LocalModelManager.isInstalled(appContext, model)) return
        val language = prefs.dictate.activeInputLanguage.get().takeIf { it != DictateLanguages.DETECT }
        LocalTranscriptionProvider.setIdleUnloadMillis(prefs.dictate.localModelUnloadMinutes.get() * 60_000L)
        scope.launch {
            val startedAt = SystemClock.elapsedRealtime()
            LocalTranscriptionProvider(LocalTranscriptionProvider.modelDir(appContext, model)).preload(language)
            Log.i(LATENCY_LOG_TAG, "phase=localPreload model=$model ms=${SystemClock.elapsedRealtime() - startedAt}")
        }
    }

    private fun warmUp(account: ProviderAccount, apiKey: String = account.apiKey) {
        if (!account.customWarmUp) return
        val preset = presetFor(account)
        val baseUrl = baseUrlOverrideFor(account)
        val key = baseUrl ?: account.providerId
        val now = SystemClock.elapsedRealtime()
        // Once a minute is plenty: the machine is either coming up already or it is up.
        if (now - (lastWarmUpAtMs[key] ?: 0L) in 0 until WARM_UP_THROTTLE_MS) return
        lastWarmUpAtMs[key] = now
        scope.launch(Dispatchers.IO) {
            runCatching {
                // Deliberately not on the user's request timeout (#337): this request exists to make
                // noise on the network, and nobody is waiting for its answer. A raised limit would only
                // keep a pointless call alive for longer.
                OpenAiCompatibleClient.from(
                    preset, apiKey,
                    baseUrlOverride = baseUrl,
                    proxy = prefs.dictate.dictateProxyConfig(),
                    trustUserCerts = account.trustUserCerts,
                    clientCertAlias = account.clientCertAlias,
                ).listModels()
            }
        }
    }

    /**
     * Whether this dictation is bound to end in a rewording, which is what makes waking the server at the
     * start of the recording worthwhile rather than presumptuous: auto-formatting or an auto-apply prompt
     * means the chain runs on its own once the transcript lands. An automatic snippet does not count: it is
     * appended without a request. Read from the cached prompt list, so this costs nothing on the recording
     * path.
     */
    private fun rewordingWillFollow(): Boolean =
        prefs.dictate.rewordingEnabled.get() &&
            (prefs.dictate.autoFormattingEnabled.get() || _prompts.value.any { it.autoApply && it.snippetBody() == null })

    /**
     * High-level rewording call: the user message is `instruction [+ system prompt] [+ input]`, in the
     * legacy app's order, with the input framed as the user's text
     * ([DictatePromptDefaults.buildRewordingRequest]) — unframed, a dictated question got answered and a
     * dictated request carried out (#469). Returns the trimmed model output.
     *
     * [live] says the instruction was spoken. It only matters when the model answers with nothing because it
     * got no text ([PromptWithoutText]).
     */
    private suspend fun requestReword(
        instruction: String,
        input: String?,
        reasoning: PromptReasoning = PromptReasoning.ACCOUNT,
        live: Boolean = false,
    ): String {
        val content = DictatePromptDefaults.buildRewordingRequest(instruction, systemPrompt(), input)
        val output = try {
            requestRewordRaw(content, reasoning)
        } catch (e: DictateApiException) {
            throw if (e.isEmptyAnswer && input.isNullOrBlank()) PromptWithoutText(live, e) else e
        }
        return DictatePromptDefaults.stripTextTags(output)
    }

    /**
     * A prompt went out without a text, and the model answered with nothing. That is the right answer to
     * "Translate to English" with nothing to translate, and "reasoning only and no text" was the wrong thing to
     * say about it: the user who reported it had tried two providers, four models and every reasoning setting
     * (e-mail, 2026-12-27), while the one switch that mattered was the prompt's own.
     *
     * Told apart by the answer and not refused beforehand, because a prompt without a text is a normal request:
     * "write a quote" and most live prompts need none, and the app cannot know which kind an instruction is.
     */
    private class PromptWithoutText(val live: Boolean, answer: DictateApiException) :
        DictateApiException(answer.kind, answer.message, answer, isEmptyAnswer = true)

    /** What to do about a [PromptWithoutText], for the error details; null for every other failure. */
    private fun promptWithoutTextNote(context: Context, failure: Throwable): String? = when {
        failure !is PromptWithoutText -> null
        failure.live -> context.getString(R.string.dictate__error_live_prompt_without_text_detail)
        else -> context.getString(
            R.string.dictate__error_prompt_without_text_detail,
            context.getString(R.string.dictate__prompt_requires_selection_title),
        )
    }

    /**
     * Low-level rewording call: sends [userContent] verbatim as a single user message. [reasoning] is the
     * prompt's level (#155); ACCOUNT is the rewording account's own setting.
     */
    private suspend fun requestRewordRaw(
        userContent: String,
        reasoning: PromptReasoning = PromptReasoning.ACCOUNT,
    ): String {
        val account = rewordingAccount()
        val apiKey = rewordingApiKey()
        val preset = presetFor(account)
        when (rewordingBlocker(account, preset, apiKey)) {
            RewordingBlocker.NO_KEY ->
                throw DictateApiException(DictateApiException.Kind.INVALID_API_KEY, "No API key set")
            // Every caller asks [currentRewordingBlocker] first and says it in the user's language; this
            // is the backstop, worded like the key one above.
            RewordingBlocker.NO_MODEL ->
                throw DictateApiException(DictateApiException.Kind.UNKNOWN, "No rewording model set")
            null -> Unit
        }
        val model = chatModelFor(account, preset)
        val client = OpenAiCompatibleClient.from(
            preset, apiKey,
            baseUrlOverride = baseUrlOverrideFor(account),
            proxy = prefs.dictate.dictateProxyConfig(),
            trustUserCerts = account.trustUserCerts,
            clientCertAlias = account.clientCertAlias,
            timeoutSeconds = prefs.dictate.requestTimeout.get().toLong(),
        )
        // Reasoning (#141): the account's own setting, unless the prompt asks for a level of its own (#155).
        val reasoningWire = rewordingReasoningWire(account, preset, model, reasoning)
        val result = client.complete(
            ChatRequest.ofUser(model, userContent, reasoningEffort = reasoningWire),
        ).text.trim()
        // Lifetime statistics (issue #142): every rewording/prompt pass funnels through here.
        DictateStats.recordRewording(prefs)
        return result
    }

    /**
     * The spoken command word (#139), or "" when the feature is off. Tied to the rewording master
     * switch: recognising the word would otherwise arm a live prompt that has nothing to run it.
     */
    private fun commandTrigger(): String =
        if (!prefs.dictate.rewordingEnabled.get()) "" else prefs.dictate.commandTriggerWord.get().trim()

    private fun systemPrompt(): String = when (prefs.dictate.systemPromptSelection.get()) {
        DictatePromptDefaults.SELECTION_PREDEFINED -> DictatePromptDefaults.REWORDING_BE_PRECISE
        DictatePromptDefaults.SELECTION_CUSTOM -> prefs.dictate.systemPromptCustom.get()
        else -> ""
    }


    /**
     * The instruction sent alongside the audio in the single-call multimodal path (issue #130). Folds
     * everything the two-call flow would otherwise do into one prompt: the spoken language (readable
     * name), the style/punctuation prompt + custom words, and — when rewording is enabled — the
     * auto-formatting rules and the user's auto-apply prompts. The client prepends a "transcribe, return
     * only the text" preamble.
     */
    private suspend fun buildChatAudioInstruction(context: Context, langCode: String): String {
        val parts = mutableListOf<String>()
        if (langCode != DictateLanguages.DETECT) {
            // Source-language hint only (not an output directive) so it never fights a "translate to X"
            // rewording prompt — the weaker models otherwise just echo the spoken language.
            DictateLanguages.englishNameFor(langCode)?.takeIf { it.isNotBlank() }
                ?.let { parts.add("The audio is spoken in $it.") }
        }
        // Everything from here on is an *instruction*, and the wrapper this ends up inside tells the
        // model they "may change the wording or even the language".
        val instructionsFrom = parts.size
        transcriptionStylePrompt(prefs, langCode)?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
        // Formatting/rewording is folded in only when the user has rewording enabled (mirrors
        // postProcessTranscript's gating), so single-call output matches the two-call output.
        if (prefs.dictate.rewordingEnabled.get()) {
            if (prefs.dictate.autoFormattingEnabled.get()) {
                parts.add(DictatePromptDefaults.AUTO_FORMATTING_PROMPT)
            }
            // Snippets stay out: they are no instruction, and [appendAutoApplySnippets] adds them to the
            // finished text afterwards.
            val autoApply = withContext(Dispatchers.IO) {
                promptsDb(context).getAll().filter { it.autoApply && it.snippetBody() == null }
            }
            autoApply.forEach { p -> p.prompt?.takeIf { it.isNotBlank() }?.let { parts.add(it) } }
            // The user's own rewording instruction goes wherever the two-call path would have sent a rewording
            // request (#497), so only with something folded in above.
            if (prefs.dictate.autoFormattingEnabled.get() || autoApply.isNotEmpty()) {
                DictatePromptDefaults.userInstructionOf(systemPrompt())?.let { parts.add(it) }
            }
        }
        // The same anchor the two-call path gets from REWORDING_BE_PRECISE (issue #268). The prompts
        // folded in above are seeded in the device's locale, so on a Ukrainian phone a "fix my grammar"
        // instruction is a Ukrainian sentence — and without this line the model answers in the language
        // it was addressed in rather than the one that was spoken.
        //
        // Anchored for *any* folded instruction, not just auto-apply prompts (issue #275): the style
        // prompt is one too, and given a wrapper that invites changing the language, an example sentence
        // is enough to pull the output towards its own. It does not fight an explicit "translate to X" —
        // the anchor defers to one that asks.
        if (parts.size > instructionsFrom) parts.add(DictatePromptDefaults.KEEP_SPOKEN_LANGUAGE)
        return parts.joinToString("\n\n")
    }

    /** Stored credentials (keyring) of the provider that transcribes [language], the active one if not named. */
    private fun transcriptionAccount(
        context: Context,
        language: String = prefs.dictate.activeInputLanguage.get(),
    ): ProviderAccount = ActiveTranscription.account(context, prefs, language)

    /**
     * Every account a dictation can go to, over all the languages the user dictates in (issue #541): what a
     * notice about a provider has to look at, rather than only the one the language of the moment uses.
     */
    private fun transcriptionAccountsInUse(context: Context): List<ProviderAccount> {
        val accounts = prefs.dictate.providerAccounts.get()
        val languages = DictateLanguages.parseSelection(prefs.dictate.inputLanguages.get()).map { it.code }
        return ActiveTranscription.providers(context, prefs).idsInUse(languages).map { accounts.getOrEmpty(it) }
    }

    /**
     * The on-device provider's stored account (issue #228): the selected local model lives in its
     * [ProviderAccount.transcriptionModel]. Used by the long-press "send with local model" shortcut.
     */
    private fun localTranscriptionAccount(): ProviderAccount =
        prefs.dictate.providerAccounts.get().getOrEmpty(ProviderRegistry.LOCAL.id)

    /**
     * The transcription model to run for [account], which on the phone itself is one of two picks:
     * [LocalModelManager.inUse].
     */
    private fun transcriptionModelFor(
        context: Context,
        account: ProviderAccount,
        preset: ProviderPreset,
        fallback: String = "",
    ): String = if (preset.transcriptionApi == TranscriptionApi.LOCAL_ONDEVICE) {
        LocalModelManager.inUse(context, account)
    } else {
        account.transcriptionModel.takeIf { it.isNotBlank() } ?: preset.defaultTranscriptionModel ?: fallback
    }

    /** The active rewording provider's stored credentials (keyring). */
    private fun rewordingAccount(): ProviderAccount {
        val id = prefs.dictate.rewordingProviderId.get()
        return prefs.dictate.providerAccounts.get().getOrEmpty(id)
    }

    /** Effective rewording key — see [rewordingKeyFor] for when the transcription key may stand in. */
    private fun rewordingApiKey(): String =
        rewordingKeyFor(rewordingAccount(), ActiveTranscription.mainAccount(prefs))

    /** What stops a rewording from being sent, if anything: the condition [requestRewordRaw] refuses on. */
    private fun currentRewordingBlocker(): RewordingBlocker? {
        val account = rewordingAccount()
        return rewordingBlocker(account, presetFor(account), rewordingApiKey())
    }

    /** Whether the automatic rewording steps may send anything at all — see [rewordingBlocker]. */
    private fun rewordingCanRun(): Boolean = currentRewordingBlocker() == null

    /**
     * Records why an automatic step was skipped, for the notice after the commit ([reportSwallowedRewording]).
     * A missing model is always worth it: a server that has no model chosen otherwise just stops reworking with
     * nothing to say why. A missing key has always been silent here, except for a prompt the user [tapped]
     * during the recording, which they are now looking for in the text.
     */
    private fun noteSkippedRewording(context: Context, tapped: Boolean = false) {
        if (swallowedRewording != null) return
        when (currentRewordingBlocker()) {
            RewordingBlocker.NO_MODEL -> swallowedRewording = noRewordingModel(context)
            RewordingBlocker.NO_KEY -> if (tapped) swallowedRewording = RewordingNotSetUpException()
            null -> Unit
        }
    }

    /** Marks a rewording the user asked for that has nothing to run on yet, see [rewordingNotSetUp]. */
    private class RewordingNotSetUpException : Exception()

    /**
     * What a prompt answers with while rewording has nothing to run on.
     *
     * For someone who set the app up with the model on their phone nothing is wrong: dictation works, and a
     * prompt is simply the first thing that needs an online service. It used to say "No API key set" in red and
     * open the list of providers, which means something only to whoever has one already. A credit account that is
     * gone keeps its own answer: that was set up, and stopped working.
     */
    private fun rewordingNotSetUp(context: Context): UiState.Error {
        val account = rewordingAccount()
        if (account.providerId == ProviderRegistry.CLOUD.id) return missingCredentialError(context, account)
        return UiState.Error(
            message = context.getString(R.string.dictate__rewording_needs_online),
            action = ErrorAction.SET_UP_REWORDING,
            neutral = true,
        )
    }

    /** The one-line message for a rewording provider without a model, naming the provider. */
    private fun noRewordingModelMessage(context: Context): String {
        val account = rewordingAccount()
        return context.getString(
            R.string.dictate__error_no_rewording_model,
            account.displayName.ifBlank { presetFor(account).displayName },
        )
    }

    private fun noRewordingModel(context: Context) =
        DictateApiException(DictateApiException.Kind.UNKNOWN, noRewordingModelMessage(context))

    private fun promptsDb(context: Context) = PromptsDatabaseHelper.getInstance(context)

    private fun requestAudioFocusIfEnabled(context: Context) {
        if (!prefs.dictate.audioFocus.get()) return
        val am = (context.getSystemService(Context.AUDIO_SERVICE) as AudioManager).also { audioManager = it }
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setOnAudioFocusChangeListener { change ->
                if (change == AudioManager.AUDIOFOCUS_LOSS) {
                    // Another app permanently took focus: pause the recording so we don't fight it.
                    val current = _state.value
                    if (current is UiState.Recording && !current.paused) togglePause()
                }
            }
            .build()
        focusRequest = request
        am.requestAudioFocus(request)
    }

    private suspend fun setupBluetoothIfEnabled(
        context: Context,
        wanted: Boolean = prefs.dictate.useBluetoothMic.get(),
    ): Int {
        // Non-Bluetooth path uses the user's chosen audio source (issue #62); Bluetooth SCO always needs
        // VOICE_COMMUNICATION. If BT is requested but can't be activated, fall back to the chosen source.
        val localSource = prefs.dictate.audioInputSource.get().resolve(context)
        if (!wanted) {
            _micRoute.value = MicRoute(wantsBluetooth = false, bluetoothActive = false, deviceName = null)
            logAudioRoute("off", localSource)
            return localSource
        }
        val router = BluetoothMicRouter(context).also { btRouter = it }
        val activated = router.activate()
        _micRoute.value = MicRoute(
            wantsBluetooth = true,
            bluetoothActive = activated,
            deviceName = if (activated) router.activeDeviceName else null,
        )
        val source = if (activated) MediaRecorder.AudioSource.VOICE_COMMUNICATION else localSource
        logAudioRoute(if (activated) "active" else "unavailable", source)
        return source
    }

    /**
     * Says which microphone a recording (or a handover, #411) actually ended up on. Without it, a
     * Bluetooth test that silently fell back to the local microphone is indistinguishable from one that
     * used the headset and survived — a day's worth of measurements can mean nothing. Both values are
     * platform constants and say nothing about the user.
     */
    private fun logAudioRoute(bluetooth: String, source: Int) {
        Log.i(LATENCY_LOG_TAG, "phase=audioRoute bluetooth=$bluetooth source=$source")
    }

    /**
     * Watches the input devices for as long as a recording runs, so a microphone that goes away
     * mid-sentence is answered instead of read until it stops producing anything (#411).
     *
     * Only a **removal** changes the route, and only of the device this capture is actually routed to: a
     * route change may rescue a dictation, never hijack one. A headset that connects while the user is
     * already speaking is theirs to pick next time, not ours to switch to mid-sentence. A Bluetooth input
     * appearing does get one answer, [scheduleReopenForBluetoothInput], but it keeps the route as it is.
     */
    private fun registerInputDeviceWatch(appContext: Context) {
        if (deviceWatch != null) return
        val am = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        // A callback is told about the devices already present as soon as it is registered, and those are
        // not news: a recording started with the headset connected must not be reopened for it.
        val knownInputs = runCatching { am.getDevices(AudioManager.GET_DEVICES_INPUTS) }
            .getOrDefault(emptyArray())
            .mapTo(mutableSetOf()) { it.id }
        val watch = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                val arrived = addedDevices.filter { it.isSource && knownInputs.add(it.id) }
                if (arrived.any { RouteReopen.isBluetoothScoInput(it.isSource, it.type) }) {
                    scheduleReopenForBluetoothInput(appContext)
                }
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
                removedDevices.forEach { knownInputs.remove(it.id) }
                val routed = recorder?.routedInputDeviceId()
                val ours = removedDevices.any { device ->
                    device.isSource && (
                        device.id == routed ||
                            // `AudioRecord.getRoutedDevice()` is NOT a reliable identity for the microphone
                            // we are listening to. Measured on an A55 (2026-09-21): while capture was
                            // routed to a Bluetooth headset via `setCommunicationDevice`, it kept reporting
                            // a built-in device (id 14) — and switching the headset off removed the SCO
                            // input under its own id (3714), which the id comparison therefore missed. So a
                            // Bluetooth input going away counts whenever *we* are on Bluetooth, whatever the
                            // platform believes the route to be.
                            (device.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO && _micRoute.value.bluetoothActive)
                        )
                }
                // Logged whether or not it matched: a headset that is switched off mid-dictation did not
                // produce a removal we recognised (#411, A55), and the only way to find out what the
                // platform *did* report is to have written it down. Device ids and types are platform
                // constants, nothing about the user.
                if (_state.value is UiState.Recording) {
                    Log.i(
                        LATENCY_LOG_TAG,
                        "phase=deviceRemoved matched=$ours routed=$routed inputs=" +
                            removedDevices.filter { it.isSource }.joinToString(",") { "${it.type}#${it.id}" },
                    )
                }
                if (ours) onCaptureRouteLost(appContext, ROUTE_LOST_REMOVED)
            }
        }
        runCatching { am.registerAudioDeviceCallback(watch, Handler(Looper.getMainLooper())) }
            .onSuccess {
                deviceWatch = watch
                deviceWatchManager = am
            }
    }

    /** Stops watching input devices. Called from every path that stops a recording. Idempotent. */
    private fun unregisterInputDeviceWatch() {
        val watch = deviceWatch ?: return
        val am = deviceWatchManager
        deviceWatch = null
        deviceWatchManager = null
        runCatching { am?.unregisterAudioDeviceCallback(watch) }
    }

    /**
     * The microphone this dictation was recording from is gone (#411) — either the device watch saw it
     * removed, or the capture thread has been getting errors instead of frames for long enough to be sure.
     *
     * Reached from the capture thread as well as from the main one, so it does nothing but hop onto the
     * main thread; everything that reads the recording's state happens in [handleCaptureRouteLost]. The
     * generation is read here, on the thread that saw the loss, so a report that was made before a user's
     * swap and only gets its turn on the main thread after it is dropped, not taken for the new microphone's.
     */
    private fun onCaptureRouteLost(appContext: Context, reason: String) {
        val generation = swapGeneration
        scope.launch {
            if (generation != swapGeneration) {
                Log.i(LATENCY_LOG_TAG, "phase=routeLost reason=$reason declined=staleSwap")
                return@launch
            }
            handleCaptureRouteLost(appContext, reason)
        }
    }

    private fun handleCaptureRouteLost(appContext: Context, reason: String) {
        // Every exit is logged, including the silent ones. A handover that never starts looks exactly
        // like one that was never needed — in a realtime run on 2026-09-21 the capture ended up on a
        // different source with no handover logged at all, which no reading of this code explains.
        val declined = when {
            _state.value !is UiState.Recording -> "notRecording"
            routeSwaps >= MAX_ROUTE_SWAPS -> "capped"
            routeChangeJob?.isActive == true || routeReopenSwapping -> "inFlight"
            recorder == null -> "noRecorder"
            else -> null
        }
        if (declined != null) {
            Log.i(LATENCY_LOG_TAG, "phase=routeLost reason=$reason declined=$declined")
            return
        }
        // A reopen still waiting out its settle time is moot: this handover opens the microphone anyway.
        routeReopenJob?.cancel()
        // Note that "inFlight" above is also what keeps a handover already under way from being restarted:
        // cancelling one mid-acquisition would leave the capture parked on a recorder that is never
        // installed. A route that is still broken afterwards reports itself again, by which time this job
        // has finished.
        Log.i(LATENCY_LOG_TAG, "phase=routeLost reason=$reason accepted")
        routeChangeJob = scope.launch {
            val startedAt = SystemClock.elapsedRealtime()
            // Removals arrive in bursts — one disconnect is several events — and the audio service needs a
            // moment to settle on what is left. Decide once, after the dust, not once per event.
            delay(ROUTE_SETTLE_MS)
            // Logged rather than returned silently: these two are the difference between "we decided not
            // to" and "we never got here", and telling those apart from the outside is impossible.
            val activeRecorder = recorder
            if (activeRecorder == null || _state.value !is UiState.Recording) {
                Log.i(
                    LATENCY_LOG_TAG,
                    "phase=routeSwap reason=$reason outcome=abandoned " +
                        "recorder=${activeRecorder != null} state=${_state.value::class.simpleName}",
                )
                return@launch
            }
            // Re-run the routing decision from scratch rather than assuming what is left: with the
            // Bluetooth headset gone this hands back the user's own local source, which is exactly the
            // route the dictation should continue on.
            //
            // A headset that is still there but delivers nothing is not asked again: closing and reopening its
            // link is what an intercom announces as "call ended", and it put the dictation back at the start
            // of the very wait that had just failed, up to MAX_ROUTE_SWAPS times (#448). The phone's own
            // microphone takes over for the rest of this dictation. It cannot bridge the wait instead: both
            // microphones share one hardware input, so opening it takes the headset's away (A55).
            btRouter?.deactivate()
            btRouter = null
            val source = try {
                if (reason == ROUTE_LOST_REMOVED) {
                    setupBluetoothIfEnabled(appContext)
                } else {
                    setupBluetoothIfEnabled(appContext, wanted = false)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            val continued = source != null && activeRecorder.swapSource(source)
            if (continued) routeSwaps++
            // A handover is invisible by design — a short gap and the dictation goes on — which also makes
            // it impossible to tell from "nothing happened" when testing it. The audio source is a
            // platform constant, so this says which route took over without saying anything about the user.
            Log.i(
                LATENCY_LOG_TAG,
                "phase=routeSwap reason=$reason outcome=${if (continued) "continued" else "ended"} " +
                    "source=$source swaps=$routeSwaps phaseMs=${SystemClock.elapsedRealtime() - startedAt}",
            )
            if (continued) return@launch
            // Re-check before ending it: the handover can take the best part of a second, and a stop that
            // arrived in the meantime has already finalized this dictation. Stopping it a second time
            // finds no recorder, and would replace the running transcription with "no audio".
            if (_state.value !is UiState.Recording || recorder !== activeRecorder) return@launch
            // Nothing left to record from. Everything spoken up to the handover is already in the WAV, so
            // end the dictation the way the stop button would: the user keeps what was captured, and we
            // never hand them a transcript of silence we knew we were recording.
            stopAndTranscribe(appContext)
        }
    }

    /**
     * A Bluetooth input appeared while the phone's own microphone is recording: open that microphone
     * again, same source, after the platform has finished with it.
     *
     * Why (Galaxy S25, One UI 8.5): when a headset connects, the audio service opens a short-lived probe
     * stream on its new input, and Samsung's capture preprocessing moves its microphone location to
     * the headset for it. Nothing re-routes our `AudioRecord` — it stays on the built-in microphone, and
     * its frames are not zeros, so the dead-route detector never fires — but, as far as the logs of a
     * closed Samsung library can say, the preprocessing keeps the headset location after the probe
     * closes, and the recording is suppressed to a flat line until a recorder is opened afresh, which
     * resets it. Opening a fresh recorder is that reset.
     *
     * Not `setPreferredDevice`: the recording is already on the built-in microphone, so naming it again
     * changes nothing the preprocessing looks at. Not [handleCaptureRouteLost]: the route has not been
     * lost, so this keeps the route (no Bluetooth decision again), does not count against
     * [MAX_ROUTE_SWAPS] — a headset that connects a few times must not use up the budget for real
     * failures — and takes the source the recording is on, whichever the user picked. Only on phones of the
     * maker it was seen on, see [RouteReopen.isAffectedMaker].
     *
     * The settle time is what makes it work: the probe is opened after the device is announced, and a
     * recorder opened before it closes would be suppressed the same way. Events in a burst are one
     * reopen. A pause is no reason to wait (the capture loop reads on, dropping the samples) and the
     * recording stays paused.
     */
    private fun scheduleReopenForBluetoothInput(appContext: Context) {
        if (!bluetoothInputReopenWanted()) return
        // Restarts the wait; a swap already under way is not interrupted (see [bluetoothInputReopenWanted]).
        routeReopenJob?.cancel()
        routeReopenJob = scope.launch {
            delay(ROUTE_SETTLE_MS)
            val activeRecorder = recorder
            if (activeRecorder == null || !bluetoothInputReopenWanted()) return@launch
            val startedAt = SystemClock.elapsedRealtime()
            val source = activeRecorder.currentSource()
            routeReopenSwapping = true
            val reopened = try {
                activeRecorder.swapSource(source)
            } finally {
                routeReopenSwapping = false
            }
            Log.i(
                LATENCY_LOG_TAG,
                "phase=routeReopen reason=btInputAdded source=$source " +
                    "outcome=${if (reopened) "ok" else "failed"} " +
                    "phaseMs=${SystemClock.elapsedRealtime() - startedAt}",
            )
            if (reopened) return@launch
            // No microphone could be acquired at all, so the capture would run on nothing. End it like the
            // handover does, unless a stop got here first.
            if (_state.value !is UiState.Recording || recorder !== activeRecorder) return@launch
            stopAndTranscribe(appContext)
        }
    }

    /** Whether the conditions for a reopen hold now; asked when the event arrives and again when the wait is over. */
    private fun bluetoothInputReopenWanted(): Boolean = RouteReopen.shouldReopen(
        affectedMaker = RouteReopen.isAffectedMaker(Build.MANUFACTURER),
        recording = _state.value is UiState.Recording,
        hasRecorder = recorder != null,
        bluetoothActive = _micRoute.value.bluetoothActive,
        swapInFlight = routeSwapInFlight(),
    )

    /** A handover, a user's swap or a reopen owns the recorder right now. */
    private fun routeSwapInFlight(): Boolean = routeChangeJob?.isActive == true || routeReopenSwapping

    private fun cleanupAudioRouting() {
        routeReopenJob?.cancel()
        routeReopenJob = null
        routeReopenSwapping = false
        routeChangeJob?.cancel()
        routeChangeJob = null
        unregisterInputDeviceWatch()
        focusRequest?.let { request -> audioManager?.abandonAudioFocusRequest(request) }
        focusRequest = null
        audioManager = null
        btRouter?.deactivate()
        btRouter = null
    }

    /** Resolves the registry preset (base URL, defaults, headers) backing [account]. */
    private fun presetFor(account: ProviderAccount): ProviderPreset = when {
        account.isCustom -> ProviderRegistry.custom(account.customBaseUrl, realtime = account.customRealtime)
        else -> ProviderRegistry.byId(account.providerId) ?: ProviderRegistry.OPENAI
    }

    /**
     * The account's own base URL, when it has one: custom endpoints always, and base-URL-editable
     * built-ins like Ollama (issue #136). Null → the preset's default base URL is used.
     */
    private fun baseUrlOverrideFor(account: ProviderAccount): String? =
        if (account.isCustom || presetFor(account).allowsCustomBaseUrl) {
            account.customBaseUrl.takeIf { it.isNotBlank() }
        } else {
            null
        }

    /**
     * Where a real-time session should connect, or null for the provider's own fixed address.
     *
     * Not the same question as [baseUrlOverrideFor], which is why it is its own function. A server of the
     * user's own hands over the base URL its batch requests use and the session derives the socket from it
     * (#249). A data-residency region instead names its streaming host itself, because that host is a
     * sibling of the REST one rather than a path under it (#403) — deriving it would mean guessing at a
     * vendor's naming scheme, and guessing wrong here means streaming out of the region the user chose
     * while every other request honours it.
     */
    private fun realtimeEndpointFor(account: ProviderAccount): String? {
        val preset = presetFor(account)
        if (preset.isCustom) return baseUrlOverrideFor(account)
        return ProviderRegistry.regionOf(preset, account.customBaseUrl)?.realtimeUrl
    }

    /**
     * Says no before the microphone opens, when the active provider has no credential to use.
     *
     * The check existed already, but it sat after the recording, just before the upload — so
     * someone whose credit account had been deleted spoke a whole dictation, waited for it to
     * upload, and only then learned it could never have worked. The audio was thrown away.
     *
     * Not a substitute for the later check, which still guards the paths that do not come through
     * here; this only moves the moment of truth to before anyone has said anything.
     */
    private fun refuseIfNoCredential(context: Context): Boolean {
        val account = transcriptionAccount(context)
        if (account.apiKey.isNotBlank() || !requiresKey(account)) return false
        noteProblem("transcription", "no API key", engineForReport(account, ""))
        _state.value = missingCredentialError(context, account)
        return true
    }

    /**
     * What to say when there is no credential, and where to send the user.
     *
     * Dictate Cloud gets its own wording and its own destination. "Check your API key" is wrong
     * twice over for it — there is no key to check, and the provider list it opens is not where
     * the answer is. The credit screen is: it already explains what happened, because the app
     * learns from the server whether the account was deleted or this device was signed out.
     */
    private fun missingCredentialError(context: Context, account: ProviderAccount): UiState.Error =
        if (account.providerId == ProviderRegistry.CLOUD.id) {
            UiState.Error(
                message = context.getString(R.string.dictate__error_cloud_no_account),
                kind = DictateApiException.Kind.INVALID_API_KEY,
                action = ErrorAction.TOP_UP,
            )
        } else {
            UiState.Error(
                message = context.getString(R.string.dictate__error_no_api_key),
                kind = DictateApiException.Kind.INVALID_API_KEY,
                action = ErrorAction.OPEN_SETTINGS,
            )
        }

    /**
     * Whether [account] needs a credential: built-in cloud providers do; custom/local servers may not.
     *
     * The rule itself lives on [ProviderAccount.requiresCredential], because the setup wizard has to
     * answer the same question and used to answer it differently (#273).
     */
    private fun requiresKey(account: ProviderAccount): Boolean = account.requiresCredential

    /**
     * The transcription fallback that applies while [account] transcribes (#104, #455): a provider account
     * id, [ProviderRegistry.LOCAL]'s for the on-device engine, or null for none. See
     * [TranscriptionFallback.effectiveId] for when a stored choice stands down.
     */
    private fun fallbackIdFor(context: Context, account: ProviderAccount): String? {
        val accounts = prefs.dictate.providerAccounts.get()
        val setUp = ProviderListing.setUpTranscriptionIds(accounts) { LocalModelManager.isInstalled(context, it) }
        return TranscriptionFallback.effectiveId(prefs.dictate.transcriptionFallbackId.get(), account.providerId, setUp)
    }

    /**
     * A dictation on its way to the fallback provider (#455): thrown out of the provider call once the active
     * provider could not do it, so the request's own `finally` still cleans up, and caught where the
     * request ends to hand [audio] — a copy, since that cleanup deletes the recording — to [account].
     */
    private class FallbackHandOver(
        val account: ProviderAccount,
        val audio: File,
        val error: DictateApiException,
    ) : Exception(error.message, error)

    /**
     * A dictation that waits for a connection if the phone has none (#420), and the field it is for. One per
     * dictation, whoever transcribes it in the end.
     */
    private class HeldDictation(appContext: Context) {
        // Asked for right away, not when the wait begins: on a connection that drops everything that is seconds later.
        private val field = scope.async { currentField() }
        private var waited = false

        val connection = ConnectionHold(
            limitMillis = prefs.dictate.connectionWaitMinutes.get() * 60_000L,
            offline = { PhoneConnection.isOffline(appContext) },
            ready = { !PhoneConnection.isOffline(appContext) && PhoneConnection.isInUse(appContext) },
            onHold = ::onHold,
            clock = SystemClock::elapsedRealtime,
        )

        private suspend fun onHold(waiting: Boolean) {
            waited = true
            (_state.value as? UiState.Transcribing)?.let {
                _state.value = it.copy(attempt = 1, waitingForConnection = waiting)
            }
        }

        /**
         * Whether the field is another one by now, or cannot be told. Only ever true after a wait: an answer that
         * comes in seconds is written where the cursor is, as it always was.
         */
        suspend fun fieldChanged(): Boolean = waited && currentField().let { it == null || it != field.await() }
    }

    /** Counts the fields the keyboard has been on, which is what tells two of them apart. Main thread only. */
    private var keyboardField = 0

    /**
     * The keyboard was put on a field, or taken off one; not when it only closes and opens again. It can be the same
     * field as before, after the screen was off for one, but nothing the system tells a keyboard would prove it: two
     * chats of one app look alike.
     */
    fun onKeyboardFieldChanged() {
        keyboardField++
    }

    /** What the field under the cursor is, to be compared with a later answer; null when there is no telling. */
    private suspend fun currentField(): Any? = when (outputTarget) {
        OutputTarget.IME -> keyboardField
        // Off the main thread like every other accessibility round trip (see [writeToSink]).
        OutputTarget.OVERLAY -> withContext(Dispatchers.IO) {
            runCatching { DictateAccessibilityService.currentField() }.getOrNull()
        }
        OutputTarget.RECOGNITION_SERVICE -> null
    }

    /** A provider a fallback stepped in for, and the answer it gave (#524). */
    private class RefusedProvider(val account: ProviderAccount, val error: DictateApiException)

    private fun providerName(account: ProviderAccount): String =
        ProviderListing.displayNameOf(account.providerId, prefs.dictate.providerAccounts.get())

    /**
     * What to say after a dictation the fallback did, when the provider it stepped in for needs the user (#524): a
     * rejected key, no credit, a model that is gone. Without it the fallback would hide a broken account for
     * good, and somebody whose key expired would only wonder why dictation got slower or less accurate. Null
     * for everything that passes by itself, where the detour icon says enough.
     *
     * The dictation is safe in the field, so it is a notice like the one for a failed rewording: themed, no
     * button, gone after a moment. Not for system voice input, which has no Smartbar to show it on.
     */
    private fun fallbackNotice(context: Context, refused: RefusedProvider): UiState.Error? {
        if (!refused.error.needsUserAction || outputTarget == OutputTarget.RECOGNITION_SERVICE) return null
        val error = apiError(refused.error, context, canResend = false)
        val name = providerName(refused.account)
        return UiState.Error(
            // "OpenAI switched off gpt-5" already says whose problem it is.
            message = if (error.message.contains(name)) error.message else {
                context.getString(R.string.dictate__fallback_notice)
                    .curlyFormat("provider" to name, "problem" to error.message)
            },
            kind = error.kind,
            detail = error.detail,
            neutral = true,
        )
    }

    /**
     * A copy of [audioFile] for the fallback provider to send, keeping its extension (#322: an imported voice
     * note is Ogg, not WAV), or null if it could not be made — then the original error stands.
     *
     * Resending a dictation the fallback failed on hands in the copy itself, kept by the resend chip, so there
     * are two names to alternate between. With one, that resend had no fallback any more.
     */
    private fun fallbackCopyOf(context: Context, audioFile: File): File? {
        val extension = audioFile.extension.ifEmpty { "wav" }
        val copy = listOf(FALLBACK_AUDIO_BASENAME, "${FALLBACK_AUDIO_BASENAME}_again")
            .map { File(context.cacheDir, "$it.$extension") }
            .first { it != audioFile }
        return runCatching { audioFile.copyTo(copy, overwrite = true) }.getOrNull()
    }

    /**
     * The on-device provider to retry [error] on as an offline fallback (#104), or null when it doesn't
     * apply: the failure isn't one it takes over from, or no local model is downloaded. Whether the on-device
     * engine is the fallback at all is the caller's to know ([fallbackIdFor]).
     */
    private fun localFallbackProvider(
        context: Context,
        error: DictateApiException,
    ): LocalFallback? {
        if (!TranscriptionFallback.takesOver(ProviderRegistry.LOCAL.id, error)) return null
        val localAccount = prefs.dictate.providerAccounts.get().getOrEmpty(ProviderRegistry.LOCAL.id)
        val localModel = transcriptionModelFor(context, localAccount, ProviderRegistry.LOCAL)
            .takeIf { it.isNotBlank() } ?: return null
        if (!LocalModelManager.isInstalled(context, localModel)) return null
        val provider = LocalTranscriptionProvider(
            LocalTranscriptionProvider.modelDir(context, localModel),
            timeoutMillis = localTimeoutMillis(),
            tighteningSymbols = context.transcriptTighteningSymbols(),
        )
        return LocalFallback(provider, localModel)
    }

    /** The engine [localFallbackProvider] hands a failed request to, and the model it runs (#457). */
    private class LocalFallback(val provider: LocalTranscriptionProvider, val model: String)

    /** [account] as a history entry names it, with the model it transcribes with (#455). */
    private fun historyEngineOf(context: Context, account: ProviderAccount): HistoryEngine {
        val preset = presetFor(account)
        val model = transcriptionModelFor(
            context, account, preset, ProviderRegistry.OPENAI.defaultTranscriptionModel.orEmpty(),
        )
        return HistoryEngine(account.providerId, account.displayName.ifBlank { preset.displayName }, model)
    }

    /** The phone's own [model] as a history entry names it (#457), for text the offline fallback wrote. */
    private fun onDeviceHistoryEngine(model: String): HistoryEngine {
        val account = localTranscriptionAccount()
        return HistoryEngine(
            account.providerId, account.displayName.ifBlank { ProviderRegistry.LOCAL.displayName }, model,
        )
    }

    /**
     * The budget an on-device transcription gets, from the same "Request timeout" setting a provider call
     * uses (issue #354). One number for "how long am I willing to wait", whichever engine is working.
     *
     * The trade-off is deliberate and the setting is where it is answered: decoding on the phone is far
     * slower than a cloud round-trip, so a long dictation on an older device may now time out where it
     * would eventually have finished. The slider goes to 600 s for exactly that case.
     */
    private fun localTimeoutMillis(): Long = prefs.dictate.requestTimeout.get() * 1000L
}
