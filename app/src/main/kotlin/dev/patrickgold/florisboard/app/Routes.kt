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

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideIn
import androidx.compose.animation.slideOut
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.IntOffset
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navDeepLink
import androidx.navigation.toRoute
import dev.patrickgold.florisboard.app.devtools.AndroidLocalesScreen
import dev.patrickgold.florisboard.app.devtools.AndroidSettingsScreen
import dev.patrickgold.florisboard.app.devtools.DevtoolsScreen
import dev.patrickgold.florisboard.app.devtools.ExportDebugLogScreen
import dev.patrickgold.florisboard.app.settings.translation.TranslationScreen
import dev.patrickgold.florisboard.app.ext.ExtensionEditScreen
import dev.patrickgold.florisboard.app.ext.ExtensionExportScreen
import dev.patrickgold.florisboard.app.ext.ExtensionHomeScreen
import dev.patrickgold.florisboard.app.ext.ExtensionImportScreen
import dev.patrickgold.florisboard.app.ext.ExtensionImportScreenType
import dev.patrickgold.florisboard.app.ext.ExtensionListScreen
import dev.patrickgold.florisboard.app.ext.ExtensionListScreenType
import dev.patrickgold.florisboard.app.ext.ExtensionViewScreen
import dev.patrickgold.florisboard.app.settings.HomeScreen
import dev.patrickgold.florisboard.app.settings.search.SettingsSearchScreen
import dev.patrickgold.florisboard.app.settings.about.AboutScreen
import dev.patrickgold.florisboard.app.settings.about.DataAttributionsScreen
import dev.patrickgold.florisboard.app.settings.about.MoreAppsScreen
import dev.patrickgold.florisboard.app.settings.about.ProjectLicenseScreen
import dev.patrickgold.florisboard.app.settings.about.ReportProblemScreen
import dev.patrickgold.florisboard.app.settings.about.ThirdPartyLicensesScreen
import dev.patrickgold.florisboard.app.settings.advanced.BackupScreen
import dev.patrickgold.florisboard.app.settings.advanced.OtherScreen
import dev.patrickgold.florisboard.app.settings.advanced.PhysicalKeyboardScreen
import dev.patrickgold.florisboard.app.settings.advanced.RestoreScreen
import dev.patrickgold.florisboard.app.settings.clipboard.ClipboardScreen
import dev.patrickgold.florisboard.app.settings.dictate.DictateLanguagesScreen
import dev.patrickgold.florisboard.app.settings.dictate.DictateMappingsScreen
import dev.patrickgold.florisboard.app.settings.dictate.DictateCloudScreen
import dev.patrickgold.florisboard.app.settings.dictate.DictateAddProviderScreen
import dev.patrickgold.florisboard.app.settings.dictate.DictateLocalModelScreen
import dev.patrickgold.florisboard.app.settings.dictate.DictateLocalModelsScreen
import dev.patrickgold.florisboard.app.settings.dictate.DictateProvidersScreen
import dev.patrickgold.florisboard.app.settings.dictate.DictateProxyScreen
import dev.patrickgold.florisboard.app.settings.dictate.DictateWearScreen
import dev.patrickgold.florisboard.app.settings.dictate.DictatePromptLibraryScreen
import dev.patrickgold.florisboard.app.settings.dictate.DictatePromptsScreen
import dev.patrickgold.florisboard.app.settings.dictate.DictateAutomationAppScreen
import dev.patrickgold.florisboard.app.settings.dictate.DictateAutomationScreen
import dev.patrickgold.florisboard.app.settings.dictate.DictateFloatingButtonAppsScreen
import dev.patrickgold.florisboard.app.settings.dictate.DictateFloatingButtonScreen
import dev.patrickgold.florisboard.app.settings.dictate.DictateFormattingScreen
import dev.patrickgold.florisboard.app.settings.dictate.DictateLayoutScreen
import dev.patrickgold.florisboard.app.settings.dictate.DictateOutputScreen
import dev.patrickgold.florisboard.app.settings.dictate.DictateRecordingScreen
import dev.patrickgold.florisboard.app.settings.dictate.DictateRewordingScreen
import dev.patrickgold.florisboard.app.settings.dictate.DictateScreen
import dev.patrickgold.florisboard.app.settings.dictate.DictateHistoryScreen
import dev.patrickgold.florisboard.app.settings.dictate.DictateStatsScreen
import dev.patrickgold.florisboard.app.settings.dictionary.DictionaryScreen
import dev.patrickgold.florisboard.app.settings.dictionary.LearnedWordsScreen
import dev.patrickgold.florisboard.app.settings.dictionary.UserDictionaryScreen
import dev.patrickgold.florisboard.app.settings.dictionary.UserDictionaryType
import dev.patrickgold.florisboard.app.settings.gestures.GesturesScreen
import dev.patrickgold.florisboard.app.settings.keyboard.CustomSymbolsScreen
import dev.patrickgold.florisboard.app.settings.keyboard.InputFeedbackScreen
import dev.patrickgold.florisboard.app.settings.keyboard.KeyboardScreen
import dev.patrickgold.florisboard.app.settings.localization.LanguagePackManagerScreen
import dev.patrickgold.florisboard.app.settings.localization.LanguagePackManagerScreenAction
import dev.patrickgold.florisboard.app.settings.localization.LocalizationScreen
import dev.patrickgold.florisboard.app.settings.localization.SelectLocaleScreen
import dev.patrickgold.florisboard.app.settings.localization.SubtypeEditorScreen
import dev.patrickgold.florisboard.app.settings.media.MediaScreen
import dev.patrickgold.florisboard.app.settings.smartbar.SmartbarScreen
import dev.patrickgold.florisboard.app.settings.smartbar.SmartbarSecondActionsScreen
import dev.patrickgold.florisboard.app.settings.theme.ThemeManagerScreen
import dev.patrickgold.florisboard.app.settings.theme.ThemeManagerScreenAction
import dev.patrickgold.florisboard.app.settings.theme.ThemeScreen
import dev.patrickgold.florisboard.app.settings.typing.TypingScreen
import dev.patrickgold.florisboard.app.setup.RewordingSetupScreen
import dev.patrickgold.florisboard.app.setup.SetupScreen
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.reflect.KClass

