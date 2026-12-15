package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.MovieFilter
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.core.configureAppCheck
import com.example.model.StudioTool
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOut
import com.example.ui.components.LiveMicIndicatorBanner
import com.example.ui.screens.AdvancedToolStudioScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ProfessionalEditorScreen
import com.example.ui.screens.ProjectsHubScreen
import com.example.ui.screens.VideoWorkflowScreen
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricPurple
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoxoraMotionTheme
import com.example.ui.viewmodel.StudioViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

const val ROUTE_DASHBOARD = "dashboard"
const val ROUTE_WORKFLOW = "workflow"
const val ROUTE_EDITOR = "editor"
const val ROUTE_PROJECTS = "projects"
const val ROUTE_TOOL = "tool/{toolId}"

internal fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureAppCheck(this, intent)

        setContent {
            VoxoraMotionTheme {
                AppNavigation()
            }
        }
    }
}

@Composable
fun AppNavigation(auth: FirebaseAuth = Firebase.auth) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            VoxoraStudioShell(
                currentUserId = user.uid,
                displayName = user.displayName ?: user.email?.substringBefore("@") ?: "NVN Creator"
            )
        }
    }
}

@Composable
private fun VoxoraStudioShell(
    currentUserId: String,
    displayName: String
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: StudioViewModel = viewModel(
        key = currentUserId,
        factory = StudioViewModel.provideFactory(context, currentUserId, displayName)
    )

    // Privacy Guarantee: Stop all microphone / hands-free listening immediately when app goes to background.
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                viewModel.onAppPaused()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()
    val assistant by viewModel.assistant.collectAsStateWithLifecycle()
    val pendingConfirmation by viewModel.pendingConfirmation.collectAsStateWithLifecycle()
    val isListening by viewModel.voiceEngine.isListening.collectAsStateWithLifecycle()
    val handsFreeActive by viewModel.voiceEngine.handsFreeActive.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(bannerMessage) {
        val msg = bannerMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    // Explicit Hands-Free Consent Dialog
    if (assistant.showHandsFreeConsentDialog) {
        AlertDialog(
            onDismissRequest = { viewModel.declineHandsFreeConsent() },
            title = { Text("Enable Hands-Free Voice Mode?") },
            text = {
                Text(
                    "When Hands-Free is ON, NVN AI automatically listens for your next Hindi or English command after finishing a reply. A live microphone indicator remains visible and listening stops immediately if you minimize or leave the app."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.acceptHandsFreeConsent(
                            onNavigateToTool = { tool -> navController.navigate("tool/${tool.id}") },
                            onNavigateToWorkflow = { navController.navigate(ROUTE_WORKFLOW) }
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricPurple)
                ) {
                    Text("I Consent & Enable")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.declineHandsFreeConsent() }) {
                    Text("Use Push-to-Talk")
                }
            }
        )
    }

    // Voice Privacy Controls Dialog
    if (assistant.showPrivacySheet) {
        val micGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        AlertDialog(
            onDismissRequest = { viewModel.closePrivacySheet() },
            title = { Text("Voice Privacy & Mic Controls") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (micGranted) "Microphone Permission: Granted (Foreground Only)" else "Microphone Permission: Not Granted",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (micGranted) EmeraldReady else CyberCyan
                    )
                    Text(
                        text = "• No background recording: mic and hands-free loops automatically terminate on ON_PAUSE.\n• Visible MIC LIVE banner whenever audio capture is active.\n• Spoken commands are sent only to Firebase AI Logic when you speak.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    OutlinedButton(
                        onClick = {
                            viewModel.closePrivacySheet()
                            viewModel.requestClearVoiceHistory()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Delete Stored Voice History")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.closePrivacySheet() },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricPurple)
                ) {
                    Text("Done")
                }
            }
        )
    }

    // Destructive / Overwrite Confirmation Dialog
    pendingConfirmation?.let { req ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissConfirmation() },
            title = { Text(req.title) },
            text = { Text(req.message) },
            confirmButton = {
                Button(
                    onClick = { viewModel.confirmAction() },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(req.confirmLabel)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissConfirmation() }) {
                    Text("Cancel")
                }
            }
        )
    }

    Scaffold(
        containerColor = ObsidianBlack,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            LiveMicIndicatorBanner(
                isListening = isListening,
                handsFreeActive = handsFreeActive,
                onStopMic = { viewModel.stopVoiceListening() }
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = ObsidianSurface,
                contentColor = Color.White
            ) {
                NavigationBarItem(
                    selected = currentRoute == ROUTE_DASHBOARD,
                    onClick = {
                        navController.navigate(ROUTE_DASHBOARD) {
                            launchSingleTop = true
                            popUpTo(ROUTE_DASHBOARD)
                        }
                    },
                    icon = { Icon(Icons.Rounded.Dashboard, contentDescription = "Studio") },
                    label = { Text("Studio") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Color.White,
                        selectedTextColor = NeonViolet,
                        indicatorColor = ElectricPurple.copy(alpha = 0.35f),
                        unselectedIconColor = TextSecondary,
                        unselectedTextColor = TextSecondary
                    )
                )
                NavigationBarItem(
                    selected = currentRoute == ROUTE_WORKFLOW,
                    onClick = {
                        navController.navigate(ROUTE_WORKFLOW) {
                            launchSingleTop = true
                        }
                    },
                    icon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = "AI Video") },
                    label = { Text("AI Video") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Color.White,
                        selectedTextColor = NeonViolet,
                        indicatorColor = ElectricPurple.copy(alpha = 0.35f),
                        unselectedIconColor = TextSecondary,
                        unselectedTextColor = TextSecondary
                    )
                )
                NavigationBarItem(
                    selected = currentRoute == ROUTE_EDITOR,
                    onClick = {
                        navController.navigate(ROUTE_EDITOR) {
                            launchSingleTop = true
                        }
                    },
                    icon = { Icon(Icons.Rounded.MovieFilter, contentDescription = "Editor") },
                    label = { Text("Editor") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Color.White,
                        selectedTextColor = NeonViolet,
                        indicatorColor = ElectricPurple.copy(alpha = 0.35f),
                        unselectedIconColor = TextSecondary,
                        unselectedTextColor = TextSecondary
                    )
                )
                NavigationBarItem(
                    selected = currentRoute == ROUTE_PROJECTS,
                    onClick = {
                        navController.navigate(ROUTE_PROJECTS) {
                            launchSingleTop = true
                        }
                    },
                    icon = { Icon(Icons.Rounded.FolderCopy, contentDescription = "Projects") },
                    label = { Text("Projects") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Color.White,
                        selectedTextColor = NeonViolet,
                        indicatorColor = ElectricPurple.copy(alpha = 0.35f),
                        unselectedIconColor = TextSecondary,
                        unselectedTextColor = TextSecondary
                    )
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            NavHost(
                navController = navController,
                startDestination = ROUTE_DASHBOARD
            ) {
                composable(ROUTE_DASHBOARD) {
                    DashboardScreen(
                        viewModel = viewModel,
                        userName = displayName,
                        onOpenWorkflow = { navController.navigate(ROUTE_WORKFLOW) },
                        onOpenEditor = { navController.navigate(ROUTE_EDITOR) },
                        onOpenProjects = { navController.navigate(ROUTE_PROJECTS) },
                        onOpenTool = { tool -> navController.navigate("tool/${tool.id}") },
                        onSignOut = { signOut(credentialManager, scope) }
                    )
                }

                composable(ROUTE_WORKFLOW) {
                    VideoWorkflowScreen(
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onOpenEditor = {
                            navController.navigate(ROUTE_EDITOR) {
                                launchSingleTop = true
                            }
                        }
                    )
                }

                composable(ROUTE_EDITOR) {
                    ProfessionalEditorScreen(
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onGoToWorkflow = { navController.navigate(ROUTE_WORKFLOW) }
                    )
                }

                composable(ROUTE_PROJECTS) {
                    ProjectsHubScreen(
                        viewModel = viewModel,
                        onOpenWorkflow = { navController.navigate(ROUTE_WORKFLOW) },
                        onOpenEditor = { navController.navigate(ROUTE_EDITOR) }
                    )
                }

                composable(
                    route = ROUTE_TOOL,
                    arguments = listOf(navArgument("toolId") { type = NavType.StringType })
                ) { entry ->
                    val toolId = entry.arguments?.getString("toolId").orEmpty()
                    val tool = StudioTool.fromId(toolId)
                    AdvancedToolStudioScreen(
                        tool = tool,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                        onOpenWorkflow = { navController.navigate(ROUTE_WORKFLOW) },
                        onOpenEditor = { navController.navigate(ROUTE_EDITOR) }
                    )
                }
            }
        }
    }
}
