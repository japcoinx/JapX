awk '
/import com.example.features.chat.ui.ChatListScreen/ {
    print $0
    print "import com.example.features.notifications.ui.NotificationsScreen"
    next
}
/                    3 -> ChatListScreen\(\)/ {
    print "                    3 -> NotificationsScreen()"
    print "                    4 -> ChatListScreen()"
    next
}
/                    4 -> com.example.features.profile.ui.ProfileScreen\(/ {
    print "                    5 -> com.example.features.profile.ui.ProfileScreen("
    next
}
1' app/src/main/java/com/example/core/navigation/AppNavigation.kt > temp.kt && mv temp.kt app/src/main/java/com/example/core/navigation/AppNavigation.kt