@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
annotation class Deeplink(val path: String)

inline fun <reified T : Any> NavGraphBuilder.composableWithDeepLink(
    kClass: KClass<T>,
    noinline content: @Composable (AnimatedContentScope.(NavBackStackEntry) -> Unit),
) {
    val deeplink = requireNotNull(kClass.annotations.firstOrNull { it is Deeplink } as? Deeplink) {
        "faulty class: $kClass with annotations ${kClass.annotations}"
    }
    composable<T>(
        deepLinks = listOf(navDeepLink<T>(basePath = "ui://florisboard/${deeplink.path}")),
        content = content,
    )
}

object Routes {
    object Setup {
        @Serializable
        object Screen
    }

    object Settings {
        @Serializable
        @Deeplink("settings/home")
        object Home

        @Serializable
        @Deeplink("settings/search")
        object Search

        @Serializable
        @Deeplink("settings/dictate")
        object Dictate

        @Serializable
        @Deeplink("settings/dictate/languages")
        object DictateLanguages

        @Serializable
        @Deeplink("settings/dictate/providers")
        object DictateProviders

        @Serializable
        @Deeplink("settings/dictate/providers/add")
        object DictateProvidersAdd

        /** [language] is the one to open on, [forSetup] whether the setup wizard is asking for a model. */
        @Serializable
        @Deeplink("settings/dictate/providers/on-device")
        data class DictateLocalModels(val language: String = "", val forSetup: Boolean = false)

        @Serializable
        @Deeplink("settings/dictate/providers/on-device/model")
        data class DictateLocalModel(val id: String = "", val language: String = "", val forSetup: Boolean = false)

        @Serializable
        @Deeplink("settings/dictate/mappings")
        object DictateMappings

        @Serializable
        @Deeplink("settings/dictate/cloud")
        object DictateCloud

        @Serializable
        @Deeplink("settings/dictate/proxy")
        object DictateProxy

        @Serializable
        @Deeplink("settings/dictate/wear")
        object DictateWear

        @Serializable
        @Deeplink("settings/dictate/rewording")
        object DictateRewording

        @Serializable
        @Deeplink("settings/dictate/rewording/setup")
        object DictateRewordingSetup

        @Serializable
        @Deeplink("settings/dictate/stats")
        object DictateStats

        @Serializable
        @Deeplink("settings/dictate/history")
        object DictateHistory

        @Serializable
        @Deeplink("settings/dictate/floating-button")
        object DictateFloatingButton

        @Serializable
        @Deeplink("settings/dictate/floating-button/apps")
        object DictateFloatingButtonApps

        @Serializable
        @Deeplink("settings/dictate/automation")
        object DictateAutomation

        @Serializable
        @Deeplink("settings/dictate/automation/app")
        data class DictateAutomationApp(val id: String = "")

