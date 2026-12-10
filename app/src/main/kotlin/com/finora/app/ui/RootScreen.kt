package com.finora.app.ui

import com.finora.app.ui.theme.shadowTint
import com.finora.app.ui.theme.FinoraRadius
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.finora.app.core.update.UpdatePrompt
import com.finora.app.core.update.UpdateViewModel
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.finora.app.core.ui.FinoraButton
import com.finora.app.core.ui.LocalAmountsHidden
import com.finora.app.core.ui.finoraFocus
import com.finora.app.ui.navigation.FinoraNavHost
import com.finora.app.ui.navigation.Screen
import com.finora.app.ui.theme.FinoraBorder
import com.finora.app.ui.theme.FinoraSpacing
import androidx.compose.animation.core.tween
import com.finora.app.ui.theme.raised
import com.finora.app.ui.theme.LocalReducedMotion
import com.finora.app.ui.theme.FinoraEasing
import com.finora.app.ui.theme.FinoraShapes
import androidx.compose.ui.draw.shadow
import com.finora.app.ui.theme.pressScale
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.style.TextAlign
import com.finora.app.core.ui.frTypo
import com.finora.app.core.ui.rememberFinoraHaptics
import com.finora.app.ui.theme.negativeContainer
import com.finora.app.ui.theme.sage

data class TopLevelRoute<T : Any>(
    val name: String,
    val route: T,
    /** Filled: shown when the tab is active (filled icons only mark selection). */
    val icon: ImageVector,
    /** Outlined: shown when inactive. */
    val unselectedIcon: ImageVector = icon,
)

/** Three tabs only. Réglages opens from Accueil; Bilan and Assistant are pushed screens. */
val TOP_LEVEL_ROUTES = listOf(
    TopLevelRoute("Accueil", Screen.Home, Icons.Rounded.Home, Icons.Outlined.Home),
    TopLevelRoute("Opérations", Screen.Transactions(), Icons.AutoMirrored.Rounded.ReceiptLong, Icons.AutoMirrored.Outlined.ReceiptLong),
    TopLevelRoute("Plans", Screen.Plans, Icons.Rounded.PieChart, Icons.Outlined.PieChart),
)

private const val UNLOCK_TITLE = "Déverrouiller Finora"
private const val UNLOCK_UNAVAILABLE = "Déverrouillage indisponible"

