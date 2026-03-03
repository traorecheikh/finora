package com.finora.app.ui

import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import com.finora.app.ui.theme.FinoraBlue
import com.finora.app.ui.theme.FinoraGreen

data class TopLevelRoute<T : Any>(
    val name: String,
    val route: T,
    val icon: ImageVector,
)

// 5 Top-level routes as per PRD
val TOP_LEVEL_ROUTES = listOf(
    TopLevelRoute("Accueil",      Screen.Home,         Icons.Rounded.Home),
    TopLevelRoute("Journal",      Screen.Transactions(), Icons.AutoMirrored.Rounded.List),
    TopLevelRoute("Assistant",    Screen.Assistant(),    Icons.Rounded.Analytics),
    TopLevelRoute("Objectifs",    Screen.Goals,        Icons.Rounded.Flag),
    TopLevelRoute("Profil",       Screen.Settings,     Icons.Rounded.Settings),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RootScreen(viewModel: RootViewModel = hiltViewModel()) {
    val isOnboardingCompleted by viewModel.isOnboardingCompleted.collectAsState()
    val requiresAppUnlock by viewModel.requiresAppUnlock.collectAsState()
    val isBottomBarVisible by viewModel.isBottomBarVisible.collectAsState()
    val waveEditRequestId by viewModel.waveEditRequestId.collectAsState()
    val deeplinkTarget by viewModel.deeplinkTarget.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current

    if (isOnboardingCompleted == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val showBottomBar = isBottomBarVisible && TOP_LEVEL_ROUTES.any { route ->
        currentDestination?.hierarchy?.any { it.hasRoute(route.route::class) } == true
    }

    val startDestination: Screen =
        if (isOnboardingCompleted == true) Screen.Home else Screen.Onboarding

    LaunchedEffect(waveEditRequestId) {
        waveEditRequestId?.let { id ->
            navController.navigate(Screen.Transactions(waveSuggestionId = id))
            viewModel.clearWaveEditRequest()
        }
    }

    LaunchedEffect(deeplinkTarget) {
        deeplinkTarget?.let { route ->
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
            viewModel.clearDeepLink()
        }
    }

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

    Box(modifier = Modifier.fillMaxSize()) {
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
                                // If already on this top-level destination, do nothing (or reset if home)
                                val isSelected = currentDestination?.hierarchy?.any { it.hasRoute(route::class) } == true
                                
                                navController.navigate(route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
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
                navController    = navController,
                startDestination = startDestination,
                modifier         = Modifier.padding(innerPadding),
                onToggleBottomBar = viewModel::setBottomBarVisible
            )
        }

        if (isOnboardingCompleted == true && requiresAppUnlock) {
            AppLockOverlay(
                onAuthenticated = { viewModel.markAppUnlocked() }
            )
        }
    }
}

@Composable
fun GlassBottomNavigation(
    currentDestination: androidx.navigation.NavDestination?,
    onNavigate: (Any) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(72.dp)
            .shadow(
                elevation = 12.dp,
                shape = RoundedCornerShape(24.dp),
                spotColor = Color.Black.copy(alpha = 0.2f)
            )
            .background(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                shape = RoundedCornerShape(24.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            TOP_LEVEL_ROUTES.forEach { route ->
                val selected = currentDestination?.hierarchy?.any {
                    it.hasRoute(route.route::class)
                } == true
                
                NavBarItem(
                    selected = selected,
                    icon = route.icon,
                    label = route.name,
                    onClick = { onNavigate(route.route) }
                )
            }
        }
    }
}

@Composable
fun NavBarItem(
    selected: Boolean,
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) FinoraGreen else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (selected) FinoraGreen else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        )
    }
}

@Composable
private fun AppLockOverlay(
    onAuthenticated: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findFragmentActivity() }
    val allowedAuthenticators =
        BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
    val latestOnAuthenticated = rememberUpdatedState(onAuthenticated)
    var errorMessage by remember { mutableStateOf<String?>(null) }

    fun canAuthenticate(): Boolean {
        if (activity == null) return false
        return BiometricManager.from(context)
            .canAuthenticate(allowedAuthenticators) == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun promptAuth() {
        val hostActivity = activity ?: run {
            errorMessage = "Authentification indisponible."
            return
        }
        if (!canAuthenticate()) {
            errorMessage = "Aucune méthode biométrique ou code appareil disponible."
            return
        }
        val executor = ContextCompat.getMainExecutor(context)
        val biometricPrompt = BiometricPrompt(
            hostActivity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    errorMessage = null
                    latestOnAuthenticated.value()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                        errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                        errorCode != BiometricPrompt.ERROR_CANCELED
                    ) {
                        errorMessage = errString.toString()
                    } else {
                        errorMessage = "Authentification annulée. Touchez Déverrouiller pour réessayer."
                    }
                }
            }
        )
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Déverrouiller Finora")
            .setSubtitle("Session verrouillée par sécurité")
            .setAllowedAuthenticators(allowedAuthenticators)
            .build()
        biometricPrompt.authenticate(promptInfo)
    }

    DisposableEffect(Unit) {
        promptAuth()
        onDispose { }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background.copy(alpha = 0.98f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = "Session verrouillée",
                tint = FinoraBlue,
                modifier = Modifier.size(56.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                "Session verrouillée",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "Authentifiez-vous pour reprendre l'accès à vos données.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (errorMessage != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    errorMessage!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Spacer(modifier = Modifier.height(20.dp))
            Button(onClick = { promptAuth() }) {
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
