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

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.LocalNavController
import dev.patrickgold.florisboard.app.Routes
import dev.patrickgold.florisboard.dictate.DictateController
import dev.patrickgold.florisboard.dictate.DictateReasoningEffort
import dev.patrickgold.florisboard.dictate.provider.PromptReasoning
import dev.patrickgold.florisboard.dictate.data.prompts.AnswerPlace
import dev.patrickgold.florisboard.dictate.data.prompts.PromptLibraryContribution
import dev.patrickgold.florisboard.dictate.data.prompts.PromptModel
import dev.patrickgold.florisboard.dictate.data.prompts.PromptsDatabaseHelper
import dev.patrickgold.florisboard.dictate.data.prompts.promptAnswerPlace
import dev.patrickgold.florisboard.dictate.data.prompts.promptRequiresSelection
import dev.patrickgold.florisboard.dictate.data.prompts.snippetBodyOf
import dev.patrickgold.florisboard.dictate.snippet.SnippetTriggers
import dev.patrickgold.florisboard.lib.compose.FlorisScreen
import dev.patrickgold.florisboard.lib.compose.SwitchRow
import org.florisboard.lib.compose.EmptyState
import org.florisboard.lib.compose.FlorisIconButton
import dev.patrickgold.jetpref.material.ui.JetPrefAlertDialog
import dev.patrickgold.jetpref.material.ui.JetPrefListItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.florisboard.lib.compose.florisScrollbar
import org.florisboard.lib.compose.florisDialogScroll
import org.florisboard.lib.compose.stringRes
import org.json.JSONArray
import org.json.JSONObject

/**
 * Manage the user's rewording prompts (roadmap 4.2 / 4.8): list, add, edit, delete, reorder by
 * drag, and JSON export/import. Persisted in the shared `prompts.db` via [PromptsDatabaseHelper] so
 * prompts created here also drive the keyboard chips (Phase 3) and the auto-apply chain. Replaces the
 * legacy `PromptsOverviewActivity` / `PromptEditActivity`; the export/import file format
 * (`{"version":1,"prompts":[…]}`) is kept byte-compatible with the legacy app so users can carry
 * their prompt collections across.
 */
