/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.app.settings.dictate

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.LocalNavController
import dev.patrickgold.florisboard.app.Routes
import dev.patrickgold.florisboard.app.setup.downloadObstacle
import dev.patrickgold.florisboard.dictate.DictateLanguages
import dev.patrickgold.florisboard.dictate.provider.LocalModelLanguages
import dev.patrickgold.florisboard.dictate.provider.LocalModelListing
import dev.patrickgold.florisboard.dictate.provider.LocalModelSpec
import dev.patrickgold.florisboard.dictate.provider.SpeechTest
import dev.patrickgold.jetpref.material.ui.JetPrefAlertDialog
import org.florisboard.lib.compose.EmptyState
import org.florisboard.lib.compose.florisDialogScroll
import org.florisboard.lib.compose.stringRes

/** Marks an error rate from other recordings than the rest, see [SpeechTest.isUsual]. */
private const val OTHER_TEST = "*"

/** The corners of a group of rows, and those where two of its rows meet. */
private val GroupCorner = 20.dp
private val InnerCorner = 4.dp

/**
 * Everything there is to download, for one language at a time: an error rate only means something for a language. It
 * opens on [openLanguage] or the first of the user's own.
 *
 * What it is looked through with stands at the top and nowhere else, and below it there is only the list.
 */
@Composable
internal fun LocalModelsCatalogPage(
    models: LocalModelsState,
    openLanguage: String?,
    forSetup: Boolean,
) {
    val context = LocalContext.current
    val navController = LocalNavController.current
    val focusManager = LocalFocusManager.current

    val offered = models.catalog.languages
    // "" is all languages, which a saved null could not be told from "not chosen yet".
    var chosen by rememberSaveable {
        val first = openLanguage?.takeIf { it.isNotBlank() }?.let { LocalModelLanguages.base(it) }
        mutableStateOf((listOfNotNull(first) + models.own).firstOrNull { it in offered }.orEmpty())
    }
    var query by rememberSaveable { mutableStateOf("") }
    var filters by rememberSaveable { mutableStateOf(emptySet<LocalModelListing.Filter>()) }
    var choosesLanguage by remember { mutableStateOf(false) }

    val listing = remember(models.catalog, chosen, query, filters) {
        LocalModelListing.of(models.catalog, chosen.ifEmpty { null }, query, filters, DictateLanguages::displayNameOf)
    }
    val languageName = listing.language?.let { DictateLanguages.displayNameOf(it) }.orEmpty()

    fun open(spec: LocalModelSpec) {
        navController.navigate(Routes.Settings.DictateLocalModel(spec.id, listing.language.orEmpty(), forSetup))
    }

    fun get(spec: LocalModelSpec) {
        when {
            forSetup -> {
                LocalModelHandoff.put(spec.id, listing.language)
                navController.popBackStack()
            }
            // No connection, no room or a mobile plan: its own page says which, next to the button.
            downloadObstacle(context, spec) != null -> open(spec)
            else -> models.download(spec, listing.language)
        }
    }

    fun LazyListScope.group(specs: List<LocalModelSpec>) = itemsIndexed(specs, key = { _, spec -> spec.id }) { at, spec ->
        ModelRow(
            spec = spec,
            language = listing.language,
            line = models.percentOf(spec)?.let {
                stringRes(R.string.dictate__local_model_downloading, "percent" to it)
            } ?: modelFacts(spec),
            above = if (at == 0) GroupCorner else InnerCorner,
            below = if (at == specs.lastIndex) GroupCorner else InnerCorner,
            onOpen = { open(spec) },
        ) {
            if (models.isInstalled(spec) && !forSetup && models.percentOf(spec) == null) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = stringRes(R.string.dictate__local_models_installed_group),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(12.dp),
                )
            } else {
                DownloadAction(models, spec, onGet = { get(spec) })
            }
        }
    }

    fun comparesRoughly(specs: List<LocalModelSpec>) =
        listing.language?.let { code -> specs.any { it.errorRate(code)?.test?.isUsual == false } } == true

    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 16.dp, bottom = 32.dp)) {
        item(key = "search") {
            SearchField(query, onChange = { query = it }, onDone = { focusManager.clearFocus() })
            ChipRow {
                FilterChip(
                    selected = true,
                    onClick = { choosesLanguage = true },
                    label = { Text(languageName.ifEmpty { stringRes(R.string.dictate__local_models_all_languages) }) },
                    leadingIcon = { Icon(Icons.Default.Translate, contentDescription = null, Modifier.size(18.dp)) },
                    trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = null, Modifier.size(18.dp)) },
                )
                LocalModelListing.Filter.entries.forEach { filter ->
                    val selected = filter in filters
                    FilterChip(
                        selected = selected,
                        onClick = { filters = if (selected) filters - filter else filters + filter },
                        label = { Text(filterLabel(filter)) },
                        leadingIcon = if (!selected) null else {
                            { Icon(Icons.Default.Check, contentDescription = null, Modifier.size(18.dp)) }
                        },
                    )
                }
            }
        }

        if (listing.recommended.isNotEmpty()) {
            item(key = "recommended") {
                GroupTitle(stringRes(R.string.dictate__local_models_recommended, "language" to languageName))
                if (listing.weak) Note(stringRes(R.string.setup__choose__phone_weak, "language" to languageName))
            }
            group(listing.recommended)
            if (comparesRoughly(listing.recommended)) item(key = "recommended-note") { RoughNote() }
        }
        if (listing.others.isNotEmpty()) {
            item(key = "others") {
                GroupTitle(
                    when {
                        listing.language == null -> stringRes(R.string.dictate__local_models_all)
                        listing.recommended.isEmpty() -> languageName
                        else -> stringRes(R.string.dictate__local_models_others, "language" to languageName)
                    },
                )
            }
            group(listing.others)
            // said once, where the first of them stands
            if (comparesRoughly(listing.others) && !comparesRoughly(listing.recommended)) {
                item(key = "others-note") { RoughNote() }
            }
        }
        if (listing.isEmpty) {
            item(key = "none") { EmptyState(Icons.Default.SearchOff, stringRes(R.string.dictate__local_models_none)) }
        }
    }

    if (choosesLanguage) {
        LanguageDialog(
            own = models.own.filter { it in offered },
            languages = offered,
            chosen = listing.language.orEmpty(),
            onPick = {
                query = ""
                chosen = it
                choosesLanguage = false
            },
            onDismiss = { choosesLanguage = false },
        )
    }
}

