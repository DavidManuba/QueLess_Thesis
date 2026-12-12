package com.example.tryqueueless

import android.content.Context
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

/* ------------------------------------------------------------------
 * Accessibility settings for QueueLess.
 *
 * Everything the Accessibility tab changes lives in ONE object
 * (A11ySettings). It is saved on the phone (so it works even before
 * login) and copied to Firestore "accessibility_preferences/{uid}"
 * so the settings follow the account (ERD: ACCESSIBILITY_PREFERENCE).
 * ------------------------------------------------------------------ */

enum class AppTheme(val label: String, val description: String) {
    STANDARD("Cafe", "Warm cream and cocoa"),
    CALM("Calm", "Soft, muted colors"),
    DARK("Dark", "Easy on the eyes at night"),
    HIGH_CONTRAST("High contrast", "Black, white and yellow")
}

/** Color-blind friendly color sets. "Normal" keeps the theme's own colors. */
enum class ColorVision(val label: String, val description: String) {
    NORMAL("Normal colors", "The usual colors"),
    DEUTERANOPIA("Deuteranopia", "Green-weak: red and green look alike"),
    PROTANOPIA("Protanopia", "Red-weak: reds look dark"),
    TRITANOPIA("Tritanopia", "Blue and yellow look alike"),
    MONOCHROMACY("Monochromacy", "No colors: clear shades of gray")
}

/**
 * Quick setup (first launch). Five needs, grouped by WHAT HELPS rather than by diagnosis,
 * so no two choices do the same thing. Together they cover every group in the thesis scope.
 * Speech or language needs no setting: the whole app already works by tapping, no talking.
 */
enum class AccessProfile(val label: String, val helps: String, val forWho: String, val emoji: String) {
    SEEING("Seeing", "Bigger text, high-contrast colors and read aloud", "Blind or low vision", "👁️"),
    HEARING("Hearing", "Vibration and flashing alerts instead of sound", "Deaf or hard of hearing", "🦻"),
    TOUCH("Touch and movement", "Extra-large buttons that are easy to tap", "Physical or motor disability", "✋"),
    READING("Reading and understanding", "Picture menu and an easier-to-read font", "Learning or intellectual disability, dyslexia", "📖"),
    CALM("Calm and focus", "Soft colors and no moving effects", "Autism, ADHD, psychosocial disability", "🌿")
}

/** Older app versions saved these names: map them to the new needs. */
private val LEGACY_PROFILES = mapOf(
    "VISION" to AccessProfile.SEEING,
    "MOTOR" to AccessProfile.TOUCH,
    "AUTISM" to AccessProfile.CALM,
    "ADHD" to AccessProfile.CALM,
    "PSYCHOSOCIAL" to AccessProfile.CALM,
    "LEARNING" to AccessProfile.READING,
    "INTELLECTUAL" to AccessProfile.READING
)

private fun profileFromName(name: String): AccessProfile? =
    AccessProfile.values().find { it.name == name } ?: LEGACY_PROFILES[name]

/** Settings a profile can switch on (and off again). */
enum class ProfileFeature { READ_ALOUD, BIG_BUTTONS, PICTURE_MENU, REDUCE_MOTION, READABLE_FONT, FLASH_ALERTS }

val AccessProfile.features: Set<ProfileFeature>
    get() = when (this) {
        AccessProfile.SEEING -> setOf(ProfileFeature.READ_ALOUD)
        AccessProfile.HEARING -> setOf(ProfileFeature.FLASH_ALERTS)
        AccessProfile.TOUCH -> setOf(ProfileFeature.BIG_BUTTONS)
        AccessProfile.READING -> setOf(ProfileFeature.PICTURE_MENU, ProfileFeature.READABLE_FONT)
        AccessProfile.CALM -> setOf(ProfileFeature.REDUCE_MOTION)
    }

val AccessProfile.theme: AppTheme?
    get() = when (this) {
        AccessProfile.SEEING -> AppTheme.HIGH_CONTRAST
        AccessProfile.CALM -> AppTheme.CALM
        else -> null
    }

val AccessProfile.minTextScale: Float
    get() = when (this) {
        AccessProfile.SEEING -> 1.5f
        else -> 1f
    }

/** Notes the customer may choose to share with the cafe staff. */
val ACCESS_NOTE_OPTIONS = listOf(
    "I am Deaf or hard of hearing. Please show me, don't call out.",
    "I am blind or have low vision. Please tell me when you arrive.",
    "I can't speak easily. I will point or type.",
    "Please speak slowly and clearly.",
    "I use a wheelchair. Please bring the order to my table.",
    "Please keep it calm and quiet around me."
)

