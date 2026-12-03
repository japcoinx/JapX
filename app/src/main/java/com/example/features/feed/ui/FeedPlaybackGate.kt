package com.example.features.feed.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * Ported from Vibely's FeedPlaybackGate (`feed_playback_gate.dart`).
 * Single coordinator deciding whether the active feed slide may play audio/video.
 * Pauses automatically when the app backgrounds or when any sheet/dialog covers the feed.
 */
@Stable
class FeedPlaybackGate {
    private var isAppPausedState by mutableStateOf(false)
    private var overlayPauseDepth by mutableIntStateOf(0)

    val canPlay: Boolean
        get() = !isAppPausedState && overlayPauseDepth == 0

    fun setAppPaused(paused: Boolean) {
        if (isAppPausedState != paused) {
            isAppPausedState = paused
        }
    }

    fun pushOverlayPause() {
        overlayPauseDepth++
    }

    fun popOverlayPause() {
        if (overlayPauseDepth > 0) {
            overlayPauseDepth--
        }
    }
}

@Composable
fun rememberFeedPlaybackGate(): FeedPlaybackGate {
    val gate = remember { FeedPlaybackGate() }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, gate) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> gate.setAppPaused(true)
                Lifecycle.Event.ON_RESUME -> gate.setAppPaused(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    return gate
}
