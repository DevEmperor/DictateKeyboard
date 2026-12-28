/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.app.setup

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material3.Button
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.dictate.ui.DictateWaveform
import kotlinx.coroutines.delay
import org.florisboard.lib.compose.stringRes
import java.text.BreakIterator

/** How much a [SetupButton] asks for. */
internal enum class ButtonWeight {
    /** What the page is there for. One of them at a time. */
    MAIN,

    /** Another thing to do here. */
    OTHER,

    /** Past it: later, not at all, without. */
    PAST,
}

/**
 * The wizard's button, in three weights that all look like something to press.
 *
 * The ways around a page used to be bare lines of text. They were quiet, as intended, and nobody could tell that
 * they were buttons: three of them under the first dictation read as a caption.
 */
@Composable
internal fun SetupButton(
    label: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    weight: ButtonWeight = ButtonWeight.OTHER,
    onClick: () -> Unit,
) {
    val content: @Composable RowScope.() -> Unit = {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(
            text = label,
            style = if (weight == ButtonWeight.MAIN) {
                MaterialTheme.typography.titleMedium
            } else {
                MaterialTheme.typography.labelLarge
            },
            textAlign = TextAlign.Center,
            // Not the whole rest of the row, or a short label would drift away from its icon.
            modifier = Modifier.weight(1f, fill = false),
        )
        if (trailingIcon != null) {
            Spacer(Modifier.width(10.dp))
            Icon(trailingIcon, contentDescription = null, modifier = Modifier.size(20.dp))
        }
    }
    val padding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)
    val sized = modifier.fillMaxWidth().heightIn(min = if (weight == ButtonWeight.MAIN) 56.dp else 48.dp)
    when (weight) {
        ButtonWeight.MAIN -> Button(onClick, sized, contentPadding = padding, content = content)
        ButtonWeight.OTHER -> FilledTonalButton(onClick, sized, contentPadding = padding, content = content)
        ButtonWeight.PAST -> OutlinedButton(onClick, sized, contentPadding = padding, content = content)
    }
}

/** One of the [SetupTiles]. */
internal data class SetupTile(val icon: ImageVector, val label: String, val onClick: () -> Unit)

/**
 * Things to do beside the main one, next to each other: stacked as buttons they took more of the page than what
 * the page is about. A single one is an ordinary button.
 */
@Composable
internal fun SetupTiles(tiles: List<SetupTile>, modifier: Modifier = Modifier) {
    if (tiles.size < 2) {
        tiles.forEach { SetupButton(it.label, modifier, icon = it.icon, onClick = it.onClick) }
        return
    }
    Row(
        // As high as the one with the longest label.
        modifier = modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        tiles.forEach { tile ->
            Surface(
                onClick = tile.onClick,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                ) {
                    Icon(tile.icon, contentDescription = null, modifier = Modifier.size(22.dp))
                    Text(
                        text = tile.label,
                        style = MaterialTheme.typography.labelLarge,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

/** What is selected, and the arrow that says there are others. */
@Composable
internal fun SelectButton(
    label: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) {
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        contentPadding = PaddingValues(start = 18.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(label, modifier = Modifier.weight(1f, fill = false))
        Spacer(Modifier.width(4.dp))
        Icon(Icons.Default.ArrowDropDown, contentDescription = null)
    }
}

/** The wizard's cards, a step darker than Material's own: buttons sit on them and have to stand out. */
@Composable
internal fun setupCardColors(): CardColors =
    CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)

internal val SetupCardShape = RoundedCornerShape(24.dp)

/** The mark in front of a way: in the accent for the main ones, plain for the rest. */
@Composable
internal fun IconPlate(icon: ImageVector, accent: Boolean, size: Dp = 44.dp) {
    Surface(
        shape = CircleShape,
        color = if (accent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
        contentColor = if (accent) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSecondaryContainer
        },
        modifier = Modifier.size(size),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.padding(size * 0.23f))
    }
}

/**
 * "1. Do this\n2. Do that" with a mark for every number.
 *
 * The strings keep their numbers, because that is what makes them a list to whoever translates them.
 */
@Composable
internal fun NumberedSteps(text: String, modifier: Modifier = Modifier) {
    val steps = remember(text) { text.split('\n').map { it.replaceFirst(LEADING_NUMBER, "") } }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        steps.forEachIndexed { index, step ->
            Row {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(24.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("${index + 1}", style = MaterialTheme.typography.labelMedium)
                    }
                }
                Text(
                    text = step,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(start = 12.dp, top = 2.dp),
                )
            }
        }
    }
}

private val LEADING_NUMBER = Regex("""^\d+\.\s*""")

/** Something has worked. */
@Composable
internal fun BouncingCheck(size: Dp, modifier: Modifier = Modifier) {
    val scale = remember { Animatable(0.4f) }
    LaunchedEffect(Unit) {
        scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
    }
    Surface(
        modifier = modifier.size(size).scale(scale.value),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
    ) {
        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.padding(size * 0.22f))
    }
}

