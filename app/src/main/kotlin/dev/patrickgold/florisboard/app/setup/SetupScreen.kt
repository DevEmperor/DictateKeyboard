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

package dev.patrickgold.florisboard.app.setup

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Adjust
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.os.ConfigurationCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.FlorisAppActivity
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.app.LocalNavController
import dev.patrickgold.florisboard.app.Routes
import dev.patrickgold.florisboard.app.settings.dictate.ProviderSetupHandoff
import dev.patrickgold.florisboard.app.settings.dictate.modelLanguagesAndSize
import dev.patrickgold.florisboard.app.settings.dictate.providerDisplayName
import dev.patrickgold.florisboard.dictate.DictateLanguages
import dev.patrickgold.florisboard.dictate.cloud.DictateCloud
import dev.patrickgold.florisboard.dictate.provider.LocalModelActivation
import dev.patrickgold.florisboard.dictate.provider.LocalModelCatalog
import dev.patrickgold.florisboard.dictate.provider.LocalModelDownloads
import dev.patrickgold.florisboard.dictate.provider.LocalModelManager
import dev.patrickgold.florisboard.dictate.provider.LocalModelSpec
import dev.patrickgold.florisboard.dictate.provider.ProviderRegistry
import dev.patrickgold.florisboard.dictate.ui.DictateWaveform
import dev.patrickgold.florisboard.lib.compose.FlorisScreen
import dev.patrickgold.florisboard.lib.util.InputMethodUtils
import dev.patrickgold.florisboard.lib.util.launchActivity
import dev.patrickgold.florisboard.lib.util.launchUrl
import dev.patrickgold.jetpref.datastore.model.collectAsState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.florisboard.lib.android.AndroidVersion
import org.florisboard.lib.compose.FlorisBulletSpacer
import org.florisboard.lib.compose.FlorisStep
import org.florisboard.lib.compose.FlorisStepLayout
import org.florisboard.lib.compose.FlorisStepLayoutScope
import org.florisboard.lib.compose.FlorisStepState
import org.florisboard.lib.compose.stringRes
import java.util.Locale

/**
 * A refused permission request that comes back sooner than this never showed its dialog. Android stops asking
 * after the second refusal and answers for the user, and nobody reads and dismisses a dialog this fast.
 */
private const val NO_DIALOG_MILLIS = 600L

/** The steps that open a [SetupPage] inside themselves. */
private val STEPS_WITH_PAGES =
    listOf(SetupFlow.Step.CHOOSE, SetupFlow.Step.TRY_IT, SetupFlow.Step.FINISH).map { it.id }

@Composable
fun SetupScreen() = FlorisScreen {
    title = stringRes(R.string.setup__title)
    navigationIconVisible = false
    scrollable = false

    content { SetupWizard() }
}

