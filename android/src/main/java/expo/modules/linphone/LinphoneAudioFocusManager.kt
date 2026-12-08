package expo.modules.linphone

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper

class LinphoneAudioFocusManager(
    private val contextProvider: () -> Context?,
    private val onAudioFocusLost: (() -> Unit)? = null
) {
    private var audioFocusRequest: AudioFocusRequest? = null
    private var hasLegacyFocus: Boolean = false
    private val mainHandler = Handler(Looper.getMainLooper())

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        if (focusChange == AudioManager.AUDIOFOCUS_LOSS ||
            focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
        ) {
            if (focusChange == AudioManager.AUDIOFOCUS_LOSS) {
                abandon()
            }
            mainHandler.post {
                onAudioFocusLost?.invoke()
            }
        }
    }

    fun request() {
        val context = contextProvider() ?: return
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (audioFocusRequest != null) return
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                .setAudioAttributes(attrs)
                .setOnAudioFocusChangeListener(focusChangeListener, mainHandler)
                .build()
            if (audioManager.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                audioFocusRequest = req
            }
        } else {
            if (hasLegacyFocus) return
            @Suppress("DEPRECATION")
            val result = audioManager.requestAudioFocus(
                focusChangeListener,
                AudioManager.STREAM_VOICE_CALL,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE
            )
            if (result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                hasLegacyFocus = true
            }
        }
    }

    fun abandon() {
        val context = contextProvider() ?: return
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { req ->
                audioManager.abandonAudioFocusRequest(req)
                audioFocusRequest = null
            }
        } else if (hasLegacyFocus) {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(focusChangeListener)
            hasLegacyFocus = false
        }
    }
}
