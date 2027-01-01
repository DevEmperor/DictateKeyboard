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

package dev.patrickgold.florisboard

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.util.Log
import androidx.core.os.UserManagerCompat
import dev.patrickgold.florisboard.app.FlorisPreferenceModel
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.app.PreferenceRecovery
import dev.patrickgold.florisboard.dictate.data.prefs.DictateLegacyMigrator
import dev.patrickgold.florisboard.dictate.provider.LocalModelCatalog
import dev.patrickgold.florisboard.dictate.wear.DictateWearPublisher
import dev.patrickgold.florisboard.ime.clipboard.ClipboardManager
import dev.patrickgold.florisboard.ime.core.SubtypeManager
import dev.patrickgold.florisboard.ime.dictionary.DictionaryManager
import dev.patrickgold.florisboard.ime.editor.EditorInstance
import dev.patrickgold.florisboard.ime.keyboard.KeyboardManager
import dev.patrickgold.florisboard.ime.media.emoji.FlorisEmojiCompat
import dev.patrickgold.florisboard.ime.nlp.NlpManager
import dev.patrickgold.florisboard.ime.text.gestures.GlideTypingManager
import dev.patrickgold.florisboard.ime.theme.ThemeManager
import dev.patrickgold.florisboard.lib.cache.CacheManager
import dev.patrickgold.florisboard.lib.crashutility.CrashUtility
import dev.patrickgold.florisboard.lib.devtools.Flog
import dev.patrickgold.florisboard.lib.devtools.LogTopic
import dev.patrickgold.florisboard.lib.devtools.flogError
import dev.patrickgold.florisboard.lib.ext.ExtensionManager
import dev.patrickgold.jetpref.datastore.runtime.initAndroid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.florisboard.lib.kotlin.io.deleteContentsRecursively
import org.florisboard.lib.kotlin.tryOrNull
import java.lang.ref.WeakReference

/**
 * Global weak reference for the [FlorisApplication] class. This is needed as in certain scenarios an application
 * reference is needed, but the Android framework hasn't finished setting up
 */
private var FlorisApplicationReference = WeakReference<FlorisApplication?>(null)

@Suppress("unused")
class FlorisApplication : Application() {
    private val mainHandler by lazy { Handler(mainLooper) }
    private val scope = CoroutineScope(Dispatchers.Default)
    val preferenceStoreLoaded = MutableStateFlow(false)

    val cacheManager = lazy { CacheManager(this) }
    val clipboardManager = lazy { ClipboardManager(this) }
    val editorInstance = lazy { EditorInstance(this) }
    val extensionManager = lazy { ExtensionManager(this) }
    val glideTypingManager = lazy { GlideTypingManager(this) }
    val keyboardManager = lazy { KeyboardManager(this) }
    val nlpManager = lazy { NlpManager(this) }
    val subtypeManager = lazy { SubtypeManager(this) }
    val themeManager = lazy { ThemeManager(this) }

    override fun onCreate() {
        super.onCreate()
        FlorisApplicationReference = WeakReference(this)
        // The translation engine's process (issue #424) runs one service and touches none of this: the
        // preference store, the dictionaries, the Wear publisher would all be a second copy of the
        // keyboard in memory, in the process that exists precisely to keep memory out of the keyboard.
        if (isTranslationEngineProcess()) return
        // Mutual TLS (#498): the network code asks for a client certificate by its KeyChain alias, during a
        // handshake and so off the main thread, and KeyChain needs a Context to answer.
        dev.patrickgold.florisboard.dictate.provider.ClientCertificates.resolver = { alias ->
            val key = android.security.KeyChain.getPrivateKey(this, alias)
            val chain = android.security.KeyChain.getCertificateChain(this, alias)
            if (key != null && !chain.isNullOrEmpty()) {
                dev.patrickgold.florisboard.dictate.provider.ClientCertificate(key, chain)
            } else {
                null
            }
        }
        try {
            Flog.install(
                context = this,
                isFloggingEnabled = BuildConfig.DEBUG,
                flogTopics = LogTopic.ALL,
                flogLevels = Flog.LEVEL_ALL,
                flogOutputs = Flog.OUTPUT_CONSOLE,
            )
            CrashUtility.install(this)
            FlorisEmojiCompat.init(this)

            if (!UserManagerCompat.isUserUnlocked(this)) {
                cacheDir?.deleteContentsRecursively()
                extensionManager.value.init()
                registerReceiver(BootComplete(), IntentFilter(Intent.ACTION_USER_UNLOCKED))
                return
            }

            init()
        } catch (e: Exception) {
            CrashUtility.stageException(e)
            return
        }
    }

