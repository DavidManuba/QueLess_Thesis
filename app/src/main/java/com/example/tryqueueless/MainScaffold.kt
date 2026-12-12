@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.tryqueueless

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Accessibility
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.tryqueueless.ui.theme.LocalExtendedColors
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The screens inside the logged-in app.
 * Bottom bar: Home · Orders · Menu (big center button) · Accessibility · Me
 * (mirrored in left-handed mode). CART opens from the menu / cart bar.
 */
enum class HomeScreen(val label: String, val spoken: String) {
    HOME("Home", "Home"),
    MENU("Menu", "Menu"),
    CART("Cart", "Your cart"),
    ORDER("Orders", "My order"),
    ACCESS("Accessibility", "Accessibility settings"),
    PROFILE("Me", "My account")
}

/**
 * The Accessibility settings plus its own "Test my alerts" preview.
 * Used as a tab after login AND from the login screen (before login).
 */
@Composable
fun AccessibilitySettingsHost(store: A11yStore) {
    val alerts = LocalAlerts.current
    val settings = store.settings
    var showTest by remember { mutableStateOf(false) }

    AccessibilityTab(
        settings = settings,
        talkBackOn = alerts.isTalkBackOn,
        onUpdate = { sync, transform ->
            store.update(sync, transform)
            if (!store.settings.readAloud) alerts.stopSpeaking()
        },
        onSyncNow = { store.pushRemote() },
        onTestAlert = {
            if (settings.vibration) alerts.vibrate(VibePattern.ALERT)
            if (settings.readAloud) {
                alerts.speak("Test alert. Ticket N 1 is ready. This is how $APP_NAME tells you your order is ready.", important = true)
            }
            showTest = true
        },
        onTestVoice = {
            alerts.speak("Hello! This is how $APP_NAME will read the menu and your order to you.", important = true)
        }
    )

    if (showTest) {
        ReadyAlertDialog(ticketNumber = "N-001", tableNumber = "", isTest = true, onDismiss = { showTest = false })
    }
}