/**
 * The wizard: what this is, what transcribes, one dictated sentence, and only then the keyboard. The order and
 * what may happen by itself are [SetupFlow]'s.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SetupWizard() {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val navController = LocalNavController.current
    val scope = rememberCoroutineScope()
    val prefs by FlorisPreferenceStore

    val keyboardEnabled by InputMethodUtils.observeIsFlorisboardEnabled(foregroundOnly = true)
    val keyboardSelected by InputMethodUtils.observeIsFlorisboardSelected(foregroundOnly = true)
    val notificationState by prefs.internal.notificationPermissionState.collectAsState()

    val accounts by prefs.dictate.providerAccounts.collectAsState()
    val activeProviderId by prefs.dictate.transcriptionProviderId.collectAsState()
    // The on-device engine needs no credential but is useless without a model, so whether dictation works
    // depends on what is on disk — asked again whenever a background download lands (issue #273).
    val installedTick by LocalModelDownloads.installedTick.collectAsState()
    val canDictate = remember(accounts, activeProviderId, installedTick) {
        LocalModelActivation.canTranscribe(accounts, activeProviderId) { LocalModelManager.isInstalled(context, it) }
    }
    val running = runningModelDownload()

    // What the user said on the way through; see SetupFlow.Progress.
    var withoutMic by rememberSaveable { mutableStateOf(false) }
    var onPhoneChosen by rememberSaveable { mutableStateOf(false) }
    var triedOrSkipped by rememberSaveable { mutableStateOf(false) }
    var withoutKeyboard by rememberSaveable { mutableStateOf(false) }
    var page by rememberSaveable { mutableStateOf<SetupPage?>(null) }

    // The phone's language to start with; whoever speaks another one into it says so on the page with the models,
    // or has said so before, in a setup that is being taken up again.
    var language by rememberSaveable {
        val active = prefs.dictate.activeInputLanguage.get()
        mutableStateOf(active.takeIf { it != DictateLanguages.DETECT } ?: deviceLanguage(context))
    }
    val offer = remember(language) { LocalModelCatalog.forSetup(language) }
    var wantedModelId by rememberSaveable { mutableStateOf(offer.picks.first().id) }
    val wantedModel = LocalModelCatalog.byId(wantedModelId) ?: offer.picks.first()
    var downloadStopped by rememberSaveable { mutableStateOf(false) }
    // The one that reads a recording on this phone, whether or not the phone is what transcribes at the moment.
    val phoneModelId = remember(accounts, installedTick) {
        LocalModelManager.inUse(context, accounts.getOrEmpty(ProviderRegistry.LOCAL.id))
    }

    /**
     * Puts the language the model was picked for among those the user dictates in. A model that has to be told
     * its language gets it as the active one as well: on "detect automatically" it would take everything for
     * English. Any other one goes back to detecting when the active language is not the one that was just picked,
     * or the choice before this one would still be what an online service is told.
     */
    fun speakTo(spec: LocalModelSpec) {
        scope.launch {
            val spoken = DictateLanguages.parseSelection(prefs.dictate.inputLanguages.get()).map { it.code } + language
            prefs.dictate.inputLanguages.set(
                DictateLanguages.serializeSelection(DictateLanguages.all.filter { it.code in spoken }),
            )
            if (!spec.detectsLanguage) {
                prefs.dictate.activeInputLanguage.set(language)
            } else if (prefs.dictate.activeInputLanguage.get() != language) {
                prefs.dictate.activeInputLanguage.set(DictateLanguages.DETECT)
            }
        }
    }

    fun useModel(spec: LocalModelSpec) {
        speakTo(spec)
        scope.launch {
            prefs.dictate.providerAccounts.set(
                LocalModelActivation.select(prefs.dictate.providerAccounts.get(), spec),
            )
            prefs.dictate.transcriptionProviderId.set(ProviderRegistry.LOCAL.id)
        }
    }

    fun download(spec: LocalModelSpec) {
        speakTo(spec)
        // One at a time: whoever picks another model does not want to pay for the first one as well.
        running?.takeIf { it.modelId != spec.id }?.let { LocalModelDownloads.cancel(it.modelId) }
        // Also from the page with the models, which a setup taken up again gets to without the choice before it.
        onPhoneChosen = true
        wantedModelId = spec.id
        downloadStopped = false
        // Already there, from an earlier setup or because it has landed this very moment.
        if (LocalModelManager.isInstalled(context, spec.id)) return useModel(spec)
        LocalModelDownloads.clearError(spec.id)
        LocalModelDownloads.start(
            context, spec, chosen = true, insteadOf = activeProviderId.takeIf { canDictate },
        )
    }

    fun stopDownload(modelId: String) {
        downloadStopped = true
        LocalModelDownloads.cancel(modelId)
    }

    fun hasMic() = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED

    var micGranted by remember { mutableStateOf(hasMic()) }
    var micDenied by rememberSaveable { mutableStateOf(false) }
    var micBlocked by rememberSaveable { mutableStateOf(false) }
    var micAskedAt by remember { mutableLongStateOf(0L) }
    // It can also be granted in the system settings, which is where the wizard sends whoever refused twice.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { micGranted = hasMic() }
    val requestMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        micGranted = granted
        micDenied = !granted
        micBlocked = !granted &&
            activity?.shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO) != true &&
            SystemClock.elapsedRealtime() - micAskedAt < NO_DIALOG_MILLIS
    }

    fun askForMic() {
        if (micBlocked) {
            context.launchActivity {
                it.action = Settings.ACTION_APPLICATION_DETAILS_SETTINGS
                it.data = Uri.fromParts("package", context.packageName, null)
            }
        } else {
            micAskedAt = SystemClock.elapsedRealtime()
            requestMic.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val due = SetupFlow.stepDue(
        SetupFlow.Progress(
            micGranted = micGranted,
            withoutMic = withoutMic,
            canDictate = canDictate,
            onPhoneChosen = onPhoneChosen,
            triedOrSkipped = triedOrSkipped,
            withoutKeyboard = withoutKeyboard,
            keyboardEnabled = keyboardEnabled,
            keyboardSelected = keyboardSelected,
        ),
    ).id
    val stepState = rememberSaveable(saver = FlorisStepState.Saver) { FlorisStepState.new(init = due) }
    val furthestStep by stepState.getCurrentAuto()
    LaunchedEffect(due, furthestStep) { stepState.setCurrentAuto(due) }
    val currentStep by stepState.getCurrent()

    /**
     * Leaves the choice for the first dictation with what was chosen, also when an earlier choice has been tried
     * out already. The step is set here and not left to [due] alone, or the page the user had come back from
     * would flash up in between.
     */
    fun chosen(next: SetupFlow.Step) {
        triedOrSkipped = false
        page = null
        stepState.setCurrentAuto(next.id)
        stepState.returnToAuto()
    }

    /** A key or credit instead of the model that was on its way: nobody wants to pay for that one as well. */
    fun chosenOverPhone() {
        onPhoneChosen = false
        running?.let { LocalModelDownloads.cancel(it.modelId) }
    }

    // The phone was picked while another provider works, or another language while the model for the first one is
    // there, and the new model is still on its way. What is there goes on transcribing until it lands, but it is
    // not what the user has just asked to try out.
    val waitsForModel = onPhoneChosen && (
        activeProviderId != ProviderRegistry.LOCAL.id ||
            running?.modelId == wantedModelId && LocalModelCatalog.byId(phoneModelId)?.speaks(language) != true
        )

    val trial = rememberSetupTrial()

    // What transcribes at the moment. A sentence heard by another engine says nothing about this one, and
    // coming back from a settings screen that set one up means the page that led there has done its job.
    val engine = if (canDictate) {
        val model = if (activeProviderId == ProviderRegistry.LOCAL.id) {
            phoneModelId
        } else {
            accounts.getOrEmpty(activeProviderId).transcriptionModel
        }
        "$activeProviderId/$model"
    } else {
        null
    }
    var engineSeen by rememberSaveable { mutableStateOf(engine) }
    val engineSetUpElsewhere = remember { engine != null && engine != engineSeen }
    LaunchedEffect(Unit) {
        if (!engineSetUpElsewhere) return@LaunchedEffect
        page = null
        if (activeProviderId != ProviderRegistry.LOCAL.id) chosenOverPhone()
        if (currentStep == SetupFlow.Step.CHOOSE.id) chosen(SetupFlow.Step.TRY_IT)
    }
    LaunchedEffect(engine) {
        if (engine != engineSeen) {
            trial.reset()
            engineSeen = engine
        }
    }

    // Coming back from the credit screen via "use my own provider" lands on the key page.
    val ownKeyRequested by DictateCloud.ownKeyRequested.collectAsState()
    LaunchedEffect(ownKeyRequested) {
        if (ownKeyRequested) {
            page = SetupPage.OWN_KEY
            DictateCloud.ownKeyRequested.value = false
        }
    }

    fun closePage() {
        // The choice itself has the key card on it, the last page reaches it through the online ways.
        page = if (page == SetupPage.OWN_KEY && currentStep == SetupFlow.Step.FINISH.id) SetupPage.ONLINE else null
    }

    val pageIsOpen = page != null && currentStep in STEPS_WITH_PAGES
    BackHandler(enabled = pageIsOpen || currentStep > SetupFlow.Step.WELCOME.id) {
        if (pageIsOpen) closePage() else stepState.setCurrentManual(currentStep - 1)
    }

    // Brings the user back from the system's keyboard list the moment the keyboard is switched on there.
    val waitingForKeyboard by rememberUpdatedState(
        stepState.getCurrentAuto().value == SetupFlow.Step.ENABLE_KEYBOARD.id &&
            stepState.getCurrentManual().value == -1,
    )
    LaunchedEffect(Unit) {
        var broughtBack = false
        while (true) {
            delay(200L)
            if (!waitingForKeyboard) continue
            val isEnabled = InputMethodUtils.isFlorisboardEnabled(context)
            if (isEnabled && !broughtBack) {
                context.launchActivity(FlorisAppActivity::class) {
                    it.flags = (Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
                        or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
            }
            broughtBack = isEnabled
        }
    }

    // Finishing flips isImeSetUp and leaves for Home; the other flag makes FlorisAppActivity continue to the
    // floating button's settings from there.
    fun leave(toFloatingButton: Boolean) {
        DictateCloud.openedFromSetup = false
        scope.launch {
            if (toFloatingButton) prefs.internal.openFloatingButtonAfterSetup.set(true)
            prefs.internal.isImeSetUp.set(true)
        }
        navController.navigate(Routes.Settings.Home) {
            popUpTo(Routes.Setup.Screen) { inclusive = true }
        }
    }

    // Notifications are asked for on the way out, and whatever the answer is, the setup is over. They used to
    // be a page of their own in front of the first dictation, for something nobody misses until much later.
    val asksForNotifications =
        AndroidVersion.ATLEAST_API33_T && notificationState == NotificationPermissionState.NOT_SET
    var leavingToFloatingButton by rememberSaveable { mutableStateOf(false) }
    val requestNotifications =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            scope.launch {
                prefs.internal.notificationPermissionState.set(
                    if (granted) NotificationPermissionState.GRANTED else NotificationPermissionState.DENIED,
                )
            }
            leave(leavingToFloatingButton)
        }

    fun finish(toFloatingButton: Boolean = false) {
        if (AndroidVersion.ATLEAST_API33_T && asksForNotifications) {
            leavingToFloatingButton = toFloatingButton
            requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            leave(toFloatingButton)
        }
    }

    fun openCloud() {
        DictateCloud.openedFromSetup = true
        navController.navigate(Routes.Settings.DictateCloud)
    }

    // A server of the user's own and the full model list have a screen already. Leaving the wizard and coming
    // back is what the credit page does too.
    fun openEditor(target: String) {
        ProviderSetupHandoff.openEditorFor = target
        navController.navigate(Routes.Settings.DictateProviders)
    }

    /** What a step opens inside itself: getting a key, another model, and on the last page the online ways. */
    @Composable
    fun FlorisStepLayoutScope.OpenPage(open: SetupPage) = SetupPageContent(
        page = open,
        language = language,
        onChooseLanguage = { code ->
            if (code != language) {
                language = code
                val picks = LocalModelCatalog.forSetup(code).picks
                wantedModelId = picks.first().id
                // Its card has no button left to say so when the model at work is one of them, so this is the
                // choice, and it ends the download for the language before.
                picks.firstOrNull { it.id == phoneModelId && activeProviderId == ProviderRegistry.LOCAL.id }
                    ?.let(::download)
            }
        },
        offer = offer,
        activeModelId = phoneModelId.takeIf { activeProviderId == ProviderRegistry.LOCAL.id },
        onOpenPage = { page = it },
        onSaveKey = { providerId, key ->
            if (currentStep == SetupFlow.Step.CHOOSE.id) {
                chosen(if (canDictate) SetupFlow.Step.TRY_IT else SetupFlow.Step.CHOOSE)
            }
            chosenOverPhone()
            page = null
            scope.launch {
                prefs.dictate.providerAccounts.set(accounts.edit(providerId) { it.copy(apiKey = key.trim()) })
                prefs.dictate.transcriptionProviderId.set(providerId)
                if (ProviderRegistry.byId(providerId)?.capabilities?.chat == true) {
                    prefs.dictate.rewordingProviderId.set(providerId)
                }
            }
        },
        onOpenCloud = ::openCloud,
        onOpenEditor = ::openEditor,
        onDownloadModel = { spec ->
            page = null
            download(spec)
        },
        onUseModel = { spec ->
            page = null
            useModel(spec)
        },
    )

    val keyboardName = stringRes(R.string.floris_app_name)
    val ready = canDictate && !withoutKeyboard

    FlorisStepLayout(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        stepState = stepState,
        backLabel = stringRes(R.string.setup__nav_back),
        nextLabel = stringRes(R.string.setup__nav_next),
        // Also for a phone on its side and for split screen, where they left a strip of the page to read.
        compact = WindowInsets.isImeVisible || LocalConfiguration.current.screenHeightDp < 480,
        footer = { Footer(context) },
        steps = listOf(
            FlorisStep(
                id = SetupFlow.Step.WELCOME.id,
                title = stringRes(R.string.setup__welcome__title),
                // The app greets with its waveform rather than a glyph — the same animation the "What's new"
                // tour opens with, so the two screens rhyme from the first second.
                art = { SetupWelcomeWave() },
            ) {
                StepText(stringRes(R.string.setup__welcome__text))
                if (micDenied && !micGranted) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = stringRes(
                            if (micBlocked) {
                                R.string.setup__welcome__mic_blocked
                            } else {
                                R.string.setup__grant_mic_permission__description
                            },
                        ),
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                    )
                }
                StepButton(
                    label = stringRes(
                        when {
                            micGranted || !micDenied -> R.string.setup__welcome__btn
                            micBlocked -> R.string.setup__enable_ime__open_settings_btn
                            else -> R.string.setup__grant_mic_permission__btn
                        },
                    ),
                ) {
                    if (micGranted) stepState.returnToAuto() else askForMic()
                }
                if (micDenied && !micGranted) {
                    QuietButton(stringRes(R.string.setup__welcome__without_mic_btn)) {
                        withoutMic = true
                        stepState.returnToAuto()
                    }
                }
            },
            FlorisStep(
                id = SetupFlow.Step.CHOOSE.id,
                title = pageTitle(page, stringRes(R.string.setup__provider__title)),
                onBack = if (page != null) ::closePage else null,
            ) {
                ScrollToTopOn(page)
                page?.let {
                    OpenPage(it)
                    return@FlorisStep
                }
                ChooseWay(
                    model = wantedModel,
                    weakLanguage = if (offer.weak) DictateLanguages.of(language).displayName() else null,
                    onPhone = {
                        onPhoneChosen = true
                        chosen(SetupFlow.Step.TRY_IT)
                        // With nothing in the way it starts right here: whoever goes on without the microphone
                        // never gets to see the page that would start it.
                        if (downloadObstacle(context, wantedModel) == null) download(wantedModel)
                    },
                    onCloud = ::openCloud,
                    onOwnKey = { page = SetupPage.OWN_KEY },
                    onServer = { openEditor(ProviderSetupHandoff.ADD_CUSTOM) },
                )
                QuietButton(stringRes(R.string.setup__provider__skip_btn)) {
                    triedOrSkipped = true
                    stepState.returnToAuto()
                }
            },
            FlorisStep(
                id = SetupFlow.Step.TRY_IT.id,
                title = pageTitle(page, stringRes(R.string.setup__try__title)),
                onBack = if (page != null) ::closePage else null,
            ) {
                ScrollToTopOn(page)
                page?.let {
                    OpenPage(it)
                    return@FlorisStep
                }
                TryItPage(
                    trial = trial,
                    onPhoneChosen = onPhoneChosen,
                    canDictate = canDictate && !waitsForModel,
                    onPhone = activeProviderId == ProviderRegistry.LOCAL.id,
                    engineName = engineName(
                        activeProviderId,
                        providerDisplayName(activeProviderId, accounts),
                        phoneModelId,
                    ),
                    model = wantedModel,
                    downloadStopped = downloadStopped,
                    keyboardReady = keyboardSelected || withoutKeyboard,
                    onDownload = { download(wantedModel) },
                    onStopDownload = ::stopDownload,
                    onMicTap = { if (micGranted) trial.onMicTap() else askForMic() },
                    onContinue = {
                        trial.cancel()
                        triedOrSkipped = true
                        stepState.returnToAuto()
                    },
                    onOtherModel = { page = SetupPage.ON_DEVICE },
                    onOtherWay = {
                        trial.cancel()
                        stepState.setCurrentManual(SetupFlow.Step.CHOOSE.id)
                    },
                )
            },
            FlorisStep(
                id = SetupFlow.Step.ENABLE_KEYBOARD.id,
                title = stringRes(R.string.setup__enable_ime__title),
                icon = Icons.Default.Keyboard,
            ) {
                // The list has a second entry of ours, the voice input for other keyboards, and the one name the
                // user has seen so far is on neither of them.
                StepText(
                    stringRes(
                        R.string.setup__enable_ime__text,
                        "keyboard" to keyboardName,
                        "voice_input" to stringRes(R.string.dictate__voice_ime_label),
                    ),
                )
                StepButton(label = stringRes(R.string.setup__enable_ime__open_settings_btn)) {
                    InputMethodUtils.showImeEnablerActivity(context)
                }
                QuietButton(stringRes(R.string.setup__enable_ime__only_button_btn)) {
                    withoutKeyboard = true
                    stepState.returnToAuto()
                }
            },
            FlorisStep(
                id = SetupFlow.Step.SELECT_KEYBOARD.id,
                title = stringRes(R.string.setup__select_ime__title),
                icon = Icons.Default.SwapHoriz,
            ) {
                StepText(stringRes(R.string.setup__select_ime__description))
                StepButton(label = stringRes(R.string.setup__select_ime__switch_keyboard_btn)) {
                    withoutKeyboard = false
                    InputMethodUtils.showImePicker(context)
                }
            },
            FlorisStep(
                id = SetupFlow.Step.FINISH.id,
                title = pageTitle(
                    page,
                    stringRes(if (ready) R.string.setup__finish_up__title else R.string.setup__finish__almost_title),
                ),
                icon = when {
                    page != null -> null
                    ready -> Icons.Default.Celebration
                    withoutKeyboard -> Icons.Default.Adjust
                    else -> Icons.Default.Download
                },
                onBack = if (page != null) ::closePage else null,
            ) {
                ScrollToTopOn(page)
                page?.let {
                    OpenPage(it)
                    return@FlorisStep
                }
                FinishPage(
                    canDictate = canDictate,
                    withoutKeyboard = withoutKeyboard,
                    running = running,
                    // Only beside the small model: someone with a provider of their own has decided already.
                    betterModel = offer.picks.getOrNull(1)?.takeIf {
                        canDictate && running == null && activeProviderId == ProviderRegistry.LOCAL.id &&
                            phoneModelId == offer.picks.first().id
                    },
                    offersOnline = !canDictate || activeProviderId == ProviderRegistry.LOCAL.id,
                    asksForNotifications = asksForNotifications,
                    onStopDownload = ::stopDownload,
                    // Starts over from what is missing, the microphone included.
                    onSetUpSpeech = {
                        withoutMic = false
                        onPhoneChosen = false
                        chosen(if (micGranted) SetupFlow.Step.CHOOSE else SetupFlow.Step.WELCOME)
                    },
                    onOpenPage = { page = it },
                    onFinish = ::finish,
                )
            },
        ),
    )
}

