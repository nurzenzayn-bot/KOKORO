package com.example.call

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

class CallForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                cancelIncomingNotification(this)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_DECLINE -> {
                val callId = intent.getStringExtra(EXTRA_CALL_ID).orEmpty()
                cancelIncomingNotification(this)
                _declineEvents.tryEmit(callId)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }

        val peerTitle = intent?.getStringExtra(EXTRA_PEER_TITLE) ?: "Panggilan KOKORO"
        val peerStatus = intent?.getStringExtra(EXTRA_PEER_STATUS) ?: "Terhubung"

        // Active call foreground service: cancel any incoming ringing notification first.
        cancelIncomingNotification(this)
        ensureActiveCallChannel(this)

        val openAppIntent = PendingIntent.getActivity(
            this,
            REQ_OPEN_ACTIVE,
            Intent(this, MainActivity::class.java).apply {
                this.flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val endCallIntent = PendingIntent.getService(
            this,
            REQ_END_ACTIVE,
            Intent(this, CallForegroundService::class.java).apply {
                action = ACTION_DECLINE
                putExtra(EXTRA_CALL_ID, intent?.getStringExtra(EXTRA_CALL_ID).orEmpty())
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(peerTitle)
            .setContentText(peerStatus)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openAppIntent)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                getString(R.string.call_end),
                endCallIntent
            )
            .build()

        val hasMicPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !hasMicPermission) {
            Log.w(TAG, "RECORD_AUDIO not granted; posting non-foreground call notification instead")
            try {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                ) {
                    NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, notification)
                }
            } catch (_: SecurityException) {
            }
            stopSelf()
            return START_NOT_STICKY
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to enter foreground for active call: ${e.message}")
            stopSelf()
        }

        return START_NOT_STICKY
    }

    companion object {
        private const val TAG = "CallForegroundService"
        private const val CHANNEL_ID = "kokoro_active_call"
        private const val CHANNEL_ID_INCOMING = "kokoro_incoming_call_v2"
        private const val NOTIFICATION_ID = 6061
        private const val INCOMING_NOTIFICATION_ID = 6062

        private const val REQ_OPEN_ACTIVE = 100
        private const val REQ_END_ACTIVE = 101
        private const val REQ_OPEN_INCOMING = 200
        private const val REQ_ACCEPT_INCOMING = 201
        private const val REQ_DECLINE_INCOMING = 202
        private const val REQ_FULLSCREEN_INCOMING = 203

        private const val ACTION_START = "com.example.call.ACTION_START"
        private const val ACTION_DECLINE = "com.example.call.ACTION_DECLINE"
        private const val ACTION_STOP = "com.example.call.ACTION_STOP"

        private const val EXTRA_PEER_TITLE = "peer_title"
        private const val EXTRA_PEER_STATUS = "peer_status"
        private const val EXTRA_CALL_ID = "call_id"

        const val EXTRA_INCOMING_CALL = "incoming_call"
        const val EXTRA_INCOMING_ACTION = "incoming_action"
        const val INCOMING_ACTION_SHOW = "show"
        const val INCOMING_ACTION_ACCEPT = "accept"

        private val _declineEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
        val declineEvents: SharedFlow<String> = _declineEvents.asSharedFlow()

        private fun ensureActiveCallChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(NotificationManager::class.java)
                val active = NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.notification_channel_calls_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = context.getString(R.string.notification_channel_calls_desc)
                    setSound(null, null)
                    enableVibration(false)
                }
                manager.createNotificationChannel(active)
            }
        }

        private fun ensureIncomingChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(NotificationManager::class.java)
                // Silent channel so CallRingtonePlayer is the single source of ringtone & vibration.
                val incoming = NotificationChannel(
                    CHANNEL_ID_INCOMING,
                    context.getString(R.string.notification_channel_incoming_name),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = context.getString(R.string.notification_channel_incoming_desc)
                    setSound(null, null)
                    enableVibration(false)
                }
                manager.createNotificationChannel(incoming)
            }
        }

        fun start(context: Context, peerTitle: String, statusText: String, callId: String = "") {
            cancelIncomingNotification(context)
            val intent = Intent(context, CallForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_PEER_TITLE, peerTitle)
                putExtra(EXTRA_PEER_STATUS, statusText)
                putExtra(EXTRA_CALL_ID, callId)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        /**
         * Posts a high-priority incoming call notification with Terima/Tolak actions without
         * starting a microphone foreground service while the call has not been answered yet.
         */
        fun showIncomingNotification(
            context: Context,
            callId: String,
            peerTitle: String,
            statusText: String
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                return
            }

            ensureIncomingChannel(context)

            val openIntent = PendingIntent.getActivity(
                context,
                REQ_OPEN_INCOMING,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
                    putExtra(EXTRA_INCOMING_CALL, true)
                    putExtra(EXTRA_INCOMING_ACTION, INCOMING_ACTION_SHOW)
                    putExtra(EXTRA_CALL_ID, callId)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val fullScreenIntent = PendingIntent.getActivity(
                context,
                REQ_FULLSCREEN_INCOMING,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(EXTRA_INCOMING_CALL, true)
                    putExtra(EXTRA_INCOMING_ACTION, INCOMING_ACTION_SHOW)
                    putExtra(EXTRA_CALL_ID, callId)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val acceptIntent = PendingIntent.getActivity(
                context,
                REQ_ACCEPT_INCOMING,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(EXTRA_INCOMING_CALL, true)
                    putExtra(EXTRA_INCOMING_ACTION, INCOMING_ACTION_ACCEPT)
                    putExtra(EXTRA_CALL_ID, callId)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val declineIntent = PendingIntent.getService(
                context,
                REQ_DECLINE_INCOMING,
                Intent(context, CallForegroundService::class.java).apply {
                    action = ACTION_DECLINE
                    putExtra(EXTRA_CALL_ID, callId)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_ID_INCOMING)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(peerTitle)
                .setContentText(statusText)
                .setOngoing(true)
                .setAutoCancel(false)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setContentIntent(openIntent)
                .setFullScreenIntent(fullScreenIntent, true)
                .addAction(
                    android.R.drawable.ic_menu_close_clear_cancel,
                    context.getString(R.string.call_decline),
                    declineIntent
                )
                .addAction(
                    android.R.drawable.ic_menu_call,
                    context.getString(R.string.call_accept),
                    acceptIntent
                )
                .build()

            try {
                NotificationManagerCompat.from(context).notify(INCOMING_NOTIFICATION_ID, notification)
            } catch (e: SecurityException) {
                Log.w(TAG, "Missing notification permission for incoming call: ${e.message}")
            }
        }

        fun cancelIncomingNotification(context: Context) {
            try {
                NotificationManagerCompat.from(context).cancel(INCOMING_NOTIFICATION_ID)
            } catch (_: Exception) {
            }
        }

        fun stop(context: Context) {
            cancelIncomingNotification(context)
            try {
                NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
            } catch (_: Exception) {
            }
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
