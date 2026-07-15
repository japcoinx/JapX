awk '
/    const val USER_PROFILE = "user_profile\/{userId}"/ {
    print $0
    print "    const val JAPX_CONNECT = \"japx_connect\""
    next
}
/                        onNavigateToJapId = \{ navController.navigate\(Destinations.JAP_ID\) \},/ {
    print $0
    print "                        onNavigateToJapXConnect = { navController.navigate(Destinations.JAPX_CONNECT) },"
    next
}
/        composable\(Destinations.JAP_ID\) \{/ {
    print "        composable(Destinations.JAPX_CONNECT) {"
    print "            com.example.features.connect.ui.JapXConnectScreen("
    print "                onBack = { navController.popBackStack() },"
    print "                onNavigateToChat = { navController.navigate(\"chat/${android.net.Uri.encode(it)}\") }"
    print "            )"
    print "        }"
    print $0
    next
}
1' app/src/main/java/com/example/core/navigation/AppNavigation.kt > temp.kt && mv temp.kt app/src/main/java/com/example/core/navigation/AppNavigation.kt