data class A11ySettings(
    val profiles: Set<AccessProfile> = emptySet(),
    val theme: AppTheme = AppTheme.STANDARD,
    val textScale: Float = 1f,            // 1.0 = 100%, 2.0 = 200%
    val readableFont: Boolean = false,    // dyslexia-friendly spacing
    val bigButtons: Boolean = false,      // 64 dp touch targets
    val pictureMode: Boolean = false,     // big pictures, fewer words
    val reduceMotion: Boolean = false,
    val readAloud: Boolean = false,       // text-to-speech
    val speechRate: Float = 1f,
    val vibration: Boolean = true,
    val flashAlerts: Boolean = false,     // pulsing frame on alerts
    val colorVision: ColorVision = ColorVision.NORMAL,
    val leftHanded: Boolean = false,      // main buttons move to the left side
    val helperMode: Boolean = false,
    val accessNotes: Set<String> = emptySet(),
    val customNote: String = "",
    val onboardingDone: Boolean = false,
    val updatedAt: Long = 0L
) {
    val isHighContrast: Boolean get() = theme == AppTheme.HIGH_CONTRAST
    val minTouch: Dp get() = if (bigButtons) 64.dp else 48.dp
    val buttonHeight: Dp get() = if (bigButtons) 68.dp else 56.dp
    val textScalePercent: Int get() = (textScale * 100).roundToInt()

    /** Notes that go with every order and help request. */
    val allAccessNotes: List<String>
        get() = buildList {
            addAll(ACCESS_NOTE_OPTIONS.filter { it in accessNotes })
            if (customNote.isNotBlank()) add(customNote.trim())
            if (helperMode) add("A helper is with me.")
        }

    /**
     * Turning a profile ON switches on the settings that usually help that group.
     * Turning it OFF switches those settings back off again, unless another
     * profile that is still on needs them (e.g. Vision and Learning both use Read aloud).
     */
    fun withProfile(profile: AccessProfile, enabled: Boolean): A11ySettings {
        val remaining = if (enabled) profiles + profile else profiles - profile
        return if (enabled) applyProfile(profile, remaining) else removeProfile(profile, remaining)
    }

    private fun applyProfile(p: AccessProfile, remaining: Set<AccessProfile>): A11ySettings {
        val f = p.features
        val wantedTheme = p.theme
        return copy(
            profiles = remaining,
            readAloud = readAloud || ProfileFeature.READ_ALOUD in f,
            bigButtons = bigButtons || ProfileFeature.BIG_BUTTONS in f,
            pictureMode = pictureMode || ProfileFeature.PICTURE_MENU in f,
            reduceMotion = reduceMotion || ProfileFeature.REDUCE_MOTION in f,
            readableFont = readableFont || ProfileFeature.READABLE_FONT in f,
            flashAlerts = flashAlerts || ProfileFeature.FLASH_ALERTS in f,
            vibration = vibration || p == AccessProfile.HEARING,
            textScale = maxOf(textScale, p.minTextScale),
            // High contrast wins over Calm (a blind/low-vision user needs it more).
            theme = when {
                wantedTheme == null -> theme
                wantedTheme == AppTheme.CALM && theme == AppTheme.HIGH_CONTRAST -> theme
                else -> wantedTheme
            }
        )
    }

    private fun removeProfile(p: AccessProfile, remaining: Set<AccessProfile>): A11ySettings {
        val stillNeeded = remaining.flatMap { it.features }.toSet()
        fun keep(current: Boolean, feature: ProfileFeature) =
            if (feature in p.features && feature !in stillNeeded) false else current

        val remainingTheme = when {
            remaining.any { it.theme == AppTheme.HIGH_CONTRAST } -> AppTheme.HIGH_CONTRAST
            remaining.any { it.theme == AppTheme.CALM } -> AppTheme.CALM
            else -> AppTheme.STANDARD
        }
        val remainingScale = remaining.maxOfOrNull { it.minTextScale } ?: 1f
        // Only shrink the text if it is still at the size this profile set (keep the user's own bigger choice).
        val newScale = if (p.minTextScale > 1f && textScale <= p.minTextScale + 0.01f) remainingScale
        else maxOf(textScale, remainingScale)

        return copy(
            profiles = remaining,
            readAloud = keep(readAloud, ProfileFeature.READ_ALOUD),
            bigButtons = keep(bigButtons, ProfileFeature.BIG_BUTTONS),
            pictureMode = keep(pictureMode, ProfileFeature.PICTURE_MENU),
            reduceMotion = keep(reduceMotion, ProfileFeature.REDUCE_MOTION),
            readableFont = keep(readableFont, ProfileFeature.READABLE_FONT),
            flashAlerts = keep(flashAlerts, ProfileFeature.FLASH_ALERTS),
            textScale = newScale,
            theme = if (p.theme != null && theme == p.theme) remainingTheme else theme
        )
    }

    fun toMap(): Map<String, Any> = mapOf(
        "profiles" to profiles.map { it.name },
        "theme" to theme.name,
        "textScale" to textScale.toDouble(),
        "readableFont" to readableFont,
        "bigButtons" to bigButtons,
        "pictureMode" to pictureMode,
        "reduceMotion" to reduceMotion,
        "readAloud" to readAloud,
        "speechRate" to speechRate.toDouble(),
        "vibration" to vibration,
        "flashAlerts" to flashAlerts,
        "colorVision" to colorVision.name,
        "leftHanded" to leftHanded,
        "helperMode" to helperMode,
        "accessNotes" to accessNotes.toList(),
        "customNote" to customNote,
        "onboardingDone" to onboardingDone,
        "updatedAt" to updatedAt,
        // Same names as the ERD table, for the admin dashboard/reports
        "readAloudEnabled" to readAloud,
        "highContrast" to isHighContrast,
        "fontSizePercent" to textScalePercent,
        "vibrationEnabled" to vibration
    )

    companion object {
        fun fromMap(m: Map<String, Any?>): A11ySettings {
            val d = A11ySettings()
            fun bool(k: String, def: Boolean) = m[k] as? Boolean ?: def
            fun float(k: String, def: Float) = (m[k] as? Number)?.toFloat() ?: def
            fun strings(k: String) = (m[k] as? List<*>)?.filterIsInstance<String>().orEmpty()
            return A11ySettings(
                profiles = strings("profiles").mapNotNull { profileFromName(it) }.toSet(),
                theme = AppTheme.values().find { it.name == m["theme"] } ?: d.theme,
                textScale = float("textScale", d.textScale).coerceIn(1f, 2f),
                readableFont = bool("readableFont", d.readableFont),
                bigButtons = bool("bigButtons", d.bigButtons),
                pictureMode = bool("pictureMode", d.pictureMode),
                reduceMotion = bool("reduceMotion", d.reduceMotion),
                readAloud = bool("readAloud", d.readAloud),
                speechRate = float("speechRate", d.speechRate).coerceIn(0.5f, 1.5f),
                vibration = bool("vibration", d.vibration),
                flashAlerts = bool("flashAlerts", d.flashAlerts),
                colorVision = ColorVision.values().find { it.name == m["colorVision"] } ?: d.colorVision,
                leftHanded = bool("leftHanded", d.leftHanded),
                helperMode = bool("helperMode", d.helperMode),
                accessNotes = strings("accessNotes").toSet(),
                customNote = m["customNote"] as? String ?: "",
                onboardingDone = bool("onboardingDone", d.onboardingDone),
                updatedAt = (m["updatedAt"] as? Number)?.toLong() ?: 0L
            )
        }
    }
}

