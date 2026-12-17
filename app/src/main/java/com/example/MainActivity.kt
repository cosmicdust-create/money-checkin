package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.AuthScreen
import com.example.auth.signOut
import com.example.data.BudgetRepository
import com.example.data.PreferencesRepository
import com.example.model.AppPreferences
import com.example.model.UiThemeMode
import com.example.notifications.ReminderNotificationHelper
import com.example.notifications.SpendingReminderScheduler
import com.example.ui.MoneyCheckInApp
import com.example.ui.theme.MoneyCheckInTheme
import com.example.viewmodel.MainViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val openAddSpendingFromIntent = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        checkIntent(intent)
        setContent {
            AppRoot(
                openAddSpendingSignal = openAddSpendingFromIntent.value,
                onConsumedOpenAddSpending = { openAddSpendingFromIntent.value = false }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        checkIntent(intent)
    }

    private fun checkIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(ReminderNotificationHelper.EXTRA_OPEN_ADD_SPENDING, false) == true) {
            openAddSpendingFromIntent.value = true
            intent.removeExtra(ReminderNotificationHelper.EXTRA_OPEN_ADD_SPENDING)
        }
    }
}

@Composable
private fun AppRoot(
    openAddSpendingSignal: Boolean,
    onConsumedOpenAddSpending: () -> Unit
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val prefsRepository = remember(appContext) { PreferencesRepository(appContext) }
    val prefs by prefsRepository.preferencesFlow.collectAsStateWithLifecycle(initialValue = AppPreferences())
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    LaunchedEffect(prefs.reminder) {
        if (prefs.reminder.enabled) {
            SpendingReminderScheduler.schedule(appContext, prefs.reminder)
        }
    }

    val darkTheme = when (prefs.themeMode) {
        UiThemeMode.LIGHT -> false
        UiThemeMode.DARK -> true
        UiThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    MoneyCheckInTheme(darkTheme = darkTheme) {
        if (currentUser == null) {
            AuthScreen(
                language = prefs.language,
                onLanguageChange = { newLang ->
                    scope.launch { prefsRepository.setLanguage(newLang) }
                },
                onAuthSuccess = {
                    currentUser = Firebase.auth.currentUser
                }
            )
        } else {
            val uid = currentUser!!.uid
            key(uid) {
                val repository = remember(appContext) {
                    val db = FirebaseFirestore.getInstance(
                        appContext.getString(R.string.firestore_database_id)
                    )
                    BudgetRepository(db = db, auth = Firebase.auth)
                }
                val viewModel: MainViewModel = viewModel(
                    key = uid,
                    factory = viewModelFactory {
                        initializer {
                            MainViewModel(
                                repository = repository,
                                prefsRepository = prefsRepository,
                                currentUserId = uid,
                                appContext = appContext
                            )
                        }
                    }
                )
                LaunchedEffect(openAddSpendingSignal) {
                    if (openAddSpendingSignal) {
                        viewModel.requestOpenAddSpendingFromNotification()
                        onConsumedOpenAddSpending()
                    }
                }
                MoneyCheckInApp(
                    viewModel = viewModel,
                    onSignOut = {
                        signOut(
                            credentialManager = credentialManager,
                            scope = scope
                        )
                    }
                )
            }
        }
    }
}