@Composable
fun MainScaffoldScreen(store: A11yStore, onLogout: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val alerts = LocalAlerts.current
    val settings = store.settings
    // Firestore callbacks run later; this always gives them the CURRENT settings.
    val latest by rememberUpdatedState(settings)

    val auth = remember { FirebaseAuth.getInstance() }
    val db = remember { FirebaseFirestore.getInstance() }
    val uid = auth.currentUser?.uid
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var screen by rememberSaveable { mutableStateOf(HomeScreen.HOME) }
    // Where "Back" goes from Accessibility (Home or Me).
    var accessReturn by rememberSaveable { mutableStateOf(HomeScreen.HOME) }
    // An item tapped on Home ("Popular now"): the menu opens it.
    var pendingItem by remember { mutableStateOf<MenuItem?>(null) }

    // ---- Account ----
    var firstName by remember { mutableStateOf("") }
    var fullName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf(auth.currentUser?.email ?: "") }
    var isGuest by remember { mutableStateOf(auth.currentUser?.isAnonymous == true) }
    var pwdStatus by remember { mutableStateOf("none") }
    // True when the bot could not match the name/ID and the record needs another look.
    var pwdNeedsMatch by remember { mutableStateOf(false) }
    var pwdId by remember { mutableStateOf("") }

    // ---- Menu and cart ----
    var menu by remember { mutableStateOf(SAMPLE_MENU) }
    val cart = remember { mutableStateListOf<CartLine>() }
    var tableNumber by rememberSaveable { mutableStateOf("") }
    var paymentMethod by rememberSaveable { mutableStateOf("cash") }
    var isPlacing by remember { mutableStateOf(false) }
    var orderError by remember { mutableStateOf<String?>(null) }

    // ---- Daily PWD discount (1 meal + 1 drink per business day, resets 9:00 AM) ----
    var discountDay by remember { mutableStateOf(businessDay()) }
    var allowance by remember { mutableStateOf(DiscountAllowance.FULL) }

    // ---- Automatic PWD ID checker (DOH bot) ----
    var botStatus by remember { mutableStateOf<BotStatus?>(null) }
    var clockNow by remember { mutableStateOf(System.currentTimeMillis()) }

    // ---- Order tracking ----
    var activeOrder by remember { mutableStateOf<ActiveOrder?>(null) }
    var stage by remember { mutableStateOf(OrderStage.RECEIVED) }
    var aheadCount by remember { mutableStateOf<Int?>(null) }
    var readyAlertFor by remember { mutableStateOf<ActiveOrder?>(null) }
    var showStaffView by remember { mutableStateOf(false) }

    // ---- Help and notes ----
    var showHelp by remember { mutableStateOf(false) }
    var helpSending by remember { mutableStateOf(false) }
    var helpSent by remember { mutableStateOf<String?>(null) }
    var helpError by remember { mutableStateOf<String?>(null) }
    var showNotes by remember { mutableStateOf(false) }

    /* ------------------------- small helpers ------------------------- */

    fun speak(message: String) {
        if (latest.readAloud) alerts.speak(message)
    }

    fun vibrate(pattern: VibePattern) {
        if (latest.vibration) alerts.vibrate(pattern)
    }

    /** On-screen message at the bottom. TalkBack reads it automatically. */
    fun notice(message: String, action: String? = null, onAction: () -> Unit = {}) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(
                message = message,
                actionLabel = action,
                withDismissAction = action == null,
                duration = if (action != null) SnackbarDuration.Long else SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) onAction()
        }
    }

    fun go(target: HomeScreen) {
        if (screen == target) return
        if (target == HomeScreen.ACCESS) accessReturn = if (screen == HomeScreen.PROFILE) HomeScreen.PROFILE else HomeScreen.HOME
        screen = target
        speak(target.spoken)
    }

    fun goBack() = go(
        when (screen) {
            HomeScreen.CART -> HomeScreen.MENU
            HomeScreen.ACCESS -> accessReturn
            else -> HomeScreen.HOME
        }
    )

    /* --------------------- live data from Firestore --------------------- */

    // Name, guest flag, PWD status. Also announces when staff verify the PWD ID.
    DisposableEffect(uid) {
        if (uid == null) return@DisposableEffect onDispose {}
        store.pullRemote()
        // Make sure users/{uid} exists for this Authentication account (email or guest).
        auth.currentUser?.let { ensureUserProfile(db, it) }
        var statusLoaded = false

        val userReg = db.collection("users").document(uid).addSnapshotListener { snap, _ ->
            if (snap == null || !snap.exists()) return@addSnapshotListener
            val f = snap.getString("firstName").orEmpty()
            val l = snap.getString("lastName").orEmpty()
            firstName = f
            fullName = snap.getString("fullName")?.takeIf { it.isNotBlank() } ?: "$f $l".trim()
            snap.getString("email")?.takeIf { it.isNotBlank() }?.let { email = it }
            isGuest = snap.getBoolean("isGuest") ?: (auth.currentUser?.isAnonymous == true)
            if (pwdId.isBlank()) pwdId = snap.getString("pwdIdMasked")
                ?: maskPwdId(snap.getString("pwdIdNumber").orEmpty())
            // Guests type their table number when they start.
            if (tableNumber.isBlank()) tableNumber = snap.getString("tableNumber").orEmpty()
        }

        val verificationReg = db.collection("pwd_verification").document(uid).addSnapshotListener { snap, _ ->
            if (snap == null) return@addSnapshotListener
            val newStatus = effectivePwdStatus(snap)
            pwdNeedsMatch = snap.getString("status") == "review"
            (snap.getString("pwdIdMasked") ?: snap.getString("pwdIdNumber")?.let { maskPwdId(it) })
                ?.takeIf { it.isNotBlank() }?.let { pwdId = it }
            if (statusLoaded && newStatus != pwdStatus) {
                when (newStatus) {
                    "verified" -> {
                        vibrate(VibePattern.CONFIRM)
                        speak("Good news. Your PWD ID is verified. Your next orders go to the Priority Queue.")
                        notice("Your PWD ID is verified. Next orders go to the Priority Queue.")
                        OrderNotifier.notify(context, "PWD ID verified ✓", "Your orders now go to the Priority Queue with your daily PWD discount.")
                    }
                    "unverified", "declined", "expired" -> {
                        vibrate(VibePattern.CONFIRM)
                        speak("Your PWD ID could not be verified. Your orders go to the Normal Queue.")
                        notice("Your PWD ID could not be verified. Orders go to the Normal Queue.")
                    }
                }
            }
            pwdStatus = newStatus
            statusLoaded = true
        }
        onDispose {
            userReg.remove()
            verificationReg.remove()
        }
    }

    // Check every minute whether the business day rolled over (9:00 AM).
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            clockNow = System.currentTimeMillis()
            val d = businessDay()
            if (d != discountDay) discountDay = d
        }
    }
    DisposableEffect(uid) {
        if (uid == null) return@DisposableEffect onDispose {}
        val reg = listenToBotStatus(db) { botStatus = it }
        onDispose { reg.remove() }
    }
    val botOnline = botStatus?.isOnline(clockNow) == true

    DisposableEffect(uid, discountDay) {
        if (uid == null) return@DisposableEffect onDispose {}
        val reg = listenToDiscountAllowance(db, uid, discountDay) { allowance = it }
        onDispose { reg.remove() }
    }

    // Menu from the admin's "menu_items" collection (falls back to the sample menu).
    DisposableEffect(Unit) {
        val reg = listenToMenu(db) { menu = it }
        onDispose { reg.remove() }
    }

    // After an app restart, continue tracking today's unfinished order.
    LaunchedEffect(uid) {
        if (uid != null) {
            findActiveOrder(db, uid) { found -> if (activeOrder == null && found != null) activeOrder = found }
        }
    }

    /** Multi-modal alert whenever the staff move the order to a new step. */
    fun announceStage(order: ActiveOrder, s: OrderStage) {
        val ticket = spokenTicket(order.ticketNumber)
        when (s) {
            OrderStage.PREPARING -> {
                vibrate(VibePattern.CONFIRM)
                speak("Ticket $ticket. Your food is now being prepared.")
                notice("Ticket ${order.ticketNumber} is being prepared.")
                OrderNotifier.notify(context, "Preparing your order", "Ticket ${order.ticketNumber} is being prepared.")
            }
            OrderStage.READY -> {
                vibrate(VibePattern.ALERT)
                // Important: spoken even when TalkBack is on (if Read aloud is on).
                if (latest.readAloud) alerts.speak("Your order is ready. Ticket $ticket. Please show your ticket to the staff.", important = true)
                readyAlertFor = order
                OrderNotifier.notify(context, "Your order is ready!", "Ticket ${order.ticketNumber}. Show your ticket to the staff.")
            }
            OrderStage.COLLECTED -> {
                vibrate(VibePattern.TAP)
                speak("Order collected. Enjoy your meal!")
                notice("Order collected. Enjoy your meal!")
            }
            OrderStage.CANCELLED -> {
                vibrate(VibePattern.ALERT)
                if (latest.readAloud) alerts.speak("Ticket $ticket was cancelled. Please tap Help to ask the staff.", important = true)
                notice("Ticket ${order.ticketNumber} was cancelled.", "Get help") {
                    helpSent = null
                    helpError = null
                    showHelp = true
                }
                OrderNotifier.notify(context, "Order cancelled", "Ticket ${order.ticketNumber} was cancelled. Please ask the staff.")
            }
            OrderStage.RECEIVED -> Unit
        }
    }

    // Live status + place in line for the active order.
    DisposableEffect(activeOrder?.orderId) {
        val order = activeOrder ?: return@DisposableEffect onDispose {}
        stage = OrderStage.RECEIVED
        aheadCount = null
        var last: OrderStage? = null
        var detailsLoaded = false
        val regs = listenToOrder(
            db, order,
            onStage = { s ->
                val previous = last
                last = s
                stage = s
                // No alert for the first reading (e.g. after reopening the app).
                if (previous != null && s != previous) announceStage(order, s)
            },
            onDetails = { payStatus, price ->
                val current = activeOrder
                if (current != null && current.orderId == order.orderId) {
                    val justPaid = detailsLoaded && current.paymentStatus != "paid" && payStatus == "paid"
                    val discountRemoved = detailsLoaded && current.price.discountApplied && !price.discountApplied
                    activeOrder = current.copy(paymentStatus = payStatus, price = price)
                    if (justPaid) {
                        vibrate(VibePattern.CONFIRM)
                        speak("Payment received. Thank you!")
                        notice("Payment received. Thank you!")
                    }
                    if (discountRemoved) {
                        speak("The PWD discount was removed because the PWD ID was not shown. New total ${pesoSpoken(price.total)}.")
                        notice("PWD discount removed (no PWD ID shown). New total ${peso(price.total)}.")
                    }
                }
                detailsLoaded = true
            }
        )
        val positionReg = listenToQueuePosition(db, order) { aheadCount = it }
        onDispose {
            regs.forEach { it.remove() }
            positionReg.remove()
        }
    }

    // Keep the screen awake while waiting, so a Deaf customer can glance at it anytime.
    val waiting = activeOrder != null && (stage == OrderStage.RECEIVED || stage == OrderStage.PREPARING || stage == OrderStage.READY)
    DisposableEffect(waiting) {
        view.keepScreenOn = waiting
        onDispose { view.keepScreenOn = false }
    }

    /* ----------------------------- actions ----------------------------- */

    fun addToCart(item: MenuItem, quantity: Int, requests: List<String>) {
        val newLine = CartLine(item, quantity, requests)
        val index = cart.indexOfFirst { it.key == newLine.key }
        if (index >= 0) {
            cart[index] = cart[index].copy(quantity = (cart[index].quantity + quantity).coerceAtMost(50))
        } else {
            cart.add(newLine)
        }
        val count = cart.sumOf { it.quantity }
        vibrate(VibePattern.TAP)
        speak("Added $quantity ${item.name}. $count item${if (count == 1) "" else "s"} in your cart.")
        notice("Added $quantity × ${item.name}", "View cart") { go(HomeScreen.CART) }
    }

    fun changeQuantity(key: String, newQuantity: Int) {
        val index = cart.indexOfFirst { it.key == key }
        if (index < 0) return
        val line = cart[index]
        if (newQuantity <= 0) {
            cart.removeAt(index)
            vibrate(VibePattern.TAP)
            speak("Removed ${line.item.name}.")
            // Undo, in case of an accidental tap.
            notice("Removed ${line.item.name}", "Undo") {
                cart.add(index.coerceAtMost(cart.size), line)
                speak("${line.item.name} is back in your cart.")
            }
        } else {
            cart[index] = line.copy(quantity = newQuantity.coerceAtMost(50))
            vibrate(VibePattern.TAP)
            speak("${line.item.name}, ${cart[index].quantity}.")
        }
    }

    fun submitOrder() {
        orderError = null
        if (tableNumber.isBlank()) {
            val msg = "Please type your table number so the staff can find you."
            orderError = msg
            vibrate(VibePattern.CONFIRM)
            speak(msg)
            return
        }
        isPlacing = true
        placeOrder(
            auth = auth,
            db = db,
            lines = cart.toList(),
            tableNumber = tableNumber,
            paymentMethod = paymentMethod,
            helperPresent = settings.helperMode,
            accessNotes = settings.allAccessNotes,
            onQueued = { order ->
                isPlacing = false
                activeOrder = order
                cart.clear()
                screen = HomeScreen.ORDER
                vibrate(VibePattern.CONFIRM)
                if (latest.readAloud) {
                    alerts.speak(
                        "Order placed. Your ticket is ${spokenTicket(order.ticketNumber)}, in the ${order.queueLabel}. " +
                                "Total ${pesoSpoken(order.price.total)}.",
                        important = true
                    )
                }
                notice("Order placed! Ticket ${order.ticketNumber} · ${order.queueLabel}")
            },
            onError = { msg ->
                isPlacing = false
                orderError = msg
                vibrate(VibePattern.CONFIRM)
                speak("Your order was not sent. $msg")
            }
        )
    }

    fun openHelp() {
        helpSent = null
        helpError = null
        showHelp = true
        speak("Ask a staff member to come. Choose a reason.")
    }

    fun sendHelp(reason: String) {
        helpError = null
        if (tableNumber.isBlank()) {
            helpError = "Please type your table number first."
            speak(helpError!!)
            return
        }
        helpSending = true
        sendAssistanceRequest(
            auth = auth,
            db = db,
            reason = reason,
            tableNumber = tableNumber,
            customerName = fullName.ifBlank { "Customer" },
            accessNotes = settings.allAccessNotes,
            helperPresent = settings.helperMode,
            orderId = activeOrder?.orderId,
            onDone = {
                helpSending = false
                helpSent = "Sent: \"$reason\". A staff member is coming to table $tableNumber."
                vibrate(VibePattern.CONFIRM)
                speak("Request sent. A staff member is coming to table $tableNumber.")
            },
            onError = { msg ->
                helpSending = false
                helpError = msg
                speak(msg)
            }
        )
    }

    fun statusSentence(order: ActiveOrder): String = buildString {
        append("Ticket ${spokenTicket(order.ticketNumber)}, ${order.queueLabel}. ")
        append("${stage.label}. ${stage.description} ")
        val ahead = aheadCount
        if (ahead != null && (stage == OrderStage.RECEIVED || stage == OrderStage.PREPARING)) {
            append(
                when (ahead) {
                    0 -> "You are next."
                    1 -> "1 order is ahead of you."
                    else -> "$ahead orders are ahead of you."
                }
            )
        }
    }

    /* ------------------------------- UI ------------------------------- */

    BackHandler(enabled = screen != HomeScreen.HOME) { goBack() }

    val cartCount = cart.sumOf { it.quantity }
    val effectiveAllowance = if (pwdStatus == "verified") allowance else DiscountAllowance.NONE
    val cartTotal = computeTotals(cart, effectiveAllowance).total

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            Column {
                HomeTopBar(
                    showBack = screen == HomeScreen.CART,
                    backLabel = "Back to menu",
                    cartCount = cartCount,
                    showCartButton = screen != HomeScreen.CART,
                    tableNumber = tableNumber,
                    onBack = { goBack() },
                    onCart = { go(HomeScreen.CART) },
                    onHelp = { openHelp() }
                )
                val order = activeOrder
                // Home shows its own ticket card.
                if (order != null && screen != HomeScreen.ORDER && screen != HomeScreen.HOME) {
                    TicketStrip(order, stage) { go(HomeScreen.ORDER) }
                }
            }
        },
        bottomBar = {
            Column {
                if ((screen == HomeScreen.MENU || screen == HomeScreen.HOME) && cartCount > 0) {
                    CartBar(cartCount, cartTotal) { go(HomeScreen.CART) }
                }
                HomeNavBar(
                    current = screen,
                    hasOrder = activeOrder != null,
                    orderReady = activeOrder != null && stage == OrderStage.READY,
                    onSelect = { go(it) }
                )
            }
        }
    ) { innerPadding ->
        val content: @Composable (HomeScreen) -> Unit = { s ->
            when (s) {
                HomeScreen.HOME -> HomeTab(
                    firstName = firstName.ifBlank { fullName.substringBefore(" ") },
                    isGuest = isGuest,
                    pwdStatus = pwdStatus,
                    pwdNeedsMatch = pwdNeedsMatch,
                    allowance = effectiveAllowance,
                    activeOrder = activeOrder,
                    stage = stage,
                    aheadCount = aheadCount,
                    menu = menu,
                    onOrderNow = { go(HomeScreen.MENU) },
                    onOpenItem = { item ->
                        pendingItem = item
                        go(HomeScreen.MENU)
                    },
                    onOpenOrder = { go(HomeScreen.ORDER) },
                    onOpenAccessibility = { go(HomeScreen.ACCESS) },
                    onHelp = { openHelp() }
                )
                HomeScreen.MENU -> MenuHomeTab(
                    menu = menu,
                    cart = cart,
                    onAddToCart = { item, qty, requests -> addToCart(item, qty, requests) },
                    onSpeak = { speak(it) },
                    onReadAloud = { alerts.speak(it, important = true) },
                    openFirst = pendingItem,
                    onOpenedFirst = { pendingItem = null }
                )
                HomeScreen.CART -> CartTab(
                    cart = cart,
                    pwdStatus = pwdStatus,
                    pwdNeedsMatch = pwdNeedsMatch,
                    allowance = effectiveAllowance,
                    botOnline = botOnline,
                    isGuest = isGuest,
                    tableNumber = tableNumber,
                    onTableChange = { tableNumber = it; orderError = null },
                    paymentMethod = paymentMethod,
                    onPaymentChange = {
                        paymentMethod = it
                        speak(if (it == "gcash") "GCash selected" else "Cash selected")
                    },
                    activeOrder = activeOrder,
                    isPlacing = isPlacing,
                    error = orderError,
                    onQuantityChange = { key, q -> changeQuantity(key, q) },
                    onPlaceOrder = { submitOrder() },
                    onBrowseMenu = { go(HomeScreen.MENU) },
                    onEditNotes = { showNotes = true }
                )
                HomeScreen.ORDER -> OrderTrackingTab(
                    order = activeOrder,
                    stage = stage,
                    aheadCount = aheadCount,
                    onShowStaff = { showStaffView = true },
                    onReadStatus = { activeOrder?.let { alerts.speak(statusSentence(it), important = true) } },
                    onCallStaff = { openHelp() },
                    onFinish = {
                        activeOrder = null
                        aheadCount = null
                        go(HomeScreen.HOME)
                    },
                    onBrowseMenu = { go(HomeScreen.MENU) }
                )
                HomeScreen.ACCESS -> AccessibilitySettingsHost(store)
                HomeScreen.PROFILE -> ProfileTab(
                    displayName = firstName.ifBlank { fullName.substringBefore(" ") }.ifBlank { "Customer" },
                    email = email,
                    pwdStatus = pwdStatus,
                    pwdId = pwdId,
                    pwdNeedsMatch = pwdNeedsMatch,
                    isGuest = isGuest,
                    botOnline = botOnline,
                    allowance = effectiveAllowance,
                    onOpenAccessibility = { go(HomeScreen.ACCESS) },
                    onOpenNotes = { showNotes = true },
                    onHelp = { openHelp() },
                    onLogout = {
                        alerts.stopSpeaking()
                        cart.clear()
                        onLogout()
                    }
                )
            }
        }

        Box(
            Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (settings.reduceMotion) {
                content(screen)
            } else {
                Crossfade(targetState = screen, animationSpec = tween(180), label = "screen") { content(it) }
            }
        }
    }

    /* ----------------------------- overlays ----------------------------- */

    readyAlertFor?.let { order ->
        ReadyAlertDialog(
            ticketNumber = order.ticketNumber,
            tableNumber = order.tableNumber,
            isTest = false,
            onDismiss = {
                readyAlertFor = null
                go(HomeScreen.ORDER)
            }
        )
    }

    val staffOrder = activeOrder
    if (showStaffView && staffOrder != null) {
        StaffViewDialog(
            order = staffOrder,
            // First name only, for privacy (RA 10173).
            customerName = firstName.ifBlank { fullName.substringBefore(" ") }.ifBlank { "Customer" },
            pwdVerified = staffOrder.isPriority,
            onDismiss = { showStaffView = false }
        )
    }

    if (showHelp) {
        HelpSheet(
            tableNumber = tableNumber,
            onTableChange = { tableNumber = it; helpError = null },
            sending = helpSending,
            sentMessage = helpSent,
            error = helpError,
            onSend = { sendHelp(it) },
            onDismiss = { showHelp = false }
        )
    }

    if (showNotes) {
        NotesSheet(store = store, onDismiss = { showNotes = false })
    }
}

