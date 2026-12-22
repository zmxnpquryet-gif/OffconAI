package com.localllm.desktop.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localllm.android.model.ChatAttachment
import com.localllm.android.model.ChatMessage
import com.localllm.android.model.MessageRole
import com.localllm.android.model.ReasoningEffortTier
import com.localllm.android.ui.chat.AssistantMarkdown
import com.localllm.android.ui.chat.PerformanceMetricsChip
import com.localllm.android.ui.chat.ReasoningCard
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
import com.localllm.desktop.state.DesktopUiState
import com.localllm.shared.ui.LocalFileImage
import kotlinx.coroutines.delay

/**
 * Center chat pane: centered `widthIn(max = 760.dp)` reading column, 14sp body typography,
 * bounded user bubbles, assistant Markdown + collapsible ReasoningCard + hover actions +
 * PerformanceMetricsChip, delegating empty state to [DesktopEmptyState] and input to [DesktopComposer].
 */
@Composable
fun DesktopChatPane(
    state: DesktopUiState,
    strings: DesktopStrings.Strings,
    onSend: (String) -> Unit,
    onStop: () -> Unit,
    onAttachFile: (ChatAttachment) -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onRegenerate: () -> Unit,
    onForkFrom: (String) -> Unit,
    onEditMessage: (String) -> Unit,
    onOpenModels: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var draft by remember(state.activeConversationId) { mutableStateOf("") }
    val listState = rememberLazyListState()
    val allMessages = remember(state.messages, state.streamingMessage) {
        if (state.streamingMessage != null) state.messages + state.streamingMessage else state.messages
    }

    LaunchedEffect(
        state.activeConversationId,
        allMessages.size,
        state.streamingMessage?.content?.length,
        state.streamingMessage?.reasoning?.length
    ) {
        if (allMessages.isNotEmpty()) {
            listState.scrollToItem(allMessages.lastIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(GlassTheme.colors.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            if (allMessages.isEmpty()) {
                DesktopEmptyState(
                    state = state,
                    strings = strings,
                    onPickPrompt = { prompt -> onSend(prompt) },
                    onOpenModels = onOpenModels,
                    modifier = Modifier.widthIn(max = 760.dp).fillMaxSize()
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.widthIn(max = 760.dp).fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    items(allMessages, key = { it.id }) { msg ->
                        val activeMtp = state.prefs.settings.enableMtp && (
                            state.activeModel?.supportsMtp == true ||
                                !state.activeModel?.localMtpDrafterPath.isNullOrBlank() ||
                                state.prefs.activeDrafterPath.isNotBlank() ||
                                state.prefs.modelDrafterOverrides.containsKey(state.activeModel?.localFilePath.orEmpty())
                            )
                        DesktopMessageRow(
                            message = msg,
                            effortLabel = ReasoningEffortTier.of(state.prefs.settings.reasoningEffort).localizedLabel(),
                            isMtpOn = activeMtp,
                            strings = strings,
                            onRegenerate = onRegenerate.takeIf {
                                !state.isGenerating && msg.id == state.messages.lastOrNull()?.id
                            },
                            onFork = { onForkFrom(msg.id) },
                            onEdit = {
                                draft = msg.content
                                onEditMessage(msg.content)
                            },
                            modifier = Modifier.animateItem(
                                fadeInSpec = tween(160),
                                placementSpec = tween(180)
                            )
                        )
                    }
                }
            }
        }

        DesktopComposer(
            draft = draft,
            onDraftChange = { draft = it },
            isGenerating = state.isGenerating,
            attachments = state.pendingAttachments,
            strings = strings,
            onSend = {
                val text = draft.trim()
                if (text.isNotEmpty() || state.pendingAttachments.isNotEmpty()) {
                    onSend(text)
                    draft = ""
                }
            },
            onStop = onStop,
            onAttachFile = onAttachFile,
            onRemoveAttachment = onRemoveAttachment,
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxWidth()
                .padding(start = 24.dp, end = 24.dp, bottom = if (LocalSeaGlassMode.current) 22.dp else 18.dp, top = 8.dp)
        )
    }
}

@Composable
private fun DesktopMessageRow(
    message: ChatMessage,
    effortLabel: String,
    isMtpOn: Boolean,
    strings: DesktopStrings.Strings,
    onRegenerate: (() -> Unit)?,
    onFork: () -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    val rowInteraction = remember { MutableInteractionSource() }
    val hovered by rowInteraction.collectIsHoveredAsState()
    var copied by remember(message.id) { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1600L)
            copied = false
        }
    }

    if (message.role == MessageRole.USER) {
        val isSeaGlass = LocalSeaGlassMode.current
        val userTone = seaGlassPalette(SeaGlassRole.Primary)
        Row(
            modifier = modifier.fillMaxWidth().hoverable(rowInteraction),
            horizontalArrangement = Arrangement.End
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .adaptiveGlassSurface(
                        cornerRadius = if (isSeaGlass) 18.dp else 12.dp,
                        fallbackBackground = GlassTheme.colors.surfaceVariant.copy(alpha = 0.72f),
                        fallbackBorderColor = GlassTheme.colors.outline.copy(alpha = 0.6f),
                        seaGlassTone = userTone,
                        seaGlassStyle = seaGlassStyle(SeaGlassPreset.DesktopControl)
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                message.attachments.forEach { att ->
                    if (att.isImage) {
                        LocalFileImage(
                            pathOrUri = att.uriString,
                            contentDescription = att.fileName,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(140.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    } else {
                        DesktopTag(att.fileName, mono = true)
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                }
                GText(
                    text = message.content,
                    style = GlassTheme.type.bodyMedium.copy(fontSize = 14.sp, lineHeight = 21.sp),
                    color = if (isSeaGlass) userTone.ink else GlassTheme.colors.onSurface
                )
            }
        }
    } else {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .hoverable(rowInteraction)
        ) {
            if (!message.reasoning.isNullOrBlank()) {
                ReasoningCard(
                    reasoningText = message.reasoning!!,
                    isStreaming = message.isReasoningStreaming,
                    reasoningEffortLabel = effortLabel,
                    initialExpanded = message.isReasoningStreaming
                )
                Spacer(modifier = Modifier.height(10.dp))
            }

            AssistantMarkdown(
                markdown = message.content,
                isStreaming = message.isStreaming,
                style = GlassTheme.type.bodyMedium.copy(fontSize = 14.sp, lineHeight = 22.sp),
                color = GlassTheme.colors.onBackground
            )

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                PerformanceMetricsChip(
                    tps = message.tps,
                    promptSpeed = message.promptSpeed,
                    contextTokens = message.contextTokens,
                    isMtpOn = isMtpOn
                )

                if (!message.isStreaming) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MessageActionPill(
                            label = if (copied) strings.copied else strings.copy,
                            emphasized = hovered || copied,
                            onClick = {
                                clipboard.setText(AnnotatedString(message.content))
                                copied = true
                            }
                        )
                        if (onRegenerate != null) {
                            MessageActionPill(label = strings.regenerate, emphasized = hovered, onClick = onRegenerate)
                        }
                        MessageActionPill(label = strings.forkChat, emphasized = hovered, onClick = onFork)
                        MessageActionPill(label = strings.edit, emphasized = hovered, onClick = onEdit)
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageActionPill(label: String, emphasized: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val alpha = if (hovered || emphasized) 1f else 0.55f
    val pillBg by animateColorAsState(
        targetValue = if (hovered) GlassTheme.colors.surfaceVariant else Color.Transparent,
        animationSpec = tween(120)
    )
    Box(
        modifier = Modifier
            .pressScale(interaction, pressedScale = 0.96f)
            .clip(RoundedCornerShape(7.dp))
            .background(pillBg)
            .hoverable(interaction)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        GText(
            text = label,
            fontSize = 11.sp,
            color = GlassTheme.colors.onSurfaceVariant.copy(alpha = alpha)
        )
    }
}
