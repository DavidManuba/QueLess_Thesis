package com.example.tryqueueless

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

/* Errors are shown ON the screen (not as Toasts that vanish),
 * and announced by TalkBack through a live region. */

@Composable
private fun FormMessage(text: String?, isError: Boolean = true) {
    if (text == null) return
    InfoBanner(
        text = text,
        icon = if (isError) Icons.Filled.ErrorOutline else Icons.Filled.CheckCircle,
        container = if (isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
        content = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
        live = true
    )
}

@Composable
private fun AuthColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
        content = content
    )
}

@Composable
private fun PasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    imeAction: ImeAction,
    onDone: () -> Unit = {},
    isError: Boolean = false,
    supporting: String? = null
) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = if (visible) "Hide password" else "Show password"
                )
            }
        },
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = imeAction),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        isError = isError,
        supportingText = supporting?.let { { Text(it) } },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
fun LoginScreen(
    onLoginSuccess: () -> Unit,
    onNavigateToRegister: () -> Unit,
    onOpenAccessibility: () -> Unit
) {
    val auth = remember { FirebaseAuth.getInstance() }
    val db = remember { FirebaseFirestore.getInstance() }
    val focus = LocalFocusManager.current

    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var showGuestDialog by remember { mutableStateOf(false) }

    fun login() {
        focus.clearFocus()
        error = null; info = null
        if (email.isBlank() || password.isBlank()) {
            error = "Please type your email and password."
            return
        }
        isLoading = true
        auth.signInWithEmailAndPassword(email.trim(), password)
            .addOnSuccessListener {
                isLoading = false
                onLoginSuccess()
            }
            .addOnFailureListener { e ->
                isLoading = false
                error = friendlyError(e)
            }
    }

    AuthColumn {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onOpenAccessibility, modifier = Modifier.heightIn(min = LocalA11y.current.minTouch)) {
                Icon(Icons.Filled.Accessibility, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Accessibility options")
            }
        }

        Pictogram("☕", 96.dp, MaterialTheme.colorScheme.primaryContainer)
        Text(
            APP_NAME,
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.semantics { heading() }
        )
        Text(
            "Order from your table. Skip the line.",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Text("$CAFE_NAME · $CAFE_LOCATION", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

        Spacer(Modifier.height(8.dp))

        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text("Email") },
            leadingIcon = { Icon(Icons.Filled.Email, contentDescription = null) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        PasswordField(password, { password = it }, "Password", ImeAction.Done, onDone = { login() })

        FormMessage(error)
        FormMessage(info, isError = false)

        BigButton(
            text = if (isLoading) "Logging in…" else "Log in",
            onClick = { login() },
            loading = isLoading,
            icon = Icons.Filled.Login
        )
        TextButton(
            onClick = {
                error = null; info = null
                if (email.isBlank()) {
                    error = "Type your email above first, then tap \"Forgot password?\" again."
                } else {
                    auth.sendPasswordResetEmail(email.trim())
                        .addOnSuccessListener { info = "We sent a password reset link to ${email.trim()}." }
                        .addOnFailureListener { e -> error = friendlyError(e) }
                }
            },
            modifier = Modifier.heightIn(min = LocalA11y.current.minTouch)
        ) { Text("Forgot password?") }

        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(Modifier.weight(1f))
            Text("  or  ", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            HorizontalDivider(Modifier.weight(1f))
        }

        BigButton(
            text = "Order as guest",
            onClick = { showGuestDialog = true },
            tone = ButtonTone.SECONDARY,
            icon = Icons.Filled.PersonOutline
        )
        Text(
            "Guests are served in the normal queue.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        QCard(modifier = Modifier.fillMaxWidth(), onClick = onNavigateToRegister) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Accessible, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("New here? Create an account", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Persons with disability: register your PWD ID to get priority queueing and your 20% discount.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(Icons.Filled.ChevronRight, contentDescription = null)
            }
        }
    }

    if (showGuestDialog) {
        GuestDialog(
            onDismiss = { showGuestDialog = false },
            onStart = { name, table, setLoading, setError ->
                setLoading(true)
                signInAsGuest(auth, db, name, table,
                    onSuccess = { setLoading(false); showGuestDialog = false; onLoginSuccess() },
                    onError = { msg -> setLoading(false); setError(msg) }
                )
            }
        )
    }
}

