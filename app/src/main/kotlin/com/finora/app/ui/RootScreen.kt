package com.finora.app.ui

import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.fragment.app.FragmentActivity
import com.finora.app.ui.navigation.FinoraNavHost
import com.finora.app.ui.navigation.Screen
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.navigation.NavHostController

data class TopLevelRoute<T : Any>(
    val name: String,
    val route: T,
    val icon: ImageVector,
)

val TOP_LEVEL_ROUTES = listOf(
    TopLevelRoute("Accueil", Screen.Home, Icons.Rounded.Home),
    TopLevelRoute("Opérations", Screen.Transactions(), Icons.AutoMirrored.Rounded.List),
    TopLevelRoute("Assistant", Screen.Assistant(), Icons.Rounded.Analytics),
    TopLevelRoute("Objectifs", Screen.Goals, Icons.Rounded.Flag),
    TopLevelRoute("Réglages", Screen.Settings, Icons.Rounded.Settings),
)

@Composable
fun RootScreen(viewModel: RootViewModel = hiltViewModel()) {
    val isOnboardingCompleted by viewModel.isOnboardingCompleted.collectAsState()
    val lockState by viewModel.lockState.collectAsState()
    val isBottomBarVisible by viewModel.isBottomBarVisible.collectAsState()
    val waveEditRequestId by viewModel.waveEditRequestId.collectAsState()
    val deeplinkTarget by viewModel.deeplinkTarget.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.appEnteredForeground()
                Lifecycle.Event.ON_STOP -> viewModel.appEnteredBackground()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Hoisted so the back stack survives while the app is hidden (Unknown) or locked.
    val navController = rememberNavController()
    val unlocked = lockState == AppLockState.Unlocked
    // App content is composed only after the first unlock of this process; afterwards it stays
    // composed (state kept) but is covered and removed from accessibility while not Unlocked.
    var contentStarted by remember { mutableStateOf(false) }
    if (unlocked && isOnboardingCompleted != null) contentStarted = true

    Box(modifier = Modifier.fillMaxSize()) {
        if (contentStarted && isOnboardingCompleted != null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .then(if (unlocked) Modifier else Modifier.clearAndSetSemantics { })
            ) {
                AppContent(
                    navController = navController,
                    onboardingCompleted = isOnboardingCompleted == true,
                    isBottomBarVisible = isBottomBarVisible,
                    onToggleBottomBar = viewModel::setBottomBarVisible,
                )
            }
            LaunchedEffect(waveEditRequestId, unlocked) {
                val id = waveEditRequestId ?: return@LaunchedEffect
                if (!unlocked) return@LaunchedEffect
                navController.navigate(Screen.Transactions(waveSuggestionId = id))
                viewModel.clearWaveEditRequest()
            }
            LaunchedEffect(deeplinkTarget, unlocked) {
                val route = deeplinkTarget ?: return@LaunchedEffect
                if (!unlocked) return@LaunchedEffect
                navController.navigate(route) {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
                viewModel.clearDeepLink()
            }
        }

        if (!unlocked || isOnboardingCompleted == null) {
            // Consume Back so nothing navigates underneath the cover.
            BackHandler(enabled = contentStarted) { }
            if (lockState == AppLockState.Locked) {
                AppLockOverlay(onAuthenticated = { viewModel.markAppUnlocked() })
            } else {
                // Unknown: plain opaque surface while the lock is checked.
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {}
            }
        }
    }
}

@Composable
private fun AppContent(
    navController: NavHostController,
    onboardingCompleted: Boolean,
    isBottomBarVisible: Boolean,
    onToggleBottomBar: (Boolean) -> Unit,
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val showBottomBar = isBottomBarVisible && TOP_LEVEL_ROUTES.any { route ->
        currentDestination?.hierarchy?.any { it.hasRoute(route.route::class) } == true
    }
    // Fixed at first composition: switching start destination would reset the graph.
    val startDestination: Screen = remember { if (onboardingCompleted) Screen.Home else Screen.Onboarding }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBottomBar) {
                Box(
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(bottom = 8.dp, start = 8.dp, end = 8.dp)
                        .fillMaxWidth()
                ) {
                    GlassBottomNavigation(
                        currentDestination = currentDestination,
                        onNavigate = { route ->
                            val isSelected = currentDestination?.hierarchy?.any { it.hasRoute(route::class) } == true
                            if (isSelected) return@GlassBottomNavigation
                            navController.navigate(route) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    )
                }
            }
        }
    ) { innerPadding ->
        FinoraNavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.padding(innerPadding),
            onToggleBottomBar = onToggleBottomBar
        )
    }
}