        @Serializable
        @Deeplink("settings/dictate/formatting")
        object DictateFormatting

        @Serializable
        @Deeplink("settings/dictate/recording")
        object DictateRecording

        @Serializable
        @Deeplink("settings/dictate/output")
        object DictateOutput

        @Serializable
        @Deeplink("settings/dictate/layout")
        object DictateLayout

        @Serializable
        @Deeplink("settings/dictate/prompts")
        data class DictatePrompts(val editPromptId: Int = -1)

        @Serializable
        @Deeplink("settings/dictate/prompts/library")
        object DictatePromptLibrary

        @Serializable
        @Deeplink("settings/localization")
        object Localization

        @Serializable
        @Deeplink("settings/localization/select-locale")
        object SelectLocale

        @Serializable
        @Deeplink("settings/localization/language-pack-manage")
        data class LanguagePackManager(val action: LanguagePackManagerScreenAction)

        @Serializable
        @Deeplink("settings/localization/subtype/add")
        object SubtypeAdd

        @Serializable
        @Deeplink("settings/localization/subtype/edit")
        data class SubtypeEdit(val id: Long)

        @Serializable
        @Deeplink("settings/theme")
        object Theme

        @Serializable
        @Deeplink("settings/theme/manage")
        data class ThemeManager(val action: ThemeManagerScreenAction)

        @Serializable
        @Deeplink("settings/keyboard")
        object Keyboard

        @Serializable
        @Deeplink("settings/keyboard/input-feedback")
        object InputFeedback

        @Serializable
        @Deeplink("settings/keyboard/custom-symbols")
        object CustomSymbols

        @Serializable
        @Deeplink("settings/smartbar")
        object Smartbar

        @Serializable
        @Deeplink("settings/smartbar/second-actions")
        object SmartbarSecondActions

        @Serializable
        @Deeplink("settings/typing")
        object Typing

        @Serializable
        @Deeplink("settings/dictionary")
        object Dictionary

        @Serializable
        @Deeplink("settings/dictionary/user-dictionary")
        data class UserDictionary(val type: UserDictionaryType)

        @Serializable
        @Deeplink("settings/dictionary/learned-words")
        object LearnedWords

        @Serializable
        @Deeplink("settings/gestures")
        object Gestures

        @Serializable
        @Deeplink("settings/clipboard")
        object Clipboard

        @Serializable
        @Deeplink("settings/media")
        object Media

        @Serializable
        @Deeplink("settings/other")
        object Other

        @Serializable
        @Deeplink("settings/other/physical-keyboard")
        object PhysicalKeyboard

        @Serializable
        @Deeplink("settings/other/backup")
        object Backup

        @Serializable
        @Deeplink("settings/other/restore")
        object Restore

        @Serializable
        @Deeplink("settings/about")
        object About

        @Serializable
        @Deeplink("settings/about/project-license")
        object ProjectLicense

        @Serializable
        @Deeplink("settings/about/third-party-licenses")
        object ThirdPartyLicenses

        @Serializable
        @Deeplink("settings/about/data-attributions")
        object DataAttributions

        // The developer's other apps; the SayOVA Smartbar nudge deep-links here.
        @Serializable
        @Deeplink("settings/about/more-apps")
        object MoreApps

        // An email about a problem, with the facts about the app already in it (issue #541).
        @Serializable
        @Deeplink("settings/about/report-problem")
        object ReportProblem

        // On-device translation (issue #424); the translate bar deep-links here for its languages.
        @Serializable
        @Deeplink("settings/translation")
        object Translation
    }

    object Devtools {
        @Serializable
        @Deeplink("devtools")
        object Home

        @Serializable
        @Deeplink("devtools/android/locales")
        object AndroidLocales

        @Serializable
        @Deeplink("devtools/android/settings")
        data class AndroidSettings(val name: String)

        @Serializable
        @Deeplink("export-debug-log")
        object ExportDebugLog
    }

    object Ext {
        @Serializable
        @Deeplink("ext")
        object Home

        @Serializable
        @Deeplink("ext/list")
        data class List(val type: ExtensionListScreenType, val showUpdate: Boolean? = null)

        @Serializable
        @Deeplink("ext/edit")
        data class Edit(val id: String, @SerialName("create") val serialType: String? = null)

        @Serializable
        @Deeplink("ext/export")
        data class Export(val id: String)

        @Serializable
        @Deeplink("ext/import")
        data class Import(val type: ExtensionImportScreenType, val uuid: String? = null)

        @Serializable
        @Deeplink("ext/view")
        data class View(val id: String)
    }

