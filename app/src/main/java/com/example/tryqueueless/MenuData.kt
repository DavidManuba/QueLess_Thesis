package com.example.tryqueueless

import com.google.firebase.firestore.DocumentSnapshot
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToLong

/** Change these two lines to rename the app or the pilot cafe everywhere. */
const val APP_NAME = "QueueLess"
const val CAFE_NAME = "22 Conchu Cafe"
const val CAFE_LOCATION = "Imus, Cavite"

/**
 * A menu item. The admin menu builder should save documents in the
 * Firestore collection "menu_items" with these same field names.
 * If that collection is empty (or offline), SAMPLE_MENU is shown.
 */
data class MenuItem(
    val id: String,
    val name: String,
    val category: String,
    val price: Double,
    val badge: String = "",
    val description: String = "",
    val emoji: String = "🍽️",
    val allergens: List<String> = emptyList(),
    val requestOptions: List<String> = emptyList(),
    val available: Boolean = true,
    val sortOrder: Int = 0,
    /** "meal", "drink" or "other" (sides, desserts). Blank = guessed from the category. */
    val kind: String = ""
) {
    /** Preset request cards: item-specific ones + ones that help many PWD customers. */
    val allRequestOptions: List<String> get() = (requestOptions + UNIVERSAL_REQUESTS).distinct()

    /** Which daily PWD discount this item can use: MEAL, DRINK, or NONE. */
    val discountKind: DiscountKind
        get() = when (kind.lowercase()) {
            "meal" -> DiscountKind.MEAL
            "drink" -> DiscountKind.DRINK
            "other" -> DiscountKind.NONE
            else -> when {
                DRINK_WORDS.containsMatchIn(category) -> DiscountKind.DRINK
                OTHER_WORDS.containsMatchIn(category) -> DiscountKind.NONE
                else -> DiscountKind.MEAL
            }
        }
}

enum class DiscountKind { MEAL, DRINK, NONE }

private val DRINK_WORDS = Regex("drink|beverage|coffee|tea|juice|shake|soda|smoothie", RegexOption.IGNORE_CASE)
private val OTHER_WORDS = Regex("side|dessert|snack|add-?on|extra", RegexOption.IGNORE_CASE)

/** One row in the cart. Same item with different requests = different rows. */
data class CartLine(val item: MenuItem, val quantity: Int, val requests: List<String> = emptyList()) {
    val key: String get() = item.id + "|" + requests.sorted().joinToString(",")
    val lineTotal: Double get() = item.price * quantity
    val summary: String
        get() = "${quantity}x ${item.name}" + if (requests.isNotEmpty()) " (${requests.joinToString(", ")})" else ""
}

/** Requests that help many customers with disabilities. Tap, don't talk. */
val UNIVERSAL_REQUESTS = listOf(
    "Cut into small pieces",
    "Bring a straw",
    "Bring spoon and fork",
    "Put in a take-out box"
)

val CATEGORY_EMOJI = mapOf(
    "Rice Meals" to "🍛",
    "Pasta" to "🍝",
    "Sides" to "🍟",
    "Drinks" to "🥤",
    "Dessert" to "🍧"
)

// NOTE: allergen info below is SAMPLE data. The cafe must supply the real
// ingredients/allergens; the app only displays them (see thesis delimitations).
val SAMPLE_MENU = listOf(
    MenuItem(
        "m1", "Chicken Joy Meal", "Rice Meals", 145.0, "Best Seller",
        "Crispy fried chicken with steamed rice and gravy.", "🍗",
        allergens = listOf("Wheat", "Soy", "Egg"),
        requestOptions = listOf("Extra rice", "Gravy on the side", "No gravy"), sortOrder = 1
    ),
    MenuItem(
        "m2", "Sweet Spaghetti", "Pasta", 95.0, "Classic",
        "Filipino-style sweet tomato sauce with hotdog slices and cheese.", "🍝",
        allergens = listOf("Wheat", "Milk"),
        requestOptions = listOf("No hotdog", "Extra cheese", "No cheese"), sortOrder = 2
    ),
    MenuItem(
        "m3", "Cheesy Burger Steak", "Rice Meals", 120.0, "Savory",
        "Beef patty with mushroom gravy and melted cheese, served with rice.", "🍔",
        allergens = listOf("Milk", "Soy", "Wheat"),
        requestOptions = listOf("Extra rice", "No mushrooms", "Gravy on the side"), sortOrder = 3
    ),
    MenuItem(
        "m4", "Crispy Fries (Large)", "Sides", 75.0, "Snack",
        "Golden potato fries, lightly salted.", "🍟",
        requestOptions = listOf("No salt", "With ketchup", "With cheese dip"), sortOrder = 4
    ),
    MenuItem(
        "m5", "Iced Lemon Tea", "Drinks", 55.0, "Cold",
        "Freshly brewed black tea with lemon.", "🍋",
        requestOptions = listOf("No ice", "Less ice", "Less sugar", "No sugar"), sortOrder = 5
    ),
    MenuItem(
        "m6", "Halo-Halo Special", "Dessert", 110.0, "Sweet",
        "Shaved ice with sweet beans, fruits, leche flan and ube.", "🍧",
        allergens = listOf("Milk", "Egg"),
        requestOptions = listOf("Less ice", "No beans", "Extra leche flan"), sortOrder = 6
    )
)

