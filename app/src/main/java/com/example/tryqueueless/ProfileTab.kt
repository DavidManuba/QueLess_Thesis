package com.example.tryqueueless

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.example.tryqueueless.ui.theme.LocalExtendedColors
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ProfileTab(
    displayName: String,
    email: String,
    pwdStatus: String,
    pwdId: String,
    pwdNeedsMatch: Boolean,
    isGuest: Boolean,
    botOnline: Boolean,
    allowance: DiscountAllowance,
    onOpenAccessibility: () -> Unit,
    onOpenNotes: () -> Unit,
    onHelp: () -> Unit,
    onLogout: () -> Unit
) {
    val a11y = LocalA11y.current
    val ext = LocalExtendedColors.current
    val db = remember { FirebaseFirestore.getInstance() }
    val uid = FirebaseAuth.getInstance().currentUser?.uid
    var history by remember { mutableStateOf<List<Pair<ActiveOrder, OrderStage>>>(emptyList()) }
    var expandedId by remember { mutableStateOf<String?>(null) }
    var confirmLogout by remember { mutableStateOf(false) }

    DisposableEffect(uid) {
        if (uid == null) return@DisposableEffect onDispose {}
        val listener = db.collection("user_orders")
            .whereEqualTo("userId", uid)
            .addSnapshotListener { snapshot, _ ->
                if (snapshot != null) {
                    history = snapshot.documents
                        .mapNotNull { d ->
                            val m = d.data ?: return@mapNotNull null
                            val order = activeOrderFromMap(m) ?: return@mapNotNull null
                            order to OrderStage.from(m["status"] as? String)
                        }
                        .sortedByDescending { it.first.createdAt }
                }
            }
        onDispose { listener.remove() }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // ---- Header: avatar, name, settings ----
        Row(verticalAlignment = Alignment.CenterVertically) {
            val initial = displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(64.dp).clearAndSetSemantics { }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(initial, style = MaterialTheme.typography.headlineMedium)
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }) {
                Text(displayName, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    if (isGuest) "Guest" else email,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onOpenAccessibility, modifier = Modifier.size(a11y.minTouch)) {
                Icon(Icons.Filled.Settings, contentDescription = "Accessibility settings")
            }
        }

        // ---- Member card ----
        MemberCard(isGuest = isGuest, pwdStatus = pwdStatus, pwdId = pwdId)

        // ---- PWD priority eligibility ----
        val idText = if (pwdId.isNotBlank()) " (ID $pwdId)" else ""
        when {
            isGuest -> InfoBanner(
                title = "Guest account",
                text = "Guest orders go to the Normal Queue. If you are a PWD, log out and create an account to get priority queueing and your discount.",
                icon = Icons.Filled.PersonOutline
            )
            pwdStatus == "verified" -> InfoBanner(
                title = "PWD verified$idText",
                text = "Your orders go to the Priority Queue. Every day you get the 20% discount + VAT exemption on 1 meal and 1 drink (resets at 9:00 AM). Please bring your physical PWD ID.",
                icon = Icons.Filled.Verified,
                container = ext.successContainer, content = ext.onSuccessContainer,
                live = true
            )
            pwdStatus == "pending" && pwdNeedsMatch -> InfoBanner(
                title = "PWD ID needs another check$idText",
                text = "The automatic check couldn't match your account with the DOH PWD list yet. This usually means the name on your account is spelled differently from your PWD ID. This page will update by itself once it's verified. Until then, orders go to the Normal Queue.",
                icon = Icons.Filled.PersonSearch,
                container = ext.warningContainer, content = ext.onWarningContainer,
                live = true
            )
            pwdStatus == "pending" -> InfoBanner(
                title = "Checking your PWD ID$idText",
                text = if (botOnline)
                    "We're checking your PWD ID with the DOH PWD list automatically. It usually takes about a minute. This page updates by itself and you'll get a notification once it's verified. Until then, orders go to the Normal Queue."
                else
                    "Your PWD ID is waiting for the automatic check with the DOH PWD list. This page updates by itself and you'll get a notification once it's verified. Until then, orders go to the Normal Queue.",
                icon = Icons.Filled.HourglassTop,
                container = ext.warningContainer, content = ext.onWarningContainer,
                live = true,
                working = true
            )
            pwdStatus == "unverified" || pwdStatus == "declined" || pwdStatus == "expired" -> InfoBanner(
                title = if (pwdStatus == "expired") "PWD ID expired$idText" else "PWD not verified$idText",
                text = if (pwdStatus == "expired")
                    "Your PWD ID has passed its validity date, so orders go to the Normal Queue. Please renew your PWD ID."
                else
                    "We couldn't verify your PWD ID with the DOH PWD list, so orders go to the Normal Queue.",
                icon = Icons.Filled.ErrorOutline,
                container = MaterialTheme.colorScheme.errorContainer, content = MaterialTheme.colorScheme.onErrorContainer,
                live = true
            )
            else -> Unit   // the member card already says "Normal Queue"
        }

        // ---- My account ----
        CapsHeader("My account")
        val verified = pwdStatus == "verified"
        val left = (if (allowance.mealAvailable) 1 else 0) + (if (allowance.drinkAvailable) 1 else 0)
        val tiles: @Composable (Modifier) -> Unit = { m ->
            AccountTile("Orders", "${history.size}", Icons.Filled.ReceiptLong, m)
            AccountTile(
                "PWD discount today",
                if (verified) "$left of 2" else "—",
                Icons.Filled.LocalOffer,
                m,
                spoken = if (verified) "PWD discount today: $left of 2 left, 1 meal and 1 drink" else "PWD discount: not available"
            )
        }
        if (a11y.textScale >= 1.4f) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { tiles(Modifier.fillMaxWidth()) }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { tiles(Modifier.weight(1f)) }
        }

        QCard(modifier = Modifier.fillMaxWidth()) {
            MenuListRow("Accessibility", Icons.Filled.Accessibility, onOpenAccessibility, subtitle = "Text size, colors, voice, alerts")
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            MenuListRow("Notes for the staff", Icons.Filled.Edit, onOpenNotes, subtitle = "How the staff can help you")
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            MenuListRow("Call a staff member", Icons.Filled.SupportAgent, onHelp)
        }

        // ---- History ----
        CapsHeader("Order history")
        if (history.isEmpty()) {
            Text("No orders yet.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        history.forEach { (order, stage) ->
            val expanded = expandedId == order.orderId
            val date = remember(order.createdAt) {
                SimpleDateFormat("MMM d · h:mm a", Locale.US).format(Date(order.createdAt))
            }
            QCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { stateDescription = if (expanded) "Receipt shown" else "Receipt hidden" },
                onClick = { expandedId = if (expanded) null else order.orderId }
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Ticket ${order.ticketNumber}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        StatusPill(stage.label, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                    Text("$date · ${order.queueLabel}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(order.items.joinToString(", "), style = MaterialTheme.typography.bodyMedium, maxLines = if (expanded) 10 else 2)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Total ${peso(order.price.total)}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Icon(
                            if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = null
                        )
                        Text(if (expanded) "Hide receipt" else "Receipt", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            if (expanded) ReceiptCard(order)
        }

        Spacer(Modifier.height(8.dp))
        BigButton("Log out", { confirmLogout = true }, icon = Icons.Filled.Logout, tone = ButtonTone.DANGER)
        Spacer(Modifier.height(16.dp))
    }

    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text("Log out?") },
            text = {
                Text(
                    if (isGuest) "You are a guest. After logging out you won't see this order history again."
                    else "You can log back in anytime with your email and password."
                )
            },
            confirmButton = { Button(onClick = { confirmLogout = false; onLogout() }) { Text("Log out") } },
            dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text("Cancel") } }
        )
    }
}