    @Composable
    fun AppNavHost(
        modifier: Modifier,
        navController: NavHostController,
        startDestination: KClass<*>,
    ) {
        NavHost(
            modifier = modifier,
            navController = navController,
            startDestination = startDestination,
            enterTransition = {
                slideIn { IntOffset(it.width, 0) } + fadeIn()
            },
            exitTransition = {
                slideOut { IntOffset(-it.width, 0) } + fadeOut()
            },
            popEnterTransition = { EnterTransition.None },
            popExitTransition = {
                scaleOut(
                    targetScale = 0.85F,
                    transformOrigin = TransformOrigin(pivotFractionX = 0.8f, pivotFractionY = 0.5f)
                ) + fadeOut(spring(stiffness = Spring.StiffnessMedium))
            },
        ) {
            composable<Setup.Screen> { SetupScreen() }

            composableWithDeepLink(Settings.Home::class) { HomeScreen() }
            composableWithDeepLink(Settings.Search::class) { SettingsSearchScreen() }

            composableWithDeepLink(Settings.Dictate::class) { DictateScreen() }
            composableWithDeepLink(Settings.DictateLanguages::class) { DictateLanguagesScreen() }
            composableWithDeepLink(Settings.DictateProviders::class) { DictateProvidersScreen() }
            composableWithDeepLink(Settings.DictateProvidersAdd::class) { DictateAddProviderScreen() }
            composableWithDeepLink(Settings.DictateLocalModels::class) { navBackStack ->
                val payload = navBackStack.toRoute<Settings.DictateLocalModels>()
                DictateLocalModelsScreen(payload.language, payload.forSetup)
            }
            composableWithDeepLink(Settings.DictateLocalModel::class) { navBackStack ->
                val payload = navBackStack.toRoute<Settings.DictateLocalModel>()
                DictateLocalModelScreen(payload.id, payload.language, payload.forSetup)
            }
            composableWithDeepLink(Settings.DictateMappings::class) { DictateMappingsScreen() }
            composableWithDeepLink(Settings.DictateCloud::class) { DictateCloudScreen() }
            composableWithDeepLink(Settings.DictateProxy::class) { DictateProxyScreen() }
            composableWithDeepLink(Settings.DictateWear::class) { DictateWearScreen() }
            composableWithDeepLink(Settings.DictateRewording::class) { DictateRewordingScreen() }
            composableWithDeepLink(Settings.DictateRewordingSetup::class) { RewordingSetupScreen() }
            composableWithDeepLink(Settings.DictateFormatting::class) { DictateFormattingScreen() }
            composableWithDeepLink(Settings.DictateRecording::class) { DictateRecordingScreen() }
            composableWithDeepLink(Settings.DictateOutput::class) { DictateOutputScreen() }
            composableWithDeepLink(Settings.DictateLayout::class) { DictateLayoutScreen() }
            composableWithDeepLink(Settings.DictateStats::class) { DictateStatsScreen() }
            composableWithDeepLink(Settings.DictateHistory::class) { DictateHistoryScreen() }
            composableWithDeepLink(Settings.DictateFloatingButton::class) { DictateFloatingButtonScreen() }
            composableWithDeepLink(Settings.DictateFloatingButtonApps::class) { DictateFloatingButtonAppsScreen() }
            composableWithDeepLink(Settings.DictateAutomation::class) { DictateAutomationScreen() }
            composableWithDeepLink(Settings.DictateAutomationApp::class) { navBackStack ->
                val payload = navBackStack.toRoute<Settings.DictateAutomationApp>()
                DictateAutomationAppScreen(id = payload.id)
            }
            composableWithDeepLink(Settings.DictatePrompts::class) { navBackStack ->
                val payload = navBackStack.toRoute<Settings.DictatePrompts>()
                DictatePromptsScreen(editPromptId = payload.editPromptId)
            }
            composableWithDeepLink(Settings.DictatePromptLibrary::class) { DictatePromptLibraryScreen() }

            composableWithDeepLink(Settings.Localization::class) { LocalizationScreen() }
            composableWithDeepLink(Settings.SelectLocale::class) { SelectLocaleScreen() }
            composableWithDeepLink(Settings.LanguagePackManager::class) { navBackStack ->
                val payload = navBackStack.toRoute<Settings.LanguagePackManager>()
                LanguagePackManagerScreen(payload.action)
            }
            composableWithDeepLink(Settings.SubtypeAdd::class) { SubtypeEditorScreen(null) }
            composableWithDeepLink(Settings.SubtypeEdit::class) { navBackStack ->
                val payload = navBackStack.toRoute<Settings.SubtypeEdit>()
                SubtypeEditorScreen(payload.id)
            }

            composableWithDeepLink(Settings.Theme::class) { ThemeScreen() }
            composableWithDeepLink(Settings.ThemeManager::class) { navBackStack ->
                val payload = navBackStack.toRoute<Settings.ThemeManager>()
                ThemeManagerScreen(payload.action)
            }

            composableWithDeepLink(Settings.Keyboard::class) { KeyboardScreen() }
            composableWithDeepLink(Settings.InputFeedback::class) { InputFeedbackScreen() }
            composableWithDeepLink(Settings.CustomSymbols::class) { CustomSymbolsScreen() }

            composableWithDeepLink(Settings.Smartbar::class) { SmartbarScreen() }
            composableWithDeepLink(Settings.SmartbarSecondActions::class) { SmartbarSecondActionsScreen() }

            composableWithDeepLink(Settings.Typing::class) { TypingScreen() }

            composableWithDeepLink(Settings.Dictionary::class) { DictionaryScreen() }
            composableWithDeepLink(Settings.LearnedWords::class) { LearnedWordsScreen() }
            composableWithDeepLink(Settings.UserDictionary::class) { navBackStack ->
                val payload = navBackStack.toRoute<Settings.UserDictionary>()
                UserDictionaryScreen(payload.type)
            }

            composableWithDeepLink(Settings.Gestures::class) { GesturesScreen() }

            composableWithDeepLink(Settings.Clipboard::class) { ClipboardScreen() }

            composableWithDeepLink(Settings.Media::class) { MediaScreen() }

            composableWithDeepLink(Settings.Other::class) { OtherScreen() }
            composableWithDeepLink(Settings.PhysicalKeyboard::class) { PhysicalKeyboardScreen() }
            composableWithDeepLink(Settings.Backup::class) { BackupScreen() }
            composableWithDeepLink(Settings.Restore::class) { RestoreScreen() }

            composableWithDeepLink(Settings.About::class) { AboutScreen() }
            composableWithDeepLink(Settings.ProjectLicense::class) { ProjectLicenseScreen() }
            composableWithDeepLink(Settings.ThirdPartyLicenses::class) { ThirdPartyLicensesScreen() }
            composableWithDeepLink(Settings.DataAttributions::class) { DataAttributionsScreen() }
            composableWithDeepLink(Settings.MoreApps::class) { MoreAppsScreen() }
            composableWithDeepLink(Settings.ReportProblem::class) { ReportProblemScreen() }
            composableWithDeepLink(Settings.Translation::class) { TranslationScreen() }

            composableWithDeepLink(Devtools.Home::class) { DevtoolsScreen() }
            composableWithDeepLink(Devtools.AndroidLocales::class) { AndroidLocalesScreen() }
            composableWithDeepLink(Devtools.AndroidSettings::class) { navBackStack ->
                val payload = navBackStack.toRoute<Devtools.AndroidSettings>()
                AndroidSettingsScreen(payload.name)
            }
            composableWithDeepLink(Devtools.ExportDebugLog::class) { ExportDebugLogScreen() }

            composableWithDeepLink(Ext.Home::class) { ExtensionHomeScreen() }
            composableWithDeepLink(Ext.List::class) { navBackStack ->
                val payload = navBackStack.toRoute<Ext.List>()
                val showUpdate = payload.showUpdate != null && payload.showUpdate
                ExtensionListScreen(payload.type, showUpdate)
            }
            composableWithDeepLink(Ext.Edit::class) { navBackStack ->
                val payload = navBackStack.toRoute<Ext.Edit>()
                val extensionId = payload.id
                val serialType = payload.serialType
                ExtensionEditScreen(
                    id = extensionId,
                    createSerialType = serialType.takeIf { !it.isNullOrBlank() },
                )
            }
            composableWithDeepLink(Ext.Export::class) { navBackStack ->
                val payload = navBackStack.toRoute<Ext.Export>()
                val extensionId = payload.id
                ExtensionExportScreen(id = extensionId)
            }
            composableWithDeepLink(Ext.Import::class) { navBackStack ->
                val payload = navBackStack.toRoute<Ext.Import>()
                val uuid = payload.uuid
                ExtensionImportScreen(payload.type, uuid)
            }
            composableWithDeepLink(Ext.View::class) { navBackStack ->
                val payload = navBackStack.toRoute<Ext.View>()
                val extensionId = payload.id
                ExtensionViewScreen(id = extensionId)
            }
        }
    }
}
