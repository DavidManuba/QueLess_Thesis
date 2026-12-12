package com.example.tryqueueless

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
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.tryqueueless.ui.theme.LocalExtendedColors

@Composable
fun CartTab(
    cart: List<CartLine>,
    pwdStatus: String,
    allowance: DiscountAllowance,
    botOnline: Boolean,
    pwdNeedsMatch: Boolean = false,
    isGuest: Boolean,
    tableNumber: String,
    onTableChange: (String) -> Unit,
    paymentMethod: String,
    onPaymentChange: (String) -> Unit,
    activeOrder: ActiveOrder?,
    isPlacing: Boolean,
    error: String?,
    onQuantityChange: (key: String, newQuantity: Int) -> Unit,
    onPlaceOrder: () -> Unit,
    onBrowseMenu: () -> Unit,
    onEditNotes: () -> Unit
) {
    val a11y = LocalA11y.current
    val ext = LocalExtendedColors.current
    val verified = pwdStatus == "verified"
    val price = computeTotals(cart, allowance)
    val itemCount = cart.sumOf { it.quantity }
    var helperConfirmed by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionTitle("Your cart", large = true)

        if (activeOrder != null) {
            InfoBanner(
                text = "You already have ticket ${activeOrder.ticketNumber}. You can still order more.",
                icon = Icons.Filled.ConfirmationNumber
            )
        }

        if (cart.isEmpty()) {
            EmptyState("🛒", "Your cart is empty", "Pick something tasty from the menu.", "Browse the menu", onBrowseMenu)
            return@Column
        }

        Text(
            "$itemCount item${if (itemCount == 1) "" else "s"}",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // ---- Items ----
        cart.forEach { line ->
            QCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!a11y.isHighContrast) {
                            Pictogram(line.item.emoji, 48.dp)
                            Spacer(Modifier.width(12.dp))
                        }
                        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { }) {
                            Text(line.item.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${peso(line.item.price)} each",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (line.requests.isNotEmpty()) {
                                Text(
                                    "Requests: " + line.requests.joinToString(", "),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val stepper: @Composable () -> Unit = {
                            QuantityStepper(
                                quantity = line.quantity,
                                itemName = line.item.name,
                                onDecrease = { onQuantityChange(line.key, line.quantity - 1) },
                                onIncrease = { onQuantityChange(line.key, line.quantity + 1) }
                            )
                        }
                        // + / − on the thumb's side: right normally, left in left-handed mode.
                        if (a11y.leftHanded) {
                            stepper()
                            Spacer(Modifier.weight(1f))
                            Text(peso(line.lineTotal), style = MaterialTheme.typography.titleLarge)
                        } else {
                            Text(peso(line.lineTotal), style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.weight(1f))
                            stepper()
                        }
                    }
                }
            }
        }

        // ---- Table ----
        SectionTitle("Your table")
        OutlinedTextField(
            value = tableNumber,
            onValueChange = { v -> onTableChange(v.filter { it.isLetterOrDigit() }.take(4)) },
            label = { Text("Table number *") },
            leadingIcon = { Icon(Icons.Filled.EventSeat, contentDescription = null) },
            supportingText = { Text("Find the number on the sign on your table.") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            singleLine = true,
            isError = error != null && tableNumber.isBlank(),
            modifier = Modifier.fillMaxWidth()
        )

        // ---- Payment ----
        SectionTitle("How will you pay?")
        Column(
            Modifier.semantics { contentDescription = "Payment method" },
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ChoiceCard(
                title = "Cash",
                description = "Pay with cash when a staff member checks your order.",
                selected = paymentMethod == "cash",
                onSelect = { onPaymentChange("cash") },
                leading = { Icon(Icons.Filled.Payments, contentDescription = null) }
            )
            ChoiceCard(
                title = "GCash",
                description = "Pay with GCash when a staff member checks your order.",
                selected = paymentMethod == "gcash",
                onSelect = { onPaymentChange("gcash") },
                leading = { Icon(Icons.Filled.QrCode2, contentDescription = null) }
            )
        }

        // ---- Notes for staff ----
        SectionTitle("Notes for the staff")
        QCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val notes = a11y.allAccessNotes
                if (notes.isEmpty()) {
                    Text("No notes. You can tell the staff how to help you, like \"Please show, don't call out\".", style = MaterialTheme.typography.bodyMedium)
                } else {
                    notes.forEach { Text("• $it", style = MaterialTheme.typography.bodyLarge) }
                }
                TextButton(onClick = onEditNotes, modifier = Modifier.heightIn(min = a11y.minTouch)) {
                    Icon(Icons.Filled.Edit, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (notes.isEmpty()) "Add notes" else "Change notes")
                }
            }
        }

        // ---- Total ----
        SectionTitle("Total")
        QCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                PriceRow("Subtotal", peso(price.subtotal))
                if (price.discountApplied) {
                    PriceRow("VAT exemption (12%)", "− ${peso(price.vatRemoved)}", valueColor = ext.success)
                    PriceRow("PWD discount (20%)", "− ${peso(price.pwdDiscount)}", valueColor = ext.success)
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                PriceRow("Total to pay", peso(price.total), bold = true)
                if (price.discountApplied) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "PWD discount on: " + price.discountedItems.joinToString(" + ") { "1 × $it" },
                        style = MaterialTheme.typography.bodyLarge,
                        color = ext.success
                    )
                    Text(
                        "Staff will check your PWD ID at your table.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // ---- Daily discount status (verified PWD only) ----
        if (verified) {
            val usedText = when {
                !allowance.mealAvailable && !allowance.drinkAvailable ->
                    "You've used today's PWD discount (1 meal + 1 drink). It resets at 9:00 AM. You still get the Priority Queue."
                !allowance.mealAvailable ->
                    "Today's meal discount is used. Your drink discount is still available. Resets at 9:00 AM."
                !allowance.drinkAvailable ->
                    "Today's drink discount is used. Your meal discount is still available. Resets at 9:00 AM."
                else ->
                    "Your PWD discount: 1 meal + 1 drink per day (20% off + VAT exemption). Resets at 9:00 AM."
            }
            InfoBanner(
                text = usedText,
                icon = Icons.Filled.Info,
                container = if (allowance.anyAvailable) ext.successContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                content = if (allowance.anyAvailable) ext.onSuccessContainer else MaterialTheme.colorScheme.onSurface
            )
        }

        // ---- Queue assignment ----
        when {
            verified -> InfoBanner(
                title = "Priority Queue",
                text = "Your PWD ID is verified. This order goes to the Priority Queue.",
                icon = Icons.Filled.Accessible,
                container = ext.priorityContainer, content = ext.onPriorityContainer
            )
            pwdStatus == "pending" -> InfoBanner(
                title = "Normal Queue for now",
                text = when {
                    pwdNeedsMatch ->
                        "The automatic check couldn't match your PWD ID with the DOH list yet. If you order now, this order goes to the Normal Queue without the discount."
                    botOnline ->
                        "Your PWD ID is being checked automatically right now (about a minute). This updates by itself. If you order before it's verified, this order goes to the Normal Queue without the discount."
                    else ->
                        "Your PWD ID is waiting for the automatic check. This updates by itself. If you order before it's verified, this order goes to the Normal Queue without the discount."
                },
                icon = Icons.Filled.HourglassTop,
                container = ext.warningContainer, content = ext.onWarningContainer,
                live = true,
                working = !pwdNeedsMatch
            )
            isGuest -> InfoBanner(
                title = "Normal Queue",
                text = "Guest orders go to the Normal Queue. PWD customers can create an account for priority.",
                icon = Icons.Filled.Groups
            )
            else -> InfoBanner(title = "Normal Queue", text = "This order goes to the Normal Queue.", icon = Icons.Filled.Groups)
        }

        // ---- Helper confirmation (helper mode) ----
        if (a11y.helperMode) {
            QCard(modifier = Modifier.fillMaxWidth(), containerColor = MaterialTheme.colorScheme.tertiaryContainer, contentColor = MaterialTheme.colorScheme.onTertiaryContainer) {
                Column(Modifier.padding(12.dp)) {
                    Text("Helper check", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 8.dp, top = 4.dp))
                    CheckRow(
                        text = "I am the helper. I checked this order and the total with the customer.",
                        checked = helperConfirmed,
                        onCheckedChange = { helperConfirmed = it }
                    )
                }
            }
        }

        if (error != null) {
            InfoBanner(
                text = error,
                icon = Icons.Filled.ErrorOutline,
                container = MaterialTheme.colorScheme.errorContainer,
                content = MaterialTheme.colorScheme.onErrorContainer,
                live = true
            )
        }

        BigButton(
            text = if (isPlacing) "Placing your order…" else "Place order · ${peso(price.total)}",
            onClick = onPlaceOrder,
            enabled = !a11y.helperMode || helperConfirmed,
            loading = isPlacing,
            icon = Icons.Filled.CheckCircle
        )
        if (a11y.helperMode && !helperConfirmed) {
            Text(
                "The helper needs to tick the box above first.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(16.dp))
    }
}
