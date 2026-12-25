package com.songtrivia.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.songtrivia.MainActivity
import com.songtrivia.R
import com.songtrivia.data.Fact
import com.songtrivia.data.SongMeta
import com.songtrivia.ui.cover.CoverSource
import com.songtrivia.ui.cover.coverColor
import com.songtrivia.ui.cover.scaledSize
import com.songtrivia.ui.cover.swatchesOf

/** Posts the app's single, silent fact card (ID 1001), replacing it in place, with the song's cover and colour. */
class TriviaNotifier(private val context: Context, private val covers: CoverSource) : Card {

    fun ensureChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.channel_name),
            NotificationManager.IMPORTANCE_LOW,
        )
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    /**
     * Shows one sourced fact for [song] (design §2). [facts] is the cycling order and [factIds] their ids,
     * carried in the "Another fact" intent so the next card can be rebuilt even if the app was killed.
     */
    fun showFact(songKey: String, song: SongMeta, factIds: List<String>, facts: List<Fact>, index: Int) {
        if (!canPost() || facts.isEmpty()) return
        val card = cardContent(song, facts, index)
        val openSong = PendingIntent.getActivity(
            context, songKey.hashCode(),
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(MainActivity.EXTRA_SONG_KEY, songKey),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(card.title)
            .setContentText(card.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(card.text))
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openSong)
        val cover = covers.cover(songKey)
        builder.setColor(coverColor(cover?.let(::swatchesOf), songKey))
        cover?.let { runCatching { small(it) }.getOrNull() }?.let(builder::setLargeIcon)
        if (card.showAnother) {
            val another = PendingIntent.getBroadcast(
                context, songKey.hashCode(),
                Intent(context, AnotherFactReceiver::class.java)
                    .putExtra(AnotherFactReceiver.EXTRA_SONG_KEY, songKey)
                    .putStringArrayListExtra(AnotherFactReceiver.EXTRA_FACT_IDS, ArrayList(factIds))
                    .putExtra(AnotherFactReceiver.EXTRA_INDEX, card.nextIndex),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            builder.addAction(0, context.getString(R.string.another_fact), another)
        }
        builder.addAction(0, context.getString(R.string.read_more), openSong)
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build())
    }

    override fun show(songKey: String, song: SongMeta, factIds: List<String>, facts: List<Fact>, index: Int) =
        showFact(songKey, song, factIds, facts, index)

    /** Removes the card, e.g. when the song is paused or the music app is closed. */
    override fun clear() {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }

    /** Players can send huge pictures; the card only needs a small one. */
    private fun small(bitmap: Bitmap): Bitmap {
        val (w, h) = scaledSize(bitmap.width, bitmap.height)
        return if (w == bitmap.width && h == bitmap.height) bitmap else Bitmap.createScaledBitmap(bitmap, w, h, true)
    }

    private fun canPost(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    companion object {
        const val CHANNEL_ID = "song_trivia"
        const val NOTIFICATION_ID = 1001
    }
}