@Composable
private fun filterLabel(filter: LocalModelListing.Filter): String = when (filter) {
    LocalModelListing.Filter.LIVE -> stringRes(R.string.dictate__local_model_live)
    LocalModelListing.Filter.SMALL -> stringRes(
        R.string.dictate__local_models_filter_small, "size" to modelSizeLabel(LocalModelListing.SMALL_BYTES),
    )
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit, onDone: () -> Unit) = TextField(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
    value = query,
    onValueChange = onChange,
    singleLine = true,
    shape = CircleShape,
    colors = MaterialTheme.colorScheme.surfaceContainerHigh.let { surface ->
        TextFieldDefaults.colors(
            focusedContainerColor = surface,
            unfocusedContainerColor = surface,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        )
    },
    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
    trailingIcon = if (query.isEmpty()) null else {
        {
            IconButton(onClick = { onChange("") }) {
                Icon(Icons.Default.Close, contentDescription = stringRes(R.string.action__clear))
            }
        }
    },
    placeholder = {
        Text(stringRes(R.string.dictate__local_models_search), maxLines = 1, overflow = TextOverflow.Ellipsis)
    },
    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
    keyboardActions = KeyboardActions(onSearch = { onDone() }),
)

@Composable
private fun ChipRow(content: @Composable () -> Unit) = Row(
    modifier = Modifier
        .fillMaxWidth()
        .padding(top = 8.dp)
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = 16.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
) { content() }

