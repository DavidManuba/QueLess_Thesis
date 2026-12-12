package com.example.tryqueueless

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.view.accessibility.AccessibilityManager
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.util.Calendar
import java.util.Locale

/* ---------------------------- Text helpers ---------------------------- */

fun maskNameForDoh(name: String): String {
    return name.trim()
        .replace(".", " ").replace(",", " ")   // "M." -> "M"
        .split("\\s+".toRegex())
        .filter { it.isNotEmpty() }
        .joinToString(" ") { part ->
            if (part.length <= 1) part
            else part.first().uppercaseChar() + "*".repeat(part.length - 1)
        }
}

/**
 * "06-0407-000-0004051" -> "06-****-***-***4051".
 * Keeps the first 2 and last 4 digits so staff and the customer can still recognise the card.
 */
fun maskPwdId(id: String): String {
    val clean = id.trim()
    val chars = clean.indices.filter { clean[it].isLetterOrDigit() }
    if (chars.size <= 6) return clean
    val keep = (chars.take(2) + chars.takeLast(4)).toSet()
    return clean.mapIndexed { i, c -> if (c.isLetterOrDigit() && i !in keep) '*' else c }.joinToString("")
}

/** ₱1,234.50 */
fun peso(amount: Double): String = "₱" + String.format(Locale.US, "%,.2f", amount)

/** "145 pesos and 50 centavos": the voice reads this better than "₱145.50". */
fun pesoSpoken(amount: Double): String {
    val cents = Math.round(amount * 100)
    val pesos = cents / 100
    val c = cents % 100
    return if (c == 0L) "$pesos pesos" else "$pesos pesos and $c centavos"
}

/** "P-004" -> "P 4" so the voice doesn't say "P minus zero zero four". */
fun spokenTicket(ticket: String): String {
    val parts = ticket.split("-")
    if (parts.size != 2) return ticket
    val number = parts[1].trimStart('0').ifEmpty { "0" }
    return "${parts[0]} $number"
}

fun startOfToday(): Long = Calendar.getInstance().apply {
    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

/* ------------------------- Voice + vibration ------------------------- */

enum class VibePattern(val timings: LongArray) {
    TAP(longArrayOf(0, 40)),
    CONFIRM(longArrayOf(0, 120, 90, 120)),
    ALERT(longArrayOf(0, 500, 200, 500, 200, 900))
}

/**
 * One shared text-to-speech engine + vibrator for the whole app.
 *
 * If TalkBack is ON, TalkBack already reads the screen, so we only speak
 * IMPORTANT messages (order ready, errors) to avoid two voices at once.
 */
class AlertManager(context: Context) {
    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pending: String? = null

    var speechRate: Float = 1f
        set(value) {
            field = value
            tts?.setSpeechRate(value)
        }

    init {
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val result = tts?.setLanguage(Locale.US)
                ttsReady = result != TextToSpeech.LANG_MISSING_DATA &&
                        result != TextToSpeech.LANG_NOT_SUPPORTED
                tts?.setSpeechRate(speechRate)
                pending?.let { speakNow(it) }
                pending = null
            }
        }
    }

    val isTalkBackOn: Boolean
        get() {
            val am = appContext.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            return am != null && am.isEnabled && am.isTouchExplorationEnabled
        }

    fun speak(message: String, important: Boolean = false) {
        if (!important && isTalkBackOn) return
        if (!ttsReady) {
            pending = message
            return
        }
        speakNow(message)
    }

    private fun speakNow(message: String) {
        tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "queueless_${System.nanoTime()}")
    }

    fun stopSpeaking() {
        tts?.stop()
    }

    fun vibrate(pattern: VibePattern) {
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (vibrator == null || !vibrator.hasVibrator()) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createWaveform(pattern.timings, -1))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(pattern.timings, -1)
        }
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}

/* ---------------------- System notification ---------------------- */

/** Shows "Your order is ready" in the phone's notification shade, even if the app is in the background. */
object OrderNotifier {
    private const val CHANNEL_ID = "order_status"

    fun ensureChannel(context: Context) {
        val channel = NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_HIGH)
            .setName("Order status")
            .setDescription("Tells you when your order is being prepared and when it is ready")
            .setVibrationEnabled(true)
            .setVibrationPattern(VibePattern.ALERT.timings)
            .build()
        NotificationManagerCompat.from(context).createNotificationChannel(channel)
    }

    @SuppressLint("MissingPermission")
    fun notify(context: Context, title: String, text: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return

        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pending = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVibrate(VibePattern.ALERT.timings)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        NotificationManagerCompat.from(context).notify(1001, notification)
    }
}
