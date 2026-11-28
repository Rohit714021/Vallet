package com.example

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material.icons.filled.DonutLarge
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CurrencyRupee
import androidx.compose.material.icons.outlined.DonutLarge
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.components.LockGateScreen
import com.example.ui.navigation.AddRoute
import com.example.ui.navigation.DashboardRoute
import com.example.ui.navigation.EntriesRoute
import com.example.ui.navigation.MoneyRoute
import com.example.ui.navigation.SetupRoute
import com.example.ui.screens.AddEntryScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.EntriesScreen
import com.example.ui.screens.MoneyScreen
import com.example.ui.screens.SetupScreen
import com.example.ui.theme.ObsidianVaultTheme
import com.example.ui.viewmodel.TrackerViewModel
import com.example.ui.viewmodel.TrackerViewModelFactory
import kotlinx.coroutines.flow.first

private data class TrackerTab(
  val label: String,
  val headerTitle: String,
  val route: Any,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val tag: String,
)

class MainActivity : FragmentActivity() {

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()

    val app = application as ObsidianVaultApp
    val factory = TrackerViewModelFactory(app)

    setContent {
      val settingsState by app.preferences.settingsFlow.collectAsStateWithLifecycle(
        initialValue = com.example.data.prefs.VaultSettingsState(),
      )

      ObsidianVaultTheme(darkTheme = settingsState.darkTheme) {
        var isUnlocked by rememberSaveable { mutableStateOf(false) }
        var lockInitialized by remember { mutableStateOf(false) }

        LaunchedEffect(settingsState.appLockEnabled) {
          if (!lockInitialized) {
            isUnlocked = !settingsState.appLockEnabled
            lockInitialized = true
            if (settingsState.appLockEnabled) {
              launchBiometricPrompt { isUnlocked = true }
            }
          } else if (!settingsState.appLockEnabled) {
            isUnlocked = true
          }
        }

        if (settingsState.appLockEnabled && !isUnlocked) {
          LockGateScreen(
            hasPinConfigured = settingsState.hasPinConfigured,
            onTriggerBiometric = { launchBiometricPrompt { isUnlocked = true } },
            onVerifyPin = { pin -> app.preferences.verifyPinFlow(pin).first() },
            onUnlocked = { isUnlocked = true },
          )
        } else {
          TrackerAppShell(factory = factory)
        }
      }
    }
  }

  private fun launchBiometricPrompt(onSuccess: () -> Unit) {
    val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
      BiometricManager.Authenticators.DEVICE_CREDENTIAL
    if (BiometricManager.from(this).canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
      return
    }
    val prompt = BiometricPrompt(
      this,
      ContextCompat.getMainExecutor(this),
      object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
          super.onAuthenticationSucceeded(result)
          onSuccess()
        }
      },
    )
    val info = BiometricPrompt.PromptInfo.Builder()
      .setTitle("Unlock Vault")
      .setSubtitle("Verify identity to access your private expense tracker")
      .setAllowedAuthenticators(authenticators)
      .build()
    prompt.authenticate(info)
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrackerAppShell(factory: TrackerViewModelFactory) {
  val navController = rememberNavController()
  val backStackEntry by navController.currentBackStackEntryAsState()
  val currentDest = backStackEntry?.destination
  val vm: TrackerViewModel = viewModel(factory = factory)
  val state by vm.uiState.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }

  LaunchedEffect(state.toastMessage) {
    val msg = state.toastMessage
    if (!msg.isNullOrBlank()) {
      snackbarHostState.showSnackbar(msg)
      vm.clearToast()
    }
  }

  val tabs = remember {
    listOf(
      TrackerTab("Add", "New entry", AddRoute, Icons.Filled.Add, Icons.Outlined.Add, "nav_add"),
      TrackerTab("Entries", "Entries", EntriesRoute, Icons.AutoMirrored.Filled.FormatListBulleted, Icons.AutoMirrored.Filled.FormatListBulleted, "nav_entries"),
      TrackerTab("Dashboard", "Dashboard", DashboardRoute, Icons.Filled.DonutLarge, Icons.Outlined.DonutLarge, "nav_dashboard"),
      TrackerTab("Money", "Money", MoneyRoute, Icons.Filled.CurrencyRupee, Icons.Outlined.CurrencyRupee, "nav_money"),
      TrackerTab("Setup", "Setup", SetupRoute, Icons.Filled.Settings, Icons.Outlined.Settings, "nav_setup"),
    )
  }

  fun navigateTo(route: Any) {
    navController.navigate(route) {
      popUpTo(navController.graph.findStartDestination().id) {
        saveState = true
      }
      launchSingleTop = true
      restoreState = true
    }
  }

  val activeTab = tabs.firstOrNull { currentDest?.hasRoute(it.route::class) == true } ?: tabs.first()
  val showFab = activeTab.route != AddRoute && activeTab.route != SetupRoute

  BoxWithConstraints(
    modifier = Modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background),
  ) {
    val useRail = maxWidth >= 600.dp

    Row(modifier = Modifier.fillMaxSize()) {
      if (useRail) {
        NavigationRail(
          containerColor = MaterialTheme.colorScheme.surface,
          modifier = Modifier.fillMaxHeight(),
        ) {
          tabs.forEach { tab ->
            val selected = currentDest?.hasRoute(tab.route::class) == true
            NavigationRailItem(
              selected = selected,
              onClick = {
                if (tab.route == AddRoute && activeTab.route != AddRoute) {
                  vm.resetDraftToFresh()
                }
                navigateTo(tab.route)
              },
              icon = {
                Icon(
                  imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                  contentDescription = tab.label,
                )
              },
              label = { Text(tab.label) },
              colors = NavigationRailItemDefaults.colors(
                selectedIconColor = Color.White,
                selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
                indicatorColor = MaterialTheme.colorScheme.primary,
              ),
              modifier = Modifier.testTag(tab.tag),
            )
          }
        }
      }

      Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
          TopAppBar(
            title = {
              Text(
                text = activeTab.headerTitle,
                style = MaterialTheme.typography.titleLarge,
              )
            },
            colors = TopAppBarDefaults.topAppBarColors(
              containerColor = MaterialTheme.colorScheme.surface,
              titleContentColor = MaterialTheme.colorScheme.onSurface,
            ),
          )
        },
        floatingActionButton = {
          if (showFab) {
            FloatingActionButton(
              onClick = {
                vm.resetDraftToFresh()
                navigateTo(AddRoute)
              },
              containerColor = MaterialTheme.colorScheme.primary,
              contentColor = Color.White,
              modifier = Modifier.testTag("fab_quick_add"),
            ) {
              Icon(Icons.Default.Add, contentDescription = "Quick add entry")
            }
          }
        },
        bottomBar = {
          if (!useRail) {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
              tabs.forEach { tab ->
                val selected = currentDest?.hasRoute(tab.route::class) == true
                NavigationBarItem(
                  selected = selected,
                  onClick = {
                    if (tab.route == AddRoute && activeTab.route != AddRoute) {
                      vm.resetDraftToFresh()
                    }
                    navigateTo(tab.route)
                  },
                  icon = {
                    Icon(
                      imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                      contentDescription = tab.label,
                    )
                  },
                  label = { Text(tab.label, maxLines = 1) },
                  colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = Color.White,
                    selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    indicatorColor = MaterialTheme.colorScheme.primary,
                  ),
                  modifier = Modifier.testTag(tab.tag),
                )
              }
            }
          }
        },
      ) { innerPadding ->
        NavHost(
          navController = navController,
          startDestination = AddRoute,
          modifier = Modifier.fillMaxSize().padding(innerPadding),
        ) {
          composable<AddRoute> {
            AddEntryScreen(
              state = state,
              vm = vm,
              onNavigateEntries = { navigateTo(EntriesRoute) },
            )
          }
          composable<EntriesRoute> {
            EntriesScreen(
              state = state,
              vm = vm,
              onOpenEditEntry = { tx ->
                vm.editTransaction(tx)
                navigateTo(AddRoute)
              },
            )
          }
          composable<DashboardRoute> {
            DashboardScreen(
              state = state,
              vm = vm,
            )
          }
          composable<MoneyRoute> {
            MoneyScreen(
              state = state,
              vm = vm,
              onOpenAccountEntries = { accId ->
                vm.jumpToAccountEntries(accId)
                navigateTo(EntriesRoute)
              },
              onOpenSettleEntry = { debtorId, creditorId, amt ->
                vm.prefillSettlement(debtorId, creditorId, amt)
                navigateTo(AddRoute)
              },
            )
          }
          composable<SetupRoute> {
            SetupScreen(
              state = state,
              vm = vm,
            )
          }
        }
      }
    }
  }
}
