package org.fossify.contacts.fork.ui.common

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect

/** Lets a face fly from a list to the page it opens. Null on screens that have nowhere to fly to. */
@OptIn(ExperimentalSharedTransitionApi::class)
class SharedPhotos(val transition: SharedTransitionScope, val visibility: AnimatedVisibilityScope)

val LocalSharedPhotos = staticCompositionLocalOf<SharedPhotos?> { null }

/**
 * Marks a face as the one with [key] on both sides of the flight. Someone can be on the screen
 * more than once, as a favorite and as a row, so the key also has to say which of them it is.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedPhoto(key: String?): Modifier {
    val shared = LocalSharedPhotos.current
    if (shared == null || key == null) return this
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Rect>()
    return with(shared.transition) {
        this@sharedPhoto.sharedElement(
            rememberSharedContentState(key),
            shared.visibility,
            boundsTransform = BoundsTransform { _, _ -> spec },
        )
    }
}