@Composable
fun DictatePromptsScreen(
    // When deep-linked from a long-pressed prompt chip on the keyboard, the id of the prompt whose
    // editor should open automatically once the list has loaded (-1 = none, the normal entry).
    editPromptId: Int = -1,
) = FlorisScreen {
    title = stringRes(R.string.dictate__prompts_title)
    previewFieldVisible = true
    scrollable = false

    val context = LocalContext.current
    val navController = LocalNavController.current
    val db = remember { PromptsDatabaseHelper.getInstance(context) }
    val scope = rememberCoroutineScope()
    val prompts = remember { mutableStateListOf<PromptModel>() }
    // The prompt currently being added/edited, or null when the editor is closed. Declared here so
    // every builder lambda (actions, fab, content) shares the same state.
    var editorTarget by remember { mutableStateOf<PromptModel?>(null) }
    // Prompts parsed from an import file, awaiting the user's replace-vs-add choice.
    var pendingImport by remember { mutableStateOf<List<PromptModel>?>(null) }
    // A prompt the user chose to contribute to the community library, awaiting the "open GitHub" confirm.
    var pendingShare by remember { mutableStateOf<PromptModel?>(null) }

    fun toast(resId: Int) = Toast.makeText(context, resId, Toast.LENGTH_SHORT).show()

    suspend fun reload() {
        val all = withContext(Dispatchers.IO) { db.getAll() }
        prompts.clear()
        prompts.addAll(all)
        // Push the change into the live keyboard's prompt flow too (same process, shared singleton),
        // so the Smartbar prompt row/panel reflects adds/edits/deletes/reorders without a reopen.
        DictateController.refreshPrompts(context)
    }

    // Persist the current in-memory order (POS = list index), preserving ids so auto-apply and the
    // keyboard chips keep working. Only rows whose position actually changed are written.
    suspend fun persistOrder() {
        withContext(Dispatchers.IO) {
            prompts.forEachIndexed { index, prompt ->
                if (prompt.pos != index) db.update(prompt.copy(pos = index))
            }
        }
        reload()
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) { exportPrompts(context, uri, db.getAll()) }
            toast(if (ok) R.string.dictate__prompts_export_success else R.string.dictate__prompts_export_failed)
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val parsed = withContext(Dispatchers.IO) { importPrompts(context, uri) }
            when {
                parsed == null -> toast(R.string.dictate__prompts_import_failed)
                parsed.isEmpty() -> toast(R.string.dictate__prompts_import_no_prompts)
                else -> pendingImport = parsed
            }
        }
    }

    actions {
        var menuExpanded by remember { mutableStateOf(false) }
        FlorisIconButton(
            onClick = { menuExpanded = true },
            icon = Icons.Default.MoreVert,
        )
        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
            DropdownMenuItem(
                leadingIcon = { Icon(Icons.Default.FileUpload, contentDescription = null) },
                text = { Text(stringRes(R.string.dictate__prompts_export)) },
                onClick = {
                    menuExpanded = false
                    exportLauncher.launch(context.getString(R.string.dictate__prompts_export_filename))
                },
            )
            DropdownMenuItem(
                leadingIcon = { Icon(Icons.Default.FileDownload, contentDescription = null) },
                text = { Text(stringRes(R.string.dictate__prompts_import)) },
                onClick = {
                    menuExpanded = false
                    importLauncher.launch(arrayOf("application/json"))
                },
            )
        }
    }

    floatingActionButton {
        ExtendedFloatingActionButton(
            icon = { Icon(Icons.Default.Add, contentDescription = null) },
            text = { Text(stringRes(R.string.dictate__prompt_add)) },
            onClick = {
                // -1 = a not-yet-persisted prompt; defaults mirror the legacy edit screen.
                editorTarget = PromptModel(-1, 0, "", "", requiresSelection = true, autoApply = false)
            },
        )
    }

    content {
        LaunchedEffect(Unit) { reload() }

        // Deep-linked from a long-pressed prompt chip on the keyboard: open that prompt's editor once
        // the list has loaded. Guarded so it fires a single time (and not again after the user closes
        // the editor, even though the route arg stays put).
        var deepLinkEditHandled by remember { mutableStateOf(false) }
        LaunchedEffect(editPromptId, prompts.size) {
            if (editPromptId < 0 || deepLinkEditHandled) return@LaunchedEffect
            val target = prompts.firstOrNull { it.id == editPromptId } ?: return@LaunchedEffect
            editorTarget = target.copy()
            deepLinkEditHandled = true
        }

        val listState = rememberLazyListState()
        // Id of the prompt being dragged, plus its current finger offset (px) for the lift effect.
        var draggingId by remember { mutableStateOf<Int?>(null) }
        var dragOffset by remember { mutableStateOf(0f) }

        Column(modifier = Modifier.fillMaxSize()) {
            // Always-visible entry into the community library, pinned above the user's own prompts so it
            // is discoverable without opening the overflow menu (issue #105).
            CommunityLibraryEntry(
                onClick = { navController.navigate(Routes.Settings.DictatePromptLibrary) },
            )

            if (prompts.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    EmptyState(Icons.Default.AutoFixHigh, stringRes(R.string.dictate__prompts_empty))
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .florisScrollbar(listState, isVertical = true),
                    state = listState,
                    // So that the last prompts can be scrolled clear of the "Add prompt" button.
                    contentPadding = PaddingValues(bottom = 88.dp),
                ) {
                itemsIndexed(prompts, key = { _, it -> it.id }) { index, prompt ->
                    val isDragging = draggingId == prompt.id
                    // The whole row both edits (tap) and reorders (long-press drag); the handle is a
                    // visual affordance. Lift the dragged row above the rest via zIndex + translation.
                    Surface(
                        tonalElevation = if (isDragging) 4.dp else 0.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(if (isDragging) 1f else 0f)
                            .graphicsLayer { translationY = if (isDragging) dragOffset else 0f }
                            .pointerInput(prompt.id) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { draggingId = prompt.id; dragOffset = 0f },
                                    onDragEnd = {
                                        draggingId = null
                                        dragOffset = 0f
                                        scope.launch { persistOrder() }
                                    },
                                    onDragCancel = {
                                        draggingId = null
                                        dragOffset = 0f
                                        scope.launch { reload() }
                                    },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        dragOffset += amount.y
                                        val curIndex = prompts.indexOfFirst { it.id == draggingId }
                                        if (curIndex < 0) return@detectDragGesturesAfterLongPress
                                        val itemHeight = listState.layoutInfo.visibleItemsInfo
                                            .firstOrNull { it.index == curIndex }?.size
                                            ?: return@detectDragGesturesAfterLongPress
                                        // Cross the half-item threshold → swap with the neighbour and
                                        // carry the offset over so the row stays under the finger.
                                        if (dragOffset > itemHeight / 2 && curIndex < prompts.lastIndex) {
                                            prompts.add(curIndex + 1, prompts.removeAt(curIndex))
                                            dragOffset -= itemHeight
                                        } else if (dragOffset < -itemHeight / 2 && curIndex > 0) {
                                            prompts.add(curIndex - 1, prompts.removeAt(curIndex))
                                            dragOffset += itemHeight
                                        }
                                    },
                                )
                            },
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { editorTarget = prompt.copy() },
                            ) {
                                JetPrefListItem(
                                    text = prompt.name.orEmpty(),
                                    // A typed trigger goes in front of the text, so it is readable without
                                    // opening the prompt which snippet has a shortcut (issue #283).
                                    secondaryText = prompt.trigger?.trim()?.takeIf { it.isNotEmpty() }
                                        ?.let { "$it · ${prompt.prompt.orEmpty()}" }
                                        ?: prompt.prompt.orEmpty(),
                                    singleLineSecondaryText = true,
                                )
                                PromptTypeTags(
                                    requiresSelection = prompt.requiresSelection,
                                    autoApply = prompt.autoApply,
                                    modifier = Modifier.padding(start = 16.dp, bottom = 12.dp),
                                )
                            }
                            Icon(
                                modifier = Modifier.padding(start = 8.dp, end = 16.dp),
                                imageVector = Icons.Default.DragHandle,
                                contentDescription = null,
                            )
                        }
                    }
                }
                }
            }
        }

        val target = editorTarget
        if (target != null) {
            PromptEditorDialog(
                initial = target,
                onDismiss = { editorTarget = null },
                triggerOwner = { typed ->
                    prompts.firstOrNull {
                        it.id != target.id && it.trigger?.trim().orEmpty().equals(typed, ignoreCase = true)
                    }?.name
                },
                onShare = { name, text, requiresSelection, autoApply ->
                    // No reasoning here on purpose — shared prompts stay reasoning-agnostic, and no
                    // trigger either: a shared prompt must not claim a shortcut in someone else's typing.
                    pendingShare = PromptModel(0, 0, name, text, requiresSelection, autoApply)
                },
                onSave = { name, text, requiresSelection, autoApply, reasoning, trigger, answerPlace ->
                    // Stored as the old words every version reads (DictateReasoningEffort.storedFor).
                    val stored = DictateReasoningEffort.storedFor(reasoning)
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            if (target.id < 0) {
                                db.add(
                                    PromptModel(
                                        0, db.count(), name, text, requiresSelection, autoApply, stored, null, trigger,
                                        answerPlace = answerPlace,
                                    ),
                                )
                            } else {
                                db.update(
                                    target.copy(
                                        name = name,
                                        prompt = text,
                                        requiresSelection = requiresSelection,
                                        autoApply = autoApply,
                                        reasoningEffort = stored,
                                        reasoningEffortCustom = null,
                                        trigger = trigger,
                                        answerPlace = answerPlace,
                                    ),
                                )
                            }
                        }
                        reload()
                    }
                    editorTarget = null
                },
                onDelete = if (target.id < 0) {
                    null
                } else {
                    {
                        scope.launch {
                            withContext(Dispatchers.IO) { db.delete(target.id) }
                            reload()
                        }
                        editorTarget = null
                    }
                },
            )
        }

        val imported = pendingImport
        if (imported != null) {
            ImportModeDialog(
                onDismiss = { pendingImport = null },
                onReplace = {
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            db.replaceAll(imported.mapIndexed { i, p -> p.copy(id = 0, pos = i) })
                        }
                        reload()
                        toast(R.string.dictate__prompts_import_success)
                    }
                    pendingImport = null
                },
                onAdd = {
                    scope.launch {
                        val start = withContext(Dispatchers.IO) { db.count() }
                        withContext(Dispatchers.IO) {
                            db.addAll(imported.mapIndexed { i, p -> p.copy(id = 0, pos = start + i) })
                        }
                        reload()
                        toast(R.string.dictate__prompts_import_success)
                    }
                    pendingImport = null
                },
            )
        }

        val share = pendingShare
        if (share != null) {
            ShareConfirmDialog(
                onDismiss = { pendingShare = null },
                onConfirm = { category, description ->
                    val url = PromptLibraryContribution.buildSubmissionUrl(share, category, description)
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            },
                        )
                    }.onFailure { toast(R.string.dictate__prompts_import_failed) }
                    pendingShare = null
                },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShareConfirmDialog(
    onDismiss: () -> Unit,
    onConfirm: (category: String?, description: String?) -> Unit,
) {
    // Optional metadata the contributor supplies so the community library stays sorted and readable.
    // Category is a fixed vocabulary (matching the library); description is a free one-liner.
    var category by remember { mutableStateOf<String?>(null) }
    var description by remember { mutableStateOf("") }

    JetPrefAlertDialog(
        scrollModifier = florisDialogScroll(),
        title = stringRes(R.string.dictate__prompt_share_title),
        confirmLabel = stringRes(R.string.dictate__prompt_share_continue),
        onConfirm = { onConfirm(category, description.trim().ifBlank { null }) },
        dismissLabel = stringRes(R.string.action__cancel),
        onDismiss = onDismiss,
        allowOutsideDismissal = true,
    ) {
        Column {
            Text(text = stringRes(R.string.dictate__prompt_share_message))
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringRes(R.string.dictate__prompt_share_category),
                style = MaterialTheme.typography.labelLarge,
            )
            Spacer(Modifier.height(4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PromptLibraryContribution.CATEGORIES.forEach { option ->
                    FilterChip(
                        selected = category == option,
                        onClick = { category = if (category == option) null else option },
                        label = { Text(option) },
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                modifier = Modifier.fillMaxWidth(),
                value = description,
                onValueChange = { description = it },
                label = { Text(stringRes(R.string.dictate__prompt_share_description)) },
                placeholder = { Text(stringRes(R.string.dictate__prompt_share_description_placeholder)) },
                singleLine = true,
            )
        }
    }
}

/** Serialises [prompts] as `{"version":1,"prompts":[…]}` (legacy-compatible). Returns success. */
private fun exportPrompts(context: android.content.Context, uri: Uri, prompts: List<PromptModel>): Boolean {
    return runCatching {
        val array = JSONArray()
        prompts.forEach { p ->
            array.put(
                JSONObject()
                    .put("name", p.name.orEmpty())
                    .put("prompt", p.prompt.orEmpty())
                    .put("requiresSelection", p.requiresSelection)
                    .put("autoApply", p.autoApply)
                    // Only written when set (null = the account's own setting); issue #155. The stored words,
                    // so a file exported here imports into any version.
                    .apply { p.reasoningEffort?.let { put("reasoningEffort", it.name) } }
                    .apply { p.reasoningEffortCustom?.takeIf { it.isNotBlank() }?.let { put("reasoningEffortCustom", it) } }
                    // The typed trigger travels with the user's own export (issue #283) — unlike a
                    // shared community prompt, this file is their own backup. Same for the library
                    // origin (issue #303), so a re-import keeps the browser's "Added" marks honest.
                    .apply { p.trigger?.takeIf { it.isNotBlank() }?.let { put("trigger", it) } }
                    .apply { p.libraryId?.takeIf { it.isNotBlank() }?.let { put("libraryId", it) } }
                    .apply { if (p.answerPlace != AnswerPlace.REPLACE) put("answerPlace", p.answerPlace.name) },
            )
        }
        val root = JSONObject().put("version", 1).put("prompts", array)
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(root.toString(2).toByteArray(Charsets.UTF_8))
        } ?: return false
        true
    }.getOrDefault(false)
}

/**
 * Reads prompts from [uri]. Accepts both the wrapped form (`{"version":…,"prompts":[…]}`) and a bare
 * top-level array. Returns null on read/parse error, or the (possibly empty) list of valid prompts.
 */
private fun importPrompts(context: android.content.Context, uri: Uri): List<PromptModel>? {
    return runCatching {
        val json = context.contentResolver.openInputStream(uri)?.use { input ->
            input.readBytes().toString(Charsets.UTF_8)
        } ?: return null
        val array = runCatching { JSONObject(json).optJSONArray("prompts") }.getOrNull()
            ?: JSONArray(json)
        val result = ArrayList<PromptModel>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val name = obj.optString("name", "")
            val prompt = obj.optString("prompt", "")
            if (name.isEmpty() || prompt.isEmpty()) continue
            result.add(
                PromptModel(
                    id = 0,
                    pos = result.size,
                    name = name,
                    prompt = prompt,
                    requiresSelection = obj.optBoolean("requiresSelection", false),
                    autoApply = obj.optBoolean("autoApply", false),
                    // Optional per-prompt reasoning override; unknown/missing → null (global). Issue #155.
                    reasoningEffort = obj.optString("reasoningEffort", "").takeIf { it.isNotEmpty() }
                        ?.let { runCatching { DictateReasoningEffort.valueOf(it) }.getOrNull() },
                    reasoningEffortCustom = obj.optString("reasoningEffortCustom", "").takeIf { it.isNotEmpty() },
                    // Only kept if it is actually usable as a trigger — an old file may hold anything.
                    trigger = obj.optString("trigger", "").trim()
                        .takeIf { SnippetTriggers.isValidTrigger(it) },
                    // Where the prompt came from, if the file says so (issue #303); missing → null.
                    libraryId = obj.optString("libraryId", "").trim().takeIf { it.isNotEmpty() },
                    answerPlace = AnswerPlace.fromStored(obj.optString("answerPlace", "")),
                ),
            )
        }
        result
    }.getOrNull()
}