fun menuItemFromDoc(doc: DocumentSnapshot): MenuItem? {
    val name = doc.getString("name") ?: return null
    val price = doc.getDouble("price") ?: return null
    val category = doc.getString("category") ?: "Other"
    fun strings(field: String) = (doc.get(field) as? List<*>)?.filterIsInstance<String>().orEmpty()
    return MenuItem(
        id = doc.id,
        name = name,
        category = category,
        price = price,
        badge = doc.getString("badge") ?: "",
        description = doc.getString("description") ?: "",
        emoji = doc.getString("emoji") ?: CATEGORY_EMOJI[category] ?: "🍽️",
        allergens = strings("allergens"),
        requestOptions = strings("requestOptions"),
        available = doc.getBoolean("available") ?: true,
        sortOrder = doc.getLong("sortOrder")?.toInt() ?: 0,
        kind = doc.getString("kind") ?: ""
    )
}

/* ------------------------------ Pricing ------------------------------ */

/*
 * Cafe rule for verified PWD accounts (per business day):
 *   • 20% discount + VAT exemption on ONE meal and ONE drink per day.
 *   • The meal and the drink are counted separately: a drink in the morning
 *     still leaves the meal discount for lunch.
 *   • The business day runs 9:00 AM → 9:00 AM (the cafe closes at 1:00 AM;
 *     the allowance resets when it opens at 9:00 AM).
 *   • Verified accounts always keep Priority Queueing, even after the discount is used.
 */
const val DISCOUNT_RESET_HOUR = 9
val CAFE_TIME_ZONE: TimeZone = TimeZone.getTimeZone("Asia/Manila")

/** "20261208" for any time from Dec 8, 9:00 AM until Dec 9, 8:59 AM (Philippine time). */
fun businessDay(nowMs: Long = System.currentTimeMillis()): String {
    val fmt = SimpleDateFormat("yyyyMMdd", Locale.US)
    fmt.timeZone = CAFE_TIME_ZONE
    return fmt.format(Date(nowMs - DISCOUNT_RESET_HOUR * 3_600_000L))
}

/** What the PWD has already used today. */
data class DiscountAllowance(val mealAvailable: Boolean, val drinkAvailable: Boolean) {
    val anyAvailable: Boolean get() = mealAvailable || drinkAvailable
    companion object {
        val NONE = DiscountAllowance(false, false)
        val FULL = DiscountAllowance(true, true)
    }
}

data class PriceBreakdown(
    val subtotal: Double,
    val vatRemoved: Double,
    val pwdDiscount: Double,
    val total: Double,
    val discountApplied: Boolean,
    /** Names of the items that got the discount, e.g. ["Chicken Joy Meal", "Iced Lemon Tea"]. */
    val discountedItems: List<String> = emptyList(),
    val usedMeal: Boolean = false,
    val usedDrink: Boolean = false
)

private fun round2(x: Double): Double = (x * 100).roundToLong() / 100.0

/**
 * RA 10754 benefit on the discounted items, for a VAT-registered cafe (prices include 12% VAT):
 *   1) remove VAT: price ÷ 1.12      2) 20% off the VAT-exclusive amount
 * Only one unit of the most expensive meal and one unit of the most expensive drink
 * get it, and only if today's allowance for that kind is still available.
 * Staff still check the physical PWD ID before the discount is honored.
 * If the cafe is NOT VAT-registered, set vatRegistered = false (20% off only).
 */
fun computeTotals(
    lines: List<CartLine>,
    allowance: DiscountAllowance,
    vatRegistered: Boolean = true
): PriceBreakdown {
    val sub = round2(lines.sumOf { it.lineTotal })
    val meal = if (allowance.mealAvailable) lines.filter { it.item.discountKind == DiscountKind.MEAL }.maxByOrNull { it.item.price }?.item else null
    val drink = if (allowance.drinkAvailable) lines.filter { it.item.discountKind == DiscountKind.DRINK }.maxByOrNull { it.item.price }?.item else null
    val base = (meal?.price ?: 0.0) + (drink?.price ?: 0.0)
    if (base <= 0.0) return PriceBreakdown(sub, 0.0, 0.0, sub, false)

    val vatExclusive = if (vatRegistered) round2(base / 1.12) else base
    val vat = round2(base - vatExclusive)
    val discount = round2(vatExclusive * 0.20)
    val total = round2(sub - vat - discount)
    return PriceBreakdown(
        subtotal = sub, vatRemoved = vat, pwdDiscount = discount, total = total, discountApplied = true,
        discountedItems = listOfNotNull(meal?.name, drink?.name),
        usedMeal = meal != null, usedDrink = drink != null
    )
}