@Composable
private fun GuestDialog(
    onDismiss: () -> Unit,
    onStart: (name: String, table: String, setLoading: (Boolean) -> Unit, setError: (String) -> Unit) -> Unit
) {
    val a11y = LocalA11y.current
    var name by remember { mutableStateOf("") }
    var table by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showErrors by remember { mutableStateOf(false) }

    fun start() {
        showErrors = true
        error = when {
            name.isBlank() -> "Please type your name."
            table.isBlank() -> "Please type your table number."
            else -> null
        }
        if (error == null) onStart(name, table, { loading = it }, { error = it })
    }

    AlertDialog(
        onDismissRequest = { if (!loading) onDismiss() },
        icon = { Icon(Icons.Filled.PersonOutline, contentDescription = null) },
        title = { Text("Order as guest") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "No account needed. Guest orders go to the Normal Queue.",
                    style = MaterialTheme.typography.bodyLarge
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(30); error = null },
                    label = { Text("Your first name *") },
                    supportingText = { Text("The staff will use this to find you.") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
                    singleLine = true,
                    isError = showErrors && name.isBlank(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = table,
                    onValueChange = { v -> table = v.filter { it.isLetterOrDigit() }.take(4); error = null },
                    label = { Text("Table number *") },
                    leadingIcon = { Icon(Icons.Filled.EventSeat, contentDescription = null) },
                    supportingText = { Text("It's on the sign on your table.") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { start() }),
                    singleLine = true,
                    isError = showErrors && table.isBlank(),
                    modifier = Modifier.fillMaxWidth()
                )
                FormMessage(error)
            }
        },
        confirmButton = {
            Button(
                onClick = { start() },
                enabled = !loading,
                modifier = Modifier.heightIn(min = a11y.minTouch)
            ) {
                if (loading) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = LocalContentColor.current)
                    Spacer(Modifier.width(8.dp))
                }
                Text(if (loading) "Starting…" else "Start ordering")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !loading, modifier = Modifier.heightIn(min = a11y.minTouch)) { Text("Cancel") }
        }
    )
}

@Composable
fun RegisterScreen(
    onRegisterSuccess: () -> Unit,
    onNavigateToLogin: () -> Unit
) {
    val auth = remember { FirebaseAuth.getInstance() }
    val db = remember { FirebaseFirestore.getInstance() }
    val focus = LocalFocusManager.current

    var firstName by remember { mutableStateOf("") }
    var middleName by remember { mutableStateOf("") }
    var lastName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var isPwd by remember { mutableStateOf(false) }
    var pwdIdNumber by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showFieldErrors by remember { mutableStateOf(false) }

    val nameKeyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next)

    fun submit() {
        focus.clearFocus()
        showFieldErrors = true
        error = null
        when {
            firstName.isBlank() || lastName.isBlank() -> error = "Please type your first and last name."
            !email.contains("@") -> error = "Please type a valid email address."
            password.length < 6 -> error = "Your password needs at least 6 characters."
            isPwd && pwdIdNumber.isBlank() -> error = "Please type your PWD ID number."
            else -> {
                isLoading = true
                registerQueueLessUser(
                    auth, db, firstName, middleName, lastName, email, password, isPwd, pwdIdNumber,
                    onSuccess = { isLoading = false; onRegisterSuccess() },
                    onError = { msg -> isLoading = false; error = msg }
                )
            }
        }
    }

    AuthColumn {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onNavigateToLogin, modifier = Modifier.size(LocalA11y.current.minTouch)) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Back to log in")
            }
            Spacer(Modifier.width(8.dp))
            SectionTitle("Create your account", large = true)
        }
        Text(
            "Fields marked * are required.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = firstName, onValueChange = { firstName = it },
            label = { Text("First name *") }, singleLine = true, keyboardOptions = nameKeyboard,
            isError = showFieldErrors && firstName.isBlank(),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = middleName, onValueChange = { middleName = it },
            label = { Text("Middle name") },
            supportingText = { Text("Helps match the name on your PWD ID") },
            singleLine = true, keyboardOptions = nameKeyboard,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = lastName, onValueChange = { lastName = it },
            label = { Text("Last name *") }, singleLine = true, keyboardOptions = nameKeyboard,
            isError = showFieldErrors && lastName.isBlank(),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = email, onValueChange = { email = it },
            label = { Text("Email *") },
            leadingIcon = { Icon(Icons.Filled.Email, contentDescription = null) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
            isError = showFieldErrors && !email.contains("@"),
            singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        PasswordField(
            password, { password = it }, "Password *",
            imeAction = if (isPwd) ImeAction.Next else ImeAction.Done,
            onDone = { submit() },
            isError = showFieldErrors && password.length < 6,
            supporting = "At least 6 characters"
        )

        QCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(vertical = 4.dp)) {
                SettingSwitchRow(
                    title = "I am a Person with Disability (PWD)",
                    description = "Get priority queueing and the 20% PWD discount once your ID is verified.",
                    checked = isPwd,
                    onCheckedChange = { isPwd = it },
                    icon = Icons.Filled.Accessible
                )
                if (isPwd) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = pwdIdNumber, onValueChange = { pwdIdNumber = it },
                            label = { Text("PWD ID number *") },
                            placeholder = { Text("e.g. 12-3456-789-0000") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { submit() }),
                            isError = showFieldErrors && pwdIdNumber.isBlank(),
                            singleLine = true, modifier = Modifier.fillMaxWidth()
                        )
                        Text("How it works", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "1. Create your account.\n" +
                                    "2. Your PWD ID is checked automatically with the DOH PWD list (about a minute).\n" +
                                    "3. Once verified, your orders go to the Priority Queue with the 20% discount and VAT exemption.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }

        FormMessage(error)

        BigButton(
            text = if (isLoading) "Creating account…" else "Create account",
            onClick = { submit() },
            loading = isLoading,
            icon = Icons.Filled.PersonAdd
        )
        TextButton(onClick = onNavigateToLogin, modifier = Modifier.heightIn(min = LocalA11y.current.minTouch)) {
            Text("Already have an account? Log in")
        }
    }
}