/* ============================ Bars and strips ============================ */

@Composable
private fun HomeTopBar(
    showBack: Boolean,
    backLabel: String,
    cartCount: Int,
    showCartButton: Boolean,
    tableNumber: String,
    onBack: () -> Unit,
    onCart: () -> Unit,
    onHelp: () -> Unit
) {
    val a11y = LocalA11y.current
    // The bar has a fixed height, so its text may grow only so much.
    CappedFontScale(1.3f) {
        val back: @Composable () -> Unit = {
            if (showBack) {
                IconButton(onClick = onBack, modifier = Modifier.size(a11y.minTouch)) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = backLabel)
                }
            }
        }
        val buttons: @Composable () -> Unit = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (a11y.leftHanded) Spacer(Modifier.width(8.dp))
                val help: @Composable () -> Unit = {
                    // "Help" is always one tap away, with a word, not just an icon.
                    FilledTonalButton(
                        onClick = onHelp,
                        modifier = Modifier.heightIn(min = a11y.minTouch),
                        contentPadding = PaddingValues(horizontal = 14.dp)
                    ) {
                        Icon(Icons.Filled.SupportAgent, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Help", modifier = Modifier.semantics { contentDescription = "Help. Call a staff member" })
                    }
                }
                val cartButton: @Composable () -> Unit = {
                    if (showCartButton) {
                        IconButton(onClick = onCart, modifier = Modifier.size(a11y.minTouch)) {
                            BadgedBox(badge = {
                                if (cartCount > 0) Badge { Text("$cartCount") }
                            }) {
                                Icon(
                                    Icons.Filled.ShoppingCart,
                                    contentDescription = if (cartCount == 0) "Cart, empty" else "Cart, $cartCount item${if (cartCount == 1) "" else "s"}"
                                )
                            }
                        }
                    }
                }
                // Left-handed: Help sits closest to the left edge.
                if (a11y.leftHanded) { help(); cartButton() } else { cartButton(); help() }
                if (!a11y.leftHanded) Spacer(Modifier.width(8.dp))
            }
        }
        TopAppBar(
            navigationIcon = { if (a11y.leftHanded) buttons() else back() },
            title = {
                Column {
                    Text(
                        APP_NAME,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1
                    )
                    Text(
                        if (tableNumber.isNotBlank()) "$CAFE_NAME · Table $tableNumber" else CAFE_NAME,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            },
            actions = { if (a11y.leftHanded) back() else buttons() },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background,
                scrolledContainerColor = MaterialTheme.colorScheme.background
            )
        )
    }
}

