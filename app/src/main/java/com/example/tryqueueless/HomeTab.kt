package com.example.tryqueueless

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.tryqueueless.ui.theme.LocalExtendedColors
import java.util.Calendar

/**
 * Home: greeting, quick actions, promo-style banners, PWD perks, popular items, cafe info.
 * Every banner and card is ONE big tap target, and every picture is hidden from TalkBack.
 */
@Composable
fun HomeTab(
    firstName: String,
    isGuest: Boolean,
    pwdStatus: String,
    pwdNeedsMatch: Boolean,
    allowance: DiscountAllowance,
    activeOrder: ActiveOrder?,
    stage: OrderStage,
    aheadCount: Int?,
    menu: List<MenuItem>,
    onOrderNow: () -> Unit,
    onOpenItem: (MenuItem) -> Unit,
    onOpenOrder: () -> Unit,
    onOpenAccessibility: () -> Unit,
    onHelp: () -> Unit
) {
    val a11y = LocalA11y.current
    val greeting = remember {
        when (Calendar.getInstance(CAFE_TIME_ZONE).get(Calendar.HOUR_OF_DAY)) {
            in 5..11 -> "Good morning"
            in 12..17 -> "Good afternoon"
            else -> "Good evening"
        }
    }
    val popular = remember(menu) {
        val available = menu.filter { it.available }
        (available.filter { it.badge.isNotBlank() } + available).distinctBy { it.id }.take(8)
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // ---- Greeting ----
        Column(Modifier.semantics(mergeDescendants = true) { heading() }) {
            Text(
                "$greeting,",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                firstName.ifBlank { if (isGuest) "Guest" else "friend" },
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        // ---- Quick actions ----
        QCard(modifier = Modifier.fillMaxWidth()) {
            val actions = listOf(
                Triple("Menu", Icons.Filled.RestaurantMenu, onOrderNow),
                Triple("My order", Icons.Filled.ReceiptLong, onOpenOrder),
                Triple("Accessibility", Icons.Filled.Accessibility, onOpenAccessibility),
                Triple("Call staff", Icons.Filled.SupportAgent, onHelp)
            )
            // Big text: 2 × 2 so the labels never get squeezed.
            val perRow = if (a11y.textScale >= 1.4f || a11y.bigButtons) 2 else 4
            Column(Modifier.padding(8.dp)) {
                actions.chunked(perRow).forEach { row ->
                    Row(Modifier.fillMaxWidth()) {
                        row.forEach { (label, icon, action) ->
                            QuickAction(
                                label = label,
                                icon = icon,
                                onClick = action,
                                modifier = Modifier.weight(1f),
                                spokenLabel = if (label == "Call staff") "Call staff. Ask a staff member to come" else label
                            )
                        }
                    }
                }
            }
        }

        // ---- Current ticket ----
        if (activeOrder != null && stage != OrderStage.COLLECTED && stage != OrderStage.CANCELLED) {
            TicketCard(activeOrder, stage, aheadCount, onOpenOrder)
        }

        // ---- Main banner ----
        BrandBanner(
            eyebrow = CAFE_NAME,
            title = "Order from your table",
            text = "Skip the line. Choose, pay at your table, and we'll tell you when it's ready.",
            buttonText = "Order now",
            onClick = onOrderNow,
            decoration = "☕\n🥐"
        )

        // ---- PWD perks ----
        when {
            isGuest -> VoucherCard(
                eyebrow = "PWD perks",
                title = "Priority queue + 20% off",
                lines = listOf(
                    "Create a free account with your PWD ID" to "",
                    "Guest orders use the Normal Queue" to ""
                ),
                footer = null
            )
            pwdStatus == "verified" -> VoucherCard(
                eyebrow = "Your PWD perks today",
                title = "Priority queue is on",
                lines = listOf(
                    "20% OFF + VAT-free · 1 meal" to if (allowance.mealAvailable) "×1" else "Used",
                    "20% OFF + VAT-free · 1 drink" to if (allowance.drinkAvailable) "×1" else "Used"
                ),
                footer = "Resets at 9:00 AM · Please bring your PWD ID"
            )
            pwdStatus == "pending" -> VoucherCard(
                eyebrow = "PWD perks",
                title = if (pwdNeedsMatch) "Your PWD ID needs another check" else "Checking your PWD ID",
                lines = listOf(
                    "Priority queue" to "Soon",
                    "20% off 1 meal + 1 drink a day" to "Soon"
                ),
                footer = "This updates by itself once it's verified."
            )
        }

        // ---- Popular items ----
        if (popular.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CapsHeader("Popular now", modifier = Modifier.weight(1f))
                TextButton(onClick = onOrderNow, modifier = Modifier.heightIn(min = a11y.minTouch)) {
                    Text("See menu")
                    Icon(Icons.Filled.ChevronRight, contentDescription = null)
                }
            }
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                items(popular, key = { it.id }) { item -> PopularCard(item) { onOpenItem(item) } }
            }
        }

        // ---- Cafe info ----
        CapsHeader("Visit us")
        QCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                InfoLine(Icons.Filled.Place, CAFE_NAME, CAFE_LOCATION)
                InfoLine(Icons.Filled.Schedule, "Open daily", "9:00 AM – 1:00 AM")
                InfoLine(Icons.Filled.Restaurant, "Order from your table", "Type your table number in the cart")
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

/** Navy card with the current ticket. The whole card opens "My order". */
@Composable
private fun TicketCard(order: ActiveOrder, stage: OrderStage, aheadCount: Int?, onClick: () -> Unit) {
    val ext = LocalExtendedColors.current
    val shape = MaterialTheme.shapes.large
    val ahead = when {
        stage == OrderStage.READY -> "Show your ticket to the staff"
        aheadCount == null -> stage.description
        aheadCount == 0 -> "You're next"
        aheadCount == 1 -> "1 order ahead of you"
        else -> "$aheadCount orders ahead of you"
    }
    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.verticalGradient(listOf(ext.memberTop, ext.memberBottom)))
            .then(if (ext.cardBorder != null) Modifier.border(2.dp, ext.cardBorder, shape) else Modifier)
            .clickable(role = Role.Button, onClickLabel = "Open my order", onClick = onClick)
            .semantics(mergeDescendants = true) {
                contentDescription = "Your ticket ${spokenTicket(order.ticketNumber)}, ${order.queueLabel}. ${stage.label}. $ahead"
            }
            .padding(20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "YOUR TICKET · ${order.queueLabel.uppercase()}",
                    style = MaterialTheme.typography.labelMedium,
                    letterSpacing = 1.5.sp,
                    color = ext.onMember.copy(alpha = 0.85f)
                )
                Text(order.ticketNumber, style = MaterialTheme.typography.displaySmall, color = ext.onMember)
                Text(stage.label, style = MaterialTheme.typography.titleMedium, color = ext.onMember)
                Text(ahead, style = MaterialTheme.typography.bodyMedium, color = ext.onMember)
            }
            Icon(
                if (stage == OrderStage.READY) Icons.Filled.NotificationsActive else Icons.Filled.ConfirmationNumber,
                contentDescription = null,
                tint = ext.onMember,
                modifier = Modifier.size(40.dp)
            )
        }
    }
}

