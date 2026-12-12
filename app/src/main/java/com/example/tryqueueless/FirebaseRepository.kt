package com.example.tryqueueless

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/* ------------------------- Friendly error text ------------------------- */

/** Plain-language messages instead of technical Firebase errors. */
fun friendlyError(e: Exception?): String = when (e) {
    is FirebaseAuthWeakPasswordException -> "That password is too weak. Use at least 6 characters."
    is FirebaseAuthInvalidUserException -> "We couldn't find an account with that email."
    is FirebaseAuthInvalidCredentialsException -> "The email or password is not correct. Please check and try again."
    is FirebaseAuthUserCollisionException -> "That email already has an account. Try logging in instead."
    is FirebaseNetworkException -> "No internet connection. Please check your Wi-Fi or mobile data."
    is FirebaseFirestoreException ->
        if (e.code == FirebaseFirestoreException.Code.UNAVAILABLE) "Can't reach the cafe's server right now. Please try again."
        else if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) "The server refused this request. Please ask the staff for help."
        else "Something went wrong. Please try again."
    is FirebaseAuthException ->
        if (e.errorCode == "ERROR_OPERATION_NOT_ALLOWED" || e.errorCode == "ERROR_ADMIN_RESTRICTED_OPERATION")
            "Guest ordering is turned off for this cafe. Please ask the staff, or create an account."
        else e.localizedMessage ?: "Sign-in failed. Please try again."
    else -> e?.localizedMessage ?: "Something went wrong. Please try again."
}

/* ----------------------------- Accounts ----------------------------- */

fun registerQueueLessUser(
    auth: FirebaseAuth,
    db: FirebaseFirestore,
    firstName: String,
    middleName: String,
    lastName: String,
    email: String,
    password: String,
    isPwd: Boolean,
    pwdIdNumber: String,
    onSuccess: () -> Unit,
    onError: (String) -> Unit
) {
    auth.createUserWithEmailAndPassword(email.trim(), password)
        .addOnSuccessListener { result ->
            val uid = result.user?.uid
            if (uid == null) {
                onError("Account was not created. Please try again.")
                return@addOnSuccessListener
            }
            val now = System.currentTimeMillis()
            // The account keeps only first + last name; the middle name is used masked, for the DOH check.
            val fullName = listOf(firstName, lastName)
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .joinToString(" ")

            val initialStatus = if (isPwd && pwdIdNumber.isNotBlank()) "pending" else "none"
            val cleanPwdId = if (isPwd) pwdIdNumber.trim() else ""

            val userProfile = hashMapOf(
                "uid" to uid,
                "firstName" to firstName.trim(),
                "lastName" to lastName.trim(),
                "fullName" to fullName,
                "email" to email.trim(),
                "role" to "customer",
                "authProvider" to "password",
                "isGuest" to false,
                "isPwd" to isPwd,
                "pwdIdMasked" to maskPwdId(cleanPwdId),
                "pwdStatus" to initialStatus,
                "createdAt" to now
            )

            // Only masked details here (same style as the DOH list: J******* D****).
            // The bot compares the first letter and the number of letters of each name.
            val verificationRecord = hashMapOf(
                "userId" to uid,
                "firstNameMasked" to maskNameForDoh(firstName),
                "middleNameMasked" to maskNameForDoh(middleName),
                "lastNameMasked" to maskNameForDoh(lastName),
                "email" to email.trim(),
                "isPwd" to isPwd,
                "pwdIdMasked" to maskPwdId(cleanPwdId),
                "status" to initialStatus,
                "botNotes" to "",
                "createdAt" to now,
                "updatedAt" to now
            )

            // The full PWD ID number goes to a locked record: only the DOH bot and staff can read it,
            // and it's saved before pwd_verification so the bot always finds it.
            val saveVerification = {
                db.collection("pwd_verification").document(uid).set(verificationRecord)
                    .addOnSuccessListener { onSuccess() }
                    .addOnFailureListener { e -> onError(friendlyError(e)) }
            }
            db.collection("users").document(uid).set(userProfile)
                .addOnSuccessListener {
                    if (cleanPwdId.isBlank()) {
                        saveVerification()
                    } else {
                        db.collection("pwd_id_private").document(uid)
                            .set(hashMapOf("pwdIdNumber" to cleanPwdId, "createdAt" to now))
                            .addOnSuccessListener { saveVerification() }
                            .addOnFailureListener { e -> onError(friendlyError(e)) }
                    }
                }
                .addOnFailureListener { e -> onError(friendlyError(e)) }
        }
        .addOnFailureListener { e -> onError(friendlyError(e)) }
}