@Composable
fun RootScreen(viewModel: RootViewModel = hiltViewModel()) {
    val isOnboardingCompleted by viewModel.isOnboardingCompleted.collectAsState()
    val lockState by viewModel.lockState.collectAsState()
    val isBottomBarVisible by viewModel.isBottomBarVisible.collectAsState()
    val waveEditRequestId by viewModel.waveEditRequestId.collectAsState()
    val deeplinkTarget by viewModel.deeplinkTarget.collectAsState()
    val amountsHidden by viewModel.amountsHidden.collectAsState()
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
                CompositionLocalProvider(LocalAmountsHidden provides amountsHidden) {
                    AppContent(
                        navController = navController,
                        onboardingCompleted = isOnboardingCompleted == true,
                        isBottomBarVisible = isBottomBarVisible,
                        onToggleBottomBar = viewModel::setBottomBarVisible,
                    )
                }
                // Checks GitHub Releases on launch (every 6 h at most) and offers the update.
                if (unlocked && isOnboardingCompleted == true) {
                    UpdatePrompt(hiltViewModel<UpdateViewModel>(), autoCheck = true)
                }
            }
            LaunchedEffect(waveEditRequestId, unlocked) {
                val id = waveEditRequestId ?: return@LaunchedEffect
                if (!unlocked) return@LaunchedEffect
                navController.navigate(Screen.Transactions(waveSuggestionId = id))
                viewModel.clearWaveEditRequest()
            }
            LaunchedEffect(deeplinkTarget, unlocked) {
                // The forecast now lives in Bilan.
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

    val haptics = rememberFinoraHaptics()
    val tabReselect = remember { kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBottomBar) {
                FinoraBottomBar(
                    currentDestination = currentDestination,
                    onNavigate = { route ->
                        val isSelected = currentDestination?.hierarchy?.any { it.hasRoute(route::class) } == true
                        if (isSelected) {
                            // Tapping the current tab again: back to the top of that page.
                            tabReselect.tryEmit(Unit)
                            return@FinoraBottomBar
                        }
                        haptics.tick()
                        navController.navigate(route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        androidx.compose.runtime.CompositionLocalProvider(com.finora.app.core.ui.LocalTabReselect provides tabReselect) {
            FinoraNavHost(
                navController = navController,
                startDestination = startDestination,
                // Consume what the root already padded, so pages that pad for system bars themselves
                // (QuestionPage, flows) don't add the status bar a second time.
                modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding),
                onToggleBottomBar = onToggleBottomBar
            )
        }
    }
}

/**
 * Floating navigation pill (DESIGN.md section 8): raised capsule, 20dp side margins, sits above
 * the system navigation inset, soft shadow. The active destination is a solid primary capsule;
 * every destination keeps a visible label and a 48dp+ target.
 */
@Composable
private fun FinoraBottomBar(
    currentDestination: NavDestination?,
    onNavigate: (Any) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Box(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = FinoraSpacing.gutter, end = FinoraSpacing.gutter, top = FinoraSpacing.s, bottom = FinoraSpacing.sm),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                // Shadow tinted with the app's ink (green-grey), not neutral black: softer on the warm canvas.
                .shadow(6.dp, FinoraShapes.pill, ambientColor = cs.shadowTint, spotColor = cs.shadowTint)
                .background(cs.raised, FinoraShapes.pill)
                .padding(6.dp)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.xs),
        ) {
            TOP_LEVEL_ROUTES.forEach { route ->
                val selected = currentDestination?.hierarchy?.any { it.hasRoute(route.route::class) } == true
                NavBarItem(
                    selected = selected,
                    icon = if (selected) route.icon else route.unselectedIcon,
                    label = route.name,
                    onClick = { onNavigate(route.route) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun NavBarItem(
    selected: Boolean,
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val reduced = LocalReducedMotion.current
    val bg by androidx.compose.animation.animateColorAsState(
        if (selected) cs.primary else Color.Transparent,
        animationSpec = tween(if (reduced) 0 else 220, easing = FinoraEasing.Out),
        label = "navBg",
    )
    val fg = if (selected) cs.onPrimary else cs.onSurfaceVariant
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .heightIn(min = 56.dp)
            .pressScale(interaction)
            .finoraFocus(cornerRadius = FinoraRadius.dialog)
            .background(bg, FinoraShapes.pill)
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        // The icon of the tab you just chose pops in (0.8 to 1, soft spring); others stay still.
        val iconScale = remember { androidx.compose.animation.core.Animatable(1f) }
        LaunchedEffect(selected) {
            if (selected && !reduced) {
                iconScale.snapTo(0.8f)
                iconScale.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.5f, stiffness = 400f))
            }
        }
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(22.dp).graphicsLayer { scaleX = iconScale.value; scaleY = iconScale.value },
        )
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = fg, maxLines = 1)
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
            errorMessage = UNLOCK_UNAVAILABLE
            return
        }
        if (BiometricManager.from(context).canAuthenticate(allowedAuthenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
            // BiometricPrompt unusable (unsupported combination, hardware error, …): ask for the
            // device PIN/pattern/password instead. Devices with no secure lock never reach this
            // overlay (RootViewModel unlocks them), so nobody is locked out and nothing fails open.
            val keyguard = context.getSystemService(android.app.KeyguardManager::class.java)
            @Suppress("DEPRECATION")
            val intent = keyguard?.createConfirmDeviceCredentialIntent(UNLOCK_TITLE, null)
            if (intent != null) {
                credentialLauncher.launch(intent)
            } else {
                errorMessage = UNLOCK_UNAVAILABLE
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
            .setTitle(UNLOCK_TITLE)
            .setAllowedAuthenticators(allowedAuthenticators)
            .build()
        biometricPrompt.authenticate(promptInfo)
    }

    DisposableEffect(Unit) {
        promptAuth()
        onDispose { }
    }

    // A failed or cancelled unlock is felt as well as read; a plain tap on the button is not.
    val haptics = rememberFinoraHaptics()
    LaunchedEffect(errorMessage) { if (errorMessage != null) haptics.reject() }

    // Calm, premium cover: canvas, a sage lock tile, a large title, one capsule within thumb reach.
    val cs = MaterialTheme.colorScheme
    Surface(modifier = Modifier.fillMaxSize(), color = cs.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars)
                .padding(horizontal = FinoraSpacing.gutter, vertical = FinoraSpacing.l),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    // The same 64dp hero circle as empty states: one shape for "a big glyph".
                    .size(64.dp)
                    .background(cs.sage.container, androidx.compose.foundation.shape.CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = cs.sage.content,
                    modifier = Modifier.size(FinoraSpacing.xl),
                )
            }
            Spacer(Modifier.height(FinoraSpacing.l))
            Text(
                "Finora est verrouillé",
                style = MaterialTheme.typography.headlineLarge,
                color = cs.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(FinoraSpacing.s))
            Text(
                "Utilisez votre empreinte, votre visage ou le code de votre téléphone.",
                style = MaterialTheme.typography.bodyLarge,
                color = cs.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            errorMessage?.let { message ->
                Spacer(Modifier.height(FinoraSpacing.l))
                Row(
                    Modifier
                        .background(cs.negativeContainer, FinoraShapes.small)
                        .padding(horizontal = FinoraSpacing.m, vertical = FinoraSpacing.sm)
                        .semantics(mergeDescendants = true) {
                            liveRegion = LiveRegionMode.Polite
                        },
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(FinoraSpacing.s),
                ) {
                    Icon(
                        Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = cs.error,
                        modifier = Modifier.size(20.dp),
                    )
                    Column(Modifier.weight(1f, fill = false)) {
                        Text(message, style = MaterialTheme.typography.titleSmall, color = cs.onSurface)
                        Text(
                            "Touchez « Déverrouiller » pour réessayer.".frTypo(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant,
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            FinoraButton(onClick = { promptAuth() }, text = "Déverrouiller")
        }
    }
}

private tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}