/** Holds the live settings. Compose re-draws the whole app when they change. */
class A11yStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("queueless_accessibility", Context.MODE_PRIVATE)

    var settings by mutableStateOf(load())
        private set

    /**
     * Change settings. Pass syncRemote = false for rapid changes (slider drags)
     * and call pushRemote() once the user lets go.
     */
    fun update(syncRemote: Boolean = true, transform: (A11ySettings) -> A11ySettings) {
        settings = transform(settings).copy(updatedAt = System.currentTimeMillis())
        save(settings)
        if (syncRemote) pushRemote()
    }

    /** Copy settings to Firestore so they follow the account to another phone. */
    fun pushRemote() {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        FirebaseFirestore.getInstance()
            .collection("accessibility_preferences").document(uid)
            .set(settings.toMap() + mapOf("userId" to uid))
    }

    /** After login: use the account's saved settings if they are newer than the phone's. */
    fun pullRemote() {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        FirebaseFirestore.getInstance()
            .collection("accessibility_preferences").document(uid).get()
            .addOnSuccessListener { doc ->
                val data = doc.data
                if (data == null) {
                    pushRemote()
                    return@addOnSuccessListener
                }
                val remote = A11ySettings.fromMap(data)
                if (remote.updatedAt > settings.updatedAt) {
                    settings = remote.copy(onboardingDone = true)
                    save(settings)
                } else if (remote.updatedAt < settings.updatedAt) {
                    pushRemote()
                }
            }
    }

    private fun load(): A11ySettings {
        val json = prefs.getString("settings", null) ?: return A11ySettings()
        return try {
            A11ySettings.fromMap(jsonToMap(JSONObject(json)))
        } catch (e: Exception) {
            A11ySettings()
        }
    }

    private fun save(s: A11ySettings) {
        prefs.edit().putString("settings", JSONObject(s.toMap()).toString()).apply()
    }

    private fun jsonToMap(o: JSONObject): Map<String, Any?> {
        val out = mutableMapOf<String, Any?>()
        val keys = o.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = o.get(k)
            out[k] = if (v is JSONArray) (0 until v.length()).map { v.get(it) } else v
        }
        return out
    }
}

/** Read the current settings anywhere: LocalA11y.current */
val LocalA11y = compositionLocalOf { A11ySettings() }

/** Voice + vibration engine: LocalAlerts.current */
val LocalAlerts = staticCompositionLocalOf<AlertManager> { error("AlertManager not provided") }
