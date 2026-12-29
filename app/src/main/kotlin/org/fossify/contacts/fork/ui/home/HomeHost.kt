package org.fossify.contacts.fork.ui.home

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.fossify.contacts.fork.ui.common.LocalSharedPhotos
import org.fossify.contacts.fork.ui.common.SharedPhotos
import org.fossify.contacts.fork.ui.details.OpenPage

/**
 * The list and the contact page that opens from it, in one place, so a photo can fly from one to
 * the other. The back gesture moves the photo along with the finger.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun HomeHost(page: OpenPage?, onClosePage: () -> Unit, home: @Composable () -> Unit, details: @Composable (OpenPage) -> Unit) {
    val shown = remember { SeekableTransitionState(page) }
    val scope = rememberCoroutineScope()
    val saved = rememberSaveableStateHolder()

    LaunchedEffect(page) { if (shown.currentState != page) shown.animateTo(page) }
    PredictiveBackHandler(enabled = page != null) { gesture ->
        try {
            gesture.collect { shown.seekTo(it.progress, targetState = null) }
            onClosePage()
        } catch (e: CancellationException) {
            // The finger went back, and so does the page.
            scope.launch { shown.animateTo(page) }
            throw e
        }
    }

    val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    SharedTransitionLayout(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        rememberTransition(shown, label = "page").AnimatedContent(
            transitionSpec = { fadeIn(fade) togetherWith fadeOut(fade) },
        ) { open ->
            CompositionLocalProvider(LocalSharedPhotos provides SharedPhotos(this@SharedTransitionLayout, this)) {
                if (open == null) saved.SaveableStateProvider("home") { home() } else details(open)
            }
        }
    }
}