/** Always-visible reminder of the current ticket and its status. */
@Composable
private fun TicketStrip(order: ActiveOrder, stage: OrderStage, onClick: () -> Unit) {
    val a11y = LocalA11y.current
    val ext = LocalExtendedColors.current
    val ready = stage == OrderStage.READY
    Surface(
        onClick = onClick,
        color = if (ready) ext.successContainer else MaterialTheme.colorScheme.primaryContainer,
        contentColor = if (ready) ext.onSuccessContainer else MaterialTheme.colorScheme.onPrimaryContainer,
        shape = MaterialTheme.shapes.medium,
        border = ext.cardBorder?.let { BorderStroke(2.dp, it) },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .semantics {
                contentDescription = "Ticket ${spokenTicket(order.ticketNumber)}, ${stage.label}. Open my order."
            }
    ) {
        Row(
            Modifier
                .heightIn(min = a11y.minTouch)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                if (ready) Icons.Filled.NotificationsActive else Icons.Filled.ConfirmationNumber,
                contentDescription = null
            )
            Spacer(Modifier.width(10.dp))
            Text("Ticket ${order.ticketNumber}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(
                "  ·  ${stage.label}",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text("View", style = MaterialTheme.typography.labelLarge)
            Icon(Icons.Filled.ChevronRight, contentDescription = null)
        }
    }
}