/**
 * Guest ordering (regular customers): anonymous sign-in + a name + table number.
 * Guests always go to the Normal Queue.
 * Requires: Firebase Console > Authentication > Sign-in method > Anonymous = Enabled.
 * If this phone already has a guest session, it is reused (no duplicate guest accounts).
 */
fun signInAsGuest(
    auth: FirebaseAuth,
    db: FirebaseFirestore,
    name: String,
    tableNumber: String,
    onSuccess: () -> Unit,
    onError: (String) -> Unit
) {
    fun saveProfile(uid: String) {
        val profile = hashMapOf(
            "uid" to uid,
            "firstName" to name.trim(),
            "lastName" to "",
            "fullName" to name.trim(),
            "email" to "",
            "role" to "guest",
            "isGuest" to true,
            "authProvider" to "anonymous",
            "isPwd" to false,
            "pwdStatus" to "none",
            "tableNumber" to tableNumber.trim(),
            "lastSeenAt" to System.currentTimeMillis()
        )
        db.collection("users").document(uid).set(profile, SetOptions.merge())
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { e ->
                // Signed in, but the profile could not be saved (usually Firestore rules).
                onError(friendlyError(e))
            }
    }

    val current = auth.currentUser
    if (current != null && current.isAnonymous) {
        saveProfile(current.uid)
        return
    }
    if (current != null) auth.signOut()
    auth.signInAnonymously()
        .addOnSuccessListener { result ->
            val uid = result.user?.uid
            if (uid == null) onError("Could not start a guest session. Please try again.")
            else saveProfile(uid)
        }
        .addOnFailureListener { e -> onError(friendlyError(e)) }
}

/**
 * Keeps Firestore users/{uid} connected to the Firebase Authentication account.
 * Runs on every sign-in (email, auto-login, guest). If the record is missing (e.g. deleted
 * in the console), it is recreated with the same UID: "customer" for email accounts,
 * "guest" for Anonymous sign-in. Existing records only get their last-login time updated.
 */
fun ensureUserProfile(db: FirebaseFirestore, user: FirebaseUser) {
    val ref = db.collection("users").document(user.uid)
    val now = System.currentTimeMillis()
    val guest = user.isAnonymous
    ref.get().addOnSuccessListener { snap ->
        if (!snap.exists()) {
            ref.set(
                hashMapOf(
                    "uid" to user.uid,
                    "email" to (user.email ?: ""),
                    "firstName" to "",
                    "lastName" to "",
                    "fullName" to if (guest) "Guest" else "",
                    "role" to if (guest) "guest" else "customer",
                    "isGuest" to guest,
                    "authProvider" to if (guest) "anonymous" else "password",
                    "isPwd" to false,
                    "pwdIdMasked" to "",
                    "pwdStatus" to "none",
                    "createdAt" to now,
                    "lastLoginAt" to now
                )
            )
        } else {
            ref.set(
                mapOf("lastLoginAt" to now, "authProvider" to if (guest) "anonymous" else "password"),
                SetOptions.merge()
            )
        }
    }
}

/** State of the automatic DOH checker (pwd_verify_bot.py), written to system_status/pwd_bot. */
data class BotStatus(val state: String, val lastSeen: Long, val detail: String) {
    /** Running and reported in within the last 3 minutes. */
    fun isOnline(now: Long = System.currentTimeMillis()): Boolean =
        state != "offline" && now - lastSeen < 3 * 60_000L
}

fun listenToBotStatus(db: FirebaseFirestore, onChange: (BotStatus?) -> Unit): ListenerRegistration =
    db.collection("system_status").document("pwd_bot").addSnapshotListener { snap, _ ->
        if (snap == null || !snap.exists()) {
            onChange(null)
            return@addSnapshotListener
        }
        onChange(BotStatus(snap.getString("state") ?: "offline", snap.getLong("lastSeen") ?: 0L, snap.getString("detail") ?: ""))
    }

