package expo.modules.linphone

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.content.ContextCompat

data class NotificationConfig(
    val incomingTitle: String = "Incoming Voice Call",
    val ongoingTitle: String = "Voice Call",
    val answerButtonText: String = "Answer",
    val declineButtonText: String = "Decline",
    val hangupButtonText: String = "Hangup",
    val incomingChannelName: String = "Incoming Voice Calls",
    val ongoingChannelName: String = "Active Voice Calls",
    val ringtoneEnabled: Boolean = true,
    val smallIconName: String? = null
)

class LinphoneCallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val callId = intent.getStringExtra(LinphoneCallService.EXTRA_CALL_ID)
        when (intent.action) {
            LinphoneCallService.ACTION_ANSWER -> {
                ExpoLinphoneModule.handleNotificationAnswer(callId)
                try {
                    context.packageManager.getLaunchIntentForPackage(context.packageName)?.let { launch ->
                        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        context.startActivity(launch)
                    }
                } catch (_: Exception) {}
            }
            LinphoneCallService.ACTION_DECLINE -> {
                ExpoLinphoneModule.handleNotificationDecline(callId)
            }
        }
    }
}

class LinphoneCallService : Service() {
    companion object {
        private const val TAG = "ExpoLinphoneService"
        const val ONGOING_CHANNEL_ID = "expo_linphone_ongoing_channel"
        const val INCOMING_CHANNEL_ID = "expo_linphone_incoming_channel"
        const val NOTIFICATION_ID = 40812

        const val EXTRA_CALL_ID = "callId"
        const val EXTRA_REMOTE_ADDRESS = "remoteAddress"
        const val EXTRA_DISPLAY_NAME = "displayName"
        const val EXTRA_CALL_STATE = "callState"
        const val EXTRA_IS_INCOMING_RINGING = "isIncomingRinging"

        const val ACTION_ANSWER = "expo.modules.linphone.ACTION_ANSWER"
        const val ACTION_DECLINE = "expo.modules.linphone.ACTION_DECLINE"

        @Volatile
        var config: NotificationConfig = NotificationConfig()

        private var activeRingtone: Ringtone? = null

        fun start(
            context: Context,
            callId: String,
            remoteAddress: String,
            displayName: String?,
            callState: String,
            isIncomingRinging: Boolean
        ): Boolean {
            val intent = Intent(context, LinphoneCallService::class.java).apply {
                putExtra(EXTRA_CALL_ID, callId)
                putExtra(EXTRA_REMOTE_ADDRESS, remoteAddress)
                putExtra(EXTRA_DISPLAY_NAME, displayName)
                putExtra(EXTRA_CALL_STATE, callState)
                putExtra(EXTRA_IS_INCOMING_RINGING, isIncomingRinging)
            }
            return try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
                true
            } catch (e: Exception) {
                Log.w(TAG, "Unable to start call foreground service: ${e.message}")
                false
            }
        }

        fun stop(context: Context) {
            stopRingtone()
            try {
                context.stopService(Intent(context, LinphoneCallService::class.java))
            } catch (_: Exception) {}
        }

        private fun startRingtone(context: Context) {
            if (!config.ringtoneEnabled || activeRingtone?.isPlaying == true) return
            try {
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                val ringtone = RingtoneManager.getRingtone(context, uri)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    ringtone?.isLooping = true
                }
                ringtone?.play()
                activeRingtone = ringtone
            } catch (_: Exception) {}
        }

        private fun stopRingtone() {
            try {
                activeRingtone?.stop()
            } catch (_: Exception) {}
            activeRingtone = null
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun resolveSmallIcon(isIncomingRinging: Boolean): Int {
        val customName = config.smallIconName?.takeIf { it.isNotBlank() }
        if (customName != null) {
            val resId = resources.getIdentifier(customName, "drawable", packageName)
            if (resId != 0) return resId
        }
        return if (isIncomingRinging) {
            android.R.drawable.sym_call_incoming
        } else {
            android.R.drawable.sym_call_outgoing
        }
    }

    private fun canUseFullScreenIntent(): Boolean {
        val hasPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.USE_FULL_SCREEN_INTENT
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPermission) return false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            return manager?.canUseFullScreenIntent() == true
        }
        return true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val currentConfig = config
        createNotificationChannels(currentConfig)

        val callId = intent?.getStringExtra(EXTRA_CALL_ID) ?: ""
        val remoteAddress = intent?.getStringExtra(EXTRA_REMOTE_ADDRESS)?.takeIf { it.isNotBlank() } ?: "SIP Call"
        val displayName = intent?.getStringExtra(EXTRA_DISPLAY_NAME)?.takeIf { it.isNotBlank() }
        val callerLabel = displayName ?: remoteAddress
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
        val smallIcon = resolveSmallIcon(isIncomingRinging)

        val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val caller = Person.Builder()
                .setName(callerLabel)
                .setImportant(true)
                .build()

            val style = if (isIncomingRinging) {
                Notification.CallStyle.forIncomingCall(caller, declineIntent, answerIntent)
            } else {
                Notification.CallStyle.forOngoingCall(caller, declineIntent)
            }

            Notification.Builder(this, channelId)
                .setSmallIcon(smallIcon)
                .setStyle(style)
                .setCategory(Notification.CATEGORY_CALL)
                .setOngoing(true)
                .apply {
                    if (contentPendingIntent != null) {
                        setContentIntent(contentPendingIntent)
                        if (isIncomingRinging && canUseFullScreenIntent()) {
                            setFullScreenIntent(contentPendingIntent, true)
                        }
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
                .setContentTitle(
                    if (isIncomingRinging) currentConfig.incomingTitle
                    else "${currentConfig.ongoingTitle} ($callState)"
                )
                .setContentText(callerLabel)
                .setSmallIcon(smallIcon)
                .setCategory(Notification.CATEGORY_CALL)
                .setOngoing(true)
                .apply {
                    if (contentPendingIntent != null) setContentIntent(contentPendingIntent)
                    if (isIncomingRinging) {
                        @Suppress("DEPRECATION")
                        addAction(android.R.drawable.ic_menu_call, currentConfig.answerButtonText, answerIntent)
                    }
                    @Suppress("DEPRECATION")
                    addAction(
                        android.R.drawable.ic_menu_close_clear_cancel,
                        if (isIncomingRinging) currentConfig.declineButtonText else currentConfig.hangupButtonText,
                        declineIntent
                    )
                }
                .build()
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to promote call service to foreground: ${e.message}")
            stopRingtone()
            stopSelf()
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopRingtone()
        super.onDestroy()
    }

    private fun createNotificationChannels(currentConfig: NotificationConfig) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            val incomingChannel = NotificationChannel(
                INCOMING_CHANNEL_ID,
                currentConfig.incomingChannelName,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Heads-up alerts for incoming SIP voice calls"
                setSound(null, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).build())
                enableVibration(true)
            }
            manager.createNotificationChannel(incomingChannel)

            val ongoingChannel = NotificationChannel(
                ONGOING_CHANNEL_ID,
                currentConfig.ongoingChannelName,
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Ongoing status bar indicator during active calls"
                setShowBadge(false)
            }
            manager.createNotificationChannel(ongoingChannel)
        }
    }
}