    private fun isTranslationEngineProcess(): Boolean {
        val name = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            Application.getProcessName()
        } else {
            runCatching { java.io.File("/proc/self/cmdline").readText().trimEnd('\u0000') }.getOrNull()
        }
        return name?.endsWith(":translate") == true
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // Under memory pressure, free the on-device STT model from RAM (it can be ~100 MB up to ~700 MB).
        // Safe mid-transcription (deferred until it finishes); the next on-device dictation rebuilds it.
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            dev.patrickgold.florisboard.dictate.provider.LocalTranscriptionProvider.unloadCachedModel()
        }
    }

    fun init() {
        cacheDir?.deleteContentsRecursively()
        LocalModelCatalog.keepIn(filesDir)
        // Read ahead of the first dictation, which asks it for the model (#549).
        scope.launch(Dispatchers.IO) { LocalModelCatalog.all }
        scope.launch {
            // A settings file that cannot be read is kept rather than written over (#383): the migrators
            // below write at once, and a write replaces the whole file.
            PreferenceRecovery.setAsideIfUnreadable(this@FlorisApplication)
            val result = FlorisPreferenceStore.initAndroid(
                context = this@FlorisApplication,
                datastoreName = FlorisPreferenceModel.NAME,
            )
            Log.i("PREFS", result.toString())
            if (result.isFailure) PreferenceRecovery.setAsideAfterFailedLoad(this@FlorisApplication)
            PreferenceRecovery.refresh(this@FlorisApplication)
            DictateLegacyMigrator.migrateIfNeeded(this@FlorisApplication)
            DictateLegacyMigrator.seedDeviceLanguageIfNeeded()
            DictateLegacyMigrator.migrateProviderKeyringIfNeeded()
            DictateLegacyMigrator.removeLivePromptActionIfNeeded(this@FlorisApplication)
            DictateLegacyMigrator.migratePromptsActionIfNeeded(this@FlorisApplication)
            DictateLegacyMigrator.migratePromptsLayoutToRowIfNeeded()
            DictateLegacyMigrator.migratePushToTalkDefaultIfNeeded()
            DictateLegacyMigrator.migrateTrustUserCertsToAccountsIfNeeded()
            DictateLegacyMigrator.migrateReasoningToAccountsIfNeeded()
            DictateLegacyMigrator.moveTranscriptionOffUnsupportedAccounts()
            DictateLegacyMigrator.migrateWordLearningDefaultIfNeeded()
            DictateLegacyMigrator.migrateHindiDefaultsIfNeeded()
            DictateLegacyMigrator.migrateFrenchPunctuationRuleIfNeeded()
            DictateLegacyMigrator.migrateDevanagariPunctuationRuleIfNeeded()
            DictateLegacyMigrator.reofferRateAndDonateIfNeeded()
            preferenceStoreLoaded.value = true
            // Keep the Wear OS companion's settings snapshot fresh: re-publish whenever a watch-relevant
            // phone setting changes (#106), so the watch reflects accent/provider/key/prompt automatically.
            DictateWearPublisher.startPublishingOnChange(this@FlorisApplication, scope)
        }
        extensionManager.value.init()
        clipboardManager.value.initializeForContext(this)
        DictionaryManager.init(this)
    }

    private inner class BootComplete : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent == null) return
            if (intent.action == Intent.ACTION_USER_UNLOCKED) {
                try {
                    unregisterReceiver(this)
                } catch (e: Exception) {
                    flogError { e.toString() }
                }
                mainHandler.post { init() }
            }
        }
    }
}

private tailrec fun Context.florisApplication(): FlorisApplication {
    return when (this) {
        is FlorisApplication -> this
        is ContextWrapper -> when {
            this.baseContext != null -> this.baseContext.florisApplication()
            else -> FlorisApplicationReference.get()!!
        }
        else -> tryOrNull { this.applicationContext as FlorisApplication } ?: FlorisApplicationReference.get()!!
    }
}

fun Context.appContext() = lazyOf(this.florisApplication())

fun Context.cacheManager() = this.florisApplication().cacheManager

fun Context.clipboardManager() = this.florisApplication().clipboardManager

fun Context.editorInstance() = this.florisApplication().editorInstance

fun Context.extensionManager() = this.florisApplication().extensionManager

fun Context.glideTypingManager() = this.florisApplication().glideTypingManager

fun Context.keyboardManager() = this.florisApplication().keyboardManager

fun Context.nlpManager() = this.florisApplication().nlpManager

fun Context.subtypeManager() = this.florisApplication().subtypeManager

fun Context.themeManager() = this.florisApplication().themeManager