/**
 * PWD status with the ID expiry date applied. Staff set "expiresAt" (milliseconds)
 * when they verify. After that date the account must be verified again.
 */
fun effectivePwdStatus(doc: DocumentSnapshot?): String {
    if (doc == null || !doc.exists()) return "none"
    // The DOH bot also writes "review" (staff must check the card) and "rejected".
    val status = when (val raw = doc.getString("status") ?: "none") {
        "review" -> "pending"
        "rejected" -> "declined"
        else -> raw
    }
    val expiresAt = doc.getLong("expiresAt") ?: 0L
    return if (status == "verified" && expiresAt > 0 && expiresAt < System.currentTimeMillis()) "expired" else status
}

/* ------------------------------ Menu ------------------------------ */

fun listenToMenu(db: FirebaseFirestore, onMenu: (List<MenuItem>) -> Unit): ListenerRegistration =
    db.collection("menu_items").addSnapshotListener { snap, _ ->
        val items = snap?.documents
            ?.mapNotNull { menuItemFromDoc(it) }
            ?.sortedWith(compareBy<MenuItem>({ it.sortOrder }, { it.name }))
            .orEmpty()
        onMenu(if (items.isEmpty()) SAMPLE_MENU else items)
    }

/* ------------------------------ Orders ------------------------------ */

enum class OrderStage(val label: String, val description: String) {
    RECEIVED("Order received", "The cafe has your order. Please wait at your table."),
    PREPARING("Preparing", "Your food is being prepared."),
    READY("Ready", "Your order is ready! Show your ticket to the staff."),
    COLLECTED("Collected", "Enjoy your meal!"),
    CANCELLED("Cancelled", "This order was cancelled. Please tap Help to ask the staff.");

    companion object {
        val steps = listOf(RECEIVED, PREPARING, READY, COLLECTED)

        /** Accepts the words a staff page might use ("waiting", "called", "served"…). */
        fun from(status: String?): OrderStage = when (status?.trim()?.lowercase()) {
            "preparing", "in_progress", "cooking" -> PREPARING
            "ready", "called", "serving", "now_serving" -> READY
            "collected", "completed", "done", "served", "claimed" -> COLLECTED
            "cancelled", "canceled", "declined" -> CANCELLED
            else -> RECEIVED // "waiting", "received", "pending"
        }
    }
}

data class ActiveOrder(
    val orderId: String,
    val ticketNumber: String,
    val queueCollection: String,
    val queueLabel: String,
    val isPriority: Boolean,
    val tableNumber: String,
    val createdAt: Long,
    val items: List<String>,
    val price: PriceBreakdown,
    val paymentMethod: String,
    val accessNotes: List<String>,
    val helperPresent: Boolean,
    val paymentStatus: String = "unpaid"   // "unpaid" or "paid" (set by staff)
)

fun activeOrderFromMap(m: Map<String, Any?>): ActiveOrder? {
    val orderId = m["orderId"] as? String ?: return null
    val ticket = m["ticketNumber"] as? String ?: return null
    val queueType = m["queueType"] as? String ?: "normal"
    val total = (m["totalAmount"] as? Number)?.toDouble() ?: 0.0
    val items = (m["items"] as? List<*>)?.mapNotNull { row ->
        val r = row as? Map<*, *> ?: return@mapNotNull null
        val qty = (r["quantity"] as? Number)?.toInt() ?: 1
        val name = r["name"] as? String ?: return@mapNotNull null
        val req = (r["requests"] as? List<*>)?.filterIsInstance<String>().orEmpty()
        "${qty}x $name" + if (req.isNotEmpty()) " (${req.joinToString(", ")})" else ""
    } ?: (m["orderSummary"] as? String)?.split(", ").orEmpty()

    return ActiveOrder(
        orderId = orderId,
        ticketNumber = ticket,
        queueCollection = m["queueCollection"] as? String ?: "${queueType}_queue",
        queueLabel = if (queueType == "priority") "Priority Queue" else "Normal Queue",
        isPriority = queueType == "priority",
        tableNumber = m["tableNumber"] as? String ?: "",
        createdAt = (m["createdAt"] as? Number)?.toLong() ?: 0L,
        items = items,
        price = PriceBreakdown(
            subtotal = (m["subtotal"] as? Number)?.toDouble() ?: total,
            vatRemoved = (m["vatExemptAmount"] as? Number)?.toDouble() ?: 0.0,
            pwdDiscount = (m["pwdDiscount"] as? Number)?.toDouble() ?: 0.0,
            total = total,
            discountApplied = m["discountApplied"] as? Boolean ?: false,
            discountedItems = (m["discountedItems"] as? List<*>)?.filterIsInstance<String>().orEmpty()
        ),
        paymentMethod = m["paymentMethod"] as? String ?: "cash",
        accessNotes = (m["accessNotes"] as? List<*>)?.filterIsInstance<String>().orEmpty(),
        helperPresent = m["helperPresent"] as? Boolean ?: false,
        paymentStatus = m["paymentStatus"] as? String ?: "unpaid"
    )
}

