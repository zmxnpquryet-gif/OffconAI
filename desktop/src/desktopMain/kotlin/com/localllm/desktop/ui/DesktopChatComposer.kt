package com.localllm.desktop.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localllm.android.model.ChatAttachment
import com.localllm.android.ui.glass.GIcon
import com.localllm.android.ui.glass.GIcons
import com.localllm.android.ui.glass.GText
import com.localllm.android.ui.glass.GlassTheme
import com.localllm.android.ui.glass.LocalSeaGlassMode
import com.localllm.android.ui.glass.SeaGlassPreset
import com.localllm.android.ui.glass.SeaGlassRole
import com.localllm.android.ui.glass.adaptiveGlassSurface
import com.localllm.android.ui.glass.pressScale
import com.localllm.android.ui.glass.seaGlassPalette
import com.localllm.android.ui.glass.seaGlassStyle
import com.localllm.desktop.i18n.DesktopStrings

@Composable
internal fun DesktopComposer(
    draft: String,
    onDraftChange: (String) -> Unit,
    isGenerating: Boolean,
    attachments: List<ChatAttachment>,
    strings: DesktopStrings.Strings,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onAttachFile: (ChatAttachment) -> Unit,
    onRemoveAttachment: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .animateContentSize(tween(150))
            .adaptiveGlassSurface(
                cornerRadius = if (LocalSeaGlassMode.current) 24.dp else 16.dp,
                fallbackBackground = GlassTheme.colors.surface,
                fallbackBorderColor = GlassTheme.colors.outline,
                seaGlassTone = seaGlassPalette(SeaGlassRole.Neutral),
                seaGlassStyle = seaGlassStyle(SeaGlassPreset.DesktopControl)
            )
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        AnimatedVisibility(
            visible = attachments.isNotEmpty(),
            enter = fadeIn(tween(140)) + expandVertically(tween(160)),
            exit = fadeOut(tween(110)) + shrinkVertically(tween(140))
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                attachments.forEach { att ->
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(GlassTheme.colors.surfaceVariant)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GText(att.fileName, style = GlassTheme.type.labelSmall, color = GlassTheme.colors.onSurface)
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable { onRemoveAttachment(att.uriString) }
                        ) {
                            GIcon(GIcons.Close, contentDescription = null, tint = GlassTheme.colors.onSurfaceVariant, modifier = Modifier.size(12.dp))
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 38.dp, max = 160.dp)
                .verticalScroll(rememberScrollState())
        ) {
            if (draft.isEmpty()) {
                GText(
                    text = strings.inputPlaceholder,
                    style = GlassTheme.type.bodyMedium.copy(fontSize = 14.sp),
                    color = GlassTheme.colors.onSurfaceVariant
                )
            }
            BasicTextField(
                value = draft,
                onValueChange = onDraftChange,
                textStyle = GlassTheme.type.bodyMedium.copy(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = GlassTheme.colors.onSurface
                ),
                cursorBrush = SolidColor(GlassTheme.colors.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown) {
                            when {
                                event.key == Key.Enter && !event.isShiftPressed -> {
                                    if (!isGenerating && (draft.isNotBlank() || attachments.isNotEmpty())) onSend()
                                    true
                                }
                                event.key == Key.Escape && isGenerating -> {
                                    onStop()
                                    true
                                }
                                else -> false
                            }
                        } else {
                            false
                        }
                    }
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val attachInteraction = remember { MutableInteractionSource() }
                val attachHover by attachInteraction.collectIsHoveredAsState()
                Row(
                    modifier = Modifier
                        .pressScale(attachInteraction, pressedScale = 0.96f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (attachHover) GlassTheme.colors.surfaceVariant else Color.Transparent)
                        .border(1.dp, GlassTheme.colors.outline.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                        .hoverable(attachInteraction)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(interactionSource = attachInteraction, indication = null) {
                            NativeFilePicker.pickFile(strings.attach, directoriesOnly = false)?.let { file ->
                                val ext = file.extension.lowercase()
                                val isImg = ext in setOf("png", "jpg", "jpeg", "webp")
                                onAttachFile(ChatAttachment(file.absolutePath, if (isImg) "image/$ext" else "application/octet-stream", file.name, isImg))
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GIcon(GIcons.Add, contentDescription = strings.attach, tint = GlassTheme.colors.onSurfaceVariant, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    GText(strings.attach, style = GlassTheme.type.labelSmall, color = GlassTheme.colors.onSurfaceVariant)
                }
                GText(
                    text = strings.inputHint,
                    fontSize = 11.sp,
                    color = GlassTheme.colors.onSurfaceVariant.copy(alpha = 0.78f)
                )
            }

            val canSend = draft.isNotBlank() || attachments.isNotEmpty()
            DesktopPrimaryButton(
                onClick = { if (isGenerating) onStop() else if (canSend) onSend() },
                enabled = isGenerating || canSend,
                danger = isGenerating
            ) {
                GIcon(
                    imageVector = if (isGenerating) GIcons.Stop else GIcons.Send,
                    contentDescription = null,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                GText(
                    text = if (isGenerating) strings.stop else strings.send,
                    fontSize = 12.sp
                )
            }
        }
    }
}
