package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring

/**
 * BitChord PlayerSheetMotion: critically damped (no bounce) slide for full-screen sheet transitions.
 * Keeps motion fast at start, then settles gently so eyes can follow artwork/content.
 */
object PlayerSheetMotion {
    const val SLIDE_STIFFNESS: Float = 195f
    const val SLIDE_SETTLED_PX: Float = 0.5f

    fun <T> slideSpec() = spring<T>(
        dampingRatio = 1f,
        stiffness = SLIDE_STIFFNESS
    )
}
