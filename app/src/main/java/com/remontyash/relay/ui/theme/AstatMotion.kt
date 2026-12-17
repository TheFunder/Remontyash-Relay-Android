package com.remontyash.relay.ui.theme

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

object AstatMotion {
    fun <T> spatialFast(): FiniteAnimationSpec<T> =
        spring(dampingRatio = 0.78f, stiffness = 620f)

    fun <T> spatialDefault(): FiniteAnimationSpec<T> =
        spring(dampingRatio = 0.82f, stiffness = 380f)

    fun <T> spatialExpressive(): FiniteAnimationSpec<T> =
        spring(dampingRatio = 0.68f, stiffness = 340f)

    fun <T> effectsFast(): FiniteAnimationSpec<T> =
        tween(durationMillis = 160, easing = FastOutSlowInEasing)

    fun <T> effectsDefault(): FiniteAnimationSpec<T> =
        tween(durationMillis = 260, easing = FastOutSlowInEasing)

    fun <T> themeMorph(): FiniteAnimationSpec<T> =
        tween(durationMillis = 420, easing = FastOutSlowInEasing)
}
