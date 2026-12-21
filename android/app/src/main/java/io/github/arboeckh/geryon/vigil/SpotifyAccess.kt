package io.github.arboeckh.geryon.vigil

import android.service.notification.NotificationListenerService

/**
 * Reads no notifications. Android only lets an app control another's playback while it holds
 * notification access, and that access is held by a service like this one, so it has to exist.
 */
class SpotifyAccess : NotificationListenerService()
