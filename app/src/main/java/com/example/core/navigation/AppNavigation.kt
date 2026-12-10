package com.example.core.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import android.net.Uri
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.example.features.chat.ui.ChatListScreen
import com.example.features.notifications.ui.NotificationsScreen
import com.example.features.feed.ui.FeedScreen
import com.example.features.wallet.ui.WalletScreen
import kotlinx.coroutines.launch

object Destinations {
    const val PAGER = "pager"
    const val UPLOAD_VIDEO = "upload_video"
    const val UPLOAD_VIDEO_ROUTE = "upload_video?uri={uri}&record={record}"
    const val MEDIA_STUDIO = "media_studio"
    const val WALLET = "wallet"
    const val MARKETPLACE = "marketplace"
    const val DAO = "dao"
    const val JAP_ID = "jap_id"
    const val LIVESTREAM = "livestream"
    const val CHAT = "chat/{creatorName}"
    const val USER_PROFILE = "user_profile/{userId}"
    const val JAPX_CONNECT = "japx_connect"
    const val PULSE = "japx_pulse"
}

@Composable
fun AppNavigation(
    navController: NavHostController,
    pagerState: androidx.compose.foundation.pager.PagerState,
    pendingDeepLinkUri: String? = null,
    onDeepLinkConsumed: () -> Unit = {}
) {
    val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()
    LaunchedEffect(pendingDeepLinkUri) {
        val raw = pendingDeepLinkUri ?: return@LaunchedEffect
        val target = DeepLinkRouter.parse(raw)
        onDeepLinkConsumed()
        when (target) {
            is DeepLinkTarget.PagerTab -> {
                navController.popBackStack(Destinations.PAGER, inclusive = false)
                pagerState.animateScrollToPage(target.pageIndex)
            }
            is DeepLinkTarget.Route -> {
                navController.navigate(target.destinationRoute) {
                    launchSingleTop = true
                }
            }
            null -> Unit
        }
    }
    NavHost(navController = navController, startDestination = Destinations.PAGER) {
        composable(Destinations.PAGER) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                when (page) {
                    0 -> FeedScreen(
                        isFeedActive = pagerState.currentPage == 0,
                        onMessageCreator = { creatorName -> 
                            navController.navigate("chat/${android.net.Uri.encode(creatorName)}") 
                        },
                        onNavigateToUserProfile = { userId ->
                            navController.navigate("user_profile/${android.net.Uri.encode(userId)}")
                        },
                        onNavigateToLivestream = {
                            navController.navigate(Destinations.LIVESTREAM)
                        },
                        onNavigateToPulse = {
                            navController.navigate(Destinations.PULSE)
                        },
                        onUploadVideo = {
                            com.example.core.data.PendingUploadUriStore.set(null)
                            navController.navigate(Destinations.UPLOAD_VIDEO)
                        },
                        onRecordVideo = {
                            com.example.core.data.PendingUploadUriStore.set(null)
                            navController.navigate("upload_video?record=true")
                        },
                        onUploadVideoWithUri = { uri ->
                            com.example.core.data.PendingUploadUriStore.set(uri)
                            navController.navigate("upload_video?uri=${Uri.encode(uri.toString())}")
                        }
                    )
                    1 -> ChatListScreen()
                    2 -> WalletScreen()
                    3 -> com.example.features.profile.ui.ProfileScreen(
                        onNavigateToWallet = { navController.navigate(Destinations.WALLET) },
                        onNavigateToMarketplace = { navController.navigate(Destinations.MARKETPLACE) },
                        onNavigateToDao = { navController.navigate(Destinations.DAO) },
                        onNavigateToJapId = { navController.navigate(Destinations.JAP_ID) },
                        onNavigateToJapXConnect = { navController.navigate(Destinations.JAPX_CONNECT) },
                        onNavigateToLivestream = { navController.navigate(Destinations.LIVESTREAM) },
                        onNavigateToPulse = { navController.navigate(Destinations.PULSE) },
                        onNavigateToUserProfile = { userId ->
                            navController.navigate("user_profile/${android.net.Uri.encode(userId)}")
                        },
                        onMessage = { navController.navigate("chat/japcoinx") },
                        onUploadVideo = { navController.navigate(Destinations.UPLOAD_VIDEO) }
                    )
                }
            }
        }
        composable(
            route = Destinations.UPLOAD_VIDEO_ROUTE,
            arguments = listOf(
                navArgument("uri") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("record") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val encodedUri = backStackEntry.arguments?.getString("uri")
            val storeUri = androidx.compose.runtime.remember(backStackEntry) {
                com.example.core.data.PendingUploadUriStore.consume()
            }
            val initialUri = storeUri ?: encodedUri?.let { runCatching { Uri.parse(it) }.getOrNull() }
            val startInRecorder = backStackEntry.arguments?.getBoolean("record") ?: false
            com.example.features.creator.ui.JueUploadWizard(
                initialVideoUri = initialUri,
                startInRecorder = startInRecorder,
                onBack = { navController.popBackStack() },
                onOpenMediaStudioV2 = { navController.navigate(Destinations.MEDIA_STUDIO) },
                onUploadComplete = {
                    navController.popBackStack(Destinations.PAGER, inclusive = false)
                    coroutineScope.launch {
                        pagerState.animateScrollToPage(0)
                    }
                }
            )
        }
        composable(Destinations.MEDIA_STUDIO) {
            com.example.features.mediastudio.JapXMediaStudioScreen(
                onBack = { navController.popBackStack() },
                onEditVideo = { uri ->
                    com.example.core.data.PendingUploadUriStore.set(uri)
                    navController.navigate("upload_video?uri=${Uri.encode(uri.toString())}")
                },
                onPublishedSuccess = {
                    navController.popBackStack(Destinations.PAGER, inclusive = false)
                }
            )
        }
        composable(Destinations.WALLET) {
            WalletScreen()
        }
        composable(Destinations.MARKETPLACE) {
            com.example.features.marketplace.ui.MarketplaceScreen(
                onBack = { navController.popBackStack() },
                onNavigateToWallet = { navController.navigate(Destinations.WALLET) },
                onNavigateToCreatorProfile = { creatorId ->
                    navController.navigate("user_profile/${Uri.encode(creatorId)}")
                }
            )
        }
        composable(Destinations.DAO) {
            com.example.features.dao.ui.DaoScreen(
                onBack = { navController.popBackStack() },
                onNavigateToWallet = { navController.navigate(Destinations.WALLET) },
                onNavigateToJapId = { navController.navigate(Destinations.JAP_ID) }
            )
        }
        composable(Destinations.JAPX_CONNECT) {
            com.example.features.connect.ui.JapXConnectScreen(
                onBack = { navController.popBackStack() },
                onNavigateToChat = { navController.navigate("chat/${android.net.Uri.encode(it)}") }
            )
        }
        composable(Destinations.PULSE) {
            com.example.features.pulse.ui.JapXPulseScreen(
                onBack = { navController.popBackStack() },
                onWatchInFeed = {
                    navController.popBackStack(Destinations.PAGER, inclusive = false)
                    coroutineScope.launch {
                        pagerState.animateScrollToPage(0)
                    }
                }
            )
        }
        composable(Destinations.JAP_ID) {
            com.example.features.japid.ui.JapIdScreen(
                onBack = { navController.popBackStack() },
                onNavigateToWallet = { navController.navigate(Destinations.WALLET) }
            )
        }
        composable(Destinations.LIVESTREAM) {
            com.example.features.livestream.ui.LivestreamScreen(
                onBack = { navController.popBackStack() },
                onUploadReplay = { uri ->
                    com.example.core.data.PendingUploadUriStore.set(uri)
                    navController.navigate("upload_video?uri=${Uri.encode(uri.toString())}")
                }
            )
        }
        composable(Destinations.USER_PROFILE) { backStackEntry ->
            val userId = backStackEntry.arguments?.getString("userId") ?: ""
            com.example.features.profile.ui.UserProfileScreen(
                userId = userId,
                onBack = { navController.popBackStack() },
                onMessageClick = { navController.navigate("chat/${android.net.Uri.encode(it)}") },
                onNavigateToUserProfile = { nextUser ->
                    navController.navigate("user_profile/${android.net.Uri.encode(nextUser)}")
                }
            )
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
