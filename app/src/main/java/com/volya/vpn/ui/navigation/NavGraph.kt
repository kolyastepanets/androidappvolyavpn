package com.volya.vpn.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.volya.vpn.data.local.TokenStore
import com.volya.vpn.ui.auth.AuthViewModel
import com.volya.vpn.ui.auth.LoginScreen
import com.volya.vpn.ui.auth.SignupScreen
import com.volya.vpn.ui.home.HomeScreen
import com.volya.vpn.ui.home.HomeViewModel
import com.volya.vpn.ui.paywall.PaywallScreen
import com.volya.vpn.ui.paywall.PaywallViewModel
import com.volya.vpn.ui.profile.ProfileScreen
import com.volya.vpn.ui.profile.ProfileViewModel

object Routes {
    const val LOGIN = "login"
    const val SIGNUP = "signup"
    const val HOME = "home"
    const val PAYWALL = "paywall"
    const val PROFILE = "profile"
}

@Composable
fun NavGraph() {
    val navController = rememberNavController()
    val authViewModel: AuthViewModel = hiltViewModel()

    // A 401 on any authenticated call (surfaced by AuthInterceptor via SessionManager)
    // means the session is dead: reset shared auth state and route to login from
    // whatever screen is showing, clearing the back stack so there's no way back in.
    LaunchedEffect(Unit) {
        authViewModel.sessionExpired.collect {
            authViewModel.onLoggedOut()
            navController.navigate(Routes.LOGIN) {
                popUpTo(navController.graph.id) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    val startDestination = if (authViewModel.uiState.value.isAuthenticated) {
        Routes.HOME
    } else {
        Routes.LOGIN
    }

    NavHost(navController = navController, startDestination = startDestination) {
        composable(Routes.LOGIN) {
            LoginScreen(
                viewModel = authViewModel,
                onNavigateToSignup = {
                    navController.navigate(Routes.SIGNUP)
                },
                onAuthenticated = {
                    navController.navigate(Routes.HOME) {
                        popUpTo(Routes.LOGIN) { inclusive = true }
                    }
                }
            )
        }

        composable(Routes.SIGNUP) {
            SignupScreen(
                viewModel = authViewModel,
                onNavigateToLogin = {
                    navController.popBackStack()
                },
                onAuthenticated = {
                    navController.navigate(Routes.HOME) {
                        popUpTo(Routes.LOGIN) { inclusive = true }
                    }
                }
            )
        }

        composable(Routes.HOME) {
            val homeViewModel: HomeViewModel = hiltViewModel()
            HomeScreen(
                viewModel = homeViewModel,
                onLoggedOut = {
                    authViewModel.onLoggedOut()
                    navController.navigate(Routes.LOGIN) {
                        popUpTo(Routes.HOME) { inclusive = true }
                    }
                },
                onNavigateToPaywall = {
                    navController.navigate(Routes.PAYWALL)
                },
                onNavigateToProfile = {
                    navController.navigate(Routes.PROFILE)
                }
            )
        }

        composable(Routes.PROFILE) {
            val profileViewModel: ProfileViewModel = hiltViewModel()
            ProfileScreen(
                viewModel = profileViewModel,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.PAYWALL) {
            val paywallViewModel: PaywallViewModel = hiltViewModel()
            PaywallScreen(
                viewModel = paywallViewModel,
                onClose = { navController.popBackStack() },
                // On a verified purchase, return to Home; its resume re-checks entitlement.
                onPurchased = { navController.popBackStack() }
            )
        }
    }
}
