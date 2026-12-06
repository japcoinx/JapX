package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Badge
import androidx.compose.runtime.collectAsState
import com.example.core.data.NotificationManager
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.core.navigation.AppNavigation
import com.example.core.navigation.Destinations
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.Slate900
import com.example.ui.theme.Slate950
import com.example.ui.theme.Slate100
import com.example.ui.theme.Slate500
import com.example.ui.theme.Slate800
import com.example.ui.theme.Gold500

import androidx.compose.material.icons.filled.Search

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import com.example.ui.theme.LocalThemeMode
import com.example.ui.theme.ThemeMode

import androidx.compose.foundation.pager.rememberPagerState
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope

import android.content.Intent
import com.example.core.ai.configureAppCheck

class MainActivity : ComponentActivity() {
    private val pendingDeepLinkUri = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        pendingDeepLinkUri.value = intent?.dataString
        enableEdgeToEdge()
        com.example.core.data.ThemeManager.init(this)
        setContent {
            val currentThemeMode by com.example.core.data.ThemeManager.themeMode.collectAsState()
            val themeModeState = remember { mutableStateOf(currentThemeMode) }
            androidx.compose.runtime.LaunchedEffect(currentThemeMode) {
                themeModeState.value = currentThemeMode
            }
            CompositionLocalProvider(LocalThemeMode provides themeModeState) {
                MyApplicationTheme {
                    MainScreen(
                        pendingDeepLinkUri = pendingDeepLinkUri.value,
                        onDeepLinkConsumed = { pendingDeepLinkUri.value = null }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        configureAppCheck(this, intent)
        pendingDeepLinkUri.value = intent.dataString
    }
}

sealed class BottomNavItem(val page: Int, val icon: ImageVector, val label: String) {
    object Feed : BottomNavItem(0, Icons.Default.Home, "Home")
    object Messages : BottomNavItem(1, Icons.Default.MailOutline, "Messages")
    object Wallet : BottomNavItem(2, Icons.Default.AccountBalanceWallet, "Wallet")
    object Profile : BottomNavItem(3, Icons.Default.AccountCircle, "Profile")
}

@Composable
fun MainScreen(
    pendingDeepLinkUri: String? = null,
    onDeepLinkConsumed: () -> Unit = {}
) {
    val navController = rememberNavController()
    val pagerState = rememberPagerState(pageCount = { 4 })
    val coroutineScope = rememberCoroutineScope()
    val items = listOf(
        BottomNavItem.Feed,
        BottomNavItem.Messages,
        BottomNavItem.Wallet,
        BottomNavItem.Profile
    )

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Slate950,
        bottomBar = {
            val navBackStackEntry by navController.currentBackStackEntryAsState()
            val currentRoute = navBackStackEntry?.destination?.route
            if (currentRoute == null || currentRoute == Destinations.PAGER) {
                NavigationBar(
                    containerColor = Slate950,
                    modifier = Modifier.border(width = 1.dp, color = Slate900)
                ) {
                    val currentPage = pagerState.currentPage
                    items.forEach { item ->
                        NavigationBarItem(
                            icon = {
                                Icon(item.icon, contentDescription = item.label)
                            },
                            label = { Text(item.label) },
                            selected = currentPage == item.page,
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Slate100,
                                selectedTextColor = Slate100,
                                indicatorColor = Slate800,
                                unselectedIconColor = Slate500,
                                unselectedTextColor = Slate500
                            ),
                            onClick = {
                                coroutineScope.launch {
                                    pagerState.animateScrollToPage(item.page)
                                }
                            }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        androidx.compose.foundation.layout.Box(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
            AppNavigation(
                navController = navController,
                pagerState = pagerState,
                pendingDeepLinkUri = pendingDeepLinkUri,
                onDeepLinkConsumed = onDeepLinkConsumed
            )
        }
    }
}