/** Navy "member" card: shows the account's queue level at a glance. */
@Composable
private fun MemberCard(isGuest: Boolean, pwdStatus: String, pwdId: String) {
    val ext = LocalExtendedColors.current
    val shape = MaterialTheme.shapes.large
    val (tier, line) = when {
        isGuest -> "GUEST" to "Normal Queue · create an account for PWD perks"
        pwdStatus == "verified" -> "PRIORITY" to "PWD verified" + if (pwdId.isNotBlank()) " · ID $pwdId" else ""
        pwdStatus == "pending" -> "CHECKING" to "Checking your PWD ID" + if (pwdId.isNotBlank()) " · ID $pwdId" else ""
        else -> "MEMBER" to "Normal Queue"
    }
    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.linearGradient(listOf(ext.memberTop, ext.memberBottom)))
            .then(if (ext.cardBorder != null) Modifier.border(2.dp, ext.cardBorder, shape) else Modifier)
            .semantics(mergeDescendants = true) { contentDescription = "Member level: ${tier.lowercase()}. $line" }
            .padding(22.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "$APP_NAME MEMBER",
                    style = MaterialTheme.typography.labelMedium,
                    letterSpacing = 1.5.sp,
                    color = ext.onMember.copy(alpha = 0.85f)
                )
                Text(tier, style = MaterialTheme.typography.headlineMedium, color = ext.onMember)
                Text(line, style = MaterialTheme.typography.bodyMedium, color = ext.onMember)
            }
            Spacer(Modifier.width(12.dp))
            Box(
                Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .border(2.dp, ext.onMember.copy(alpha = 0.7f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(if (pwdStatus == "verified") "♿" else "☕", fontSize = 34.sp)
            }
        }
    }
}

/** "ORDERS  3" style tile. */
@Composable
private fun AccountTile(label: String, value: String, icon: ImageVector, modifier: Modifier, spoken: String = "$label: $value") {
    QCard(modifier = modifier.semantics(mergeDescendants = true) { contentDescription = spoken }) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label.uppercase(), style = MaterialTheme.typography.labelLarge, letterSpacing = 1.sp, modifier = Modifier.weight(1f))
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(22.dp))
            }
            Text(value, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}