/**
 * The last page. The keyboard gets tried out right here, and what it could do beyond this comes below the
 * button that ends the setup: nobody has to read it, and by now it can be judged.
 */
@Composable
private fun FlorisStepLayoutScope.FinishPage(
    canDictate: Boolean,
    withoutKeyboard: Boolean,
    running: LocalModelDownloads.State?,
    betterModel: LocalModelSpec?,
    offersOnline: Boolean,
    asksForNotifications: Boolean,
    onStopDownload: (modelId: String) -> Unit,
    onSetUpSpeech: () -> Unit,
    onOpenPage: (SetupPage) -> Unit,
    onFinish: (toFloatingButton: Boolean) -> Unit,
) {
    val nothingYet = !canDictate && running == null
    if (nothingYet) {
        StepText(stringRes(R.string.setup__finish__missing_text))
        StepButton(label = stringRes(R.string.setup__finish__missing_btn), onClick = onSetUpSpeech)
        Spacer(modifier = Modifier.height(16.dp))
    }
    if (!canDictate && running != null) {
        StepText(stringRes(R.string.setup__finish__downloading_text))
        Spacer(modifier = Modifier.height(12.dp))
    }
    running?.let {
        ModelDownloadCard(it, onCancel = { onStopDownload(it.modelId) })
        Spacer(modifier = Modifier.height(16.dp))
    }

    if (withoutKeyboard) {
        StepText(stringRes(R.string.setup__floating_button__intro))
        Spacer(modifier = Modifier.height(8.dp))
        StepText(stringRes(R.string.setup__floating_button__accessibility_note))
        StepButton(label = stringRes(R.string.setup__floating_button__btn)) { onFinish(true) }
        QuietButton(stringRes(R.string.setup__finish_up__finish_btn)) { onFinish(false) }
    } else {
        if (canDictate) {
            var tried by rememberSaveable { mutableStateOf("") }
            StepText(stringRes(R.string.setup__finish__try_text))
            OutlinedTextField(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                value = tried,
                onValueChange = { tried = it },
                placeholder = { Text(stringRes(R.string.setup__finish__field_hint)) },
                minLines = 2,
            )
        }
        if (nothingYet) {
            QuietButton(stringRes(R.string.setup__finish_up__finish_btn)) { onFinish(false) }
        } else {
            StepButton(label = stringRes(R.string.setup__finish_up__finish_btn)) { onFinish(false) }
        }
    }
    if (asksForNotifications) SmallPrint(stringRes(R.string.setup__finish__notifications_note))

    val extras = buildList<@Composable () -> Unit> {
        if (!withoutKeyboard) add {
            MoreWayRow(
                icon = Icons.Default.Adjust,
                title = stringRes(R.string.dictate__floating_button_title),
                body = stringRes(R.string.setup__floating_button__intro),
                onClick = { onFinish(true) },
            )
        }
        if (betterModel != null) add {
            MoreWayRow(
                icon = Icons.Default.Download,
                title = stringRes(R.string.setup__finish__model_title),
                body = stringRes(R.string.setup__finish__model_body, "model" to modelLanguagesAndSize(betterModel)),
                onClick = { onOpenPage(SetupPage.ON_DEVICE) },
            )
        }
        if (offersOnline) add {
            MoreWayRow(
                icon = Icons.Default.Cloud,
                title = stringRes(R.string.setup__finish__online_title),
                body = stringRes(R.string.setup__finish__online_body),
                onClick = { onOpenPage(SetupPage.ONLINE) },
            )
        }
    }
    if (extras.isEmpty()) return
    Text(
        text = stringRes(R.string.setup__finish__options_title),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 28.dp, bottom = 8.dp),
    )
    Card(modifier = Modifier.fillMaxWidth()) {
        Column {
            extras.forEachIndexed { index, row ->
                if (index > 0) HorizontalDivider()
                row()
            }
        }
    }
}