/**
 * The welcome: Dictate's waveform, the same one the "What's new" tour opens with, and the sentence it turns into.
 *
 * The waveform says "this listens" and follows the user's accent colour. What it is *for* had to be read from the
 * paragraph below, so now it can be watched: the words arrive one by one, once, and then stand there.
 */
@Composable
internal fun WelcomeArt() {
    Column(
        modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        DictateWaveform(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(88.dp))
        Spacer(Modifier.height(16.dp))
        Surface(
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomEnd = 24.dp, bottomStart = 6.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Text(
                text = arrivingWords(stringRes(R.string.setup__try__sample)),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
            )
        }
    }
}

/** [sentence] word by word. The rest is laid out but not seen, so that nothing moves when it arrives. */
@Composable
private fun arrivingWords(sentence: String) = buildAnnotatedString {
    // A BreakIterator rather than the spaces, which Chinese and Japanese do not write.
    val ends = remember(sentence) {
        val words = BreakIterator.getWordInstance().apply { setText(sentence) }
        generateSequence { words.next().takeIf { it != BreakIterator.DONE } }.toList()
    }
    var arrived by remember(sentence) { mutableIntStateOf(if (ValueAnimator.areAnimatorsEnabled()) 0 else ends.size) }
    LaunchedEffect(sentence) {
        delay(700)
        while (arrived < ends.size) {
            // Spaces and punctuation come with the word before them.
            val from = ends.getOrElse(arrived - 1) { 0 }
            if (sentence.substring(from, ends[arrived]).any { it.isLetterOrDigit() }) delay(260)
            arrived++
        }
    }
    val end = ends.getOrElse(arrived - 1) { 0 }
    append(sentence.substring(0, end))
    withStyle(SpanStyle(color = Color.Transparent)) { append(sentence.substring(end)) }
}

/**
 * What the next screen looks like, for the two screens that are Android's and not ours: the list of keyboards with
 * its switches, and the one to pick from. The entry to look for carries the name it has there.
 *
 * Only a picture, so a screen reader skips it, but a tap goes where it shows: it looks like the real thing.
 */
@Composable
internal fun KeyboardListArt(pick: Boolean, keyboardName: String, otherName: String?, onClick: () -> Unit) {
    // Switched on again and again for whoever looks later, and simply on where animations are turned off.
    var on by remember { mutableStateOf(!ValueAnimator.areAnimatorsEnabled()) }
    LaunchedEffect(Unit) {
        while (ValueAnimator.areAnimatorsEnabled()) {
            delay(1_200)
            on = true
            delay(3_000)
            on = false
        }
    }
    val control: @Composable (Boolean) -> Unit = { checked ->
        if (pick) RadioButton(selected = checked, onClick = null) else Switch(checked = checked, onCheckedChange = null)
    }
    Surface(
        modifier = Modifier.widthIn(max = 320.dp).fillMaxWidth().clearAndSetSemantics { },
        shape = SetupCardShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(modifier = Modifier.clickable(onClick = onClick)) {
            val dictate = @Composable {
                ListArtRow(accent = true, name = keyboardName) { control(on) }
            }
            val other = @Composable {
                ListArtRow(accent = false, name = otherName) { control(pick && !on) }
            }
            // Where one is picked, the one in use is on top.
            if (pick) other() else dictate()
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            if (pick) dictate() else other()
        }
    }
}

/** [name] null stands for a keyboard that has a name of its own there, which is a bar here. */
@Composable
private fun ListArtRow(accent: Boolean, name: String?, control: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconPlate(Icons.Default.Keyboard, accent = accent, size = 36.dp)
        Box(modifier = Modifier.weight(1f).padding(horizontal = 14.dp)) {
            if (name != null) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (accent) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (accent) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            } else {
                Surface(
                    modifier = Modifier.width(96.dp).height(10.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.outlineVariant,
                    content = {},
                )
            }
        }
        control()
    }
}
