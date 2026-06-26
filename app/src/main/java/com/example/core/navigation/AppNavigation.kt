package com.example.core.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.example.features.chat.ui.ChatListScreen
import com.example.features.feed.ui.FeedScreen
import com.example.features.japid.ui.JapIdScreen
import com.example.features.wallet.ui.WalletScreen

object Destinations {
    const val FEED = "feed"
    const val EXPLORE = "explore"
    const val CHAT = "chat"
    const val CREATOR = "creator"
    const val WALLET = "wallet"
    const val PROFILE = "profile"
    const val MARKETPLACE = "marketplace"
    const val DAO = "dao"
}

@Composable
fun AppNavigation(navController: NavHostController) {
    NavHost(navController = navController, startDestination = Destinations.FEED) {
        composable(Destinations.FEED) {
            FeedScreen()
        }
        composable(Destinations.EXPLORE) {
            com.example.features.explore.ui.ExploreScreen()
        }
        composable(Destinations.CHAT) {
            ChatListScreen()
        }
        composable(Destinations.CREATOR) {
            com.example.features.creator.ui.CreatorScreen()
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
        composable(Destinations.PROFILE) {
            com.example.features.profile.ui.ProfileScreen(
                onNavigateToWallet = { navController.navigate(Destinations.WALLET) },
                onNavigateToMarketplace = { navController.navigate(Destinations.MARKETPLACE) },
                onNavigateToDao = { navController.navigate(Destinations.DAO) }
            )
        }
    }
}
