package com.localllm.desktop.ui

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.localllm.android.ui.glass.GIcon
import com.localllm.android.ui.glass.GIcons
import com.localllm.android.ui.glass.GText
import com.localllm.android.ui.glass.GlassTheme
import java.io.File
import javax.swing.JFileChooser

/**
 * First-party GlassTheme dropdown menu (real Popup menu — never a fake toggle chip or OS ComboBox).
 */
@Composable
fun <T> GDropdownField(
    selectedLabel: String,
    options: List<Pair<T, String>>,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val triggerInteraction = remember { MutableInteractionSource() }
    val triggerHovered by triggerInteraction.collectIsHoveredAsState()

    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(if (triggerHovered) GlassTheme.colors.surfaceVariant else GlassTheme.colors.surface)
                .border(
                    1.dp,
                    if (expanded || triggerHovered) GlassTheme.colors.primary.copy(alpha = 0.55f) else GlassTheme.colors.outline,
                    RoundedCornerShape(10.dp)
                )
                .hoverable(triggerInteraction)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(interactionSource = triggerInteraction, indication = null) { expanded = !expanded }
                .padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            GText(
                text = selectedLabel,
                style = GlassTheme.type.bodySmall,
                color = GlassTheme.colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(6.dp))
            GIcon(
                imageVector = if (expanded) GIcons.ArrowUp else GIcons.ArrowDown,
                contentDescription = null,
                tint = GlassTheme.colors.onSurfaceVariant,
                modifier = Modifier.size(15.dp)
            )
        }

        if (expanded) {
            Popup(
                alignment = Alignment.TopStart,
                offset = IntOffset(0, 42),
                onDismissRequest = { expanded = false },
                properties = PopupProperties(focusable = true)
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(min = 210.dp, max = 320.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(GlassTheme.colors.surface)
                        .border(1.dp, GlassTheme.colors.outline, RoundedCornerShape(12.dp))
                        .padding(4.dp)
                ) {
                    options.forEach { (value, label) ->
                        val rowInteraction = remember { MutableInteractionSource() }
                        val rowHovered by rowInteraction.collectIsHoveredAsState()
                        val isSelected = label == selectedLabel
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    when {
                                        isSelected -> GlassTheme.colors.primary.copy(alpha = 0.16f)
                                        rowHovered -> GlassTheme.colors.surfaceVariant
                                        else -> Color.Transparent
                                    }
                                )
                                .hoverable(rowInteraction)
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable(interactionSource = rowInteraction, indication = null) {
                                    expanded = false
                                    onSelect(value)
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            GText(
                                text = label,
                                style = GlassTheme.type.bodySmall,
                                color = if (isSelected) GlassTheme.colors.primary else GlassTheme.colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (isSelected) {
                                GIcon(GIcons.Check, contentDescription = null, tint = GlassTheme.colors.primary, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Opens the native OS file/folder chooser dialog so users never have to hand-type paths. */
object NativeFilePicker {
    fun pickFile(title: String, directoriesOnly: Boolean = false): File? = runCatching {
        val chooser = JFileChooser().apply {
            dialogTitle = title
            fileSelectionMode = if (directoriesOnly) JFileChooser.DIRECTORIES_ONLY else JFileChooser.FILES_ONLY
        }
        val result = chooser.showOpenDialog(null)
        if (result == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
    }.getOrNull()
}