/** What a button is about to set off, right below it. */
@Composable
private fun SmallPrint(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun Footer(context: Context) {
    Spacer(modifier = Modifier.height(16.dp))
    // A FlowRow, because a Row broke the second link in the middle of its word on a narrow phone with large text.
    FlowRow(
        modifier = Modifier
            .fillMaxWidth(),
        itemVerticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        val linkPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
        val privacyPolicyUrl = stringRes(R.string.florisboard__privacy_policy_url)
        TextButton(onClick = { context.launchUrl(privacyPolicyUrl) }, contentPadding = linkPadding) {
            Text(text = stringRes(R.string.setup__footer__privacy_policy))
        }
        FlorisBulletSpacer()
        val repositoryUrl = stringRes(R.string.florisboard__repo_url)
        TextButton(onClick = { context.launchUrl(repositoryUrl) }, contentPadding = linkPadding) {
            Text(text = stringRes(R.string.setup__footer__repository))
        }
    }
}

/**
 * The welcome: Dictate's waveform, the same one the "What's new" tour opens with.
 *
 * Chosen over the cloud orb deliberately. The orb is one of several floating-button skins and only
 * some users ever see it, so as a first impression it promises a look the app may not have. The
 * waveform is Dictate's general picture of itself — it says "this listens" without committing to a
 * skin, and it follows the user's own accent colour.
 *
 * This one loops, unlike the plates on the other steps: it is the page's subject rather than its
 * decoration, and a frozen equaliser would look broken.
 */
@Composable
private fun SetupWelcomeWave() {
    DictateWaveform(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .height(96.dp),
    )
}

/** The caption under the trial's microphone: which provider, or which model and that it stays on the phone. */
@Composable
private fun engineName(providerId: String, providerName: String, phoneModelId: String): String {
    if (providerId != ProviderRegistry.LOCAL.id) return providerName
    return listOfNotNull(LocalModelCatalog.byId(phoneModelId)?.displayName, stringRes(R.string.setup__provider__choice_local_title))
        .joinToString(" · ")
}

/**
 * The phone's own language as a [DictateLanguages] code — the best guess at what is going to be spoken, since the
 * keyboard's subtypes have not been chosen at this point either. English where Dictate knows no such language.
 */
private fun deviceLanguage(context: Context): String {
    val locale = ConfigurationCompat.getLocales(context.resources.configuration)[0] ?: Locale.getDefault()
    return DictateLanguages.matchDevice(locale)?.code ?: "en"
}
