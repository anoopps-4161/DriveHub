package com.anoop.drivehub

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class MusicService : NotificationListenerService() {

    companion object {
        var currentTitle: String = ""
        var currentArtist: String = ""
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {

        val extras = sbn.notification.extras

        val title = extras.getString("android.title")
        val artist = extras.getString("android.text")

        if (title != null && artist != null) {
            currentTitle = title
            currentArtist = artist
        }
    }
}