@Composable
private fun ImportModeDialog(
    onDismiss: () -> Unit,
    onReplace: () -> Unit,
    onAdd: () -> Unit,
) {
    JetPrefAlertDialog(
        scrollModifier = florisDialogScroll(),
        title = stringRes(R.string.dictate__prompts_import_mode_title),
        confirmLabel = stringRes(R.string.dictate__prompts_import_mode_replace),
        onConfirm = onReplace,
        neutralLabel = stringRes(R.string.dictate__prompts_import_mode_add),
        onNeutral = onAdd,
        dismissLabel = stringRes(R.string.action__cancel),
        onDismiss = onDismiss,
        allowOutsideDismissal = true,
    ) {
        Text(text = stringRes(R.string.dictate__prompts_import_mode_message))
    }
}

@Composable
private fun PromptEditorDialog(
    initial: PromptModel,
    onDismiss: () -> Unit,
    // Given a typed trigger, the name of the OTHER prompt already using it (or null if it is free).
    triggerOwner: (String) -> String?,
    // Reasoning effort is intentionally NOT part of sharing — it's a local, per-user/per-server choice,
    // so community contributions never carry it (recipients decide their own). Only onSave gets it.
    // The typed trigger stays out of sharing for the same reason, plus a stronger one: a prompt from a
    // stranger must never quietly claim a shortcut in someone else's typing.
    onShare: (name: String, prompt: String, requiresSelection: Boolean, autoApply: Boolean) -> Unit,
    onSave: (
        name: String,
        prompt: String,
        requiresSelection: Boolean,
        autoApply: Boolean,
        reasoning: PromptReasoning,
        trigger: String?,
        answerPlace: AnswerPlace,
    ) -> Unit,
    onDelete: (() -> Unit)?,
) {
    var name by remember { mutableStateOf(initial.name.orEmpty()) }
    var text by remember { mutableStateOf(initial.prompt.orEmpty()) }
    var requiresSelection by remember { mutableStateOf(initial.requiresSelection) }
    var autoApply by remember { mutableStateOf(initial.autoApply) }
    var reasoning by remember { mutableStateOf(initial.reasoning) }
    var trigger by remember { mutableStateOf(initial.trigger.orEmpty()) }
    var answerPlace by remember { mutableStateOf(initial.answerPlace) }
    var showError by remember { mutableStateOf(false) }
    // Set on save when the trigger itself is the problem, so the field can say which of the two it is.
    var triggerError by remember { mutableStateOf<Int?>(null) }
    var triggerErrorOwner by remember { mutableStateOf("") }
    // Whether the prompt field has focus — decides whether its label carries the bracket tip.
    var textFocused by remember { mutableStateOf(false) }

    // A prompt wrapped in [brackets] is inserted literally — that is what makes it a snippet, and only
    // a snippet can carry a typed trigger (issue #283).
    val isSnippet = snippetBodyOf(text.trim()) != null

    // "Requires selection" has no meaning for a snippet: it is written verbatim, the selection is never
    // read. Clear it the moment the brackets appear rather than saving a flag that quietly does nothing.
    // An automatic prompt is the opposite case: it always works on the dictation, so the switch is set
    // and locked while "Apply automatically" is on (see [promptRequiresSelection]).
    LaunchedEffect(isSnippet, autoApply) {
        requiresSelection = promptRequiresSelection(text.trim(), requiresSelection, autoApply)
    }

    JetPrefAlertDialog(
        scrollModifier = florisDialogScroll(),
        title = stringRes(
            if (initial.id < 0) R.string.dictate__prompt_add else R.string.dictate__prompt_edit,
        ),
        confirmLabel = stringRes(R.string.action__save),
        onConfirm = {
            val cleanTrigger = trigger.trim()
            val owner = if (cleanTrigger.isEmpty()) null else triggerOwner(cleanTrigger)
            when {
                name.isBlank() || text.isBlank() -> showError = true
                cleanTrigger.isNotEmpty() && !SnippetTriggers.isValidTrigger(cleanTrigger) -> {
                    triggerError = R.string.dictate__prompt_trigger_error_invalid
                }
                owner != null -> {
                    triggerErrorOwner = owner
                    triggerError = R.string.dictate__prompt_trigger_error_duplicate
                }
                else -> onSave(
                    name.trim(),
                    text.trim(),
                    requiresSelection,
                    autoApply,
                    reasoning,
                    cleanTrigger.ifBlank { null },
                    promptAnswerPlace(text.trim(), answerPlace, requiresSelection, autoApply),
                )
            }
        },
        dismissLabel = stringRes(R.string.action__cancel),
        onDismiss = onDismiss,
        neutralLabel = onDelete?.let { stringRes(R.string.action__delete) },
        onNeutral = { onDelete?.invoke() },
        allowOutsideDismissal = true,
    ) {
        Column {
            OutlinedTextField(
                modifier = Modifier.fillMaxWidth(),
                value = name,
                onValueChange = { name = it; showError = false },
                label = { Text(stringRes(R.string.dictate__prompt_name_title)) },
                placeholder = { Text(stringRes(R.string.dictate__prompt_name_placeholder)) },
                singleLine = true,
                isError = showError && name.isBlank(),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                modifier = Modifier
                    .fillMaxWidth()
                    // Cap the height so a long prompt scrolls inside the field instead of stretching the
                    // whole dialog into a scroll (issue #149).
                    .heightIn(min = 110.dp, max = 220.dp)
                    .onFocusChanged { textFocused = it.isFocused },
                value = text,
                onValueChange = { text = it; showError = false },
                // An empty, untouched field carries the tip about the brackets in place of the bare
                // "Prompt" label — that sentence is the whole answer to issue #283, and inside the field
                // it costs no extra height. As soon as the field is used, the label shrinks back to
                // "Prompt" and the tip moves into the placeholder.
                label = {
                    Text(
                        text = stringRes(
                            if (text.isEmpty() && !textFocused) {
                                R.string.dictate__prompt_text_placeholder
                            } else {
                                R.string.dictate__prompt_text_title
                            },
                        ),
                        maxLines = 2,
                    )
                },
                placeholder = { Text(stringRes(R.string.dictate__prompt_text_placeholder)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                isError = showError && text.isBlank(),
            )
            // The typed shortcut appears only once the text is wrapped in brackets — a shortcut on an
            // AI prompt would do nothing anyway, and the field's arrival is itself the hint that the
            // brackets turned this into a snippet (issue #283).
            if (isSnippet) {
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    modifier = Modifier.fillMaxWidth(),
                    value = trigger,
                    onValueChange = { trigger = it; triggerError = null },
                    label = { Text(stringRes(R.string.dictate__prompt_trigger_title)) },
                    placeholder = { Text(stringRes(R.string.dictate__prompt_trigger_placeholder)) },
                    singleLine = true,
                    isError = triggerError != null,
                    // Only an error takes space under the field; there is no standing help line.
                    supportingText = triggerError?.let { error ->
                        { Text(text = stringRes(error, "name" to triggerErrorOwner)) }
                    },
                )
            }
            Spacer(Modifier.height(12.dp))
            // The two toggles keep only their title inline; the longer description now shows on a
            // long-press as a tooltip, so the (already tall) editor dialog stays compact.
            TooltipSwitchRow(
                title = stringRes(R.string.dictate__prompt_requires_selection_title),
                tooltip = stringRes(R.string.dictate__prompt_requires_selection_summary),
                checked = requiresSelection,
                onCheckedChange = { requiresSelection = it },
                // A snippet is inserted verbatim and never looks at a selection, so the switch would be
                // a promise the prompt cannot keep — it is cleared and locked while the brackets are
                // there, and selectable again the moment they are gone. An automatic prompt keeps it
                // set and locked, because off it would only ever see its own instruction.
                enabled = !isSnippet && !autoApply,
            )
            // Only a prompt that works on selected text has a choice (issue #229).
            if (requiresSelection && !isSnippet && !autoApply) {
                PromptChoiceRow(
                    title = stringRes(R.string.dictate__prompt_answer_place_title),
                    options = AnswerPlace.entries,
                    selected = answerPlace,
                    label = { answerPlaceLabel(it) },
                    onSelected = { answerPlace = it },
                )
            }
            TooltipSwitchRow(
                title = stringRes(R.string.dictate__prompt_auto_apply_title),
                tooltip = stringRes(R.string.dictate__prompt_auto_apply_summary),
                checked = autoApply,
                onCheckedChange = { autoApply = it },
            )
            // The prompt's own reasoning level (#155), resolved against the rewording model's words.
            PromptChoiceRow(
                title = stringRes(R.string.dictate__prompt_reasoning_title),
                dialogTitle = stringRes(R.string.dictate__reasoning_effort_title),
                options = PromptReasoning.entries,
                selected = reasoning,
                label = { promptReasoningLabel(it) },
                onSelected = { reasoning = it },
            )
            Spacer(Modifier.height(12.dp))
            // Contribute this prompt to the community library (issue #105) — a tonal button, only enabled
            // once there is something worth sharing; the submission itself happens as a GitHub pull request.
            val shareEnabled = name.isNotBlank() && text.isNotBlank()
            Surface(
                onClick = { onShare(name.trim(), text.trim(), requiresSelection, autoApply) },
                enabled = shareEnabled,
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = stringRes(R.string.dictate__prompt_share_title),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

/**
 * The pinned entry point into the community prompt library (issue #105), shown at the top of the
 * Prompts screen. A tinted, tappable banner so it is obvious without opening the overflow menu.
 */
@Composable
private fun CommunityLibraryEntry(onClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.secondaryContainer,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Default.CloudDownload,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Text(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp),
                text = stringRes(R.string.dictate__prompt_library_menu),
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                style = MaterialTheme.typography.bodyLarge,
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

/**
 * What sets a prompt apart, in words, and only where there is something to say. These were two bare icons on
 * every row, dimmed when they did not apply, and nothing on the page said what they mean.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PromptTypeTags(requiresSelection: Boolean, autoApply: Boolean, modifier: Modifier = Modifier) {
    if (!requiresSelection && !autoApply) return
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (requiresSelection) {
            PromptTypeTag(Icons.Default.SelectAll, stringRes(R.string.dictate__prompt_badge_selection))
        }
        if (autoApply) {
            PromptTypeTag(Icons.Default.Autorenew, stringRes(R.string.dictate__prompt_badge_auto))
        }
    }
}

@Composable
private fun PromptTypeTag(icon: ImageVector, text: String) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Row(
            modifier = Modifier.padding(start = 6.dp, end = 8.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp))
            Text(text, style = MaterialTheme.typography.labelSmall)
        }
    }
}

/**
 * A compact toggle row: the shared [SwitchRow] with its title only, and [tooltip] (the former inline
 * description) surfaced on a long-press so the editor dialog stays short.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TooltipSwitchRow(
    title: String,
    tooltip: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(tooltip) } },
        state = rememberTooltipState(isPersistent = false),
    ) {
        SwitchRow(title = title, checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

/**
 * One of a prompt's choices: a label that opens the shared radio dialog. Used for its reasoning level (#155),
 * whose levels are in no provider's words, since a prompt outlives the provider it was written for
 * ([PromptReasoning]), and for where its answer goes (#229).
 */
@Composable
private fun <T> PromptChoiceRow(
    title: String,
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelected: (T) -> Unit,
    dialogTitle: String = title,
) {
    var dialogOpen by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { dialogOpen = true }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1f).padding(end = 12.dp),
            maxLines = 1,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label(selected),
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
            )
            Icon(
                imageVector = Icons.Default.ArrowDropDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
    if (dialogOpen) {
        ReasoningChoiceDialog(
            title = dialogTitle,
            options = options,
            initial = selected,
            label = label,
            onConfirm = { onSelected(it); dialogOpen = false },
            onDismiss = { dialogOpen = false },
        )
    }
}