/**
 * Places the order and joins the right queue.
 * - Verified PWD -> "priority_queue", ticket P-001…, and the 20% discount + VAT exemption
 *   on 1 meal + 1 drink per business day (tracked in pwd_discount_usage/{uid}_{day})
 * - Everyone else -> "normal_queue", ticket N-001…
 * Ticket numbers come from a transaction-safe counter that restarts every day,
 * so two phones ordering at the same second never get the same number.
 * Full order details go to user_orders/{orderId} (only this customer can read it) and
 * staff_order_history/{orderId} (only staff can read it). The queue document
 * <queue>/{orderId} holds just the ticket, status and time, so customers can see
 * how many are ahead of them without seeing anyone's name, PWD ID or notes.
 */
fun placeOrder(
    auth: FirebaseAuth,
    db: FirebaseFirestore,
    lines: List<CartLine>,
    tableNumber: String,
    paymentMethod: String,
    helperPresent: Boolean,
    accessNotes: List<String>,
    onQueued: (ActiveOrder) -> Unit,
    onError: (String) -> Unit
) {
    val uid = auth.currentUser?.uid ?: run {
        onError("Please log in again.")
        return
    }
    if (lines.isEmpty()) {
        onError("Your cart is empty.")
        return
    }

    db.collection("pwd_verification").document(uid).get()
        .addOnSuccessListener { vDoc ->
            db.collection("users").document(uid).get()
                .addOnSuccessListener { uDoc ->
                    val verified = effectivePwdStatus(vDoc) == "verified"
                    val firstName = uDoc.getString("firstName") ?: ""
                    val lastName = uDoc.getString("lastName") ?: ""
                    val customerName = "$firstName $lastName".trim().ifEmpty { "Guest" }
                    val pwdIdMasked = vDoc.getString("pwdIdMasked")
                        ?: maskPwdId(vDoc.getString("pwdIdNumber") ?: "")

                    val queueType = if (verified) "priority" else "normal"
                    val queueCollection = "${queueType}_queue"
                    val prefix = if (verified) "P" else "N"
                    val queueLabel = if (verified) "Priority Queue" else "Normal Queue"
                    val now = System.currentTimeMillis()
                    val orderId = "ord_${now}_${uid.take(6)}"
                    val dayKey = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(now))
                    val counterRef = db.collection("queue_counters").document("${queueType}_$dayKey")
                    val items = lines.map {
                        mapOf(
                            "itemId" to it.item.id,
                            "name" to it.item.name,
                            "quantity" to it.quantity,
                            "unitPrice" to it.item.price,
                            "requests" to it.requests,
                            "lineTotal" to it.lineTotal
                        )
                    }
                    val summary = lines.joinToString(", ") { it.summary }
                    val discountDay = businessDay(now)
                    val usageRef = db.collection("pwd_discount_usage").document("${uid}_$discountDay")

                    db.runTransaction { tx ->
                        // All reads first (Firestore transaction rule), then writes.
                        val counter = tx.get(counterRef)
                        val usage = if (verified) tx.get(usageRef) else null
                        val allowance = if (!verified) DiscountAllowance.NONE else DiscountAllowance(
                            mealAvailable = usage?.getString("mealOrderId") == null,
                            drinkAvailable = usage?.getString("drinkOrderId") == null
                        )
                        val price = computeTotals(lines, allowance)
                        val next = (counter.getLong("last") ?: 0L) + 1
                        val ticketNumber = "$prefix-${next.toString().padStart(3, '0')}"

                        val data: Map<String, Any> = mapOf(
                            // fields the original code already used (staff page keeps working)
                            "ticketNumber" to ticketNumber,
                            "orderId" to orderId,
                            "userId" to uid,
                            "customerName" to customerName,
                            "pwdIdMasked" to if (verified) pwdIdMasked else "",
                            "pwdVerified" to verified,
                            "partySize" to 1,
                            "orderSummary" to summary,
                            "totalAmount" to price.total,
                            "status" to "waiting",
                            "createdAt" to now,
                            // new fields
                            "queueType" to queueType,
                            "isPriority" to verified,
                            "queueCollection" to queueCollection,
                            "tableNumber" to tableNumber,
                            "items" to items,
                            "subtotal" to price.subtotal,
                            "vatExemptAmount" to price.vatRemoved,
                            "pwdDiscount" to price.pwdDiscount,
                            "discountApplied" to price.discountApplied,
                            "discountedItems" to price.discountedItems,
                            "discountMeal" to price.usedMeal,
                            "discountDrink" to price.usedDrink,
                            "discountDay" to discountDay,
                            "paymentMethod" to paymentMethod,
                            "paymentStatus" to "unpaid",
                            "helperPresent" to helperPresent,
                            "accessNotes" to accessNotes,
                            "updatedAt" to now
                        )

                        tx.set(counterRef, mapOf("last" to next, "queueType" to queueType, "day" to dayKey, "updatedAt" to now))
                        val queueEntry: Map<String, Any> = mapOf(
                            "orderId" to orderId,
                            "userId" to uid,
                            "ticketNumber" to ticketNumber,
                            "queueType" to queueType,
                            "isPriority" to verified,
                            "status" to "waiting",
                            "createdAt" to now,
                            "updatedAt" to now
                        )
                        tx.set(db.collection(queueCollection).document(orderId), queueEntry)
                        tx.set(db.collection("user_orders").document(orderId), data)
                        tx.set(db.collection("staff_order_history").document(orderId), data)
                        if (price.discountApplied) {
                            // Mark today's meal and/or drink discount as used.
                            val used = mutableMapOf<String, Any>("userId" to uid, "day" to discountDay, "updatedAt" to now)
                            if (price.usedMeal) used["mealOrderId"] = orderId
                            if (price.usedDrink) used["drinkOrderId"] = orderId
                            tx.set(usageRef, used, SetOptions.merge())
                        }
                        Pair(ticketNumber, price)
                    }.addOnSuccessListener { (ticketNumber, price) ->
                        onQueued(
                            ActiveOrder(
                                orderId = orderId,
                                ticketNumber = ticketNumber,
                                queueCollection = queueCollection,
                                queueLabel = queueLabel,
                                isPriority = verified,
                                tableNumber = tableNumber,
                                createdAt = now,
                                items = lines.map { it.summary },
                                price = price,
                                paymentMethod = paymentMethod,
                                accessNotes = accessNotes,
                                helperPresent = helperPresent
                            )
                        )
                    }.addOnFailureListener { e -> onError(friendlyError(e)) }
                }
                .addOnFailureListener { e -> onError(friendlyError(e)) }
        }
        .addOnFailureListener { e -> onError(friendlyError(e)) }
}

