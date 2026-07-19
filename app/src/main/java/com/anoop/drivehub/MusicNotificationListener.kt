package com.anoop.drivehub

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.media.session.MediaSessionManager
import android.content.Context

object MusicData {
    var title: String = ""
    var artist: String = ""
    var packageName: String = ""
    var albumArt: android.graphics.Bitmap? = null
}

class MusicNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        updateMedia()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        try {
            val extras = sbn.notification.extras

            val pkg = sbn.packageName

            // 🔥 Only allow real media apps
            if (pkg != "com.apple.android.music" &&
                pkg != "com.spotify.music" &&
                !pkg.contains("bluetooth", true)) {
                return
            }

            android.util.Log.d("MUSIC_DEBUG", "Package: " + sbn.packageName)
            android.util.Log.d("MUSIC_DEBUG", "Keys: " + extras.keySet())

            val title = extras.getCharSequence(android.app.Notification.EXTRA_TITLE)?.toString()
                ?: extras.getCharSequence("android.title")?.toString()
                ?: ""

            val artist = extras.getCharSequence(android.app.Notification.EXTRA_TEXT)?.toString()
                ?: extras.getCharSequence("android.text")?.toString()
                ?: extras.getCharSequence("android.subText")?.toString()
                ?: ""

            val largeIcon = if (android.os.Build.VERSION.SDK_INT >= 33) {
                extras.getParcelable("android.largeIcon", android.graphics.Bitmap::class.java)
                    ?: extras.getParcelable(android.app.Notification.EXTRA_LARGE_ICON, android.graphics.Bitmap::class.java)
                    ?: extras.getParcelable(android.app.Notification.EXTRA_LARGE_ICON_BIG, android.graphics.Bitmap::class.java)
            } else {
                @Suppress("DEPRECATION")
                extras.getParcelable<android.graphics.Bitmap>("android.largeIcon")
                    ?: extras.getParcelable(android.app.Notification.EXTRA_LARGE_ICON)
                    ?: extras.getParcelable(android.app.Notification.EXTRA_LARGE_ICON_BIG)
            }

            val picture = extras.getParcelable<android.graphics.Bitmap>("android.picture")

            if (title.isNotEmpty() && !title.contains("Charging", true)) {
                MusicData.title = title
                MusicData.artist = artist
                MusicData.packageName = sbn.packageName
                MusicData.albumArt = largeIcon ?: picture
            }

            // 🔥 Always sync with active MediaSession (fix for Apple Music)
            try {
                val mediaSessionManager = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
                val controllers = mediaSessionManager.getActiveSessions(
                    android.content.ComponentName(this, MusicNotificationListener::class.java)
                )

                for (controller in controllers) {
                    val metadata = controller.metadata ?: continue
                    val state = controller.playbackState

                    // Only take currently playing session
                    if (state != null && state.state == android.media.session.PlaybackState.STATE_PLAYING) {

                        val titleSession = metadata.getString(android.media.MediaMetadata.METADATA_KEY_TITLE)
                        val artistSession = metadata.getString(android.media.MediaMetadata.METADATA_KEY_ARTIST)

                        val bitmap = metadata.getBitmap(android.media.MediaMetadata.METADATA_KEY_ALBUM_ART)
                            ?: metadata.getBitmap(android.media.MediaMetadata.METADATA_KEY_ART)

                        if (!titleSession.isNullOrEmpty()) {
                            MusicData.title = titleSession
                            MusicData.artist = artistSession ?: ""
                            MusicData.packageName = controller.packageName
                            MusicData.albumArt = bitmap

                            android.util.Log.d("MUSIC_FIX", "Title: $titleSession Artist: $artistSession")
                            break
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }

        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun updateMedia() {
        // No-op: using notification-based extraction in onNotificationPosted
    }
}