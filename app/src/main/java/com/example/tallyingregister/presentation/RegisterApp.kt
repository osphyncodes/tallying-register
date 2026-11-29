package com.example.tallyingregister.presentation

import android.content.Intent
import android.net.Uri
import androidx.biometric.BiometricManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.tallyingregister.presentation.screens.BackupScreen
import com.example.tallyingregister.presentation.screens.HistoryScreen
import com.example.tallyingregister.presentation.screens.PinLockScreen
import com.example.tallyingregister.presentation.screens.ProjectsScreen
import com.example.tallyingregister.presentation.screens.SectionsScreen
import com.example.tallyingregister.presentation.screens.SettingsScreen
import com.example.tallyingregister.presentation.screens.SummaryScreen
import com.example.tallyingregister.presentation.screens.TallyScreen
import com.example.tallyingregister.presentation.screens.TemplatesScreen
import com.example.tallyingregister.data.security.PinRecoveryQuestion
import com.example.tallyingregister.R
import kotlinx.coroutines.launch

@Composable
fun RegisterApp(
    viewModel: RegisterViewModel,
    isUnlocked: Boolean,
    onUnlocked: () -> Unit,
    onRequestBiometric: () -> Unit,
    onEraseLocalData: () -> Unit
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val preferences by viewModel.preferences.collectAsState()
    val preferencesLoaded by viewModel.preferencesLoaded.collectAsState()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var showWelcome by remember { mutableStateOf(false) }
    var verifyingPin by remember { mutableStateOf(false) }
    var recoveryCodeToShow by remember { mutableStateOf<String?>(null) }
    var recoveryQuestions by remember { mutableStateOf<List<PinRecoveryQuestion>>(emptyList()) }
    val biometricAvailable = BiometricManager.from(context).canAuthenticate(
        BiometricManager.Authenticators.BIOMETRIC_STRONG
    ) == BiometricManager.BIOMETRIC_SUCCESS

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(it) }
    }
    LaunchedEffect(preferencesLoaded) {
        if (preferencesLoaded) {
            showWelcome = true
            recoveryQuestions = viewModel.pinRecoveryQuestions()
        }
    }

    val topLevelRoutes = setOf("projects", "templates", "settings")
    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (preferencesLoaded &&
                currentRoute in topLevelRoutes &&
                !(preferences.pinLockEnabled && !isUnlocked)
            ) {
                NavigationBar {
                    NavigationBarItem(
                        selected = currentRoute == "projects",
                        onClick = { navigateTopLevel(navController, "projects") },
                        icon = { Icon(Icons.Default.Assessment, contentDescription = null) },
                        label = { Text("Projects") }
                    )
                    NavigationBarItem(
                        selected = currentRoute == "templates",
                        onClick = { navigateTopLevel(navController, "templates") },
                        icon = { Icon(Icons.Default.ViewList, contentDescription = null) },
                        label = { Text("Templates") }
                    )
                    NavigationBarItem(
                        selected = currentRoute == "settings",
                        onClick = { navigateTopLevel(navController, "settings") },
                        icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                        label = { Text("Settings") }
                    )
                }
            }
        }
    ) { padding ->
        when {
            !preferencesLoaded -> Box(
                Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
            preferences.pinLockEnabled && !isUnlocked -> PinLockScreen(
                biometricAvailable = biometricAvailable,
                biometricEnabled = preferences.biometricEnabled,
                isUnlocking = verifyingPin,
                recoveryQuestions = recoveryQuestions,
                onSubmitPin = { pin ->
                    verifyingPin = true
                    viewModel.verifyPin(pin) { valid ->
                        verifyingPin = false
                        if (valid) onUnlocked()
                        else viewModel.reportMessage("PIN is incorrect.")
                    }
                },
                onBiometric = onRequestBiometric,
                onRecoverWithQuestions = { answers, pin, confirmation ->
                    viewModel.recoverPinWithQuestions(answers, pin, confirmation) { code ->
                        recoveryCodeToShow = code
                        onUnlocked()
                    }
                },
                onRecoverWithCode = { code, pin, confirmation ->
                    viewModel.recoverPinWithCode(code, pin, confirmation) { newCode ->
                        recoveryCodeToShow = newCode
                        onUnlocked()
                    }
                },
                onEraseLocalData = onEraseLocalData
            )
            else -> NavHost(
                navController = navController,
                startDestination = "projects",
                modifier = Modifier.padding(padding)
            ) {
                composable("projects") {
                    ProjectsScreen(
                        viewModel = viewModel,
                        onOpenProject = { projectId ->
                            viewModel.openProject(projectId) { periodId ->
                                navController.navigate("sections/$projectId/$periodId")
                            }
                        },
                        onOpenPeriod = { projectId, periodId ->
                            navController.navigate("sections/$projectId/$periodId")
                        },
                        onOpenTemplates = { navigateTopLevel(navController, "templates") },
                        onOpenSettings = { navigateTopLevel(navController, "settings") }
                    )
                }
                composable("settings") {
                    SettingsScreen(
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onBackup = { navController.navigate("backup") },
                        onUnlocked = onUnlocked,
                        onRecoveryCode = {
                            recoveryCodeToShow = it
                            scope.launch {
                                recoveryQuestions = viewModel.pinRecoveryQuestions()
                            }
                        }
                    )
                }
                composable("backup") {
                    BackupScreen(viewModel) { navController.popBackStack() }
                }
                composable("templates") {
                    TemplatesScreen(
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onProjectCreated = { projectId ->
                            viewModel.openProject(projectId) { periodId ->
                                navController.navigate("sections/$projectId/$periodId") {
                                    popUpTo("projects") { inclusive = false }
                                }
                            }
                        }
                    )
                }
                composable(
                    route = "sections/{projectId}/{periodId}",
                    arguments = listOf(
                        navArgument("projectId") { type = NavType.LongType },
                        navArgument("periodId") { type = NavType.LongType }
                    )
                ) { entry ->
                    val projectId = entry.arguments?.getLong("projectId") ?: return@composable
                    val periodId = entry.arguments?.getLong("periodId") ?: return@composable
                    SectionsScreen(
                        viewModel = viewModel,
                        projectId = projectId,
                        periodId = periodId,
                        onPeriodSelected = { selectedPeriod ->
                            navController.navigate("sections/$projectId/$selectedPeriod") {
                                popUpTo("projects") { inclusive = false }
                            }
                        },
                        onOpenSection = { sectionId ->
                            navController.navigate("tally/$projectId/$periodId/$sectionId")
                        },
                        onShowSummary = { navController.navigate("summary/$periodId") },
                        onShowHistory = { navController.navigate("history/$periodId") },
                        onBack = { navController.popBackStack() }
                    )
                }
                composable(
                    route = "tally/{projectId}/{periodId}/{sectionId}",
                    arguments = listOf(
                        navArgument("projectId") { type = NavType.LongType },
                        navArgument("periodId") { type = NavType.LongType },
                        navArgument("sectionId") { type = NavType.LongType }
                    )
                ) { entry ->
                    val projectId = entry.arguments?.getLong("projectId") ?: return@composable
                    val periodId = entry.arguments?.getLong("periodId") ?: return@composable
                    val sectionId = entry.arguments?.getLong("sectionId") ?: return@composable
                    TallyScreen(
                        viewModel = viewModel,
                        projectId = projectId,
                        periodId = periodId,
                        sectionId = sectionId,
                        onBack = { navController.popBackStack() },
                        onSectionSelected = { selectedSection ->
                            navController.navigate("tally/$projectId/$periodId/$selectedSection") {
                                popUpTo("sections/$projectId/$periodId") { inclusive = false }
                                launchSingleTop = true
                            }
                        },
                        onSummary = { navController.navigate("summary/$periodId") },
                        onHistory = { navController.navigate("history/$periodId") }
                    )
                }
                composable(
                    route = "summary/{periodId}",
                    arguments = listOf(navArgument("periodId") { type = NavType.LongType })
                ) { entry ->
                    val periodId = entry.arguments?.getLong("periodId") ?: return@composable
                    SummaryScreen(viewModel, periodId) { navController.popBackStack() }
                }
                composable(
                    route = "history/{periodId}",
                    arguments = listOf(navArgument("periodId") { type = NavType.LongType })
                ) { entry ->
                    val periodId = entry.arguments?.getLong("periodId") ?: return@composable
                    HistoryScreen(viewModel, periodId) { navController.popBackStack() }
                }
            }
        }
            if (preferencesLoaded && showWelcome) {
                AlertDialog(
                    onDismissRequest = { showWelcome = false },
                    title = { Text("Welcome to Tally Register") },
                    text = {
                        Column {
                            androidx.compose.foundation.Image(
                                painter = painterResource(R.drawable.ic_tally_register_logo),
                                contentDescription = "Tally Register logo",
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .size(88.dp)
                                    .padding(bottom = 12.dp),
                                contentScale = ContentScale.Fit
                            )
                            Text(
                                "Developer: Josephy Ng’omba\n" +
                                    "Osphyncodes Digital Solutions\n" +
                                    "Statistical clerk at Malombe Health Centre\n" +
                                    "PO Box 42, Mangochi\n" +
                                    "+265 888 078 808\n" +
                                    "ngombajosephy@gmail.com"
                            )
                            TextButton(onClick = {
                                try {
                                    context.startActivity(
                                        Intent(
                                            Intent.ACTION_VIEW,
                                            Uri.parse(YOUTUBE_TUTORIAL_EXAMPLE_URL)
                                        )
                                    )
                                } catch (exception: Exception) {
                                    viewModel.reportMessage(
                                        exception.message ?: "Could not open the YouTube tutorial link."
                                    )
                                }
                            }) {
                                Text("Watch tutorial (example YouTube link)")
                            }
                            Text(
                                "Tutorial link is a placeholder and can be replaced with the recorded video.",
                                style = androidx.compose.material3.MaterialTheme.typography.bodySmall
                            )
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { showWelcome = false }) { Text("Continue") }
                    }
                )
            }
            recoveryCodeToShow?.let { code ->
                AlertDialog(
                    onDismissRequest = { recoveryCodeToShow = null },
                    title = { Text("Save your one-time recovery code") },
                    text = {
                        Column {
                            Text("This code is shown only once. Keep it somewhere private and separate from your phone.")
                            Text(code, style = androidx.compose.material3.MaterialTheme.typography.headlineSmall)
                            Text("Using this code resets your PIN and creates a replacement code.")
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            clipboard.setText(AnnotatedString(code))
                            recoveryCodeToShow = null
                        }) { Text("Copy code and close") }
                    },
                    dismissButton = {
                        TextButton(onClick = { recoveryCodeToShow = null }) { Text("Close") }
                    }
                )
            }
    }
}

private fun navigateTopLevel(navController: NavHostController, route: String) {
    navController.navigate(route) {
        popUpTo(navController.graph.startDestinationId) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private const val YOUTUBE_TUTORIAL_EXAMPLE_URL = "https://www.youtube.com/watch?v=aqz-KE-bpKQ"