/**
 * Today's PWD discount allowance (1 meal + 1 drink per business day).
 * Staff give it back by clearing mealOrderId / drinkOrderId (cancelled order or no PWD ID shown).
 */
fun listenToDiscountAllowance(
    db: FirebaseFirestore,
    uid: String,
    day: String,
    onChange: (DiscountAllowance) -> Unit
): ListenerRegistration =
    db.collection("pwd_discount_usage").document("${uid}_$day").addSnapshotListener { snap, _ ->
        if (snap == null) return@addSnapshotListener
        onChange(
            DiscountAllowance(
                mealAvailable = snap.getString("mealOrderId") == null,
                drinkAvailable = snap.getString("drinkOrderId") == null
            )
        )
    }

/** On app start: find today's unfinished order so tracking continues after a restart. */
fun findActiveOrder(db: FirebaseFirestore, uid: String, onResult: (ActiveOrder?) -> Unit) {
    db.collection("user_orders").whereEqualTo("userId", uid).get()
        .addOnSuccessListener { snap ->
            val today = startOfToday()
            val latest = snap.documents
                .mapNotNull { d ->
                    val m = d.data ?: return@mapNotNull null
                    val order = activeOrderFromMap(m) ?: return@mapNotNull null
                    val stage = OrderStage.from(m["status"] as? String)
                    if (order.createdAt >= today && stage != OrderStage.COLLECTED && stage != OrderStage.CANCELLED) order else null
                }
                .maxByOrNull { it.createdAt }
            onResult(latest)
        }
        .addOnFailureListener { onResult(null) }
}

