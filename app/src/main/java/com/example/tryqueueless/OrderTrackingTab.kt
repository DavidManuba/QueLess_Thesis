package com.example.tryqueueless

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.tryqueueless.ui.theme.LocalExtendedColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun OrderTrackingTab(
    order: ActiveOrder?,
    stage: OrderStage,
    aheadCount: Int?,
    onShowStaff: () -> Unit,
    onReadStatus: () -> Unit,
    onCallStaff: () -> Unit,
    onFinish: () -> Unit,
    onBrowseMenu: () -> Unit
) {
    val a11y = LocalA11y.current
    val ext = LocalExtendedColors.current

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionTitle("My order", large = true)

        if (order == null) {
            EmptyState(
                "🧾", "No active order",
                "When you place an order, your ticket and live status will show here.",
                "Browse the menu", onBrowseMenu
            )
            return@Column
        }

        // ---- Big ticket card ----
        val ready = stage == OrderStage.READY
        QCard(
            modifier = Modifier.fillMaxWidth(),
            containerColor = if (ready) ext.successContainer else MaterialTheme.colorScheme.primaryContainer,
            contentColor = if (ready) ext.onSuccessContainer else MaterialTheme.colorScheme.onPrimaryContainer
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
                    .semantics(mergeDescendants = true) { },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("Your ticket", style = MaterialTheme.typography.titleMedium)
                Text(
                    order.ticketNumber,
                    style = MaterialTheme.typography.displayLarge,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.semantics { contentDescription = "Ticket ${spokenTicket(order.ticketNumber)}" }
                )
                Text(
                    order.queueLabel + if (order.tableNumber.isNotBlank()) " · Table ${order.tableNumber}" else "",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    stage.label.uppercase(),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                )
                Text(stage.description, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
            }
        }

        // ---- Payment ----
        if (stage != OrderStage.CANCELLED) {
            val paid = order.paymentStatus == "paid"
            val method = if (order.paymentMethod == "gcash") "GCash" else "cash"
            InfoBanner(
                title = if (paid) "Paid · ${peso(order.price.total)}" else "Not paid yet · ${peso(order.price.total)}",
                text = if (paid) "Thank you! Your payment by $method was received."
                else "A staff member will come to your table to collect payment by $method" +
                        (if (order.isPriority) " and to check your PWD ID." else ".") +
                        " Your food is prepared after payment.",
                icon = if (paid) Icons.Filled.Verified else Icons.Filled.Payments,
                container = if (paid) ext.successContainer else ext.warningContainer,
                content = if (paid) ext.onSuccessContainer else ext.onWarningContainer,
                live = true
            )
        }

        if (aheadCount != null && (stage == OrderStage.RECEIVED || stage == OrderStage.PREPARING)) {
            InfoBanner(
                text = when (aheadCount) {
                    0 -> "You're next in the ${order.queueLabel}!"
                    1 -> "1 order is ahead of you in the ${order.queueLabel}."
                    else -> "$aheadCount orders are ahead of you in the ${order.queueLabel}."
                },
                icon = Icons.Filled.People,
                live = true
            )
        }

        // ---- Progress steps ----
        SectionTitle("Progress")
        QCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                if (stage == OrderStage.CANCELLED) {
                    StepRow(1, 1, "Cancelled", OrderStage.CANCELLED.description, StepState.CURRENT, isLast = true, icon = Icons.Filled.Cancel)
                } else {
                    val currentIndex = OrderStage.steps.indexOf(stage)
                    OrderStage.steps.forEachIndexed { i, s ->
                        val state = when {
                            i < currentIndex -> StepState.DONE
                            i == currentIndex -> StepState.CURRENT
                            else -> StepState.UPCOMING
                        }
                        StepRow(
                            number = i + 1, total = OrderStage.steps.size,
                            title = s.label,
                            subtitle = if (state == StepState.CURRENT) s.description else null,
                            state = state,
                            isLast = i == OrderStage.steps.lastIndex,
                            icon = when (s) {
                                OrderStage.RECEIVED -> Icons.Filled.ReceiptLong
                                OrderStage.PREPARING -> Icons.Filled.Restaurant
                                OrderStage.READY -> Icons.Filled.NotificationsActive
                                else -> Icons.Filled.DoneAll
                            }
                        )
                    }
                }
            }
        }

        // ---- Actions ----
        if (stage != OrderStage.COLLECTED && stage != OrderStage.CANCELLED) {
            BigButton(
                text = "Show my ticket to staff",
                onClick = onShowStaff,
                icon = Icons.Filled.Fullscreen,
                tone = if (ready) ButtonTone.PRIMARY else ButtonTone.SECONDARY
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = onReadStatus,
                modifier = Modifier.weight(1f).heightIn(min = a11y.buttonHeight)
            ) {
                Icon(Icons.Filled.VolumeUp, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Read status")
            }
            OutlinedButton(
                onClick = onCallStaff,
                modifier = Modifier.weight(1f).heightIn(min = a11y.buttonHeight)
            ) {
                Icon(Icons.Filled.SupportAgent, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Call staff")
            }
        }

        // ---- Receipt ----
        SectionTitle("Receipt")
        ReceiptCard(order)

        if (stage == OrderStage.COLLECTED || stage == OrderStage.CANCELLED) {
            BigButton("Done. Start a new order", onFinish, icon = Icons.Filled.Check)
        }
        Spacer(Modifier.height(16.dp))
    }
}

