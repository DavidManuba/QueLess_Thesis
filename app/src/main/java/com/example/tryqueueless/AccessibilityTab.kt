@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.tryqueueless

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.example.tryqueueless.ui.theme.visionPreview
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Accessibility settings. Each setting appears ONCE, grouped by what it helps with.
 * Every switch changes the WHOLE app at once and is saved on the phone and to the account.
 * The five quick-setup needs (first launch) are a shortcut that switches these same settings.
 */
@Composable
fun AccessibilityTab(
    settings: A11ySettings,
    talkBackOn: Boolean,
    onUpdate: (syncRemote: Boolean, transform: (A11ySettings) -> A11ySettings) -> Unit,
    onSyncNow: () -> Unit,
    onTestAlert: () -> Unit,
    onTestVoice: () -> Unit
) {
    fun set(transform: (A11ySettings) -> A11ySettings) = onUpdate(true, transform)
    var confirmReset by remember { mutableStateOf(false) }
    var showQuickSetup by remember { mutableStateOf(false) }

    // Save the typed note to the account a moment after the user stops typing.
    LaunchedEffect(settings.customNote) {
        delay(1200)
        onSyncNow()
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionTitle("Accessibility", large = true)

        if (talkBackOn) {
            InfoBanner(
                title = "TalkBack is on",
                text = "To avoid two voices at once, $APP_NAME only speaks important alerts, like when your order is ready.",
                icon = Icons.Filled.RecordVoiceOver
            )
        }

        // Color themes are one choice: turning one on turns the others off.
        fun setTheme(t: AppTheme, on: Boolean) = set { it.copy(theme = if (on) t else if (it.theme == t) AppTheme.STANDARD else it.theme) }

        // ---------------- Blind or low vision ----------------
        NeedCard("👁️", "Blind or low vision") {
            SettingSwitchRow(
                "Read aloud", "Reads menu items, your ticket number and order updates out loud.",
                settings.readAloud, { v -> set { it.copy(readAloud = v) } }, Icons.Filled.VolumeUp
            )
            if (settings.readAloud) {
                SpeechRateControl(
                    value = settings.speechRate,
                    onChange = { v -> onUpdate(false) { it.copy(speechRate = v) } },
                    onFinished = onSyncNow,
                    onTest = onTestVoice
                )
            }
            CardDivider()
            TextSizeControl(
                value = settings.textScale,
                onChange = { v -> onUpdate(false) { it.copy(textScale = v) } },
                onFinished = onSyncNow,
                framed = false
            )
            CardDivider()
            SettingSwitchRow(
                "High-contrast colors", "Black, white and yellow. The easiest colors to see.",
                settings.theme == AppTheme.HIGH_CONTRAST, { v -> setTheme(AppTheme.HIGH_CONTRAST, v) }, Icons.Filled.Contrast
            )
        }

        // ---------------- Color blindness ----------------
        NeedCard("🎨", "Color blindness") {
            ColorVisionPicker(settings.colorVision) { v -> set { it.copy(colorVision = v) } }
            if (settings.theme == AppTheme.HIGH_CONTRAST && settings.colorVision != ColorVision.NORMAL) {
                Text(
                    "High-contrast colors are on, and they already work for every type of color blindness.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }

        // ---------------- Dyslexia ----------------
        NeedCard("📖", "Dyslexia or reading difficulty") {
            SettingSwitchRow(
                "Easier-to-read font", "Plain letters with more space between letters and lines.",
                settings.readableFont, { v -> set { it.copy(readableFont = v) } }, Icons.Filled.FontDownload
            )
        }

        // ---------------- Deaf or hard of hearing ----------------
        NeedCard("🦻", "Deaf or hard of hearing") {
            SettingSwitchRow(
                "Vibration", "Your phone vibrates when you add items and when your order is ready.",
                settings.vibration, { v -> set { it.copy(vibration = v) } }, Icons.Filled.Vibration
            )
            CardDivider()
            SettingSwitchRow(
                "Flashing screen", "A big pulsing screen when your order is ready.",
                settings.flashAlerts, { v -> set { it.copy(flashAlerts = v) } }, Icons.Filled.FlashOn
            )
            Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                BigButton("Test my alerts", onTestAlert, icon = Icons.Filled.NotificationsActive, tone = ButtonTone.SECONDARY)
            }
        }

        // ---------------- Physical or motor ----------------
        NeedCard("✋", "Physical or motor disability") {
            SettingSwitchRow(
                "Big buttons", "Every button becomes extra large and easy to tap.",
                settings.bigButtons, { v -> set { it.copy(bigButtons = v) } }, Icons.Filled.TouchApp
            )
        }

        // ---------------- Left-handed ----------------
        NeedCard("👈", "Left-handed") {
            SettingSwitchRow(
                "Left-handed mode",
                "Main buttons move to the left side: the bottom bar, Help and cart, switches and the + / − buttons.",
                settings.leftHanded, { v -> set { it.copy(leftHanded = v) } }, Icons.Filled.PanTool
            )
        }

        // ---------------- Autism, ADHD, psychosocial ----------------
        NeedCard("🧩", "Autism, ADHD or psychosocial disability") {
            SettingSwitchRow(
                "Calm colors", "Soft, muted colors with no bright accents.",
                settings.theme == AppTheme.CALM, { v -> setTheme(AppTheme.CALM, v) }, Icons.Filled.Spa
            )
            CardDivider()
            SettingSwitchRow(
                "Reduce motion", "No moving or fading effects.",
                settings.reduceMotion, { v -> set { it.copy(reduceMotion = v) } }, Icons.Filled.MotionPhotosOff
            )
        }

        // ---------------- Learning or intellectual ----------------
        NeedCard("🖼️", "Learning or intellectual disability") {
            SettingSwitchRow(
                "Picture menu", "Large food pictures with fewer words.",
                settings.pictureMode, { v -> set { it.copy(pictureMode = v) } }, Icons.Filled.Image
            )
        }

        // ---------------- Speech or language ----------------
        val speechNote = ACCESS_NOTE_OPTIONS[2]   // "I can't speak easily. I will point or type."
        NeedCard("💬", "Speech or language") {
            SettingSwitchRow(
                "Tell the staff I can't speak easily",
                "Everything in the app works by tapping. The staff see this note with your order.",
                speechNote in settings.accessNotes,
                { on -> set { s -> s.copy(accessNotes = if (on) s.accessNotes + speechNote else s.accessNotes - speechNote) } },
                Icons.Filled.RecordVoiceOver
            )
        }

        // ---------------- At the cafe ----------------
        NeedCard("🤝", "At the cafe") {
            SettingSwitchRow(
                "Helper mode",
                "A family member or caregiver is with me and confirms the order.",
                settings.helperMode, { v -> set { it.copy(helperMode = v) } }, Icons.Filled.Groups
            )
            CardDivider()
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Notes for the staff (optional)", style = MaterialTheme.typography.titleMedium)
                ACCESS_NOTE_OPTIONS.filter { it != speechNote }.forEach { note ->
                    ToggleCard(
                        title = note,
                        checked = note in settings.accessNotes,
                        onCheckedChange = { on ->
                            set { s -> s.copy(accessNotes = if (on) s.accessNotes + note else s.accessNotes - note) }
                        }
                    )
                }
                OutlinedTextField(
                    value = settings.customNote,
                    onValueChange = { v -> onUpdate(false) { it.copy(customNote = v.take(150)) } },
                    label = { Text("Other note (optional)") },
                    placeholder = { Text("e.g. Please write things down for me") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // ---------------- General ----------------
        NeedCard("⚙️", "General") {
            SettingSwitchRow(
                "Dark mode", "Dark background, easier on the eyes at night.",
                settings.theme == AppTheme.DARK, { v -> setTheme(AppTheme.DARK, v) }, Icons.Filled.DarkMode
            )
        }

        Spacer(Modifier.height(4.dp))
        BigButton("Quick setup", { showQuickSetup = true }, icon = Icons.Filled.AutoFixHigh, tone = ButtonTone.SECONDARY)
        BigButton("Reset all accessibility settings", { confirmReset = true }, icon = Icons.Filled.RestartAlt, tone = ButtonTone.DANGER)
        Spacer(Modifier.height(16.dp))
    }

    if (showQuickSetup) {
        QuickSetupSheet(
            selected = settings.profiles,
            onToggle = { p, on -> set { it.withProfile(p, on) } },
            onDismiss = { showQuickSetup = false }
        )
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset settings?") },
            text = { Text("All accessibility settings go back to normal. Your account and orders are not affected.") },
            confirmButton = {
                Button(onClick = { set { A11ySettings(onboardingDone = true) }; confirmReset = false }) { Text("Reset") }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } }
        )
    }
}

/** One card per condition, with only the settings that help it. */
@Composable
private fun NeedCard(emoji: String, title: String, content: @Composable ColumnScope.() -> Unit) {
    QCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp)
                .semantics(mergeDescendants = true) { heading() },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Pictogram(emoji, 44.dp, MaterialTheme.colorScheme.primaryContainer)
            Spacer(Modifier.width(12.dp))
            Text(title, style = MaterialTheme.typography.titleLarge)
        }
        content()
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun CardDivider() {
    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

/** Five color choices, each with a small color wheel showing the colors it uses. */
@Composable
private fun ColorVisionPicker(current: ColorVision, onPick: (ColorVision) -> Unit) {
    val a11y = LocalA11y.current
    Column(Modifier.selectableGroup().padding(vertical = 4.dp)) {
        ColorVision.values().forEach { v ->
            val selected = v == current
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = a11y.minTouch + 12.dp)
                    .selectable(selected = selected, role = Role.RadioButton, onClick = { onPick(v) })
                    .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (a11y.leftHanded) {
                    RadioButton(selected = selected, onClick = null)
                    Spacer(Modifier.width(12.dp))
                }
                ColorWheel(visionPreview(v), Modifier.size(48.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(v.label, style = MaterialTheme.typography.titleMedium)
                    Text(v.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (!a11y.leftHanded) {
                    Spacer(Modifier.width(12.dp))
                    RadioButton(selected = selected, onClick = null)
                }
            }
        }
    }
}

/** A ring split into colored slices (decorative, hidden from TalkBack). */
@Composable
private fun ColorWheel(colors: List<Color>, modifier: Modifier) {
    val outline = MaterialTheme.colorScheme.outline
    Canvas(modifier.clearAndSetSemantics { }) {
        val stroke = size.minDimension * 0.32f
        val inset = stroke / 2f
        val arcSize = Size(size.width - stroke, size.height - stroke)
        val sweep = 360f / colors.size
        colors.forEachIndexed { i, c ->
            drawArc(
                color = c,
                startAngle = -90f + i * sweep,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke)
            )
        }
        drawCircle(color = outline, radius = size.minDimension / 2f, style = Stroke(width = 1.dp.toPx()))
    }
}

/** The five first-launch needs, opened again from the Accessibility screen. */
@Composable
private fun QuickSetupSheet(
    selected: Set<AccessProfile>,
    onToggle: (AccessProfile, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionTitle("Quick setup", large = true)
            Text(
                "Pick what would help. It switches on the settings for you.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            AccessProfilePicker(selected = selected, onToggle = onToggle)
            BigButton("Done", onDismiss, icon = Icons.Filled.Check)
        }
    }
}

@Composable
private fun SpeechRateControl(value: Float, onChange: (Float) -> Unit, onFinished: () -> Unit, onTest: () -> Unit) {
    val label = when {
        value < 0.75f -> "Slow"
        value < 0.95f -> "A bit slow"
        value <= 1.05f -> "Normal"
        value <= 1.25f -> "A bit fast"
        else -> "Fast"
    }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        Text("Voice speed: $label", style = MaterialTheme.typography.bodyLarge)
        Slider(
            value = value,
            onValueChange = { onChange((it * 5).roundToInt() / 5f) },
            onValueChangeFinished = onFinished,
            valueRange = 0.6f..1.4f,
            steps = 3,
            modifier = Modifier.semantics { stateDescription = label }
        )
        OutlinedButton(onClick = onTest, modifier = Modifier.heightIn(min = LocalA11y.current.minTouch)) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Test voice")
        }
        Spacer(Modifier.height(8.dp))
    }
}