/** "3 items · View cart ₱365.00" bar above the bottom navigation. */
@Composable
private fun CartBar(count: Int, total: Double, onClick: () -> Unit) {
    val a11y = LocalA11y.current
    val ext = LocalExtendedColors.current
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        shape = MaterialTheme.shapes.large,
        border = ext.cardBorder?.let { BorderStroke(2.dp, MaterialTheme.colorScheme.onBackground) },
        shadowElevation = 4.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(
            Modifier
                .heightIn(min = a11y.buttonHeight)
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.ShoppingCart, contentDescription = null)
            Spacer(Modifier.width(10.dp))
            Text(
                "$count item${if (count == 1) "" else "s"}",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            Text("View cart · ${peso(total)}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }
}

/**
 * Bottom bar: Home · Menu · Orders · Me. Menu is a big raised round button in the middle.
 * The selected tab changes icon SHAPE (filled), color, weight and gets an underline,
 * so it never depends on color alone.
 */
@Composable
private fun HomeNavBar(
    current: HomeScreen,
    hasOrder: Boolean,
    orderReady: Boolean,
    onSelect: (HomeScreen) -> Unit
) {
    val ext = LocalExtendedColors.current
    val leftHanded = LocalA11y.current.leftHanded
    CappedFontScale(1.3f) {
        Box(Modifier.fillMaxWidth().selectableGroup()) {
            // Bar background starts a little lower, so the Menu button sticks out above it.
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                shadowElevation = 12.dp,
                border = ext.cardBorder?.let { BorderStroke(2.dp, it) },
                modifier = Modifier
                    .matchParentSize()
                    .padding(top = 18.dp)
            ) {}
            Row(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 2.dp)
                    .padding(bottom = 4.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                val home: @Composable RowScope.() -> Unit = {
                    NavTab("Home", Icons.Filled.Home, Icons.Outlined.Home, current == HomeScreen.HOME) { onSelect(HomeScreen.HOME) }
                }
                val orders: @Composable RowScope.() -> Unit = {
                    NavTab(
                        "Orders", Icons.Filled.ReceiptLong, Icons.Outlined.ReceiptLong, current == HomeScreen.ORDER,
                        badgeColor = if (!hasOrder) null else if (orderReady) ext.success else MaterialTheme.colorScheme.error,
                        stateText = if (!hasOrder) null else if (orderReady) "Your order is ready" else "Order in progress"
                    ) { onSelect(HomeScreen.ORDER) }
                }
                val access: @Composable RowScope.() -> Unit = {
                    NavTab("Access", Icons.Filled.Accessibility, Icons.Outlined.Accessibility, current == HomeScreen.ACCESS,
                        spoken = "Accessibility") { onSelect(HomeScreen.ACCESS) }
                }
                val me: @Composable RowScope.() -> Unit = {
                    NavTab("Me", Icons.Filled.Person, Icons.Outlined.Person, current == HomeScreen.PROFILE) { onSelect(HomeScreen.PROFILE) }
                }
                val menuButton: @Composable RowScope.() -> Unit = {
                    MenuCenterButton(
                        selected = current == HomeScreen.MENU || current == HomeScreen.CART,
                        onClick = { onSelect(HomeScreen.MENU) },
                        modifier = Modifier.weight(1.2f)
                    )
                }
                // Left-handed mode mirrors the bar (same design, opposite sides).
                val order = if (leftHanded) listOf(me, access, menuButton, orders, home)
                else listOf(home, orders, menuButton, access, me)
                order.forEach { it() }
            }
        }
    }
}

@Composable
private fun RowScope.NavTab(
    label: String,
    selectedIcon: ImageVector,
    icon: ImageVector,
    selected: Boolean,
    badgeColor: Color? = null,
    stateText: String? = null,
    spoken: String? = null,
    onClick: () -> Unit
) {
    val a11y = LocalA11y.current
    val color = if (selected) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        Modifier
            .weight(1f)
            .heightIn(min = a11y.minTouch + 16.dp)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .then(if (stateText != null) Modifier.semantics { stateDescription = stateText } else Modifier)
            .then(if (spoken != null) Modifier.semantics(mergeDescendants = true) { contentDescription = spoken } else Modifier)
            .padding(top = 26.dp, bottom = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val shown = if (selected) selectedIcon else icon
        if (badgeColor != null) {
            BadgedBox(badge = { Badge(containerColor = badgeColor) }) {
                Icon(shown, contentDescription = null, tint = color)
            }
        } else {
            Icon(shown, contentDescription = null, tint = color)
        }
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = color,
            maxLines = 1,
            softWrap = false
        )
        NavUnderline(selected, color)
    }
}

