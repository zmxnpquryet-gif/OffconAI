package com.localllm.shared.ui.seaglass.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.localllm.shared.ui.seaglass.material.SeaGlassIcon
import com.localllm.shared.ui.seaglass.material.SeaGlassIconKind
import com.localllm.shared.ui.seaglass.material.SeaGlassIndication
import com.localllm.shared.ui.seaglass.material.SeaGlassStyles
import com.localllm.shared.ui.seaglass.material.SeaGlassSurface
import com.localllm.shared.ui.seaglass.material.SeaGlassText
import com.localllm.shared.ui.seaglass.material.seaGlass
import com.localllm.shared.ui.seaglass.shapes.MorphingRoundedCornerShape
import com.localllm.shared.ui.seaglass.shapes.SeaGlassCornerScale
import com.localllm.shared.ui.seaglass.theme.LocalSeaGlassTumble
import com.localllm.shared.ui.seaglass.theme.SeaGlassTheme
import com.localllm.shared.ui.seaglass.theme.SeaGlassTone

/**
 * Full-round frosted Sea Glass prompt bar (`+`, live editable `BasicTextField`, Mic, and elevated Waveform button).
 */
@Composable
fun SeaGlassPromptBar(
    value: String,
    onValueChange: (String) -> Unit,
    onPlusClick: () -> Unit,
    onMicClick: () -> Unit,
    onWaveClick: () -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Ask anything",
    palette: SeaGlassTone = SeaGlassTheme.colors.cobalt
) {
    val tumble = LocalSeaGlassTumble.current
    val pillShape = remember(tumble) { MorphingRoundedCornerShape(SeaGlassCornerScale.pill, tumble = tumble * 0.6f) }
    val circleShape = remember(tumble) { MorphingRoundedCornerShape(SeaGlassCornerScale.pill, tumble = tumble * 0.4f) }

    val plusInteraction = remember { MutableInteractionSource() }
    val micInteraction = remember { MutableInteractionSource() }
    val waveInteraction = remember { MutableInteractionSource() }

    SeaGlassSurface(
        palette = palette,
        shape = pillShape,
        style = SeaGlassStyles.Pill,
        modifier = modifier.height(54.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .hoverable(plusInteraction)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(
                        interactionSource = plusInteraction,
                        indication = SeaGlassIndication(palette.hi),
                        role = Role.Button,
                        onClick = onPlusClick
                    ),
                contentAlignment = Alignment.Center
            ) {
                SeaGlassIcon(SeaGlassIconKind.Plus, contentDescription = "Add", modifier = Modifier.size(18.dp), tint = palette.ink)
            }

            Spacer(Modifier.width(4.dp))

            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (value.isEmpty()) {
                    SeaGlassText(
                        text = placeholder,
                        style = SeaGlassTheme.typography.body,
                        color = palette.ink.copy(alpha = 0.72f),
                        maxLines = 1
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = SeaGlassTheme.typography.body.copy(color = palette.ink),
                    cursorBrush = SolidColor(palette.ink),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(Modifier.width(6.dp))

            Box(
                modifier = Modifier
                    .size(34.dp)
                    .hoverable(micInteraction)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(
                        interactionSource = micInteraction,
                        indication = SeaGlassIndication(palette.hi),
                        role = Role.Button,
                        onClick = onMicClick
                    ),
                contentAlignment = Alignment.Center
            ) {
                SeaGlassIcon(SeaGlassIconKind.Mic, contentDescription = "Mic", modifier = Modifier.size(17.dp), tint = palette.ink)
            }

            Spacer(Modifier.width(4.dp))

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .seaGlass(
                        palette = SeaGlassTheme.colors.frost,
                        shape = circleShape,
                        style = SeaGlassStyles.Subtle,
                        interactionSource = waveInteraction
                    )
                    .hoverable(waveInteraction)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(
                        interactionSource = waveInteraction,
                        indication = SeaGlassIndication(palette.hi),
                        role = Role.Button,
                        onClick = onWaveClick
                    ),
                contentAlignment = Alignment.Center
            ) {
                SeaGlassIcon(SeaGlassIconKind.Waveform, contentDescription = "Voice", modifier = Modifier.size(17.dp), tint = palette.ink)
            }
        }
    }
}
