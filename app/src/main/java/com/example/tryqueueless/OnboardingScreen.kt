package com.example.tryqueueless

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * First launch: "How can we make ordering easier for you?"
 * The customer picks one or more access profiles; the app adjusts itself.
 */
@Composable
fun OnboardingScreen(store: A11yStore, onDone: () -> Unit) {
    val settings = store.settings
    val alerts = LocalAlerts.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Pictogram("☕", 80.dp, MaterialTheme.colorScheme.primaryContainer)
        Text(
            "Welcome to $APP_NAME",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() }
        )
        Text(
            "What would make ordering easier for you? Pick any, or none.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        AccessProfilePicker(
            selected = settings.profiles,
            onToggle = { profile, on ->
                store.update(syncRemote = false) { it.withProfile(profile, on) }
                if (store.settings.readAloud) {
                    alerts.speak(if (on) "${profile.label}, on" else "${profile.label}, off")
                } else {
                    alerts.stopSpeaking()
                }
            }
        )

        Text(
            "💬 Speech or language: everything works by tapping. No talking needed.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        SectionTitle("Text size")
        TextSizeControl(
            value = settings.textScale,
            onChange = { v -> store.update(syncRemote = false) { it.copy(textScale = v) } }
        )

        Spacer(Modifier.height(4.dp))
        BigButton(
            text = if (settings.profiles.isEmpty()) "Continue without changes" else "Continue",
            onClick = onDone,
            icon = Icons.Filled.ArrowForward
        )
    }
}

/** The five quick-setup needs; each row is one big toggle. */
@Composable
fun AccessProfilePicker(selected: Set<AccessProfile>, onToggle: (AccessProfile, Boolean) -> Unit) {
    val a11y = LocalA11y.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AccessProfile.values().forEach { profile ->
            val isOn = profile in selected
            ToggleCard(
                title = profile.label,
                description = "${profile.helps}\nFor: ${profile.forWho}",
                checked = isOn,
                onCheckedChange = { onToggle(profile, it) },
                leading = if (a11y.isHighContrast) null else {
                    { Pictogram(profile.emoji, 48.dp, MaterialTheme.colorScheme.surfaceContainerLowest) }
                }
            )
        }
    }
}

/** Text size 100%–200% with big A− / A+ buttons (sliders are hard for some hands). */
@Composable
fun TextSizeControl(value: Float, onChange: (Float) -> Unit, onFinished: () -> Unit = {}, framed: Boolean = true) {
    val a11y = LocalA11y.current
    val percent = (value * 100).roundToInt()
    fun step(delta: Float) {
        val next = ((value + delta) * 4).roundToInt() / 4f
        onChange(next.coerceIn(1f, 2f))
        onFinished()
    }
    val body: @Composable () -> Unit = {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Text size: $percent%",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilledTonalIconButton(
                    onClick = { step(-0.25f) },
                    enabled = value > 1f,
                    modifier = Modifier.size(a11y.minTouch)
                ) { Icon(Icons.Filled.Remove, contentDescription = "Smaller text") }
                Slider(
                    value = value,
                    onValueChange = { onChange((it * 4).roundToInt() / 4f) },
                    onValueChangeFinished = onFinished,
                    valueRange = 1f..2f,
                    steps = 3,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp)
                        .semantics { stateDescription = "$percent percent" }
                )
                FilledTonalIconButton(
                    onClick = { step(0.25f) },
                    enabled = value < 2f,
                    modifier = Modifier.size(a11y.minTouch)
                ) { Icon(Icons.Filled.Add, contentDescription = "Bigger text") }
            }
            Text(
                "Preview: Iced Latte ₱145.00",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
        }
    }
    if (framed) QCard(modifier = Modifier.fillMaxWidth()) { body() } else body()
}
