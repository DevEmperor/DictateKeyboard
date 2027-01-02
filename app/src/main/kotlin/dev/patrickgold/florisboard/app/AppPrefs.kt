/*
 * Copyright (C) 2021-2025 The FlorisBoard Contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package dev.patrickgold.florisboard.app

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import dev.patrickgold.florisboard.app.settings.theme.ColorPreferenceSerializer
import dev.patrickgold.florisboard.app.settings.theme.DisplayKbdAfterDialogs
import dev.patrickgold.florisboard.app.settings.theme.SnyggLevel
import dev.patrickgold.florisboard.app.setup.NotificationPermissionState
import dev.patrickgold.florisboard.dictate.DictateFloatingButtonAppScope
import dev.patrickgold.florisboard.dictate.DictateFloatingButtonDesign
import dev.patrickgold.florisboard.dictate.DictateFloatingButtonShowWhen
import dev.patrickgold.florisboard.dictate.DictateLongformMode
import dev.patrickgold.florisboard.dictate.audio.AudioSpeedUp
import dev.patrickgold.florisboard.dictate.audio.DictateAudioSource
import dev.patrickgold.florisboard.dictate.automation.AutomationApps
import dev.patrickgold.florisboard.dictate.provider.ProviderRegistry
import dev.patrickgold.florisboard.dictate.DictateFloatingButtonSize
import dev.patrickgold.florisboard.dictate.DictateLegacyLayout
import dev.patrickgold.florisboard.dictate.DictatePromptsLayout
import dev.patrickgold.florisboard.dictate.DictateRecordingAnimation
import dev.patrickgold.florisboard.dictate.DictateReasoningEffort
import dev.patrickgold.florisboard.dictate.data.mappings.DictateMappings
import dev.patrickgold.florisboard.dictate.data.prompts.AnswerPlace
import dev.patrickgold.florisboard.dictate.gif.GifContentFilter
import dev.patrickgold.florisboard.dictate.gif.GifHistory
import dev.patrickgold.florisboard.dictate.overlay.BubbleAnchor
import dev.patrickgold.florisboard.dictate.overlay.BubbleAnchors
import dev.patrickgold.florisboard.dictate.overlay.BubbleApps
import dev.patrickgold.florisboard.dictate.provider.DictateProxyType
import dev.patrickgold.florisboard.dictate.provider.ProviderAccounts
import dev.patrickgold.florisboard.dictate.sticker.StickerHistory
import dev.patrickgold.florisboard.dictate.sticker.StickerPackSettings
import dev.patrickgold.florisboard.ime.clipboard.CLIPBOARD_HISTORY_NUM_GRID_COLUMNS_AUTO
import dev.patrickgold.florisboard.ime.clipboard.ClipboardSyncBehavior
import dev.patrickgold.florisboard.ime.core.DisplayLanguageNamesIn
import dev.patrickgold.florisboard.ime.core.Subtype
import dev.patrickgold.florisboard.ime.input.CapitalizationBehavior
import dev.patrickgold.florisboard.ime.input.HapticVibrationMode
import dev.patrickgold.florisboard.ime.input.InputFeedbackActivationMode
import dev.patrickgold.florisboard.ime.keyboard.DoubleSpaceAction
import dev.patrickgold.florisboard.ime.keyboard.IncognitoMode
import dev.patrickgold.florisboard.ime.keyboard.SpaceBarMode
import dev.patrickgold.florisboard.ime.landscapeinput.LandscapeInputUiMode
import dev.patrickgold.florisboard.ime.media.emoji.EmojiHistory
import dev.patrickgold.florisboard.ime.media.emoji.EmojiSkinTone
import dev.patrickgold.florisboard.ime.media.emoji.EmojiSuggestionType
import dev.patrickgold.florisboard.ime.nlp.SpellingLanguageMode
import dev.patrickgold.florisboard.ime.nlp.latin.AutoCorrectStrength
import dev.patrickgold.florisboard.ime.smartbar.CandidatesDisplayMode
import dev.patrickgold.florisboard.ime.smartbar.ExtendedActionsPlacement
import dev.patrickgold.florisboard.ime.smartbar.IncognitoDisplayMode
import dev.patrickgold.florisboard.ime.smartbar.SmartbarLayout
import dev.patrickgold.florisboard.ime.smartbar.quickaction.QuickAction
import dev.patrickgold.florisboard.ime.smartbar.quickaction.QuickActionArrangement
import dev.patrickgold.florisboard.ime.smartbar.quickaction.QuickActionSecondActions
import dev.patrickgold.florisboard.ime.smartbar.quickaction.QuickActionJsonConfig
import dev.patrickgold.florisboard.ime.text.gestures.SwipeAction
import dev.patrickgold.florisboard.ime.text.key.KeyCode
import dev.patrickgold.florisboard.ime.text.key.KeyHintConfiguration
import dev.patrickgold.florisboard.ime.text.key.KeyHintMode
import dev.patrickgold.florisboard.ime.text.key.UtilityKeyAction
import dev.patrickgold.florisboard.ime.text.keyboard.TextKeyData
import dev.patrickgold.florisboard.ime.theme.ThemeMode
import dev.patrickgold.florisboard.ime.theme.extCoreTheme
import dev.patrickgold.florisboard.ime.window.ImeWindowConfig
import dev.patrickgold.florisboard.lib.ext.ExtensionComponentName
import dev.patrickgold.florisboard.lib.util.VersionName
import dev.patrickgold.jetpref.datastore.annotations.Preferences
import dev.patrickgold.jetpref.datastore.jetprefDataStoreOf
import dev.patrickgold.jetpref.datastore.model.LocalTime
import dev.patrickgold.jetpref.datastore.model.PreferenceData
import dev.patrickgold.jetpref.datastore.model.PreferenceMigrationEntry
import dev.patrickgold.jetpref.datastore.model.PreferenceModel
import dev.patrickgold.jetpref.datastore.model.PreferenceType
import dev.patrickgold.jetpref.material.ui.ColorRepresentation
import kotlinx.serialization.json.Json
import org.florisboard.lib.android.isOrientationPortrait

val FlorisPreferenceStore = jetprefDataStoreOf(FlorisPreferenceModel::class)

@Preferences
abstract class FlorisPreferenceModel : PreferenceModel() {
    companion object {
        const val NAME = "florisboard-app-prefs"
    }

    val clipboard = Clipboard()
    inner class Clipboard {
        val useInternalClipboard = boolean(
            key = "clipboard__use_internal_clipboard",
            default = false,
        )
        val syncToFloris = enum(
            key = "clipboard__sync_to_floris",
            default = ClipboardSyncBehavior.ALL_EVENTS,
        )
        val syncToSystem = enum(
            key = "clipboard__sync_to_system",
            default = ClipboardSyncBehavior.NO_EVENTS,
        )
        // Opt-in on purpose (issue #329): this quietly changes what the user pastes, and that is only
        // ever acceptable because they asked for it.
        val stripTrackingParams = boolean(
            key = "clipboard__strip_tracking_params",
            default = false,
        )
        // On by default, unlike the link cleaner above (issue #335). The difference is what is at stake
        // when it is wrong: dropping a tracking parameter can break a link, while dropping the space the
        // selection handle caught costs nothing anyone wanted to keep — and a selection made of nothing
        // but whitespace is left alone, so the one case where the padding *is* the content still works.
        val trimOnCopy = boolean(
            key = "clipboard__trim_on_copy",
            default = true,
        )
        val suggestionEnabled = boolean(
            key = "clipboard__suggestion_enabled",
            default = true,
        )
        val suggestionTimeout = int(
            key = "clipboard__suggestion_timeout",
            default = 60,
        )
        // The links, email addresses and phone numbers pulled out of a copied text as chips of their own,
        // beside the clip itself (issue #429). On by default because that is how it always behaved; off
        // leaves the clip as the only thing offered, which is also what Gboard's equivalent switch does.
        val suggestionShowExtracted = boolean(
            key = "clipboard__suggestion_show_extracted",
            default = true,
        )
        val historyEnabled = boolean(
            key = "clipboard__history_enabled",
            default = false,
        )
        val historyNumGridColumnsPortrait = int(
            key = "clipboard__history_num_grid_columns_portrait",
            default = CLIPBOARD_HISTORY_NUM_GRID_COLUMNS_AUTO,
        )
        val historyNumGridColumnsLandscape = int(
            key = "clipboard__history_num_grid_columns_landscape",
            default = CLIPBOARD_HISTORY_NUM_GRID_COLUMNS_AUTO,
        )
        @Composable
        fun historyNumGridColumns(): PreferenceData<Int> {
            val configuration = LocalConfiguration.current
            return if (configuration.isOrientationPortrait()) {
                historyNumGridColumnsPortrait
            } else {
                historyNumGridColumnsLandscape
            }
        }
        // Off by default since issue #395: pins only ever grow, so on top they pushed what was just
        // copied further down with every one added. The header tabs keep them one tap away below.
        val historyPinnedOnTop = boolean(
            key = "clipboard__history_pinned_on_top",
            default = false,
        )
        val historyAutoCleanOldEnabled = boolean(
            key = "clipboard__history_auto_clean_old_enabled",
            default = false,
        )
        val historyAutoCleanOldAfter = int(
            key = "clipboard__history_auto_clean_old_after",
            default = 20,
        )
        val historyAutoCleanSensitiveEnabled = boolean(
            key = "clipboard__history_auto_clean_sensitive_enabled",
            default = false,
        )
        val historyAutoCleanSensitiveAfter = int(
            key = "clipboard__history_auto_clean_sensitive_after",
            default = 20,
        )
        val historySizeLimitEnabled = boolean(
            key = "clipboard__history_size_limit_enabled",
            default = true,
        )
        val historySizeLimit = int(
            key = "clipboard__history_size_limit",
            default = 20,
        )
        val historyHideOnPaste = boolean(
            key = "clipboard__history_hide_on_paste",
            default = false,
        )
        val historyHideOnNextTextField = boolean(
            key = "clipboard__history_hide_on_next_text_field",
            default = true,
        )
        val clearPrimaryClipAffectsHistoryIfUnpinned = boolean(
            key = "clipboard__clear_primary_clip_affects_history_if_unpinned",
            default = true,
        )
    }

    val correction = Correction()
    inner class Correction {
        val autoCapitalization = boolean(
            key = "correction__auto_capitalization",
            default = true,
        )
        // How much tap evidence autocorrect wants before replacing a word on its own (issue #295). Only
        // the silent swap is affected — every level shows the same suggestions in the strip.
        val autoCorrectStrength = enum(
            key = "correction__auto_correct_strength",
            default = AutoCorrectStrength.BALANCED,
        )
        val autoSpacePunctuation = boolean(
            key = "correction__auto_space_punctuation",
            default = false,
        )
        // The other half of the same idea (issue #329): auto-space puts a space *after* a punctuation
        // mark, this removes one the user typed *before* it. Its own switch rather than a widening of
        // auto-space, because this one rewrites what was already typed.
        val tightenPunctuationSpacing = boolean(
            key = "correction__tighten_punctuation_spacing",
            default = false,
        )
        val doubleSpacePeriod = boolean(
            key = "correction__double_space_period",
            default = true,
        )
        // What that second tap writes (issue #333). Kept apart from the switch above rather than folded
        // into it as an "off" value, so nobody's existing on/off choice has to be migrated to keep
        // meaning what it meant. The default asks the language rather than naming a character — Hindi
        // ends a sentence with the danda (issue #315).
        val doubleSpaceAction = enum(
            key = "correction__double_space_action",
            default = DoubleSpaceAction.PUNCTUATION,
        )
        val rememberCapsLockState = boolean(
            key = "correction__remember_caps_lock_state",
            default = false,
        )
    }

    val devtools = Devtools()
    inner class Devtools {
        val enabled = boolean(
            key = "devtools__enabled",
            default = false,
        )
        val showPrimaryClip = boolean(
            key = "devtools__show_primary_clip",
            default = false,
        )
        val showInputStateOverlay = boolean(
            key = "devtools__show_input_state_overlay",
            default = false,
        )
        val showSpellingOverlay = boolean(
            key = "devtools__show_spelling_overlay",
            default = false,
        )
        val showInlineAutofillOverlay = boolean(
            key = "devtools__show_inline_autofill_overlay",
            default = false,
        )
        val showKeyTouchBoundaries = boolean(
            key = "devtools__show_touch_boundaries",
            default = false,
        )
        // Makes the floating button insert as if the accessibility input connection did not exist, i.e.
        // the way it must on Android 12 and older, where that API is not there at all. Without this the
        // whole node/placeholder/paste half of the insert path (issue #314) is unreachable on a modern
        // phone — and an emulator cannot stand in for it, because the apps whose fields misreport their
        // placeholder are exactly the ones not installed there.
        val forceLegacyInsertion = boolean(
            key = "devtools__force_legacy_insertion",
            default = false,
        )
        val showDragAndDropHelpers = boolean(
            key = "devtools__show_drag_and_drop_helpers",
            default = false,
        )
        val showWindowResizeHandleBoundaries = boolean(
            key = "devtools__show_window_resize_handle_boundaries",
            default = false,
        )
    }

    val dictate = Dictate()
    inner class Dictate {
        // --- Provider keyring (multi-provider, roadmap section 4.x) ------------------------------
        // Per-provider credentials (API key + chosen models + custom base URL), keyed by provider id.
        // This is the source of truth for keys/models; transcriptionProviderId / rewordingProviderId
        // below are just the *active* pointers into this keyring. See ProviderAccounts.
        val providerAccounts = custom(
            key = "dictate__provider_accounts",
            default = ProviderAccounts.Empty,
            serializer = ProviderAccounts.Serializer,
        )
        // Guard so the one-time import of the legacy flat prefs (apiKey/transcriptionModel/… below)
        // into the keyring runs exactly once. See DictateProviderMigrator.
        val providerAccountsMigrated = boolean(
            key = "dictate__provider_accounts_migrated",
            default = false,
        )

        // Active transcription provider id, matching a ProviderRegistry id that supports speech-to-text
        // ("openai", "groq") or a "custom:<uuid>" endpoint. The actual key/model live in the keyring.
        val transcriptionProviderId = string(
            key = "dictate__transcription_provider_id",
            default = "openai",
        )

        // The languages with a transcription provider of their own (issue #541), as "de=groq,hi=custom:<uuid>";
        // every other language, and "detect", goes to the one above. Empty on every install that never used it.
        // Read through ActiveTranscription, never directly. See LanguageProviders.
        val languageProviders = string(
            key = "dictate__language_providers",
            default = "",
        )

        // The provider that takes over a dictation the active transcription provider cannot handle, as a
        // provider account id; empty is off. The on-device engine (issue #104, id "local") takes over when
        // the device is offline or the request times out; any other set-up provider (issue #455) only when
        // the active one cannot be reached at all. Either takes over from a provider that answers with an
        // error (issue #524). See TranscriptionFallback. Replaces the boolean
        // `dictate__local_fallback_enabled`, which migrate() carries over as "local".
        val transcriptionFallbackId = string(
            key = "dictate__transcription_fallback",
            default = "",
        )

        // Wear OS standalone (#106): when on, the paired watch is allowed to transcribe by itself and
        // the API key is included in the settings snapshot synced to it (stored private to the watch app).
        // On by default so the watch keeps working when the phone is out of range; it still tethers
        // through the phone whenever one is reachable. Turn off to keep the key strictly on the phone
        // (the watch is then tether-only and can't dictate without the phone).
        val wearStandaloneEnabled = boolean(
            key = "dictate__wear_standalone_enabled",
            default = true,
        )

        // Wear OS (#106/#130): when on, dictations made from the watch are auto-reworded like on the
        // phone — tethered dictations are reworded by the phone, standalone ones by the watch itself
        // (using the synced rewording config + auto-apply prompts). On by default.
        val wearAutoRewordingEnabled = boolean(
            key = "dictate__wear_auto_rewording_enabled",
            default = true,
        )

        // --- Network proxy (roadmap 5.6) ---------------------------------------------------------
        // Optional proxy applied to *every* provider API call (transcription, rewording, model
        // listing, connection test). Disabled by default; built into a ProxyConfig via ProxyConfig.of
        // and forwarded to OkHttp. HTTP proxies support user/password; SOCKS5 credentials are not
        // forwarded (JVM limitation). See dictateProxyConfig().
        val proxyEnabled = boolean(
            key = "dictate__proxy_enabled",
            default = false,
        )
        val proxyType = enum(
            key = "dictate__proxy_type",
            default = DictateProxyType.HTTP,
        )
        val proxyHost = string(
            key = "dictate__proxy_host",
            default = "",
        )
        val proxyPort = string(
            key = "dictate__proxy_port",
            default = "8080",
        )
        val proxyUsername = string(
            key = "dictate__proxy_username",
            default = "",
        )
        val proxyPassword = string(
            key = "dictate__proxy_password",
            default = "",
        )
        /**
         * DEPRECATED: the app-wide switch, now [dev.patrickgold.florisboard.dictate.provider.ProviderAccount.trustUserCerts]
         * per account (#383). Read once by the migrator, which turns it off; never for a live call.
         */
        val trustUserCertificates = boolean(
            key = "dictate__trust_user_certificates",
            default = false,
        )
        /**
         * Seconds a request may go without a byte before it counts as failed (issue #337).
         *
         * One number for both halves of the wait — the gap between bytes and the budget for the whole
         * call — because they are the same question to the person waiting, and telling the two apart
         * takes knowing how OkHttp works. Two minutes is right for a cloud provider; the reason this is
         * adjustable at all is the self-hosted end of the range, where a model on a slow machine can
         * think for longer than that before it answers. Uploads are not capped by this: while bytes are
         * moving, every one of them starts the clock again.
         *
         * It also ends the automatic retries: once a request has been going this long, it fails rather
         * than starting another attempt, which the resend chip leaves to the user (#438).
         *
         * The file import ignores anything lower than its own, more generous limits — a screen with a
         * cancel button on it is not the place to give up early.
         */
        val requestTimeout = int(
            key = "dictate__request_timeout",
            default = 120,
        )

        // --- DEPRECATED flat credential prefs (migration source only) ----------------------------
        // Kept solely so DictateProviderMigrator can copy them into the keyring once. Do not read these
        // for live calls anymore – use providerAccounts[transcriptionProviderId].
        @Deprecated("Migrated into providerAccounts; read the keyring instead.")
        val apiKey = string(
            key = "dictate__api_key",
            default = "",
        )
        @Deprecated("Migrated into providerAccounts; read the keyring instead.")
        val transcriptionModel = string(
            key = "dictate__transcription_model",
            default = "",
        )
        @Deprecated("Migrated into providerAccounts; read the keyring instead.")
        val customBaseUrl = string(
            key = "dictate__custom_base_url",
            default = "",
        )
        // Pause/duck other apps' audio while recording (default on, as in the legacy Dictate).
        val audioFocus = boolean(
            key = "dictate__audio_focus",
            default = true,
        )
        // Route recording through a connected Bluetooth (SCO) microphone when available.
        val useBluetoothMic = boolean(
            key = "dictate__use_bluetooth_mic",
            default = false,
        )
        // Which audio source the recorder captures from (issue #62). Default keeps the device MIC
        // (current behavior); VOICE_RECOGNITION/UNPROCESSED skip phone audio processing that can hurt
        // transcription. Ignored on the Bluetooth-SCO path (always VOICE_COMMUNICATION).
        val audioInputSource = enum(
            key = "dictate__audio_input_source",
            default = DictateAudioSource.DEFAULT,
        )
        // Keep the screen awake while a recording is in progress (default on).
        val keepScreenAwake = boolean(
            key = "dictate__keep_screen_awake",
            default = true,
        )
        // How the recording indicator moves while dictating — the Smartbar's recording bar and the classic
        // layout's record button (issue #238). Defaults to PULSE, the red dot beating beside a time in the
        // middle of the bar: Jannis chose it over the voice-driven dot (LEVEL) and the waveform (WAVE, #371)
        // on 2026-12-28. The waveform needs the middle for itself and pushes the time to the edge. STATIC
        // removes the movement entirely for anyone who finds it distracting while speaking.
        val recordingAnimation = enum(
            key = "dictate__recording_animation",
            default = DictateRecordingAnimation.PULSE,
        )
        // Skip transcription when a local Silero VAD finds no speech in the recording, so silent clips
        // don't produce "ghost text" hallucinations or waste API credits (issue #93). Default on.
        val skipSilentRecordings = boolean(
            key = "dictate__skip_silent_recordings",
            default = true,
        )
        // Trim long internal pauses (> ~2 s of silence) out of a recording before it's uploaded, using the
        // same local Silero VAD as the silence gate (issue #232). Every spoken segment is kept in full;
        // only the dead time between them is collapsed, so a dictation with big gaps sends less audio (less
        // cost/latency) without losing a word. Default on. Ignored while long-form dictation is active — it
        // does its own segment-cutting.
        val trimSilentGaps = boolean(
            key = "dictate__trim_silent_gaps",
            default = true,
        )
        // Play the recording faster before uploading it, without raising its pitch (issue #272). Stored as
        // a percentage of the original speed: 100 = off, 150 = 1.5x, which bills two thirds of what was
        // spoken. Where #93 and #232 remove dead time, this shortens the speech itself — so it is off by
        // default: it is the only one of the three that can change what the model hears.
        val audioSpeedUpPercent = int(
            key = "dictate__audio_speed_up_percent",
            default = AudioSpeedUp.MIN_PERCENT,
        )
        // Break long *plain* transcripts into paragraphs (issue #225): once at least this many words have
        // accumulated, the next sentence end starts a new paragraph. 0 = off (default). Deterministic and
        // only applied to a pure transcript — never to reworded / auto-formatted output, which already
        // carries its own paragraphing.
        val paragraphSplitWords = int(
            key = "dictate__paragraph_split_words",
            default = 0,
        )
        // Leave the full stop off a dictation that is a single sentence (issue #468) — notes, list items,
        // chat replies. Off by default: in running text the stop belongs there. Several sentences keep every
        // mark, and a dictation right behind one puts its stop back (see FinalFullStop, DictateController.seamFor).
        val dropFinalFullStop = boolean(
            key = "dictate__drop_final_full_stop",
            default = false,
        )
        // Case a dictation's first letter for where it lands (issue #476): small in the middle of a sentence,
        // where the dictionaries write the word small; a capital after a sentence end. On by default — a
        // provider capitalises every utterance, and in the middle of a sentence that is nearly always wrong.
        // See applySeamCase, DictateController.seamFor.
        val seamCase = boolean(
            key = "dictate__seam_case",
            default = true,
        )
        // Long-press the send (mic) button while recording to transcribe with the on-device model instead
        // of the configured cloud provider (issue #228), for a quick offline one-off without digging
        // through the provider settings. Toggled from the on-device model dialog. Off by default. Only
        // applies to a plain recording — in long-form / streaming there is no plain send button to hold.
        val longPressSendLocalModel = boolean(
            key = "dictate__long_press_send_local_model",
            default = false,
        )
        // Hold-to-record instead of tap-to-start/tap-to-stop (issue #235): press and hold the mic, speak,
        // release to send — slide left to discard, slide up to latch. Long-form segmented ignores it: a
        // ten-minute dictation cannot be held down.
        //
        // ON by default since 2026-09-06. It shipped off because it takes the mic's *idle* long-press,
        // which is how you pick a file to transcribe (#88) — but that has its own way in since #301: share
        // the file to Dictate, or use the import row in the Dictate settings. Holding to speak is what
        // almost everyone reaches for; transcribing a file is the rarer errand and no longer depends on
        // this gesture. The send-button hold for the on-device model (#228) is not affected, since that
        // one is only reachable while a recording is already running.
        val pushToTalk = boolean(
            key = "dictate__push_to_talk",
            default = true,
        )
        // Guard for the one-time switch of existing users onto hold-to-record (the new default above).
        // Fires once, so a keyboard already in use ends up behaving like a fresh install rather than
        // keeping a default nobody chose; the setting is one tap away in Dictate › Recording for anyone
        // who wants the old behaviour. See DictateLegacyMigrator.migratePushToTalkDefaultIfNeeded.
        val pushToTalkDefaultMigrated = boolean(
            key = "dictate__push_to_talk_default_migrated",
            default = false,
        )
        // Minutes the on-device model may sit idle before it is unloaded from RAM to free memory (models
        // are ~100 MB up to ~700 MB). It is always also freed immediately on an Android memory-pressure
        // signal; this timer additionally covers the "keyboard alive but not dictating" window. 0 = only
        // on memory pressure (no idle timer). Default 5 minutes.
        val localModelUnloadMinutes = int(
            key = "dictate__local_model_unload_minutes",
            default = 5,
        )
        // Haptic feedback on dictation state changes (issue #166): a short buzz on record start/stop, a
        // double on transcription done, a longer one when a rewording/LLM prompt finished — so the user
        // knows blindly when to look back at the screen. Off by default. Amplitude honours the system
        // haptic intensity. Also mirrored on the watch (synced to it via DictateSyncedSettings).
        val hapticFeedback = boolean(
            key = "dictate__haptic_feedback",
            default = false,
        )
        // Start recording immediately whenever the keyboard opens on a text field (default off).
        val instantRecording = boolean(
            key = "dictate__instant_recording",
            default = false,
        )
        // When instant recording is on, still don't auto-start on number-only fields (number, phone, PIN,
        // date/time), where dictation rarely makes sense (issue #146). Default on.
        val instantRecordingSkipNumeric = boolean(
            key = "dictate__instant_recording_skip_numeric",
            default = true,
        )

        /**
         * Narrows instant recording to the one moment the user clearly meant it: having just switched
         * *to* Dictate from another keyboard (issue #224). With this off it fires on every field the
         * keyboard opens on, which as a default keyboard is most taps into most fields.
         *
         * Stored beside [instantRecording] rather than folded into one enum so that nobody's existing
         * setting has to be migrated; the settings screen presents the two as a single three-way choice.
         */
        val instantRecordingAfterSwitchOnly = boolean(
            key = "dictate__instant_recording_after_switch_only",
            default = false,
        )

        // Floating dictation button (issue #88): the in-app master toggle. The bubble only shows when
        // this is on AND the DictateAccessibilityService is enabled in the system accessibility settings
        // (the latter is the actual permission; this lets the user hide the bubble without digging into
        // system settings). Default off — opt-in feature.
        val floatingButtonEnabled = boolean(
            key = "dictate__floating_button_enabled",
            default = false,
        )
        // When the floating button comes up (issue #439): as soon as a field is selected, only while a
        // keyboard is open, or also over the Dictate keyboard. Replaces the boolean
        // `dictate__floating_button_show_with_dictate_keyboard`, which migrate() carries over.
        val floatingButtonShowWhen = enum(
            key = "dictate__floating_button_show_when",
            default = DictateFloatingButtonShowWhen.FIELD_SELECTED,
        )
        // Visual style of the floating button: a compact ring (RING) or a bubble that expands into a pill
        // with a timer + live waveform while active (PILL). See DictateFloatingButtonDesign.
        val floatingButtonDesign = enum(
            key = "dictate__floating_button_design",
            default = DictateFloatingButtonDesign.PILL,
        )
        // Overall size of the floating button (scales the skin dimensions).
        val floatingButtonSize = enum(
            key = "dictate__floating_button_size",
            default = DictateFloatingButtonSize.MEDIUM,
        )
        // Whether the floating button snaps to the nearest screen edge after being dragged. Default on;
        // turn off to leave it wherever it is dropped (still kept within the screen bounds).
        val floatingButtonSnapToEdge = boolean(
            key = "dictate__floating_button_snap_to_edge",
            default = true,
        )
        // Accent color of the floating button (idle/transcribing visuals). Defaults to the Dictate light blue.
        val floatingButtonColor = custom(
            key = "dictate__floating_button_color",
            default = Color(0xFF30B7E6),
            serializer = ColorPreferenceSerializer,
        )
        // Fade + shrink the button to a small dot after a few seconds of inactivity; tap to restore.
        val floatingButtonAutoDim = boolean(
            key = "dictate__floating_button_auto_dim",
            default = true,
        )
        // Remember the button's position separately per app.
        val floatingButtonRememberPosition = boolean(
            key = "dictate__floating_button_remember_position",
            default = true,
        )
        // The remembered positions themselves (issue #323). Each is an anchor — a side of the screen plus
        // a share of the travel — not a pixel pair, so a position keeps its meaning when the screen it was
        // made on changes shape: a rotation, a foldable opening, a move into split screen. Persisted
        // because the map used to live in the accessibility service and nowhere else, which made
        // "remember" true only until that service was next restarted.
        val floatingButtonPositions = custom(
            key = "dictate__floating_button_positions",
            default = BubbleAnchors.Empty,
            serializer = BubbleAnchors.Serializer,
        )
        // While a keyboard is on screen, the button sits on its top edge and goes where that goes (issue
        // #541). Without one it is back at its own place.
        val floatingButtonDockToKeyboard = boolean(
            key = "dictate__floating_button_dock_to_keyboard",
            default = false,
        )
        // Where on that edge: one place for all apps, since the keyboard is the same one in all of them.
        val floatingButtonDockPosition = custom(
            key = "dictate__floating_button_dock_position",
            default = BubbleAnchor.DockDefault,
            serializer = BubbleAnchor.Serializer,
        )
        // Which apps the button may appear over (issue #392). ALL by default, so the setting changes
        // nothing until someone opens it. Note the load order: the accessibility service can connect
        // before the preference store has finished loading, so the first value the bubble sees is this
        // default — it fails open, and the flow re-emits the real one a moment later.
        val floatingButtonAppScope = enum(
            key = "dictate__floating_button_app_scope",
            default = DictateFloatingButtonAppScope.ALL,
        )
        // The apps themselves. One list for both directions of floatingButtonAppScope, so switching the
        // mode keeps the selection rather than silently emptying it.
        val floatingButtonApps = custom(
            key = "dictate__floating_button_apps",
            default = BubbleApps.Empty,
            serializer = BubbleApps.Serializer,
        )
        // The small buttons beside the bubble, ticked together in one "Extra buttons" dialog
        // (BubbleSideButton). The cancel × used to be always there, so it stays on unless taken away; the
        // pause button (e-mail, 2026-10-20) is new and joins nobody's overlay unasked. Whether the bubble
        // vibrates on a tap is no longer a switch of its own: it follows the keyboard's haptic feedback.
        val floatingButtonCancelEnabled = boolean(
            key = "dictate__floating_button_cancel_enabled",
            default = true,
        )
        val floatingButtonPauseEnabled = boolean(
            key = "dictate__floating_button_pause_enabled",
            default = false,
        )
        // The mic switch among the floating button's extra buttons: moves the running recording to the
        // other microphone (phone or Bluetooth) while a Bluetooth device is connected. Off by default like
        // every other addition to the bubble (#408).
        val floatingButtonMicSwitch = boolean(
            key = "dictate__floating_button_mic_switch",
            default = false,
        )
        // Optional undo control on the floating button (issue #133): when on, an undo button appears
        // next to the bubble after a dictation and removes the last inserted text in one tap. Off by
        // default to keep the overlay minimal; needs "remember last dictation" to have something to undo.
        val floatingButtonUndoEnabled = boolean(
            key = "dictate__floating_button_undo_enabled",
            default = false,
        )
        // Safety net (issue #214): unconditionally copy every floating-button dictation to the system
        // clipboard, so nothing is lost if the accessibility insert is silently swallowed (the known
        // "green check but no text" failure) — the user can then just paste it manually. Off by default
        // because it overwrites the clipboard on every dictation (and shows a system clipboard toast on
        // some OEMs like Samsung).
        val floatingButtonCopyToClipboard = boolean(
            key = "dictate__floating_button_copy_to_clipboard",
            default = false,
        )
        // Extra entries in the menu the hold opens (issue #408), below the prompts. All off by default:
        // for a Gboard + bubble user that menu is the only route to their prompts, so nothing joins it
        // unasked. The hold is also the only free gesture the button has — #357 is why these are menu
        // entries and not a second gesture.
        //
        // The language rows (discussion #454) list the transcription languages to pick the active one from,
        // for people who dictate only through the button and had to open a keyboard to switch.
        val floatingButtonMenuLanguage = boolean(
            key = "dictate__floating_button_menu_language",
            default = false,
        )
        val floatingButtonMenuTranscribeFile = boolean(
            key = "dictate__floating_button_menu_transcribe_file",
            default = false,
        )
        val floatingButtonMenuHistory = boolean(
            key = "dictate__floating_button_menu_history",
            default = false,
        )
        val floatingButtonMenuSettings = boolean(
            key = "dictate__floating_button_menu_settings",
            default = false,
        )
        // The apps that may start and stop a dictation from outside (issue #540), each with the key it has to send.
        // Empty by default, and empty means that no command is obeyed. Left out of a backup without credentials,
        // see BackupRedaction.
        val automationApps = custom(
            key = "dictate__automation_apps",
            default = AutomationApps.Empty,
            serializer = AutomationApps.Serializer,
        )
        // --- Output behavior (roadmap section 10) ------------------------------------------------
        // Press Enter / trigger the editor action automatically after committing a transcription.
        val autoEnter = boolean(
            key = "dictate__auto_enter",
            default = false,
        )
        // Commit the transcription all at once (true) or "type" it out character by character (false).
        val instantOutput = boolean(
            key = "dictate__instant_output",
            default = true,
        )
        // Real-time (streaming) transcription (issue #128): transcribe while speaking, for providers
        // that support it (OpenAI realtime, Soniox, Deepgram, …). Global switch; falls back to batch when
        // the selected provider has no realtime support. Default off.
        val realtimeTranscription = boolean(
            key = "dictate__realtime_transcription",
            default = false,
        )
        // Whether the streaming transcript stays out of sight until the recording is stopped (issue #345).
        // The stream runs either way — this only decides whether its provisional words are typed into the
        // field as they arrive or held back and inserted in one piece at the end, which reads like a batch
        // dictation at streaming speed.
        //
        // Stored beside [realtimeTranscription] rather than folded into one enum so that nobody's existing
        // on/off choice needs migrating; false keeps exactly the behaviour realtime has always had.
        val realtimeHidePreview = boolean(
            key = "dictate__realtime_hide_preview",
            default = false,
        )
        // --- Long-form segmented dictation (issue #170) ------------------------------------------
        // Transcribe long dictations segment-by-segment in the background while you keep talking, so you
        // don't wait for one big upload at the end. OFF by default; MANUAL shows the "Next" button, AUTO
        // additionally uses Silero VAD + Smart Turn v3 at speech pauses. Keyboard and floating button (#460),
        // not for realtime / live-prompt / multimodal / system voice input.
        val longformMode = enum(
            key = "dictate__longform_mode",
            default = DictateLongformMode.OFF,
        )
        // Maximum silence (Pipecat Smart Turn stop_secs fallback) before AUTO mode cuts even when the
        // semantic classifier says the current thought may be incomplete.
        val longformAutoSplitSeconds = int(
            key = "dictate__longform_auto_split_seconds",
            default = 3,
        )
        // Opt-in semantic auto-segmentation: when on (and the model is downloaded), AUTO mode uses the
        // on-device Smart Turn v3 classifier to cut at completed thoughts instead of only on silence.
        // Off by default; the ~8 MB model is downloaded on demand, not bundled.
        val smartTurnEnabled = boolean(
            key = "dictate__smart_turn_enabled",
            default = false,
        )
        // End a recording by itself after this many seconds without speech (issue #541), 0 = never. Keyboard and
        // floating button, also in real-time; not in long-form, where a pause ends a part and not the dictation.
        val stopAfterPauseSeconds = int(
            key = "dictate__stop_after_pause_seconds",
            default = 0,
        )
        // Speed of the typewriter animation when instantOutput is off (1 = slow … 10 = fast).
        val outputSpeed = int(
            key = "dictate__output_speed",
            default = 5,
        )
        // Show a resend button when a recording failed to transcribe/reword, to retry the same audio.
        val resendButton = boolean(
            key = "dictate__resend_button",
            default = true,
        )
        // Safety net (issue #111): keep the last successful dictation around so it can be re-inserted
        // via the "Re-insert last dictation" Smartbar action after the field is cleared (rotation,
        // context switch, host app refreshing its state). When off, nothing is cached and the action
        // stays disabled. The text is stored locally (see lastDictation) until the next dictation.
        val rememberLastDictation = boolean(
            key = "dictate__remember_last_dictation",
            default = true,
        )
        // The last successfully committed dictation text, persisted so it survives the IME process being
        // killed. Overwritten by the next successful dictation; never shown directly in the UI. Empty
        // means there is nothing to re-insert. Only populated while rememberLastDictation is on.
        val lastDictation = string(
            key = "dictate__last_dictation",
            default = "",
        )
        // Interrupted recording (keyboard closed mid-recording): the audio is finalized and moved to a
        // file in filesDir so it survives the recorder/process being destroyed; these prefs are the
        // persisted marker + metadata so the "recording interrupted — send it?" offer can be restored on
        // the next keyboard open. pending=true means an interrupted-audio file is waiting.
        val interruptedAudioPending = boolean(
            key = "dictate__interrupted_audio_pending",
            default = false,
        )
        // Recorded seconds of the interrupted audio, re-credited towards the rate/donate nudges on send.
        val interruptedAudioSeconds = long(
            key = "dictate__interrupted_audio_seconds",
            default = 0L,
        )
        // Whether the interrupted recording was a live-prompt session, so sending it repeats that mode.
        val interruptedAudioLive = boolean(
            key = "dictate__interrupted_audio_live",
            default = false,
        )
        // --- Transcription history / activity log (issue #140) -----------------------------------
        // Keep a rolling, browsable log of finished dictations (transcript + metadata) so they can be
        // re-inserted, re-transcribed or reviewed later. Supersedes the single lastDictation slot for the
        // history UI; when off, nothing is logged. Never captured in incognito/password fields.
        val historyEnabled = boolean(
            key = "dictate__history_enabled",
            default = true,
        )
        // Additionally keep the source audio (WAV) of each logged dictation so a flaky transcription can be
        // replayed and re-transcribed. Off by default (privacy + disk: ~1.9 MB per recorded minute); the
        // audio lives in the app's private storage and is pruned by the byte budget below.
        val historyAudioRetention = boolean(
            key = "dictate__history_audio_retention",
            default = false,
        )
        // Cap: how many entries to keep (oldest dropped first).
        val historyMaxEntries = int(
            key = "dictate__history_max_entries",
            default = 50,
        )
        // Cap: entries older than this many days are dropped (0 = no age limit).
        val historyMaxAgeDays = int(
            key = "dictate__history_max_age_days",
            default = 30,
        )
        // Cap: total megabytes of retained audio; once exceeded, the oldest recordings' audio is dropped
        // (their transcript text is kept).
        val historyAudioBudgetMb = int(
            key = "dictate__history_audio_budget_mb",
            default = 200,
        )
        // --- Folder export (issue #379) ----------------------------------------------------------
        // A SAF tree URI we hold a persisted read+write grant on. Every finished dictation is written
        // into it as a plain .txt the moment it exists, so whatever the user already runs on that folder
        // (a sync client, a script, an agent) can pick it up. Empty = off, which is also where a revoked
        // grant lands. Deliberately not an account integration: the app writes files, it never uploads.
        val historyExportFolderUri = string(
            key = "dictate__history_export_folder_uri",
            default = "",
        )
        // Display name of that folder, so the settings row can name it without touching SAF.
        val historyExportFolderName = string(
            key = "dictate__history_export_folder_name",
            default = "",
        )
        // Also write the retained WAV next to the transcript. Only does anything while audio retention
        // is on — without it the recording is deleted as soon as it has been transcribed.
        val historyExportAudio = boolean(
            key = "dictate__history_export_audio",
            default = false,
        )
        // Epoch millis of the last write that failed (0 = none since the last success), so the settings
        // row can say so. There is no retry queue; "export everything" is the catch-up.
        val historyExportLastFailure = long(
            key = "dictate__history_export_last_failure",
            default = 0L,
        )
        // --- Lifetime dictation statistics (issue #142) ------------------------------------------
        // Never auto-reset (unlike totalAudioSeconds below, which the rate nudge clears); only the user
        // can reset them from the stats screen. Updated centrally after each successful dictation.
        val statsDictations = long(key = "dictate__stats_dictations", default = 0L)
        val statsWords = long(key = "dictate__stats_words", default = 0L)
        val statsChars = long(key = "dictate__stats_chars", default = 0L)
        val statsSpokenSeconds = long(key = "dictate__stats_spoken_seconds", default = 0L)
        val statsRewordings = long(key = "dictate__stats_rewordings", default = 0L)
        // Epoch millis of the first ever dictation (0 = none yet), for the "tracking since" line.
        val statsFirstUseEpochMs = long(key = "dictate__stats_first_use_epoch_ms", default = 0L)
        // Day-streak bookkeeping: last active day (epoch day) plus current/best consecutive-day runs.
        val statsLastDayEpoch = long(key = "dictate__stats_last_day_epoch", default = 0L)
        val statsStreakCurrent = int(key = "dictate__stats_streak_current", default = 0)
        val statsStreakBest = int(key = "dictate__stats_streak_best", default = 0)
        // Compact rolling per-day word counts for the 7-day chart: "epochDay:words;epochDay:words;…".
        val statsDaily = string(key = "dictate__stats_daily", default = "")
        // One-time milestone celebrations (issue #142). Only saved-time and dictation-count milestones,
        // shown once each in the app (never on the keyboard). Toggle lives on the stats screen.
        val statsMilestonesEnabled = boolean(key = "dictate__stats_milestones_enabled", default = true)
        val statsMilestoneTimeShown = long(key = "dictate__stats_milestone_time_shown", default = 0L)
        val statsMilestoneCountShown = long(key = "dictate__stats_milestone_count_shown", default = 0L)
        // A crossed-but-not-yet-shown milestone, consumed on next app open: "time:<min>" | "count:<n>".
        val statsPendingMilestone = string(key = "dictate__stats_pending_milestone", default = "")

        // --- Rate / Donate nudges (roadmap 9.7/9.8) ----------------------------------------------
        // Cumulative seconds of successfully transcribed *recorded* audio, used to gate the one-time
        // rate/donate prompts. Replaces the legacy usage DB (which was dropped); only this counter
        // remains. Incremented after each successful mic transcription.
        val totalAudioSeconds = long(
            key = "dictate__total_audio_seconds",
            default = 0L,
        )
        // Set once the user has acted on the rate prompt (accepted or declined), so it never reappears.
        val hasRated = boolean(
            key = "dictate__has_rated",
            default = false,
        )
        // Set once the user has acted on the donate prompt; accepting/declining donate also sets
        // hasRated, so a donor is never asked to rate afterwards (mirrors the legacy behavior).
        val hasDonated = boolean(
            key = "dictate__has_donated",
            default = false,
        )
        // Set once the "credit is running low" nudge has been shown, so it appears once per
        // depletion rather than on every keyboard open. Cleared again the moment a purchase credits
        // the wallet (see DictateCloud.store), which makes one nudge per refill cycle.
        val cloudLowCreditNudged = boolean(
            key = "dictate__cloud_low_credit_nudged",
            default = false,
        )
        // The app version whose "Dictate was updated" changelog nudge has already been shown on the
        // keyboard (Smartbar). Set when the user taps or dismisses that nudge, so it appears only once
        // per update. Empty until the first post-update nudge. Independent of the in-app dialog's
        // versionLastChangelog bookkeeping, so the two surfaces never suppress each other.
        val changelogNudgeVersion = string(
            key = "dictate__changelog_nudge_version",
            default = "",
        )
        // When the Smartbar nudge for SayOVA falls due, in epoch milliseconds. 0 until the first keyboard
        // open with no other nudge to show; that open schedules it a few days later, so it never arrives
        // together with the update notice. See DictateController.maybePromptSayova.
        val sayovaNudgeDueAt = long(
            key = "dictate__sayova_nudge_due_at",
            default = 0L,
        )
        // Set once the SayOVA nudge was tapped or waved away, so it never reappears.
        val sayovaNudgeDone = boolean(
            key = "dictate__sayova_nudge_done",
            default = false,
        )
        // The switch-off notices (#503) the user has answered, one Retirement.key per model and date,
        // comma-separated. A new date for the same model is a new key, and so news again.
        val retiringModelsTold = string(
            key = "dictate__retiring_models_told",
            default = "",
        )
        // Comma-separated dictation language codes the user cycles through on the recording bar
        // (see DictateLanguages; "detect" = auto-detect). Default mirrors the legacy app.
        val inputLanguages = string(
            key = "dictate__input_languages",
            default = "detect,en",
        )
        // The currently active dictation language code; persists across sessions and is switched
        // from the recording bar's language chip.
        val activeInputLanguage = string(
            key = "dictate__active_input_language",
            default = "detect",
        )
        // The language a shared file is transcribed in, once one has been picked on the share screen
        // (issue #461). Blank until then, which means the active dictation language, as before. Its own
        // value because a shared voice message is somebody else speaking: the keyboard's language says
        // what the user dictates in, not what they are sent.
        val importLanguage = string(
            key = "dictate__import_language",
            default = "",
        )
        // Switching the keyboard's language also switches the dictation language, when that language is
        // one of inputLanguages (issue #431). Off by default: #347 settled that a layout says nothing
        // about the spoken language for most people, so this is for the ones for whom it does. Acts on
        // the switch only — never on opening the keyboard — so a language picked by hand stays picked.
        val languageFollowsKeyboard = boolean(
            key = "dictate__language_follows_keyboard",
            default = false,
        )
        // Guard so the one-time seeding of the device/system dictation language (added on top of the
        // default detect,en) runs only once on a fresh install. See
        // DictateLegacyMigrator.seedDeviceLanguageIfNeeded.
        val inputLanguagesSeeded = boolean(
            key = "dictate__input_languages_seeded",
            default = false,
        )
        // Guard so the one-time import from the legacy Dictate SharedPreferences runs only once.
        val legacyImported = boolean(
            key = "dictate__legacy_imported",
            default = false,
        )
        // Guard for the one-time injection of the AI prompt-panel Smartbar action (DICTATE_PROMPTS) into
        // arrangements saved before it existed.
        val promptsActionMigrated = boolean(
            key = "dictate__prompts_action_migrated",
            default = false,
        )
        // Guard for the one-time *removal* of the live-prompt Smartbar action: the live prompt is now a
        // chip inside the prompt panel/row, so it no longer ships as a separate Smartbar button. Strips
        // any previously-injected DICTATE_LIVE_PROMPT action from saved arrangements exactly once.
        val livePromptActionRemoved = boolean(
            key = "dictate__live_prompt_action_removed",
            default = false,
        )
        // Guard for the one-time switch of existing users to the always-on prompt ROW layout (the new
        // default). Fires once so users who were on PANEL land on ROW after the update; they can switch
        // back any time. See DictateLegacyMigrator.migratePromptsLayoutToRowIfNeeded.
        val promptsLayoutRowMigrated = boolean(
            key = "dictate__prompts_layout_row_migrated",
            default = false,
        )
        // Guard for the one-time re-engagement reset shipped with the 4.0.0 relaunch: existing users
        // (who had already rated/donated, or whose audio counter was long past the thresholds) are
        // given the rate & donate nudges one more time so they can react to the new app. Clears
        // hasRated/hasDonated and resets totalAudioSeconds exactly once. See
        // DictateLegacyMigrator.reofferRateAndDonateIfNeeded.
        val promoReengagementDone = boolean(
            key = "dictate__promo_reengagement_done",
            default = false,
        )

        // --- Rewording / GPT (roadmap section 4) -------------------------------------------------
        // Master switch for the rewording feature (prompt chips, auto-apply, live prompt). Default
        // on, mirroring the legacy app.
        val rewordingEnabled = boolean(
            key = "dictate__rewording_enabled",
            default = true,
        )
        // The spoken command word (issue #139): a dictation opening with it runs as a live prompt
        // instead of being inserted. Blank (the default) switches the whole recognition off — there is
        // no word everyone says rarely enough to be a safe default, so the user picks their own.
        val commandTriggerWord = string(
            key = "dictate__command_trigger_word",
            default = "",
        )
        // Where a live prompt's answer goes when text was selected (#229). A saved prompt has its own
        // (PromptModel.answerPlace); a spoken one is a different instruction every time.
        val livePromptAnswerPlace = enum(
            key = "dictate__live_prompt_answer_place",
            default = AnswerPlace.REPLACE,
        )
        // The old global reasoning effort (#141). Since 2026-11-04 each account holds its own
        // (ProviderAccount.chatReasoning); this is only read once, by migrateReasoningToAccountsIfNeeded,
        // which then resets it to OFF. Kept so a backup from an older version still moves into the accounts.
        val rewordingReasoningEffort = enum(
            key = "dictate__rewording_reasoning_effort",
            default = DictateReasoningEffort.OFF,
        )
        // The old global setting's Custom word (#186), migrated with it.
        val rewordingReasoningEffortCustom = string(
            key = "dictate__rewording_reasoning_effort_custom",
            default = "",
        )
        // How the rewording prompt chips are surfaced: a dedicated panel (PANEL) opened from the
        // Smartbar, or an always-on extra row pinned above the Smartbar (ROW). See DictatePromptsLayout.
        // Defaults to ROW so the prompts are immediately visible; existing users are moved to ROW once via
        // DictateLegacyMigrator.migratePromptsLayoutToRowIfNeeded.
        val promptsLayout = enum(
            key = "dictate__prompts_layout",
            default = DictatePromptsLayout.ROW,
        )
        // Classic keyboard-less "legacy" dictation layout (issue #125): OFF = modern keyboard (default);
        // LOCKED = only the legacy record-first UI; SWIPE = legacy UI as home, horizontal swipe flips to
        // the modern typing keyboard and back. See DictateLegacyLayout / LegacyDictateLayout.
        val legacyLayout = enum(
            key = "dictate__legacy_layout",
            default = DictateLegacyLayout.OFF,
        )
        // Configurable legacy action row (#183/#194): comma-separated LegacyEditAction names, arranged by
        // the user via drag-and-drop. Default reproduces the original fixed row.
        val legacyActionRow = string(
            key = "dictate__legacy_action_row",
            default = "SELECT_ALL,UNDO,REDO,CUT,COPY,PASTE,EMOJI,NUMBERS",
        )
        // How many rows of prompt/revision buttons the legacy prompt strip shows (1 or 2, issue #194/#8).
        val legacyPromptRows = int(
            key = "dictate__legacy_prompt_rows",
            default = 1,
        )
        // Characters offered by the classic layout's Enter-key long-press popup (#196): hold Enter, swipe
        // left/right to pick one, release to insert. Up to 8 individual characters (whitespace ignored);
        // empty disables the popup so Enter just inserts a newline as usual.
        val enterLongPressChars = string(
            key = "dictate__enter_long_press_chars",
            default = ".,?!:;-…",
        )
        // Chat (rewording) provider id – any chat-capable ProviderRegistry id ("openai", "groq",
        // "openrouter", … or "custom"). Independent from the transcription provider.
        val rewordingProviderId = string(
            key = "dictate__rewording_provider_id",
            default = "openai",
        )
        // --- DEPRECATED flat rewording credential prefs (migration source only) ------------------
        // Kept solely for the one-time keyring import; live calls read providerAccounts instead.
        @Deprecated("Migrated into providerAccounts; read the keyring instead.")
        val rewordingApiKey = string(
            key = "dictate__rewording_api_key",
            default = "",
        )
        @Deprecated("Migrated into providerAccounts; read the keyring instead.")
        val rewordingModel = string(
            key = "dictate__rewording_model",
            default = "",
        )
        @Deprecated("Migrated into providerAccounts; read the keyring instead.")
        val rewordingCustomBaseUrl = string(
            key = "dictate__rewording_custom_base_url",
            default = "",
        )
        // System prompt appended to every rewording request: 0 = none, 1 = predefined (be-precise),
        // 2 = custom. See DictatePromptDefaults.SELECTION_*.
        val systemPromptSelection = int(
            key = "dictate__system_prompt_selection",
            default = 1,
        )
        val systemPromptCustom = string(
            key = "dictate__system_prompt_custom",
            default = "",
        )
        // Style prompt biasing the transcription model (roadmap 2.4): 0 = none, 1 = predefined
        // per-language punctuation/capitalization sentence, 2 = custom.
        val stylePromptSelection = int(
            key = "dictate__style_prompt_selection",
            default = 1,
        )
        val stylePromptCustom = string(
            key = "dictate__style_prompt_custom",
            default = "",
        )
        // Custom vocabulary (roadmap 11.12): names/jargon appended to the transcription prompt so the
        // speech model spells them correctly. Comma- or newline-separated; empty = unused. Applied on
        // top of whatever style prompt (none/predefined/custom) is active.
        val customWords = string(
            key = "dictate__custom_words",
            default = "",
        )
        // Custom mappings (issue #129): deterministic find-and-replace applied to the finished transcript
        // before it is inserted — exact and token-free, unlike the prompt-hint customWords above.
        val customMappings = custom(
            key = "dictate__custom_mappings",
            default = DictateMappings.Empty,
            serializer = DictateMappings.Serializer,
        )
        // Run the spoken-formatting-cues → Markdown pass automatically on every transcript.
        val autoFormattingEnabled = boolean(
            key = "dictate__auto_formatting_enabled",
            default = false,
        )
    }

    /**
     * Whether word learning is actually running — the switch **and** the dictionary it writes into.
     *
     * The settings screen has always greyed the learning switch out while the internal user dictionary
     * is off, because promotion writes into exactly that dictionary and a learned word could otherwise
     * never graduate. The engine never knew about that dependency: it read the switch alone, so the
     * combination "learning on, internal dictionary off" learned words all the way into a dictionary
     * that was then not consulted — half-working in the way the comment on that screen warns about.
     *
     * Reachable for real since issue #375 turned learning on by default: anyone who had switched the
     * internal dictionary off would land in exactly that state without ever touching the learning switch.
     */
    val wordLearningIsOn: Boolean
        get() = suggestion.learnTypedWords.get() && dictionary.enableFlorisUserDictionary.get()

    val dictionary = Dictionary()
    inner class Dictionary {
        val enableSystemUserDictionary = boolean(
            key = "suggestion__enable_system_user_dictionary",
            default = true,
        )
        val enableFlorisUserDictionary = boolean(
            key = "suggestion__enable_floris_user_dictionary",
            default = true,
        )
    }

    val emoji = Emoji()
    inner class Emoji {
        val preferredSkinTone = enum(
            key = "emoji__preferred_skin_tone",
            default = EmojiSkinTone.DEFAULT,
        )
        val historyEnabled = boolean(
            key = "emoji__history_enabled",
            default = true,
        )
        val historyData = custom(
            key = "emoji__history_data",
            default = EmojiHistory.Empty,
            serializer = EmojiHistory.Serializer,
        )
        val historyPinnedUpdateStrategy = enum(
            key = "emoji__history_pinned_update_strategy",
            default = EmojiHistory.UpdateStrategy.MANUAL_SORT_PREPEND,
        )
        val historyPinnedMaxSize = int(
            key = "emoji__history_pinned_max_size",
            default = EmojiHistory.MaxSizeUnlimited,
        )
        val historyRecentUpdateStrategy = enum(
            key = "emoji__history_recent_update_strategy",
            default = EmojiHistory.UpdateStrategy.AUTO_SORT_PREPEND,
        )
        val historyRecentMaxSize = int(
            key = "emoji__history_recent_max_size",
            default = 90,
        )

        /**
         * The row of recently used emojis between the Smartbar and the keyboard (issue #340).
         *
         * Off by default on purpose: it makes the keyboard one row taller, and growing everyone's
         * keyboard unasked on an update is the kind of surprise that gets reported as a bug.
         */
        val rowEnabled = boolean(
            key = "emoji__row_enabled",
            default = false,
        )
        val suggestionEnabled = boolean(
            key = "emoji__suggestion_enabled",
            default = true,
        )
        val suggestionType = enum(
            key = "emoji__suggestion_type",
            default = EmojiSuggestionType.LEADING_COLON,
        )
        val suggestionUpdateHistory = boolean(
            key = "emoji__suggestion_update_history",
            default = true,
        )
        val suggestionCandidateShowName = boolean(
            key = "emoji__suggestion_candidate_show_name",
            default = false,
        )
        val suggestionQueryMinLength = int(
            key = "emoji__suggestion_query_min_length",
            default = 3,
        )
        val suggestionCandidateMaxCount = int(
            key = "emoji__suggestion_candidate_max_count",
            default = 5,
        )
    }

    val gif = Gif()
    inner class Gif {
        // "gif__enabled" (default off) was read by nothing but the settings summary, so GIF search ran
        // with it off. Made to work, it would have switched GIFs off for everyone who had added a key
        // without touching it; a new key that starts on keeps them working, and off now means off. The
        // old key is dropped in migrate().
        val enabled = boolean(
            key = "gif__search_enabled",
            default = true,
        )
        // Bring-your-own KLIPY API key (see KlipyGifProvider). Empty = GIF search disabled.
        val klipyApiKey = string(
            key = "gif__klipy_api_key",
            default = "",
        )
        val contentFilter = enum(
            key = "gif__content_filter",
            default = GifContentFilter.HIGH,
        )
        // Stable per-install id sent to KLIPY for relevance/localization (generated on first use).
        val customerId = string(
            key = "gif__customer_id",
            default = "",
        )
        // Recently searched terms + recently inserted GIFs, for quick re-access.
        val history = custom(
            key = "gif__history",
            default = GifHistory.Empty,
            serializer = GifHistory.Serializer,
        )
    }

    // On-device translation bar (issue #424). Both are catalog codes ("de", "zh_hant", "en"); the source
    // may also be empty, which means "detect it". The target is empty until the bar is first opened, when
    // it is set to the likeliest choice (see TranslateBarController.initialTarget) and then remembered.
    val translation = Translation()
    inner class Translation {
        val sourceLanguage = string(
            key = "translation__source_language",
            default = "",
        )
        val targetLanguage = string(
            key = "translation__target_language",
            default = "",
        )
    }

    val sticker = Sticker()
    inner class Sticker {
        // The folder the user picked, as a SAF tree URI we hold a persisted read permission on.
        // Empty = the sticker panel is off, which is also what an revoked permission falls back to.
        val folderUri = string(
            key = "sticker__folder_uri",
            default = "",
        )
        // Display name of that folder, kept so the settings row can name it without touching SAF.
        val folderName = string(
            key = "sticker__folder_name",
            default = "",
        )
        // Smallest thumbnail width in dp; the grid fits as many columns as this allows.
        val thumbnailSize = int(
            key = "sticker__thumbnail_size",
            default = 72,
        )
        val historyRecentMaxSize = int(
            key = "sticker__history_recent_max_size",
            default = 16,
        )
        // Ask for a second tap before a sticker is sent (#308). Off by default: it costs every send a
        // tap to save the occasional wrong one, which is only worth it to someone who keeps making
        // that mistake. A quick double-tap arms and confirms in one motion, so the habit survives.
        val confirmBeforeInsert = boolean(
            key = "sticker__confirm_before_insert",
            default = false,
        )
        // Favourites and recently used, per category (see StickerHistory).
        val historyData = custom(
            key = "sticker__history_data",
            default = StickerHistory.Empty,
            serializer = StickerHistory.Serializer,
        )
        // What the user decided about their packs beyond what the folder says: the order of the tabs
        // and the sticker that stands for each one. Keyed by pack name, because a renamed folder is a
        // different document id (see StickerPackSettings).
        val packSettings = custom(
            key = "sticker__pack_settings",
            default = StickerPackSettings.Empty,
            serializer = StickerPackSettings.Serializer,
        )
    }

    val gestures = Gestures()
    inner class Gestures {
        val swipeUp = enum(
            key = "gestures__swipe_up",
            default = SwipeAction.SHIFT,
        )
        val swipeDown = enum(
            key = "gestures__swipe_down",
            default = SwipeAction.HIDE_KEYBOARD,
        )
        // Off by default (issue #418), where FlorisBoard switched the language. That default was harmless
        // while a swipe hardly ever fired; since the swipe commits under the finger (#327) it fires every
        // time, so a thumb sliding sideways over the letters changed the language by accident. Anyone with
        // two or more languages has the globe on the utility key anyway.
        val swipeLeft = enum(
            key = "gestures__swipe_left",
            default = SwipeAction.NO_ACTION,
        )
        val swipeRight = enum(
            key = "gestures__swipe_right",
            default = SwipeAction.NO_ACTION,
        )
        // Up and down default to a cursor move, where up used to do nothing at all (issue #364): the
        // vertical glide they switch on is the other half of the one left/right have had all along, and a
        // trackpad that only goes sideways was the complaint that asked for it.
        val spaceBarSwipeUp = enum(
            key = "gestures__space_bar_swipe_up",
            default = SwipeAction.MOVE_CURSOR_UP,
        )
        val spaceBarSwipeDown = enum(
            key = "gestures__space_bar_swipe_down",
            default = SwipeAction.MOVE_CURSOR_DOWN,
        )
        val spaceBarSwipeLeft = enum(
            key = "gestures__space_bar_swipe_left",
            default = SwipeAction.MOVE_CURSOR_LEFT,
        )
        val spaceBarSwipeRight = enum(
            key = "gestures__space_bar_swipe_right",
            default = SwipeAction.MOVE_CURSOR_RIGHT,
        )
        val spaceBarLongPress = enum(
            key = "gestures__space_bar_long_press",
            default = SwipeAction.SHOW_INPUT_METHOD_PICKER,
        )
        val deleteKeySwipeLeft = enum(
            key = "gestures__delete_key_swipe_left",
            default = SwipeAction.DELETE_CHARACTERS_PRECISELY,
        )
        val deleteKeyLongPress = enum(
            key = "gestures__delete_key_long_press",
            default = SwipeAction.DELETE_CHARACTER,
        )
        // On by default (issue #366): for anyone who only taps ?123 nothing changes except that the layer
        // appears under the finger instead of on the lift, and holding it open is the gesture people arrive
        // from an iPhone expecting. Switchable all the same, because it does claim the slide off the key.
        val momentaryLayer = boolean(
            key = "gestures__momentary_layer",
            default = true,
        )
        val swipeDistanceThreshold = int(
            key = "gestures__swipe_distance_threshold",
            default = 32,
        )
        val swipeVelocityThreshold = int(
            key = "gestures__swipe_velocity_threshold",
            default = 1900,
        )
    }

    val glide = Glide()
    inner class Glide {
        val enabled = boolean(
            key = "glide__enabled",
            default = false,
        )
        val showTrail = boolean(
            key = "glide__show_trail",
            default = true,
        )
        val trailDuration = int(
            key = "glide__trail_fade_duration",
            default = 200,
        )
        val showPreview = boolean(
            key = "glide__show_preview",
            default = true,
        )
        val previewRefreshDelay = int(
            key = "glide__preview_refresh_delay",
            default = 150,
        )
        val immediateBackspaceDeletesWord = boolean(
            key = "glide__immediate_backspace_deletes_word",
            default = true,
        )
    }

    val inputFeedback = InputFeedback()
    inner class InputFeedback {
        val audioEnabled = boolean(
            key = "input_feedback__audio_enabled",
            default = true,
        )
        val audioActivationMode = enum(
            key = "input_feedback__audio_activation_mode",
            default = InputFeedbackActivationMode.RESPECT_SYSTEM_SETTINGS,
        )
        val audioVolume = int(
            key = "input_feedback__audio_volume",
            default = 50,
        )
        val audioFeatKeyPress = boolean(
            key = "input_feedback__audio_feat_key_press",
            default = true,
        )
        val audioFeatKeyLongPress = boolean(
            key = "input_feedback__audio_feat_key_long_press",
            default = false,
        )
        val audioFeatKeyRepeatedAction = boolean(
            key = "input_feedback__audio_feat_key_repeated_action",
            default = false,
        )
        val audioFeatGestureSwipe = boolean(
            key = "input_feedback__audio_feat_gesture_swipe",
            default = false,
        )
        val audioFeatGestureMovingSwipe = boolean(
            key = "input_feedback__audio_feat_gesture_moving_swipe",
            default = false,
        )

        val hapticEnabled = boolean(
            key = "input_feedback__haptic_enabled",
            default = true,
        )
        val hapticActivationMode = enum(
            key = "input_feedback__haptic_activation_mode",
            default = InputFeedbackActivationMode.RESPECT_SYSTEM_SETTINGS,
        )
        val hapticVibrationMode = enum(
            key = "input_feedback__haptic_vibration_mode",
            default = HapticVibrationMode.USE_VIBRATOR_DIRECTLY,
        )
        val hapticVibrationDuration = int(
            key = "input_feedback__haptic_vibration_duration",
            default = 10,
        )
        val hapticVibrationStrength = int(
            key = "input_feedback__haptic_vibration_strength",
            default = 5,
        )
        val hapticFeatKeyPress = boolean(
            key = "input_feedback__haptic_feat_key_press",
            default = true,
        )
        // On since issue #325. Both were off upstream, which was defensible while gesture swipes fed
        // nothing and a long press was only ever an accent popup. Now that the swipe channel reaches the
        // keyboard, and because both also carry the push-to-talk hold — start, lock, and *discard a
        // recording* — leaving them off shipped a destructive gesture you cannot feel.
        val hapticFeatKeyLongPress = boolean(
            key = "input_feedback__haptic_feat_key_long_press",
            default = true,
        )
        val hapticFeatKeyRepeatedAction = boolean(
            key = "input_feedback__haptic_feat_key_repeated_action",
            default = true,
        )
        val hapticFeatGestureSwipe = boolean(
            key = "input_feedback__haptic_feat_gesture_swipe",
            default = true,
        )
        val hapticFeatGestureMovingSwipe = boolean(
            key = "input_feedback__haptic_feat_gesture_moving_swipe",
            default = true,
        )
    }

    val internal = Internal()
    inner class Internal {
        val homeIsBetaToolboxCollapsed = boolean(
            key = "internal__home_is_beta_toolbox_collapsed_040a01",
            default = false,
        )
        val isImeSetUp = boolean(
            key = "internal__is_ime_set_up",
            default = false,
        )
        // One-shot signal set by the onboarding's optional floating-button step: completing setup flips
        // [isImeSetUp], which rebuilds the nav graph and resets the back stack to Home; this flag lets
        // FlorisAppActivity then navigate on to the floating-button settings once that reset has settled.
        val openFloatingButtonAfterSetup = boolean(
            key = "internal__open_floating_button_after_setup",
            default = false,
        )
        // Newline-separated most-recent settings-search queries (newest first), for the search screen's
        // recent-search chips (issue #187).
        val settingsSearchHistory = string(
            key = "internal__settings_search_history",
            default = "",
        )
        val versionOnInstall = string(
            key = "internal__version_on_install",
            default = VersionName.DEFAULT_RAW,
        )
        val versionLastUse = string(
            key = "internal__version_last_use",
            default = VersionName.DEFAULT_RAW,
        )
        val versionLastChangelog = string(
            key = "internal__version_last_changelog",
            default = VersionName.DEFAULT_RAW,
        )
        val versionLastWhatsNew = string(
            key = "internal__version_last_whats_new",
            default = VersionName.DEFAULT_RAW,
        )
        val notificationPermissionState = enum(
            key = "internal__notification_permission_state",
            default = NotificationPermissionState.NOT_SET,
        )
    }

    val keyboard = Keyboard()
    inner class Keyboard {
        val windowConfig = custom(
            key = "keyboard__window_config",
            default = emptyMap(),
            serializer = ImeWindowConfig.ByTypeSerializer,
        )
        val numberRow = boolean(
            key = "keyboard__number_row",
            default = false,
        )
        val hintedNumberRowEnabled = boolean(
            key = "keyboard__hinted_number_row_enabled",
            default = true,
        )
        val hintedNumberRowMode = enum(
            key = "keyboard__hinted_number_row_mode",
            default = KeyHintMode.SMART_PRIORITY,
        )
        val hintedSymbolsEnabled = boolean(
            key = "keyboard__hinted_symbols_enabled",
            default = true,
        )
        val hintedSymbolsMode = enum(
            key = "keyboard__hinted_symbols_mode",
            default = KeyHintMode.SMART_PRIORITY,
        )
        /**
         * Whether both symbol pages are the user's own (issue #342), in every language. What is on them
         * is not a preference but a file of its own, see [dev.patrickgold.florisboard.dictate.symbols.CustomSymbolsStore].
         */
        val customSymbolsEnabled = boolean(
            key = "keyboard__custom_symbols_enabled",
            default = false,
        )
        val utilityKeyEnabled = boolean(
            key = "keyboard__utility_key_enabled",
            default = true,
        )
        val utilityKeyAction = enum(
            key = "keyboard__utility_key_action",
            default = UtilityKeyAction.DYNAMIC_SWITCH_LANGUAGE_EMOJIS,
        )
        val spaceBarMode = enum(
            key = "keyboard__space_bar_display_mode",
            default = SpaceBarMode.CURRENT_LANGUAGE,
        )
        val capitalizationBehavior = enum(
            key = "keyboard__capitalization_behavior",
            default = CapitalizationBehavior.CAPSLOCK_BY_DOUBLE_TAP,
        )
        val fontSizeMultiplierPortrait = int(
            key = "keyboard__font_size_multiplier_portrait",
            default = 100,
        )
        val fontSizeMultiplierLandscape = int(
            key = "keyboard__font_size_multiplier_landscape",
            default = 100,
        )
        val landscapeInputUiMode = enum(
            key = "keyboard__landscape_input_ui_mode",
            default = LandscapeInputUiMode.DYNAMICALLY_SHOW,
        )
        val keySpacingVertical = int(
            key = "keyboard__key_spacing_vertical",
            default = 100,
        )
        val keySpacingHorizontal = int(
            key = "keyboard__key_spacing_horizontal",
            default = 100,
        )
        val popupEnabled = boolean(
            key = "keyboard__popup_enabled",
            default = true,
        )
        val mergeHintPopupsEnabled = boolean(
            key = "keyboard__merge_hint_popups_enabled",
            default = false,
        )
        val longPressDelay = int(
            key = "keyboard__long_press_delay",
            default = 300,
        )
        val spaceBarSwitchesToCharacters = boolean(
            key = "keyboard__space_bar_switches_to_characters",
            default = true,
        )
        // Enter as a hardware keyboard's Enter (KEYCODE_ENTER) wherever it would otherwise type a line break.
        // A terminal runs its line only on that key and reads a typed "\n" as Ctrl+J. Off by default: an app
        // with "Enter sends" for hardware keyboards would send on it. While on, the long-press entry of Enter
        // types the line break instead (see KeyboardManager.handleEnter).
        val enterSendsKeyPress = boolean(
            key = "keyboard__enter_sends_key_press",
            default = false,
        )
        val incognitoDisplayMode = enum(
            key = "keyboard__incognito_indicator",
            default = IncognitoDisplayMode.DISPLAY_BEHIND_KEYBOARD,
        )

        fun keyHintConfiguration(): KeyHintConfiguration {
            return KeyHintConfiguration(
                numberHintMode = when {
                    hintedNumberRowEnabled.get() -> hintedNumberRowMode.get()
                    else -> KeyHintMode.DISABLED
                },
                symbolHintMode = when {
                    hintedSymbolsEnabled.get() -> hintedSymbolsMode.get()
                    else -> KeyHintMode.DISABLED
                },
                mergeHintPopups = mergeHintPopupsEnabled.get(),
            )
        }
    }

    val localization = Localization()
    inner class Localization {
        val displayLanguageNamesIn = enum(
            key = "localization__display_language_names_in",
            default = DisplayLanguageNamesIn.SYSTEM_LOCALE,
        )
        val displayKeyboardLabelsInSubtypeLanguage = boolean(
            key = "localization__display_keyboard_labels_in_subtype_language",
            default = false,
        )
        val activeSubtypeId = long(
            key = "localization__active_subtype_id",
            default = Subtype.DEFAULT.id,
        )
        val subtypes = string(
            key = "localization__subtypes",
            default = "[]",
        )
        // One-time guard: existing Hindi subtypes were saved with the old character layout and the
        // Devanagari digit row, neither of which the preset asks for any more (issue #315). See
        // DictateLegacyMigrator.migrateHindiDefaultsIfNeeded.
        val hindiDefaultsMigrated = boolean(
            key = "localization__hindi_defaults_migrated",
            default = false,
        )
        // One-time guard: French subtypes saved before the "french" punctuation rule existed still name
        // "default", which would let punctuation tightening eat the space French wants before ? ! ; :
        // (issue #329). See DictateLegacyMigrator.migrateFrenchPunctuationRuleIfNeeded.
        val frenchPunctuationMigrated = boolean(
            key = "localization__french_punctuation_migrated",
            default = false,
        )
        val devanagariPunctuationMigrated = boolean(
            key = "localization__devanagari_punctuation_migrated",
            default = false,
        )
    }

    val other = Other()
    inner class Other {
        val settingsTheme = enum(
            key = "other__settings_theme",
            default = AppTheme.AUTO,
        )
        val accentColor = custom(
            key = "other__accent_color",
            default = Color(0xFF30B7E6), // Dictate light blue
            serializer = ColorPreferenceSerializer,
        )
        val settingsLanguage = string(
            key = "other__settings_language",
            default = "auto",
        )
        val showAppIcon = boolean(
            key = "other__show_app_icon",
            default = true,
        )
    }

    val physicalKeyboard = PhysicalKeyboard()
    inner class PhysicalKeyboard {
        val showOnScreenKeyboard = boolean(
            key = "physical_keyboard__show_on_screen_keyboard",
            default = false,
        )
    }

    val smartbar = Smartbar()
    inner class Smartbar {
        val enabled = boolean(
            key = "smartbar__enabled",
            default = true,
        )
        val layout = enum(
            key = "smartbar__layout",
            default = SmartbarLayout.SUGGESTIONS_ACTIONS_SHARED,
        )
        val actionArrangement = custom(
            key = "smartbar__action_arrangement",
            default = QuickActionArrangement.Default,
            serializer = QuickActionArrangement.Serializer,
        )
        // Which action each Smartbar button runs when it is held (issue #385). Its own preference
        // rather than a field on the arrangement above: a pairing moves nothing, so the arrangement's
        // three lists — and everything that migrates them — stay exactly as they were.
        val actionSecondActions = custom(
            key = "smartbar__action_second_actions",
            default = QuickActionSecondActions.Default,
            serializer = QuickActionSecondActions.Serializer,
        )
        val flipToggles = boolean(
            key = "smartbar__flip_toggles",
            default = false,
        )
        val sharedActionsExpanded = boolean(
            key = "smartbar__shared_actions_expanded",
            default = false,
        )
        @Deprecated("Always enabled due to UX issues")
        val sharedActionsAutoExpandCollapse = boolean(
            key = "smartbar__shared_actions_auto_expand_collapse",
            default = true,
        )
        val sharedActionsExpandWithAnimation = boolean(
            key = "smartbar__shared_actions_expand_with_animation",
            default = true,
        )
        val extendedActionsExpanded = boolean(
            key = "smartbar__extended_actions_expanded",
            default = false,
        )
        val extendedActionsPlacement = enum(
            key = "smartbar__extended_actions_placement",
            default = ExtendedActionsPlacement.ABOVE_CANDIDATES,
        )
        // Word and character count of the selection, in the suggestion strip (issue #335). Off by
        // default: the strip is the suggestions' place, and this borrows it for a moment.
        val selectionMetrics = boolean(
            key = "smartbar__selection_metrics",
            default = false,
        )
    }

    val spelling = Spelling()
    inner class Spelling {
        val languageMode = enum(
            key = "spelling__language_mode",
            default = SpellingLanguageMode.USE_KEYBOARD_SUBTYPES,
        )
        val useContacts = boolean(
            key = "spelling__use_contacts",
            default = true,
        )
        val useUdmEntries = boolean(
            key = "spelling__use_udm_entries",
            default = true,
        )
    }

    val suggestion = Suggestion()
    inner class Suggestion {
        val api30InlineSuggestionsEnabled = boolean(
            key = "suggestion__api30_inline_suggestions_enabled",
            default = true,
        )
        val enabled = boolean(
            key = "suggestion__enabled",
            default = true,
        )
        // Autocorrect the typed word on space/punctuation when it looks like a typo (issue #127). Gated by
        // [enabled]; on by default like other keyboards, with its own switch so suggestions can stay on
        // without autocorrect.
        val autoCorrect = boolean(
            key = "suggestion__auto_correct",
            default = true,
        )
        // Multilingual typing (issue #190): accept words from every configured keyboard language, not just
        // the active one, so a bilingual's second-language words aren't flagged as typos or autocorrected
        // away. Opt-in; leaves single-language behavior unchanged when off.
        val multilingualTyping = boolean(
            key = "suggestion__multilingual_typing",
            default = false,
        )
        // Next-word prediction from the bigram tables (issue #245). Only ever offers words once a previous
        // word exists — never on an empty field, so opening the keyboard still shows the quick actions.
        val nextWordPrediction = boolean(
            key = "suggestion__next_word_prediction",
            default = true,
        )
        // Build a personal vocabulary out of what is typed (issue #318): a word no dictionary knows is
        // remembered, offered from the second sighting and added to the personal dictionary at the third.
        //
        // **On by default since issue #375.** It shipped off, on the reasoning that a keyboard which
        // starts keeping a record of what you write is a thing to be asked about rather than told. What
        // that produced instead was a core keyboard feature nobody found: it sits three screens deep, and
        // a personal vocabulary that only switched-on users get is one most users never have. The record
        // it keeps never leaves the device, it is listed word by word in settings with a delete next to
        // each, and none of the never-learn rules move — nothing in incognito, in password fields, or
        // from anything that was not typed key by key, dictation and glide included.
        //
        // No migration key is needed for the flip: JetPref only stores what was touched, so a user who
        // switched this *off* keeps their stored `false`, and only those who never had an opinion get the
        // new default. The release that carries this says so in its what's-new, with where to turn it off.
        val learnTypedWords = boolean(
            key = "suggestion__learn_typed_words",
            default = true,
        )
        // Guard for the one-time switch of existing users onto word learning (the new default above).
        //
        // Same shape and same reasoning as `dictate__push_to_talk_default_migrated`: a keyboard already in
        // use would otherwise keep a default nobody ever chose and go on behaving differently from every
        // fresh install for as long as it exists — and this is the feature the whole personalisation story
        // rests on, so "only new installs get it" is most of the feature not existing.
        //
        // It does write over a deliberate "off", and nothing can tell that apart from a default never
        // touched. That is exactly why it belongs in the what's-new of the release that carries it: the
        // switch is one tap away in Typing › User dictionaries, the learned words are listed word by word
        // with a delete next to each, and the release has to say so plainly. Idempotent via this flag.
        val learnTypedWordsDefaultMigrated = boolean(
            key = "suggestion__learn_typed_words_default_migrated",
            default = false,
        )
        // On by default (issue #329), unlike the learning above: this one keeps no record, changes
        // nothing on its own, and only ever appears on a sum somebody has literally typed — with an
        // equals sign, or with an operator that cannot mean anything else (issue #440). Tapping it is the
        // only way anything reaches the field.
        val mathSuggestions = boolean(
            key = "suggestion__math_suggestions",
            default = true,
        )
        // Some apps set TYPE_TEXT_FLAG_NO_SUGGESTIONS on ordinary text fields — Instagram and a lot of
        // WebViews do — which takes the composing region away and with it every word suggestion and the
        // autocorrect (issue #296). Gboard and SwiftKey ignore that flag outside password fields; this
        // lets the user do the same. Off by default: an app asking for a quiet strip is taken at its word
        // until somebody says otherwise.
        val ignoreAppSuggestionBlock = boolean(
            key = "suggestion__ignore_app_suggestion_block",
            default = false,
        )
        val displayMode = enum(
            key = "suggestion__display_mode",
            default = CandidatesDisplayMode.DYNAMIC_SCROLLABLE,
        )
        val incognitoMode = enum(
            key = "suggestion__incognito_mode",
            default = IncognitoMode.DYNAMIC_ON_OFF,
        )
        // Internal pref
        val forceIncognitoModeFromDynamic = boolean(
            key = "suggestion__force_incognito_mode_from_dynamic",
            default = false,
        )
    }

    val theme = Theme()
    inner class Theme {
        val mode = enum(
            key = "theme__mode",
            default = ThemeMode.FOLLOW_SYSTEM,
        )
        val dayThemeId = custom(
            key = "theme__day_theme_id",
            default = extCoreTheme("floris_day"),
            serializer = ExtensionComponentName.Serializer,
        )
        val nightThemeId = custom(
            key = "theme__night_theme_id",
            default = extCoreTheme("floris_night"),
            serializer = ExtensionComponentName.Serializer,
        )
        val accentColor = custom(
            key = "theme__accent_color",
            default = Color(0xFF30B7E6), // Dictate light blue
            serializer = ColorPreferenceSerializer,
        )
        // What the high-contrast switch (#387) replaced, so turning it off puts the user's own themes
        // back. The switch itself is not a preference: its state is read off dayThemeId/nightThemeId,
        // so picking another theme by hand turns it off instead of leaving a stored "on" lying about
        // the keyboard someone is looking at.
        val themeIdBeforeHighContrastDay = custom(
            key = "theme__day_theme_id_before_high_contrast",
            default = extCoreTheme("floris_day"),
            serializer = ExtensionComponentName.Serializer,
        )
        val themeIdBeforeHighContrastNight = custom(
            key = "theme__night_theme_id_before_high_contrast",
            default = extCoreTheme("floris_night"),
            serializer = ExtensionComponentName.Serializer,
        )
        val sunriseTime = localTime(
            key = "theme__sunrise_time",
            default = LocalTime(6, 0),
        )
        val sunsetTime = localTime(
            key = "theme__sunset_time",
            default = LocalTime(18, 0),
        )
        val editorColorRepresentation = enum(
            key = "theme__editor_color_representation",
            default = ColorRepresentation.HEX,
        )
        val editorDisplayKbdAfterDialogs = enum(
            key = "theme__editor_display_kbd_after_dialogs",
            default = DisplayKbdAfterDialogs.REMEMBER,
        )
        val editorLevel = enum(
            key = "theme__editor_level",
            default = SnyggLevel.ADVANCED,
        )
    }

    override fun migrate(entry: PreferenceMigrationEntry): PreferenceMigrationEntry {
        return when (entry.key) {

            // The GIF switch that never switched anything; see Gif.enabled.
            "gif__enabled" -> entry.reset()

            // Migrate media prefs to emoji prefs
            // Keep migration rule until: 0.6 dev cycle
            "media__emoji_recently_used" -> {
                val emojiValues = entry.rawValue.split(";")
                val recent = emojiValues.map {
                    dev.patrickgold.florisboard.ime.media.emoji.Emoji(it, "", emptyList())
                }
                val data = EmojiHistory(emptyList(), recent)
                entry.transform(key = "emoji__history_data", rawValue = Json.encodeToString(data))
            }
            "media__emoji_recently_used_max_size" -> {
                entry.transform(key = "emoji__history_recent_max_size")
            }

            // Migrate advanced prefs to other prefs
            // Keep migration rules until: 0.7 dev cycle
            "advanced__settings_theme" -> {
                entry.transform(key = "other__settings_theme")
            }
            "advanced__accent_color" -> {
                entry.transform(key = "other__accent_color")
            }
            "advanced__settings_language" -> {
                entry.transform(key = "other__settings_language")
            }
            "advanced__show_app_icon" -> {
                entry.transform(key = "other__show_app_icon")
            }
            "advanced__incognito_mode" -> {
                entry.transform(key = "suggestion__incognito_mode")
            }
            "advanced__force_incognito_mode_from_dynamic" -> {
                entry.transform(key = "suggestion__force_incognito_mode_from_dynamic")
            }
            // Migrate clipboard suggestion prefs to clipboard
            // Keep migration rules until: 0.7 dev cycle
            "suggestion__clipboard_content_enabled" -> {
                entry.transform(key = "clipboard__suggestion_enabled")
            }
            "suggestion__clipboard_content_timeout" -> {
                entry.transform(key = "clipboard__suggestion_timeout")
            }

            //Migrate one hand mode prefs keep until: 0.7 dev cycle
            "keyboard__one_handed_mode" -> {
                if (entry.rawValue == "OFF") {
                    entry.reset()
                } else {
                    entry.keepAsIs()
                }
            }
            "smartbar__action_arrangement" -> {
                fun migrateAction(action: QuickAction): QuickAction {
                    return if (action is QuickAction.InsertKey && action.data.code == KeyCode.COMPACT_LAYOUT_TO_RIGHT) {
                        action.copy(data = TextKeyData.TOGGLE_COMPACT_LAYOUT)
                    } else {
                        action
                    }
                }

                val arrangement = QuickActionJsonConfig.decodeFromString<QuickActionArrangement>(entry.rawValue)
                var newArrangement = arrangement.copy(
                    stickyAction = arrangement.stickyAction?.let{ migrateAction(it) },
                    dynamicActions = arrangement.dynamicActions.map { migrateAction(it) },
                    hiddenActions = arrangement.hiddenActions.map { migrateAction(it) },
                )
                if (QuickAction.InsertKey(TextKeyData.LANGUAGE_SWITCH) !in newArrangement) {
                    newArrangement = newArrangement.copy(
                        dynamicActions = newArrangement.dynamicActions.plus(QuickAction.InsertKey(TextKeyData.LANGUAGE_SWITCH))
                    )
                }
                if (QuickAction.InsertKey(TextKeyData.FORWARD_DELETE) !in newArrangement) {
                    newArrangement = newArrangement.copy(
                        dynamicActions = newArrangement.dynamicActions.plus(QuickAction.InsertKey(TextKeyData.FORWARD_DELETE))
                    )
                }
                if (QuickAction.InsertKey(TextKeyData.IME_HIDE_UI) !in newArrangement) {
                    newArrangement = newArrangement.copy(
                        dynamicActions = newArrangement.dynamicActions.plus(QuickAction.InsertKey(TextKeyData.IME_HIDE_UI))
                    )
                }
                if (QuickAction.InsertKey(TextKeyData.TOGGLE_FLOATING_WINDOW) !in newArrangement) {
                    newArrangement = newArrangement.copy(
                        dynamicActions = newArrangement.dynamicActions.plus(QuickAction.InsertKey(TextKeyData.TOGGLE_FLOATING_WINDOW))
                    )
                }
                if (QuickAction.InsertKey(TextKeyData.TOGGLE_RESIZE_MODE) !in newArrangement) {
                    newArrangement = newArrangement.copy(
                        dynamicActions = newArrangement.dynamicActions.plus(QuickAction.InsertKey(TextKeyData.TOGGLE_RESIZE_MODE))
                    )
                }
                // The split keyboard (issue #362) is new, so an arrangement saved before it existed has
                // no entry for it and would never show it — the action list is the saved one, not the
                // default one.
                if (QuickAction.InsertKey(TextKeyData.SPLIT_LAYOUT) !in newArrangement) {
                    newArrangement = newArrangement.copy(
                        dynamicActions = newArrangement.dynamicActions.plus(QuickAction.InsertKey(TextKeyData.SPLIT_LAYOUT))
                    )
                }
                val json = QuickActionJsonConfig.encodeToString(newArrangement.distinct())
                entry.transform(rawValue = json)
            }

            // Migrate theme editor fine-tuning
            // Keep migration rule until: 0.6 dev cycle
            "theme__editor_display_colors_as" -> {
                val colorRepresentation = when (entry.rawValue) {
                    "RGBA" -> ColorRepresentation.RGB
                    else -> ColorRepresentation.HEX
                }
                entry.transform(
                    key = "theme__editor_color_representation",
                    rawValue = colorRepresentation.name,
                )
            }

            // Migrate clipboard history pref names
            // Keep migration rules until: 0.7 dev cycle
            "clipboard__sync_to_floris", "clipboard__sync_to_system" -> {
                entry.transform(
                    type = PreferenceType.string(),
                    rawValue = when (entry.rawValue) {
                        "true" -> ClipboardSyncBehavior.ALL_EVENTS.name
                        "false" -> ClipboardSyncBehavior.NO_EVENTS.name
                        else -> entry.rawValue
                    },
                )
            }
            "clipboard__num_history_grid_columns_portrait" -> {
                entry.transform(key = "clipboard__history_num_grid_columns_portrait")
            }
            "clipboard__num_history_grid_columns_landscape" -> {
                entry.transform(key = "clipboard__history_num_grid_columns_landscape")
            }
            "clipboard__clean_up_old" -> {
                entry.transform(key = "clipboard__history_auto_clean_old_enabled")
            }
            "clipboard__clean_up_after" -> {
                entry.transform(key = "clipboard__history_auto_clean_old_after")
            }
            "clipboard__auto_clean_sensitive" -> {
                entry.transform(key = "clipboard__history_auto_clean_sensitive_enabled")
            }
            "clipboard__auto_clean_sensitive_after" -> {
                entry.transform(key = "clipboard__history_auto_clean_sensitive_after")
            }
            "clipboard__limit_history_size" -> {
                entry.transform(key = "clipboard__history_size_limit_enabled")
            }
            "clipboard__max_history_size" -> {
                entry.transform(key = "clipboard__history_size_limit")
            }
            "clipboard__clear_primary_clip_deletes_last_item" -> {
                entry.transform(key = "clipboard__clear_primary_clip_affects_history_if_unpinned")
            }

            // Migrate key spacing rules
            // Keep migration rules until: 0.8 dev cycle
            "keyboard__key_spacing_horizontal" -> {
                if (entry.type.isFloat()) {
                    entry.reset()
                } else {
                    entry.keepAsIs()
                }
            }
            "keyboard__key_spacing_vertical" -> {
                if (entry.type.isFloat()) {
                    entry.reset()
                } else {
                    entry.keepAsIs()
                }
            }

            // The floating button's "Show with Dictate keyboard" switch became one of three entries of
            // floatingButtonShowWhen (issue #439). Runs on load and on a backup import alike.
            "dictate__floating_button_show_with_dictate_keyboard" -> {
                entry.transform(
                    type = PreferenceType.string(),
                    key = "dictate__floating_button_show_when",
                    rawValue = DictateFloatingButtonShowWhen.fromShowWithDictateKeyboard(entry.rawValue).name,
                )
            }

            // The floating button's own "Vibrate on tap" switch is gone: a tap on it now buzzes when the
            // keyboard's key presses do (Sounds & Vibration), the way the keyboard's microphone always has.
            // Nothing reads the old value any more, so it is dropped rather than carried along.
            "dictate__floating_button_haptic" -> entry.reset()

            // The floating button's Smartbar spotlight is gone (2026-11-05): since 4.2.0 it came back with
            // every feature release to exactly the people who had already waved it away, and the setup
            // wizard introduces the button to new users anyway.
            "dictate__floating_button_spotlight_version" -> entry.reset()
            // Its "New" badge in the Dictate settings went the same day, and with it the flag that cleared it.
            "dictate__floating_button_hint_seen" -> entry.reset()

            // The offline-fallback switch became one choice of the transcription fallback (issue #455):
            // switched on, it meant the on-device engine; switched off, nothing at all. Runs on load and on
            // a backup import alike.
            "dictate__local_fallback_enabled" -> {
                if (entry.rawValue == "true") {
                    entry.transform(
                        type = PreferenceType.string(),
                        key = "dictate__transcription_fallback",
                        rawValue = ProviderRegistry.LOCAL.id,
                    )
                } else {
                    entry.reset()
                }
            }

            // Default: keep entry
            else -> entry.keepAsIs()
        }
    }
}