private enum class StepState { DONE, CURRENT, UPCOMING }

@Composable
private fun StepRow(
    number: Int,
    total: Int,
    title: String,
    subtitle: String?,
    state: StepState,
    isLast: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    val primary = MaterialTheme.colorScheme.primary
    val spokenState = when (state) {
        StepState.DONE -> "done"
        StepState.CURRENT -> "current step"
        StepState.UPCOMING -> "not yet"
    }
    Row(
        Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { contentDescription = "Step $number of $total, $title, $spokenState" }
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .then(
                        when (state) {
                            StepState.DONE -> Modifier.background(primary)
                            StepState.CURRENT -> Modifier.background(primary).border(3.dp, MaterialTheme.colorScheme.primaryContainer, CircleShape)
                            StepState.UPCOMING -> Modifier.border(2.dp, MaterialTheme.colorScheme.outline, CircleShape)
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (state == StepState.DONE) Icons.Filled.Check else icon,
                    contentDescription = null,
                    tint = if (state == StepState.UPCOMING) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onPrimary
                )
            }
            if (!isLast) {
                Box(
                    Modifier
                        .width(3.dp)
                        .height(28.dp)
                        .background(if (state == StepState.DONE) primary else MaterialTheme.colorScheme.outlineVariant)
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.padding(top = 8.dp)) {
            Text(
                title,
                style = if (state == StepState.CURRENT) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                color = if (state == StepState.UPCOMING) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
            )
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Digital receipt (FR9). Used here and in Profile > history. */
@Composable
fun ReceiptCard(order: ActiveOrder) {
    val ext = LocalExtendedColors.current
    val time = remember(order.createdAt) {
        SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.US).format(Date(order.createdAt))
    }
    QCard(modifier = Modifier.fillMaxWidth(), containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(CAFE_NAME, style = MaterialTheme.typography.titleMedium)
            Text(time, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Reference: ${order.orderId}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            order.items.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            PriceRow("Subtotal", peso(order.price.subtotal))
            if (order.price.discountApplied) {
                PriceRow("VAT exemption (12%)", "− ${peso(order.price.vatRemoved)}", valueColor = ext.success)
                PriceRow("PWD discount (20%)", "− ${peso(order.price.pwdDiscount)}", valueColor = ext.success)
                if (order.price.discountedItems.isNotEmpty()) {
                    Text(
                        "Discount on: " + order.price.discountedItems.joinToString(" + ") { "1 × $it" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            PriceRow("Total", peso(order.price.total), bold = true)
            Spacer(Modifier.height(4.dp))
            Text(
                "Payment: " + (if (order.paymentMethod == "gcash") "GCash" else "Cash") + " · " +
                        (if (order.paymentStatus == "paid") "PAID" else "not paid yet"),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (order.paymentStatus == "paid") FontWeight.Bold else FontWeight.Normal
            )
        }
    }
}
