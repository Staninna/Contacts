package org.fossify.contacts.fork.ui.common

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.fossify.commons.models.contacts.Contact
import org.fossify.contacts.fork.ui.theme.AvatarPalette
import org.fossify.contacts.fork.ui.theme.avatarPaletteFor
import kotlin.math.max

/**
 * Where a person's picture comes from. Android keeps a small and a full version of a photo, and
 * private contacts carry theirs as a bitmap, because no address book holds a file for them.
 */
@Immutable
data class Face(val thumbnail: String = "", val full: String = "", val bitmap: Bitmap? = null) {
    val exists get() = thumbnail.isNotEmpty() || full.isNotEmpty() || bitmap != null

    /** Thumbnails are 96 pixels, which is only sharp in a list row. */
    fun uriFor(size: Dp) = if (size > 48.dp) full.ifEmpty { thumbnail } else thumbnail.ifEmpty { full }
}

fun Contact.face() = Face(thumbnailUri, photoUri, photo)

/**
 * A contact's photo, or their initial on a theme-tinted shape when there is none.
 * Photos are decoded off the main thread at the size they're shown and kept in a
 * small memory cache, so long lists scroll without stutter. [behind] is the color the avatar lies on.
 */
@Composable
fun ContactAvatar(
    name: String,
    face: Face,
    size: Dp,
    modifier: Modifier = Modifier,
    shape: Shape = CircleShape,
    colorKey: String = name,
    behind: Color = Color.Unspecified,
) {
    val context = LocalContext.current
    val px = with(LocalDensity.current) { size.roundToPx() }
    val uri = face.uriFor(size)
    val version = PhotoCache.version
    val image by produceState(face.bitmap?.asImageBitmap() ?: PhotoCache.peek(uri, px), face, px, version) {
        // Until the new picture is decoded the old one stays, so an edit doesn't flash the initial.
        value = face.bitmap?.asImageBitmap() ?: PhotoCache.load(context, uri, px)
    }
    // On a card of its own color the shape would be invisible, so there the two colors trade places.
    val palette = avatarPaletteFor(colorKey).let { if (it.container == behind) AvatarPalette(it.content, it.container) else it }
    Box(
        modifier = modifier
            .size(size)
            .clip(shape),
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(targetState = image, animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(), label = "avatar") { shown ->
            if (shown != null) {
                Image(
                    bitmap = shown,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (name.isBlank()) {
                Box(Modifier.fillMaxSize().background(palette.container), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Person, contentDescription = null, tint = palette.content, modifier = Modifier.fillMaxSize(0.5f))
                }
            } else {
                val measurer = rememberTextMeasurer()
                val style = MaterialTheme.typography.titleMedium.copy(color = palette.content, fontWeight = FontWeight.Medium, lineHeight = TextUnit.Unspecified)
                // Drawn and not a Text: the letter follows the circle, also while the circle grows,
                // and the name is right beside it, so a screen reader has no use for it.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(palette.container)
                        .drawBehind {
                            val letter = measurer.measure(initialOf(name), style.copy(fontSize = (this.size.minDimension * 0.42f).toSp()))
                            drawText(letter, topLeft = Offset((this.size.width - letter.size.width) / 2, (this.size.height - letter.size.height) / 2))
                        },
                )
            }
        }
    }
}

fun initialOf(name: String): String {
    val first = name.trim().firstOrNull { it.isLetterOrDigit() } ?: return "#"
    return if (first.isLetter()) first.uppercase() else "#"
}

object PhotoCache {
    private val cache = object : LruCache<String, ImageBitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    /** Goes up when the photos may have changed. Faces on screen watch it and load again. */
    var version by mutableIntStateOf(0)
        private set

    private fun key(uri: String, px: Int) = "$uri@${bucket(px)}"

    /** Sizes are rounded up to a few buckets, so a list and its header can share a decode. */
    private fun bucket(px: Int) = when {
        px <= 128 -> 128
        px <= 256 -> 256
        px <= 640 -> 640
        else -> 1080
    }

    fun peek(uri: String, px: Int): ImageBitmap? = if (uri.isEmpty()) null else cache.get(key(uri, px))

    suspend fun load(context: Context, uri: String, px: Int): ImageBitmap? {
        if (uri.isEmpty()) return null
        return withContext(Dispatchers.IO) {
            val k = key(uri, px)
            cache.get(k)?.let { return@withContext it }
            val target = bucket(px)
            val decoded = runCatching { decode(context, Uri.parse(uri), target) }.getOrNull() ?: return@withContext null
            val image = decoded.asImageBitmap()
            cache.put(k, image)
            image
        }
    }

    /** Call when the address book changed: a new thumbnail keeps the address of the old one. */
    fun clear() {
        cache.evictAll()
        version++
    }

    private fun decode(context: Context, uri: Uri, target: Int): Bitmap? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        val smallest = minOf(bounds.outWidth, bounds.outHeight)
        while (smallest / (sample * 2) >= target) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = max(1, sample) }
        return resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    }
}
