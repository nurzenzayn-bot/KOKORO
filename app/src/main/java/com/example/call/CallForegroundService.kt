package com.example.call

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R

class CallForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val peerTitle = intent?.getStringExtra(EXTRA_PEER_TITLE) ?: "Panggilan KOKORO"
        val peerStatus = intent?.getStringExtra(EXTRA_PEER_STATUS) ?: "Terhubung"
        val isIncoming = intent?.action == ACTION_INCOMING

        val channelId = if (isIncoming) CHANNEL_ID_INCOMING else CHANNEL_ID
        ensureNotificationChannel(incoming = isIncoming)

        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                this.flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(peerTitle)
            .setContentText(peerStatus)
            .setOngoing(!isIncoming)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openAppIntent)

        if (isIncoming) {
            // Try full-screen intent so the incoming call UI can surface on locked screens.
            val fullScreenPendingIntent = PendingIntent.getActivity(
                this,
                1,
                Intent(this, MainActivity::class.java).apply {
                    this.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(EXTRA_INCOMING_CALL, true)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.setFullScreenIntent(fullScreenPendingIntent, true)
        }

        val notification = builder.build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        return START_NOT_STICKY
    }

    private fun ensureNotificationChannel(incoming: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            if (!incoming) {
                val active = NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.notification_channel_calls_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = getString(R.string.notification_channel_calls_desc)
                }
                manager.createNotificationChannel(active)
            }
            val ring = NotificationChannel(
                CHANNEL_ID_INCOMING,
                getString(R.string.notification_channel_incoming_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = getString(R.string.notification_channel_incoming_desc)
                enableVibration(true)
                setSound(
                    android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_RINGTONE),
                    null
                )
            }
            manager.createNotificationChannel(ring)
        }
    }

    companion object {
        private const val CHANNEL_ID = "hexacall_active_call"
        private const val CHANNEL_ID_INCOMING = "hexacall_incoming_call"
        private const val NOTIFICATION_ID = 6061
        private const val ACTION_START = "com.example.call.ACTION_START"
        private const val ACTION_INCOMING = "com.example.call.ACTION_INCOMING"
        private const val ACTION_STOP = "com.example.call.ACTION_STOP"
        private const val EXTRA_PEER_TITLE = "peer_title"
        private const val EXTRA_PEER_STATUS = "peer_status"
        const val EXTRA_INCOMING_CALL = "incoming_call"

        fun start(context: Context, peerTitle: String, statusText: String) {
            val intent = Intent(context, CallForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_PEER_TITLE, peerTitle)
                putExtra(EXTRA_PEER_STATUS, statusText)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun startIncoming(context: Context, peerTitle: String, statusText: String) {
            val intent = Intent(context, CallForegroundService::class.java).apply {
                action = ACTION_INCOMING
                putExtra(EXTRA_PEER_TITLE, peerTitle)
                putExtra(EXTRA_PEER_STATUS, statusText)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, CallForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
                context.stopService(Intent(context, CallForegroundService::class.java))
            }
        }
    }
}
