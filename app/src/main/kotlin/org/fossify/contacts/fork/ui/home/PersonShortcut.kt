package org.fossify.contacts.fork.ui.home

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.os.Build
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.IconCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.fossify.commons.extensions.getContactPublicUri
import org.fossify.contacts.activities.ViewContactActivity
import org.fossify.contacts.fork.ui.common.PhotoCache
import org.fossify.contacts.fork.ui.common.initialOf
import kotlin.math.min

/**
 * Asks the launcher to put someone on the phone's home screen. The shortcut opens upstream's
 * [ViewContactActivity] with the contact's lasting address, which keeps working after a sync.
 * Returns false when the launcher can't do this.
 */
internal suspend fun pinPerson(context: Context, item: ContactItem): Boolean = withContext(Dispatchers.IO) {
    if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) return@withContext false
    val address = context.getContactPublicUri(item.contact)
    val photo = item.face.bitmap ?: PhotoCache.load(context, item.face.uriFor(108.dp), IconSize)?.asAndroidBitmap()
    val shortcut = ShortcutInfoCompat.Builder(context, "person_${address.lastPathSegment}")
        .setShortLabel(item.name)
        .setIcon(IconCompat.createWithAdaptiveBitmap(personIcon(context, item.name, photo)))
        .setIntent(Intent(Intent.ACTION_VIEW, address, context, ViewContactActivity::class.java))
        .build()
    ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
}

/** 108 dp on the sharpest screens, the size of an adaptive icon. */
private const val IconSize = 432

/** The launcher cuts its own shape out of this, so the picture fills the square. */
private fun personIcon(context: Context, name: String, photo: Bitmap?): Bitmap {
    val icon = createBitmap(IconSize, IconSize)
    val canvas = Canvas(icon)
    if (photo != null) {
        val side = min(photo.width, photo.height)
        val left = (photo.width - side) / 2
        val top = (photo.height - side) / 2
        canvas.drawBitmap(photo, Rect(left, top, left + side, top + side), Rect(0, 0, IconSize, IconSize), Paint(Paint.FILTER_BITMAP_FLAG))
        return icon
    }
    val wallpaper = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    canvas.drawColor(if (wallpaper) ContextCompat.getColor(context, android.R.color.system_accent1_100) else 0xFFEADDFF.toInt())
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (wallpaper) ContextCompat.getColor(context, android.R.color.system_accent1_900) else 0xFF21005D.toInt()
        textSize = IconSize * 0.3f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    canvas.drawText(initialOf(name), IconSize / 2f, IconSize / 2f - (paint.ascent() + paint.descent()) / 2, paint)
    return icon
}
