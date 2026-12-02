package expo.modules.linphone

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder

class LinphoneCallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val callId = intent.getStringExtra(LinphoneCallService.EXTRA_CALL_ID)
        when (intent.action) {
            LinphoneCallService.ACTION_ANSWER -> {
                ExpoLinphoneModule.handleNotificationAnswer(callId)
                // Bring the app UI to the foreground when answering from the banner
                context.packageManager.getLaunchIntentForPackage(context.packageName)?.let { launch ->
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    context.startActivity(launch)
                }
            }

            LinphoneCallService.ACTION_DECLINE -> {
                ExpoLinphoneModule.handleNotificationDecline(callId)
            }
        }
    }
}

class LinphoneCallService : Service() {
    companion object {
        const val ONGOING_CHANNEL_ID = "expo_linphone_ongoing_channel"
        const val INCOMING_CHANNEL_ID = "expo_linphone_incoming_channel"
        const val NOTIFICATION_ID = 40812

        const val EXTRA_CALL_ID = "callId"
        const val EXTRA_REMOTE_ADDRESS = "remoteAddress"
        const val EXTRA_CALL_STATE = "callState"
        const val EXTRA_IS_INCOMING_RINGING = "isIncomingRinging"

        const val ACTION_ANSWER = "expo.modules.linphone.ACTION_ANSWER"
        const val ACTION_DECLINE = "expo.modules.linphone.ACTION_DECLINE"

        private var activeRingtone: Ringtone? = null

        fun start(
            context: Context,
            callId: String,
            remoteAddress: String,
            callState: String,
            isIncomingRinging: Boolean
        ) {
            val intent = Intent(context, LinphoneCallService::class.java).apply {
                putExtra(EXTRA_CALL_ID, callId)
                putExtra(EXTRA_REMOTE_ADDRESS, remoteAddress)
                putExtra(EXTRA_CALL_STATE, callState)
                putExtra(EXTRA_IS_INCOMING_RINGING, isIncomingRinging)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            stopRingtone()
            context.stopService(Intent(context, LinphoneCallService::class.java))
        }

        private fun startRingtone(context: Context) {
            if (activeRingtone?.isPlaying == true) return
            try {
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                val ringtone = RingtoneManager.getRingtone(context, uri)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    ringtone?.isLooping = true
                }
                ringtone?.play()
                activeRingtone = ringtone
            } catch (_: Exception) {
            }
        }

        private fun stopRingtone() {
            try {
                activeRingtone?.stop()
            } catch (_: Exception) {
            }
            activeRingtone = null
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createNotificationChannels()

        val callId = intent?.getStringExtra(EXTRA_CALL_ID) ?: ""
        val remoteAddress = intent?.getStringExtra(EXTRA_REMOTE_ADDRESS) ?: "SIP Call"
        val callState = intent?.getStringExtra(EXTRA_CALL_STATE) ?: "In progress"
        val isIncomingRinging = intent?.getBooleanExtra(EXTRA_IS_INCOMING_RINGING, false) ?: false

        if (isIncomingRinging) {
            startRingtone(this)
        } else {
            stopRingtone()
        }

        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val contentPendingIntent = if (launchIntent != null) {
            PendingIntent.getActivity(
                this,
                0,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else {
            null
        }

        val answerIntent = PendingIntent.getBroadcast(
            this,
            1,
            Intent(this, LinphoneCallActionReceiver::class.java).apply {
                action = ACTION_ANSWER
                putExtra(EXTRA_CALL_ID, callId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val declineIntent = PendingIntent.getBroadcast(
            this,
            2,
            Intent(this, LinphoneCallActionReceiver::class.java).apply {
                action = ACTION_DECLINE
                putExtra(EXTRA_CALL_ID, callId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val channelId = if (isIncomingRinging) INCOMING_CHANNEL_ID else ONGOING_CHANNEL_ID

        val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val caller = Person.Builder()
                .setName(remoteAddress)
                .setImportant(true)
                .build()

            val style = if (isIncomingRinging) {
                Notification.CallStyle.forIncomingCall(caller, declineIntent, answerIntent)
            } else {
                Notification.CallStyle.forOngoingCall(caller, declineIntent)
            }

            Notification.Builder(this, channelId)
                .setSmallIcon(android.R.drawable.sym_call_incoming)
                .setStyle(style)
                .setCategory(Notification.CATEGORY_CALL)
                .setOngoing(true)
                .apply {
                    if (contentPendingIntent != null) {
                        setContentIntent(contentPendingIntent)
                        if (isIncomingRinging) setFullScreenIntent(contentPendingIntent, true)
                    }
                }
                .build()
        } else {
            val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Notification.Builder(this, channelId)
            } else {
                @Suppress("DEPRECATION")
                Notification.Builder(this)
            }

            builder
                .setContentTitle(if (isIncomingRinging) "Incoming Voice Call" else "Voice Call ($callState)")
                .setContentText(remoteAddress)
                .setSmallIcon(if (isIncomingRinging) android.R.drawable.sym_call_incoming else android.R.drawable.sym_call_outgoing)
                .setCategory(Notification.CATEGORY_CALL)
                .setOngoing(true)
                .apply {
                    if (contentPendingIntent != null) setContentIntent(contentPendingIntent)
                    if (isIncomingRinging) {
                        @Suppress("DEPRECATION")
                        addAction(android.R.drawable.ic_menu_call, "Answer", answerIntent)
                    }
                    @Suppress("DEPRECATION")
                    addAction(
                        android.R.drawable.ic_menu_close_clear_cancel,
                        if (isIncomingRinging) "Decline" else "Hangup",
                        declineIntent
                    )
                }
                .build()
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopRingtone()
        super.onDestroy()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            // 1. High-importance channel so incoming calls pop up as heads-up banners
            if (manager.getNotificationChannel(INCOMING_CHANNEL_ID) == null) {
                val incomingChannel = NotificationChannel(
                    INCOMING_CHANNEL_ID,
                    "Incoming Voice Calls",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Heads-up alerts for incoming SIP voice calls"
                    setSound(
                        null,
                        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).build()
                    )
                    enableVibration(true)
                }
                manager.createNotificationChannel(incomingChannel)
            }

            // 2. Low-importance channel for ongoing active calls (no repeated sound/popup)
            if (manager.getNotificationChannel(ONGOING_CHANNEL_ID) == null) {
                val ongoingChannel = NotificationChannel(
                    ONGOING_CHANNEL_ID,
                    "Active Voice Calls",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Ongoing status bar indicator during active calls"
                    setShowBadge(false)
                }
                manager.createNotificationChannel(ongoingChannel)
            }
        }
    }
}