@Composable
private fun GroupTitle(text: String) = Text(
    text = text,
    style = MaterialTheme.typography.titleMedium,
    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 12.dp).semantics { heading() },
)

@Composable
private fun Note(text: String) = Text(
    text = text,
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
)

@Composable
private fun RoughNote() = Note("$OTHER_TEST ${stringRes(R.string.dictate__local_models_other_test)}")

/** The button that gets a model, and while it is on its way the progress with a way to stop it. */
@Composable
private fun DownloadAction(models: LocalModelsState, spec: LocalModelSpec, onGet: () -> Unit) {
    val percent = models.percentOf(spec)
    if (percent == null) {
        FilledTonalIconButton(onClick = onGet) {
            Icon(Icons.Default.Download, contentDescription = stringRes(R.string.dictate__local_model_action_install))
        }
    } else {
        IconButton(onClick = { models.cancel(spec) }) {
            Box(contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    progress = { percent / 100f },
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(34.dp),
                )
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringRes(R.string.dictate__local_model_action_cancel),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/**
 * A model of the list. In front stands how much it gets wrong in [language]: it is the figure the list is sorted by,
 * and a column of them can be compared at a glance.
 */
@Composable
private fun ModelRow(
    spec: LocalModelSpec,
    language: String?,
    line: String,
    above: Dp,
    below: Dp,
    onOpen: () -> Unit,
    action: @Composable () -> Unit,
) = Surface(
    onClick = onOpen,
    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 1.dp),
    shape = RoundedCornerShape(topStart = above, topEnd = above, bottomStart = below, bottomEnd = below),
    color = MaterialTheme.colorScheme.surfaceContainer,
) {
    Row(
        modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (language != null) ErrorFigure(spec, language)
        Column(modifier = Modifier.weight(1f).padding(start = if (language != null) 12.dp else 8.dp, end = 8.dp)) {
            Text(
                text = spec.displayName,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = line,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        action()
    }
}

@Composable
private fun ErrorFigure(spec: LocalModelSpec, language: String) {
    val rate = spec.errorRate(language)
    val percent = rate?.percent
    val spoken = errorRateSentence(percent, language)
    Column(
        modifier = Modifier.width(56.dp).clearAndSetSemantics { contentDescription = spoken },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = percent?.let { percentLabel(it) + if (rate.test.isUsual) "" else OTHER_TEST } ?: "?",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = errorRateColor(percent),
            maxLines = 1,
        )
        Text(
            text = stringRes(R.string.dictate__local_model_errors),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Every language one of the models speaks, by its name in the user's own: first all of them, then the user's [own]. */
@Composable
private fun LanguageDialog(
    own: List<String>,
    languages: List<String>,
    chosen: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val names = remember(languages) {
        DictateLanguages.sortedByName(languages.map { it to DictateLanguages.displayNameOf(it) })
    }
    var query by remember { mutableStateOf("") }

    @Composable
    fun Entry(code: String, name: String) = Row(
        modifier = Modifier.fillMaxWidth().clickable { onPick(code) }.padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        if (code == chosen) Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
    }

    JetPrefAlertDialog(
        title = stringRes(R.string.settings__localization__subtype_select_locale),
        scrollModifier = Modifier,
        dismissLabel = stringRes(R.string.action__cancel),
        onDismiss = onDismiss,
    ) {
        Column {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            )
            Column(modifier = florisDialogScroll()) {
                val searched = query.trim()
                if (searched.isEmpty()) {
                    Entry("", stringRes(R.string.dictate__local_models_all_languages))
                    own.forEach { Entry(it, DictateLanguages.displayNameOf(it)) }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                }
                names
                    .filter { (code, name) ->
                        if (searched.isEmpty()) code !in own else name.contains(searched, ignoreCase = true)
                    }
                    .forEach { (code, name) -> Entry(code, name) }
            }
        }
    }
}
