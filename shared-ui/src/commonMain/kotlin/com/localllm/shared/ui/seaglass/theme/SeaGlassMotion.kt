package com.localllm.shared.ui.seaglass.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring

/**
 * Dual Spring Physics tokens:
 * - Spatial springs drive position, width, scale, and corner morphing with subtle overshoot.
 * - Effects springs drive color, alpha, and luminous rim transitions without bounce.
 *
 * Passing [motionScale] (e.g. `0.3f` for slow-motion inspection) scales spring stiffness by
 * `scale^2` so natural spring frequency slows proportionally while damping ratio stays invariant.
 */
object SeaGlassMotion {

    private fun scaledStiffness(baseStiffness: Float, motionScale: Float): Float {
        val clamped = motionScale.coerceIn(0.15f, 2f)
        return baseStiffness * clamped * clamped
    }

    fun <T> fastSpatial(
        motionScale: Float = 1f,
        visibilityThreshold: T? = null
    ): SpringSpec<T> = spring(
        dampingRatio = 0.62f,
        stiffness = scaledStiffness(750f, motionScale),
        visibilityThreshold = visibilityThreshold
    )

    fun <T> defaultSpatial(
        motionScale: Float = 1f,
        visibilityThreshold: T? = null
    ): SpringSpec<T> = spring(
        dampingRatio = 0.78f,
        stiffness = scaledStiffness(380f, motionScale),
        visibilityThreshold = visibilityThreshold
    )

    fun <T> slowSpatial(
        motionScale: Float = 1f,
        visibilityThreshold: T? = null
    ): SpringSpec<T> = spring(
        dampingRatio = 0.82f,
        stiffness = scaledStiffness(200f, motionScale),
        visibilityThreshold = visibilityThreshold
    )

    fun <T> effects(
        motionScale: Float = 1f,
        visibilityThreshold: T? = null
    ): SpringSpec<T> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = scaledStiffness(500f, motionScale),
        visibilityThreshold = visibilityThreshold
    )

    fun durationMillis(baseMs: Int, motionScale: Float): Int =
        (baseMs / motionScale.coerceIn(0.15f, 2f)).toInt().coerceAtLeast(1)
}