/** The raised round "Menu" button in the middle of the bottom bar. */
@Composable
private fun MenuCenterButton(selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val ext = LocalExtendedColors.current
    val color = if (selected) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(bottom = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(60.dp)
                .shadow(6.dp, CircleShape)
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(ext.bannerTop, ext.bannerBottom)))
                .then(if (ext.cardBorder != null) Modifier.border(2.dp, ext.cardBorder, CircleShape) else Modifier),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.LocalCafe, contentDescription = null, tint = ext.onBanner, modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "Menu",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = color,
            maxLines = 1,
            softWrap = false
        )
        NavUnderline(selected, color)
    }
}

@Composable
private fun NavUnderline(selected: Boolean, color: Color) {
    Box(
        Modifier
            .padding(top = 3.dp)
            .size(width = 22.dp, height = 3.dp)
            .clip(CircleShape)
            .background(if (selected) color else Color.Transparent)
    )
}

/* ============================ Notes for staff ============================ */

/** Quick edit of the notes the staff see with the order (opened from the cart). */
@Composable
private fun NotesSheet(store: A11yStore, onDismiss: () -> Unit) {
    val settings = store.settings
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    fun close() {
        store.pushRemote()
        onDismiss()
    }
    ModalBottomSheet(
        onDismissRequest = { close() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SectionTitle("Notes for the staff", large = true)
            Text(
                "Choose any that fit. The staff see them with your order and when you ask for help.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            ACCESS_NOTE_OPTIONS.forEach { note ->
                ToggleCard(
                    title = note,
                    checked = note in settings.accessNotes,
                    onCheckedChange = { on ->
                        store.update(syncRemote = false) { s ->
                            s.copy(accessNotes = if (on) s.accessNotes + note else s.accessNotes - note)
                        }
                    }
                )
            }
            OutlinedTextField(
                value = settings.customNote,
                onValueChange = { v -> store.update(syncRemote = false) { it.copy(customNote = v.take(150)) } },
                label = { Text("Other note (optional)") },
                placeholder = { Text("e.g. Please write things down for me") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth()
            )
            QCard(modifier = Modifier.fillMaxWidth()) {
                SettingSwitchRow(
                    title = "Helper mode",
                    description = "A family member, caregiver or companion is with me and will confirm the order.",
                    checked = settings.helperMode,
                    onCheckedChange = { v -> store.update(syncRemote = false) { it.copy(helperMode = v) } },
                    icon = Icons.Filled.Groups
                )
            }
            Spacer(Modifier.height(4.dp))
            BigButton("Done", { close() }, icon = Icons.Filled.Check)
        }
    }
}
