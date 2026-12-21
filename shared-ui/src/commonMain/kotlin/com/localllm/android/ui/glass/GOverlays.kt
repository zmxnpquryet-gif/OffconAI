package com.localllm.android.ui.glass

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.localllm.shared.core.SharedI18n
import com.localllm.shared.core.SharedTextKey

/** Full-screen scaffold replacing M3 Scaffold (no insets magic; callers own padding). */
@Composable
fun GScaffold(
    modifier: Modifier = Modifier,
    topBar: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    content: @Composable () -> Unit
) {
    Column(modifier = modifier.fillMaxSize().background(GlassTheme.colors.background)) {
        topBar()
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) { content() }
        bottomBar()
    }
}

/** 56dp top bar replacing M3 TopAppBar. */
@Composable
fun GTopBar(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {}
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(60.dp)
            .background(GlassTheme.colors.background)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Box(modifier = Modifier.width(48.dp), contentAlignment = Alignment.Center) { navigationIcon() }
        Box(modifier = Modifier.weight(1f)) { title() }
        Row(verticalAlignment = Alignment.CenterVertically, content = actions)
    }
}

/** Dialog replacing M3 AlertDialog. */
@Composable
fun GDialog(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    confirmButton: (@Composable () -> Unit)? = null,
    dismissButton: (@Composable () -> Unit)? = null
) {
    Dialog(onDismissRequest = onDismissRequest) {
        var shown by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { shown = true }
        AnimatedVisibility(
            visible = shown,
            enter = fadeIn(tween(GlassMotion.StandardMs)) +
                scaleIn(initialScale = 0.94f, animationSpec = tween(GlassMotion.StandardMs))
        ) {
            GCard(modifier = modifier.fillMaxWidth(), cornerRadius = if (LocalSeaGlassMode.current) 24.dp else 20.dp) {
                Column(modifier = Modifier.padding(24.dp)) {
                    title?.let {
                        it()
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                    text?.let { it() }
                    if (confirmButton != null || dismissButton != null) {
                        Spacer(modifier = Modifier.height(18.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            dismissButton?.let { it() }
                            if (confirmButton != null && dismissButton != null) {
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            confirmButton?.let { it() }
                        }
                    }
                }
            }
        }
    }
}

/** Popup menu replacing M3 DropdownMenu. */
@Composable
fun GMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    if (!expanded) return
    Popup(
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true)
    ) {
        var shown by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { shown = true }
        AnimatedVisibility(
            visible = shown,
            enter = fadeIn(tween(GlassMotion.FastMs)) +
                scaleIn(initialScale = 0.94f, animationSpec = tween(GlassMotion.FastMs))
        ) {
            GCard(modifier = modifier, cornerRadius = 16.dp) {
                Column(
                    modifier = Modifier.padding(vertical = 8.dp),
                    content = content
                )
            }
        }
    }
}

@Composable
fun GMenuItem(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    text: @Composable () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val rowBg by animateColorAsState(
        targetValue = if (hovered) GlassTheme.colors.surfaceVariant.copy(alpha = 0.65f) else Color.Transparent,
        animationSpec = tween(GlassMotion.FastMs),
        label = "menuItemBackground"
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .pressScale(interaction, pressedScale = 0.985f)
            .background(rowBg)
            .hoverable(interaction)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        leadingIcon?.let {
            it()
            Spacer(modifier = Modifier.width(12.dp))
        }
        Box(modifier = Modifier.weight(1f)) { text() }
        trailingIcon?.let {
            Spacer(modifier = Modifier.width(12.dp))
            it()
        }
    }
}

/**
 * Navigation-bar insets captured from the host Activity window.
 *
 * Dialog windows on some OEM builds (e.g. Samsung One UI with 3-button
 * navigation) report zero navigation-bar insets when
 * `decorFitsSystemWindows = false`, so sheet content drawn inside a Dialog
 * would extend behind the nav bar and its lowest rows become untappable.
 * MainActivity provides the Activity's real insets here as a fallback.
 */
val LocalHostNavBarInsets = staticCompositionLocalOf { WindowInsets(0, 0, 0, 0) }

/**
 * Bottom sheet replacing M3 ModalBottomSheet.
 *
 * The content column is height-capped to [maxHeightFraction] of the window and scrolls
 * when it overflows, so a long list (e.g. the indexed-document library) can never push
 * its rows off the top of the sheet or grow past the screen. Navigation-bar insets are
 * applied to the sheet itself, which keeps the last row above the gesture bar.
 */
@Composable
fun GSheet(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    maxHeightFraction: Float = 0.85f,
    content: @Composable ColumnScope.() -> Unit
) {
    if (!visible) return
    val dismissLabel = SharedI18n.get(SharedTextKey.CLOSE)
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val maxSheetContentHeight = maxHeight * maxHeightFraction
            var shown by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) { shown = true }
            AnimatedVisibility(
                visible = shown,
                enter = fadeIn(tween(GlassMotion.FastMs)),
                exit = fadeOut(tween(GlassMotion.FastMs))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f))
                        .semantics { contentDescription = dismissLabel }
                        .clickable(onClick = onDismissRequest)
                )
            }
            AnimatedVisibility(
                visible = shown,
                enter = slideInVertically(tween(GlassMotion.SlowMs)) { it },
                exit = slideOutVertically(tween(GlassMotion.StandardMs)) { it },
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                Box(
                    modifier = modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
                        .background(GlassTheme.colors.surface.copy(alpha = 0.92f))
                        // Dialog windows may not report navigation-bar insets on all
                        // OEM builds; fall back to the host Activity's captured insets.
                        .windowInsetsPadding(
                            if (WindowInsets.navigationBars.getBottom(LocalDensity.current) > 0) {
                                WindowInsets.navigationBars
                            } else {
                                LocalHostNavBarInsets.current
                            }
                        )
                ) {
                    Column(
                        modifier = Modifier
                            .heightIn(max = maxSheetContentHeight)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 24.dp, vertical = 20.dp),
                        content = content
                    )
                }
            }
        }
    }
}

/**
 * Side drawer replacing M3 ModalNavigationDrawer (open state hoisted by caller;
 * no swipe gesture — opened via hamburger, closed via scrim tap or selection).
 */
@Composable
fun GDrawer(
    open: Boolean,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    drawerContent: @Composable BoxScope.() -> Unit,
    content: @Composable BoxScope.() -> Unit
) {
    Box(modifier = modifier.fillMaxSize()) {
        content()
        AnimatedVisibility(
            visible = open,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            val dismissLabel = SharedI18n.get(SharedTextKey.CLOSE)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .semantics { contentDescription = dismissLabel }
                    .clickable(onClick = onClose)
            )
        }
        AnimatedVisibility(
            visible = open,
            enter = slideInHorizontally { -it },
            exit = slideOutHorizontally { -it }
        ) {
            Box(modifier = Modifier.fillMaxHeight()) {
                drawerContent()
            }
        }
    }
}
