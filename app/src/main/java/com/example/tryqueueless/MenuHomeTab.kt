@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.example.tryqueueless

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.tryqueueless.ui.theme.LocalExtendedColors

@Composable
fun MenuHomeTab(
    menu: List<MenuItem>,
    cart: List<CartLine>,
    onAddToCart: (item: MenuItem, quantity: Int, requests: List<String>) -> Unit,
    onSpeak: (String) -> Unit,      // automatic speech (only when Read aloud is on)
    onReadAloud: (String) -> Unit,  // the user pressed a "Read aloud" button: always speak
    openFirst: MenuItem? = null,    // opened from Home ("Popular now")
    onOpenedFirst: () -> Unit = {}
) {
    val a11y = LocalA11y.current
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("All") }
    var openItem by remember { mutableStateOf<MenuItem?>(null) }

    LaunchedEffect(openFirst) {
        if (openFirst != null) {
            openItem = openFirst
            onSpeak(spokenItem(openFirst))
            onOpenedFirst()
        }
    }

    val categories = remember(menu) { listOf("All") + menu.map { it.category }.distinct() }
    val filtered = remember(menu, searchQuery, category) {
        menu.filter { item ->
            (category == "All" || item.category == category) &&
                    (searchQuery.isBlank() ||
                            item.name.contains(searchQuery, ignoreCase = true) ||
                            item.category.contains(searchQuery, ignoreCase = true))
        }
    }
    // One column when text is big or in picture mode, so nothing gets squeezed.
    val columns = if (a11y.textScale >= 1.4f || (a11y.pictureMode && a11y.bigButtons)) 1 else 2

    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search the menu") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Clear, contentDescription = "Clear search")
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                shape = MaterialTheme.shapes.extraLarge,
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = "Search the menu" }
            )
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(categories) { cat ->
                    val selected = cat == category
                    FilterChip(
                        selected = selected,
                        onClick = {
                            category = cat
                            onSpeak(if (cat == "All") "Showing all items" else "Showing $cat")
                        },
                        label = {
                            val emoji = if (cat == "All") "🍽️" else CATEGORY_EMOJI[cat] ?: "🍴"
                            Text(
                                if (a11y.pictureMode) "$emoji  $cat" else cat,
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.padding(vertical = 6.dp)
                            )
                        },
                        leadingIcon = if (selected) {
                            { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                        } else null,
                        modifier = Modifier.heightIn(min = a11y.minTouch)
                    )
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle(if (category == "All") "Menu" else category, modifier = Modifier.weight(1f))
                Text(
                    "${filtered.size} item${if (filtered.size == 1) "" else "s"}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (filtered.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                EmptyState(
                    "🔍", "Nothing found",
                    "No items match \"$searchQuery\". Try another word or pick \"All\".",
                    "Show all items"
                ) { searchQuery = ""; category = "All" }
            }
        }

        items(filtered, key = { it.id }) { item ->
            val inCart = cart.filter { it.item.id == item.id }.sumOf { it.quantity }
            MenuItemCard(item = item, inCart = inCart, onOpen = {
                openItem = item
                onSpeak(spokenItem(item))
            })
        }
    }

    openItem?.let { item ->
        ItemDetailSheet(
            item = item,
            onDismiss = { openItem = null },
            onAdd = { qty, requests ->
                onAddToCart(item, qty, requests)
                openItem = null
            },
            onReadAloud = onReadAloud
        )
    }
}

private fun spokenItem(item: MenuItem): String = buildString {
    append("${item.name}. ${pesoSpoken(item.price)}. ")
    if (item.description.isNotBlank()) append(item.description).append(" ")
    if (item.allergens.isNotEmpty()) append("Contains ${item.allergens.joinToString(", ")}.")
}

