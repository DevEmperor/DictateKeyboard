/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.ime.keyboard

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.ime.input.LocalInputFeedbackController
import dev.patrickgold.florisboard.ime.text.keyboard.TextKeyData
import dev.patrickgold.florisboard.ime.theme.FlorisImeUi
import dev.patrickgold.jetpref.datastore.model.collectAsState
import org.florisboard.lib.compose.onAccent
import org.florisboard.lib.snygg.ui.SnyggButton
import org.florisboard.lib.snygg.ui.SnyggIcon
import org.florisboard.lib.snygg.ui.SnyggText

/**
 * Below this height the picture goes and the words and the button stay: a phone lying on its side has no
 * room for all of them. A notice with a paragraph to say needs [ParagraphHeight] on top.
 */
private val PictureMinHeight = 170.dp
private val ParagraphHeight = 70.dp

/** Lines longer than this are hard to read, but a low panel has only its width to put a paragraph in. */
private val TextMaxWidth = 320.dp
private val TextMaxWidthLowPanel = 520.dp

/**
 * What a panel shows when it has nothing to show: a picture, what is the matter, and the button that does
 * something about it. One for all of them — each panel had its own bare line of text, and what could be
 * tapped underneath was more text that did not look like it.
 *
 * It borrows the elements the clipboard's own notices have had in every theme for as long as there are
 * themes, so a user's theme covers it already.
 */
@Composable
fun PanelNotice(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    message: String? = null,
    action: String? = null,
    iconSize: Dp = 28.dp,
    onAction: () -> Unit = {},
) {
    val prefs by FlorisPreferenceStore
    val accent by prefs.theme.accentColor.collectAsState()
    val inputFeedbackController = LocalInputFeedbackController.current
    val pop = remember { Animatable(0.4f) }
    LaunchedEffect(Unit) {
        pop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow))
    }
    BoxWithConstraints(
        contentAlignment = Alignment.Center,
        modifier = modifier.fillMaxSize(),
    ) {
        val showPicture = maxHeight >= PictureMinHeight + if (message != null) ParagraphHeight else 0.dp
        val textWidth = Modifier.widthIn(max = if (showPicture) TextMaxWidth else TextMaxWidthLowPanel)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp),
        ) {
            if (showPicture) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .padding(bottom = 6.dp)
                        .graphicsLayer {
                            scaleX = pop.value
                            scaleY = pop.value
                        }
                        .size(56.dp)
                        .background(accent, CircleShape),
                ) {
                    SnyggIcon(
                        imageVector = icon,
                        tint = accent.onAccent(),
                        modifier = Modifier.size(iconSize),
                    )
                }
            }
            SnyggText(
                elementName = FlorisImeUi.ClipboardHistoryLockedTitle.elementName,
                modifier = textWidth,
                textAlign = TextAlign.Center,
                text = title,
            )
            if (message != null) {
                SnyggText(
                    elementName = FlorisImeUi.ClipboardHistoryLockedMessage.elementName,
                    modifier = textWidth,
                    textAlign = TextAlign.Center,
                    text = message,
                )
            }
            if (action != null) {
                SnyggButton(
                    elementName = FlorisImeUi.ClipboardHistoryDisabledButton.elementName,
                    modifier = Modifier.padding(top = 8.dp),
                    onClick = {
                        inputFeedbackController.keyPress(TextKeyData.UNSPECIFIED)
                        onAction()
                    },
                ) {
                    SnyggText(text = action)
                }
            }
        }
    }
}