/** Voucher-style card: tan, with a dashed-look edge and "×1" counters on the right. */
@Composable
private fun VoucherCard(eyebrow: String, title: String, lines: List<Pair<String, String>>, footer: String?) {
    val ext = LocalExtendedColors.current
    val shape = MaterialTheme.shapes.large
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(ext.voucher)
            .border(1.5.dp, ext.voucherEdge, shape)
            .semantics(mergeDescendants = true) { }
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(eyebrow.uppercase(), style = MaterialTheme.typography.labelMedium, letterSpacing = 1.5.sp, color = ext.onVoucher)
        Text(title, style = MaterialTheme.typography.titleLarge, color = ext.onVoucher)
        lines.forEach { (label, count) ->
            HorizontalDivider(color = ext.voucherEdge.copy(alpha = 0.6f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = MaterialTheme.typography.bodyLarge, color = ext.onVoucher, modifier = Modifier.weight(1f))
                if (count.isNotBlank()) {
                    Text(
                        count,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = ext.onVoucher,
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.small)
                            .border(1.5.dp, ext.voucherEdge, MaterialTheme.shapes.small)
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }
        }
        if (footer != null) {
            Text(footer, style = MaterialTheme.typography.bodySmall, color = ext.onVoucher)
        }
    }
}

@Composable
private fun PopularCard(item: MenuItem, onClick: () -> Unit) {
    QCard(
        onClick = onClick,
        modifier = Modifier
            .width(156.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "${item.name}, ${peso(item.price)}" + if (item.badge.isNotBlank()) ", ${item.badge}" else ""
            }
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Pictogram(item.emoji, 64.dp)
            Text(item.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (item.badge.isNotBlank()) {
                Text(
                    item.badge,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 1
                )
            }
            Text(peso(item.price), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun InfoLine(icon: ImageVector, title: String, detail: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics(mergeDescendants = true) { }) {
        Box(
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
