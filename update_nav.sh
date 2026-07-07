awk '/composable\(Destinations\.CHAT\) \{ backStackEntry ->/ {
    print "        composable(Destinations.USER_PROFILE) { backStackEntry ->"
    print "            val userId = backStackEntry.arguments?.getString(\"userId\") ?: \"\""
    print "            com.example.features.profile.ui.UserProfileScreen(userId = userId)"
    print "        }"
} 1' app/src/main/java/com/example/core/navigation/AppNavigation.kt > temp.kt && mv temp.kt app/src/main/java/com/example/core/navigation/AppNavigation.kt
