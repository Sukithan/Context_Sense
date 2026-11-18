package com.contextsense.app.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.contextsense.app.ui.screens.*
import com.contextsense.app.ui.theme.ContextSenseTheme

class MainActivity : ComponentActivity() {

    private val viewModel: ContextSenseViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ContextSenseTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    ContextSenseApp(viewModel)
                }
            }
        }
    }
}

@Composable
fun ContextSenseApp(viewModel: ContextSenseViewModel) {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = "dashboard"
    ) {
        composable("dashboard") {
            DashboardScreen(
                viewModel = viewModel,
                onNavigateToSetup = { navController.navigate("setup") },
                onNavigateToHistory = { navController.navigate("history") },
                onNavigateToResults = { navController.navigate("results") }
            )
        }

        composable("setup") {
            SetupScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onStartTrial = { navController.navigate("live_trial") }
            )
        }

        composable("live_trial") {
            LiveTrialScreen(
                viewModel = viewModel,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToResults = {
                    navController.navigate("results") {
                        popUpTo("dashboard")
                    }
                }
            )
        }

        composable("history") {
            HistoryScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() }
            )
        }

        composable("results") {
            ResultsScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() }
            )
        }
    }
}