@Composable
private fun MenuItemCard(item: MenuItem, inCart: Int, onOpen: () -> Unit) {
    val a11y = LocalA11y.current
    val picture = a11y.pictureMode
    val spoken = buildString {
        append("${item.name}, ${peso(item.price)}")
        if (item.badge.isNotBlank()) append(", ${item.badge}")
        if (!item.available) append(", sold out")
        if (inCart > 0) append(", $inCart in your cart")
    }

    QCard(
        onClick = if (item.available) onOpen else null,
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = spoken
                if (item.available) onClick(label = "see details and add") { onOpen(); true }
            }
    ) {
        Column(
            Modifier.padding(if (picture) 18.dp else 14.dp),
            horizontalAlignment = if (picture) Alignment.CenterHorizontally else Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                if (!picture) Pictogram(item.emoji, 52.dp)
                Spacer(Modifier.weight(1f))
                if (inCart > 0) {
                    StatusPill(
                        "$inCart in cart",
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.onPrimary,
                        Icons.Filled.ShoppingCart
                    )
                } else if (item.badge.isNotBlank() && !picture) {
                    StatusPill(item.badge, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                }
            }
            if (picture) Pictogram(item.emoji, 104.dp)

            Text(
                item.name,
                style = if (picture) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                maxLines = if (picture) 3 else 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!picture && item.description.isNotBlank()) {
                Text(
                    item.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                if (item.available) peso(item.price) else "Sold out",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = if (item.available) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )
            if (item.available) {
                // Visual hint only. The whole card is the button.
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        Modifier.heightIn(min = a11y.minTouch).padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

/** Item details + tap-only request cards ("No ice", "Cut into small pieces"…) + quantity. */
@Composable
private fun ItemDetailSheet(
    item: MenuItem,
    onDismiss: () -> Unit,
    onAdd: (quantity: Int, requests: List<String>) -> Unit,
    onReadAloud: (String) -> Unit
) {
    val a11y = LocalA11y.current
    val ext = LocalExtendedColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var quantity by remember { mutableIntStateOf(1) }
    val chosen = remember { mutableStateListOf<String>() }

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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Pictogram(item.emoji, if (a11y.pictureMode) 112.dp else 80.dp)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(item.name, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
                    Text(peso(item.price), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                }
            }
            if (item.description.isNotBlank()) {
                Text(item.description, style = MaterialTheme.typography.bodyLarge)
            }

            OutlinedButton(
                onClick = { onReadAloud(spokenItem(item)) },
                modifier = Modifier.heightIn(min = a11y.minTouch)
            ) {
                Icon(Icons.Filled.VolumeUp, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Read aloud")
            }

            InfoBanner(
                title = "Ingredients & allergens",
                text = (if (item.allergens.isEmpty()) "The cafe has not listed any common allergens for this item."
                else "Contains: ${item.allergens.joinToString(", ")}.") +
                        " Information comes from the cafe. If you have a serious allergy, tap Help to ask the staff.",
                icon = Icons.Filled.Warning,
                container = ext.warningContainer,
                content = ext.onWarningContainer
            )

            SectionTitle("Special requests")
            Text(
                "Tap to choose. No need to speak to anyone.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item.allRequestOptions.forEach { option ->
                    val on = option in chosen
                    FilterChip(
                        selected = on,
                        onClick = { if (on) chosen.remove(option) else chosen.add(option) },
                        label = { Text(option, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 8.dp)) },
                        leadingIcon = if (on) {
                            { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                        } else null,
                        modifier = Modifier.heightIn(min = a11y.minTouch)
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                val stepper: @Composable () -> Unit = {
                    QuantityStepper(
                        quantity = quantity,
                        itemName = item.name,
                        onDecrease = { if (quantity > 1) quantity-- },
                        onIncrease = { if (quantity < 20) quantity++ },
                        minQuantity = 1
                    )
                }
                // Left-handed mode: the + / − buttons sit on the left.
                if (a11y.leftHanded) {
                    stepper()
                    Spacer(Modifier.width(16.dp))
                    Text("Quantity", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                } else {
                    Text("Quantity", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    stepper()
                }
            }

            BigButton(
                text = "Add to cart · ${peso(item.price * quantity)}",
                onClick = { onAdd(quantity, chosen.toList()) },
                icon = Icons.Filled.AddShoppingCart
            )
        }
    }
}