@Composable
fun GlassBottomNavigation(
    currentDestination: androidx.navigation.NavDestination?,
    onNavigate: (Any) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .shadow(elevation = 12.dp, shape = RoundedCornerShape(24.dp), spotColor = Color.Black.copy(alpha = 0.2f))
            .background(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(24.dp))
            .selectableGroup()
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TOP_LEVEL_ROUTES.forEach { route ->
            val selected = currentDestination?.hierarchy?.any { it.hasRoute(route.route::class) } == true
            NavBarItem(
                selected = selected,
                icon = route.icon,
                label = route.name,
                onClick = { onNavigate(route.route) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
fun NavBarItem(
    selected: Boolean,
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent)
                .padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = color, modifier = Modifier.size(24.dp))
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = color,
            maxLines = 1
        )
    }
}

@Composable
private fun AppLockOverlay(
    onAuthenticated: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findFragmentActivity() }
    // BIOMETRIC_STRONG | DEVICE_CREDENTIAL is not a supported combination below API 30
    // (canAuthenticate returns BIOMETRIC_ERROR_UNSUPPORTED on API 28-29), which would lock
    // PIN users out for good. Below API 30 use BIOMETRIC_WEAK | DEVICE_CREDENTIAL instead.
    val allowedAuthenticators = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
        BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
    } else {
        BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
    }
    val latestOnAuthenticated = rememberUpdatedState(onAuthenticated)
    var errorMessage by remember { mutableStateOf<String?>(null) }
    // Fallback when BiometricPrompt can't be used: the system's own PIN/pattern/password screen.
    // Fails closed: only a successful device-credential check unlocks.
    val credentialLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            errorMessage = null
            latestOnAuthenticated.value()
        } else {
            errorMessage = "Déverrouillage annulé"
        }
    }

    fun promptAuth() {
        val hostActivity = activity
        if (hostActivity == null) {
            errorMessage = "Déverrouillage indisponible"
            return
        }
        if (BiometricManager.from(context).canAuthenticate(allowedAuthenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
            // BiometricPrompt unusable (unsupported combination, hardware error, …): ask for the
            // device PIN/pattern/password instead. Devices with no secure lock never reach this
            // overlay (RootViewModel unlocks them), so nobody is locked out and nothing fails open.
            val keyguard = context.getSystemService(android.app.KeyguardManager::class.java)
            @Suppress("DEPRECATION")
            val intent = keyguard?.createConfirmDeviceCredentialIntent("Déverrouiller Finora", null)
            if (intent != null) {
                credentialLauncher.launch(intent)
            } else {
                errorMessage = "Déverrouillage indisponible"
            }
            return
        }
        val biometricPrompt = BiometricPrompt(
            hostActivity,
            ContextCompat.getMainExecutor(context),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    errorMessage = null
                    latestOnAuthenticated.value()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    errorMessage = if (errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                        errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                        errorCode == BiometricPrompt.ERROR_CANCELED
                    ) null else errString.toString()
                }
            }
        )
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Déverrouiller Finora")
            .setAllowedAuthenticators(allowedAuthenticators)
            .build()
        biometricPrompt.authenticate(promptInfo)
    }

    DisposableEffect(Unit) {
        promptAuth()
        onDispose { }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(56.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                "Verrouillé",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() }
            )
            errorMessage?.let {
                Spacer(modifier = Modifier.height(12.dp))
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
            Spacer(modifier = Modifier.height(24.dp))
            Button(onClick = { promptAuth() }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Déverrouiller")
            }
        }
    }
}

private tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}
