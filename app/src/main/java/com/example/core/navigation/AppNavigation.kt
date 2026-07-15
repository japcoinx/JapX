package com.example.core.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.example.features.chat.ui.ChatListScreen
import com.example.features.notifications.ui.NotificationsScreen
import com.example.features.feed.ui.FeedScreen
import com.example.features.wallet.ui.WalletScreen

object Destinations {
    const val PAGER = "pager"
    const val WALLET = "wallet"
    const val MARKETPLACE = "marketplace"
    const val DAO = "dao"
    const val JAP_ID = "jap_id"
    const val LIVESTREAM = "livestream"
    const val CHAT = "chat/{creatorName}"
    const val USER_PROFILE = "user_profile/{userId}"
    const val JAPX_CONNECT = "japx_connect"
}

@Composable
fun AppNavigation(navController: NavHostController, pagerState: androidx.compose.foundation.pager.PagerState) {
    NavHost(navController = navController, startDestination = Destinations.PAGER) {
        composable(Destinations.PAGER) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                when (page) {
                    0 -> FeedScreen(
                        onMessageCreator = { creatorName -> 
                            navController.navigate("chat/${android.net.Uri.encode(creatorName)}") 
                        }
                    )
                    1 -> com.example.features.explore.ui.ExploreScreen()
                    2 -> com.example.features.creator.ui.CreatorScreen(onNavigateToLivestream = { navController.navigate(Destinations.LIVESTREAM) })
                    3 -> NotificationsScreen()
                    4 -> ChatListScreen()
                    5 -> com.example.features.profile.ui.ProfileScreen(
                        onNavigateToWallet = { navController.navigate(Destinations.WALLET) },
                        onNavigateToMarketplace = { navController.navigate(Destinations.MARKETPLACE) },
                        onNavigateToDao = { navController.navigate(Destinations.DAO) },
                        onNavigateToJapId = { navController.navigate(Destinations.JAP_ID) },
                        onNavigateToJapXConnect = { navController.navigate(Destinations.JAPX_CONNECT) },
                        onNavigateToLivestream = { navController.navigate(Destinations.LIVESTREAM) },
                        onMessage = { navController.navigate("chat/japcoinx") }
                    )
                }
            }
        }
        composable(Destinations.WALLET) {
            WalletScreen()
        }
        composable(Destinations.MARKETPLACE) {
            com.example.features.marketplace.ui.MarketplaceScreen()
        }
        composable(Destinations.DAO) {
            com.example.features.dao.ui.DaoScreen()
        }
        composable(Destinations.JAPX_CONNECT) {
            com.example.features.connect.ui.JapXConnectScreen(
                onBack = { navController.popBackStack() },
                onNavigateToChat = { navController.navigate("chat/${android.net.Uri.encode(it)}") }
            )
        }
        composable(Destinations.JAP_ID) {
            com.example.features.japid.ui.JapIdScreen(onBack = { navController.popBackStack() })
        }
        composable(Destinations.LIVESTREAM) {
            com.example.features.livestream.ui.LivestreamScreen(onBack = { navController.popBackStack() })
        }
        composable(Destinations.USER_PROFILE) { backStackEntry ->
            val userId = backStackEntry.arguments?.getString("userId") ?: ""
            com.example.features.profile.ui.UserProfileScreen(userId = userId, onBack = { navController.popBackStack() }, onMessageClick = { navController.navigate("chat/${android.net.Uri.encode(it)}") })
        }
        composable(Destinations.CHAT) { backStackEntry ->
            val creatorName = backStackEntry.arguments?.getString("creatorName") ?: "Unknown"
            val context = androidx.compose.ui.platform.LocalContext.current
            val database = androidx.compose.runtime.remember { com.example.core.data.AppDatabase.getDatabase(context) }
            val repository = androidx.compose.runtime.remember { com.example.core.data.ChatRepository(database.chatDao()) }
            val viewModel: com.example.features.chat.ui.ChatViewModel = androidx.lifecycle.viewmodel.compose.viewModel(factory = com.example.features.chat.ui.ChatViewModelFactory(repository))
            com.example.features.chat.ui.ChatScreen(
                contactName = creatorName,
                viewModel = viewModel,
                onBack = { navController.popBackStack() }
            )
        }
    }
}
