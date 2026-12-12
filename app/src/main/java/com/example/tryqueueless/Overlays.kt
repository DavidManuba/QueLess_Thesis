@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.tryqueueless

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.tryqueueless.ui.theme.LocalExtendedColors

/**
 * Full-screen "YOUR ORDER IS READY" alert, a visual alert for Deaf and
 * hard-of-hearing customers. With "Flashing screen alerts" on, the thick
 * frame pulses slowly (under 1 flash per second, safe for photosensitivity).
 * The text area never flashes, so it always stays readable.
 */
@Composable
fun ReadyAlertDialog(ticketNumber: String, tableNumber: String, isTest: Boolean, onDismiss: () -> Unit) {
    val a11y = LocalA11y.current
    val ext = LocalExtendedColors.current
    val animate = a11y.flashAlerts && !a11y.reduceMotion
    val pulse = if (animate) {
        val transition = rememberInfiniteTransition(label = "flash")
        transition.animateFloat(
            initialValue = 0f, targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
            label = "flashValue"
        ).value
    } else 1f
    val frame = lerp(MaterialTheme.colorScheme.primary, ext.alertFlash, pulse)

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier
                .fillMaxSize()
                .background(frame)
                .padding(14.dp)
        ) {
            Surface(
                color = ext.successContainer,
                contentColor = ext.onSuccessContainer,
                shape = MaterialTheme.shapes.extraLarge,
                modifier = Modifier.fillMaxSize()
            ) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)
                ) {
                    Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(96.dp))
                    Text(
                        if (isTest) "TEST ALERT" else "YOUR ORDER IS READY",
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Black,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.semantics {
                            heading()
                            liveRegion = LiveRegionMode.Assertive
                        }
                    )
                    CappedFontScale(1.2f) {
                        Text(
                            ticketNumber,
                            fontSize = 84.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.semantics { contentDescription = "Ticket ${spokenTicket(ticketNumber)}" }
                        )
                    }
                    if (tableNumber.isNotBlank()) {
                        Text("Table $tableNumber", style = MaterialTheme.typography.headlineSmall)
                    }
                    Text(
                        if (isTest) "This is how you will be alerted when your order is ready."
                        else "Show this screen to the staff to claim your order.",
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(8.dp))
                    BigButton("OK, got it", onDismiss, icon = Icons.Filled.Check)
                }
            }
        }
    }
}

/**
 * "Show to staff" screen: huge ticket + order + notes, so a Deaf or
 * non-speaking customer can just turn the phone around. No talking needed.
 */
@Composable
fun StaffViewDialog(order: ActiveOrder, customerName: String, pwdVerified: Boolean, onDismiss: () -> Unit) {
    val ext = LocalExtendedColors.current
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("SHOW THIS TO STAFF", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                CappedFontScale(1.2f) {
                    Text(order.ticketNumber, fontSize = 96.sp, fontWeight = FontWeight.Black)
                }
                Text(customerName, style = MaterialTheme.typography.headlineMedium)
                Text(
                    order.queueLabel + if (order.tableNumber.isNotBlank()) " · Table ${order.tableNumber}" else "",
                    style = MaterialTheme.typography.titleLarge
                )
                if (pwdVerified) {
                    InfoBanner(
                        title = "PWD customer",
                        text = "Please check my PWD ID for the discount.",
                        icon = Icons.Filled.Accessible,
                        container = ext.priorityContainer,
                        content = ext.onPriorityContainer
                    )
                }
                if (order.accessNotes.isNotEmpty()) {
                    QCard(modifier = Modifier.fillMaxWidth(), containerColor = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer) {
                        Column(Modifier.padding(16.dp)) {
                            Text("How to help me", style = MaterialTheme.typography.titleLarge)
                            order.accessNotes.forEach { Text("• $it", style = MaterialTheme.typography.titleMedium) }
                        }
                    }
                }
                QCard(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("My order", style = MaterialTheme.typography.titleLarge)
                        order.items.forEach { Text(it, style = MaterialTheme.typography.titleMedium) }
                        HorizontalDivider(Modifier.padding(vertical = 8.dp))
                        PriceRow("Total", peso(order.price.total), bold = true)
                        Text("Paying by " + if (order.paymentMethod == "gcash") "GCash" else "cash", style = MaterialTheme.typography.bodyLarge)
                    }
                }
                BigButton("Close", onDismiss, icon = Icons.Filled.Close, tone = ButtonTone.SECONDARY)
            }
        }
    }
}

val HELP_REASONS = listOf(
    "Help me place my order",
    "I have a question about the food",
    "Please bring my order to my table",
    "I need help with payment",
    "Please come to my table"
)

/** "Call staff" (Request Accessibility Assistance use case). */
@Composable
fun HelpSheet(
    tableNumber: String,
    onTableChange: (String) -> Unit,
    sending: Boolean,
    sentMessage: String?,
    error: String?,
    onSend: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionTitle("Ask a staff member to come", large = true)
            Text(
                "Choose a reason. A staff member will come to your table. You don't need to speak.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = tableNumber,
                onValueChange = { v -> onTableChange(v.filter { it.isLetterOrDigit() }.take(4)) },
                label = { Text("Table number *") },
                leadingIcon = { Icon(Icons.Filled.EventSeat, contentDescription = null) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                isError = error != null && tableNumber.isBlank(),
                modifier = Modifier.fillMaxWidth()
            )
            if (sentMessage != null) {
                InfoBanner(
                    text = sentMessage,
                    icon = Icons.Filled.CheckCircle,
                    container = LocalExtendedColors.current.successContainer,
                    content = LocalExtendedColors.current.onSuccessContainer,
                    live = true
                )
                BigButton("Close", onDismiss)
            } else {
                if (error != null) {
                    InfoBanner(
                        text = error,
                        icon = Icons.Filled.ErrorOutline,
                        container = MaterialTheme.colorScheme.errorContainer,
                        content = MaterialTheme.colorScheme.onErrorContainer,
                        live = true
                    )
                }
                HELP_REASONS.forEach { reason ->
                    BigButton(reason, { onSend(reason) }, tone = ButtonTone.SECONDARY, enabled = !sending)
                }
                if (sending) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
        }
    }
}