/**
 * Live status of one order. Listens to BOTH the queue document and
 * user_orders, and uses whichever is further along. This way it works
 * whether the staff page updates the queue doc or the history doc.
 */
fun listenToOrder(
    db: FirebaseFirestore,
    order: ActiveOrder,
    onStage: (OrderStage) -> Unit,
    onDetails: (paymentStatus: String, price: PriceBreakdown) -> Unit = { _, _ -> }
): List<ListenerRegistration> {
    var queueStage: OrderStage? = null
    var historyStage: OrderStage? = null

    fun emit() {
        val best = listOfNotNull(queueStage, historyStage).maxByOrNull { it.ordinal } ?: return
        onStage(best)
    }

    val queueReg = db.collection(order.queueCollection).document(order.orderId)
        .addSnapshotListener { snap, _ ->
            if (snap == null || !snap.exists()) return@addSnapshotListener
            val raw = snap.getString("status")
            val stage = OrderStage.from(raw)
            queueStage = stage
            // keep the customer's history in step with the queue
            val hist = historyStage
            if (raw != null && hist != null && stage.ordinal > hist.ordinal) {
                db.collection("user_orders").document(order.orderId)
                    .update("status", raw, "updatedAt", System.currentTimeMillis())
            }
            emit()
        }
    val historyReg = db.collection("user_orders").document(order.orderId)
        .addSnapshotListener { snap, _ ->
            if (snap == null || !snap.exists()) return@addSnapshotListener
            historyStage = OrderStage.from(snap.getString("status"))
            // Staff may mark the order paid, or remove the discount if no PWD ID was shown.
            snap.data?.let { m -> activeOrderFromMap(m)?.let { o -> onDetails(o.paymentStatus, o.price) } }
            emit()
        }
    return listOf(queueReg, historyReg)
}

/** How many of today's orders in the same queue are ahead and not ready yet. */
fun listenToQueuePosition(db: FirebaseFirestore, order: ActiveOrder, onAhead: (Int) -> Unit): ListenerRegistration =
    db.collection(order.queueCollection)
        .whereGreaterThanOrEqualTo("createdAt", startOfToday())
        .addSnapshotListener { snap, _ ->
            if (snap == null) return@addSnapshotListener
            val ahead = snap.documents.count { d ->
                val created = d.getLong("createdAt") ?: 0L
                val stage = OrderStage.from(d.getString("status"))
                created < order.createdAt && (stage == OrderStage.RECEIVED || stage == OrderStage.PREPARING)
            }
            onAhead(ahead)
        }

/* ------------------------- Assistance requests ------------------------- */

/** "Call staff" button. Staff page should list "assistance_requests" where status == "open". */
fun sendAssistanceRequest(
    auth: FirebaseAuth,
    db: FirebaseFirestore,
    reason: String,
    tableNumber: String,
    customerName: String,
    accessNotes: List<String>,
    helperPresent: Boolean,
    orderId: String?,
    onDone: () -> Unit,
    onError: (String) -> Unit
) {
    val uid = auth.currentUser?.uid ?: run {
        onError("Please log in again.")
        return
    }
    val now = System.currentTimeMillis()
    val request = hashMapOf(
        "userId" to uid,
        "customerName" to customerName,
        "orderId" to (orderId ?: ""),
        "tableNumber" to tableNumber,
        "requestType" to reason,
        "message" to reason,
        "accessNotes" to accessNotes,
        "helperPresent" to helperPresent,
        "status" to "open",
        "createdAt" to now,
        "resolvedAt" to 0L
    )
    db.collection("assistance_requests").add(request)
        .addOnSuccessListener { onDone() }
        .addOnFailureListener { e -> onError(friendlyError(e)) }
}
