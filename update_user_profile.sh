awk '
/                    onClick = \{ isFollowing = !isFollowing \},/ {
    print "                    onClick = {"
    print "                        isFollowing = !isFollowing"
    print "                        if (isFollowing) {"
    print "                            android.widget.Toast.makeText(context, \"Following ${japIdProfile.username}\", android.widget.Toast.LENGTH_SHORT).show()"
    print "                        } else {"
    print "                            android.widget.Toast.makeText(context, \"Unfollowed ${japIdProfile.username}\", android.widget.Toast.LENGTH_SHORT).show()"
    print "                        }"
    print "                    },"
    next
}
/    val blockedUsers by com.example.core.data.BlockManager.blockedUsers.collectAsState\(\)/ {
    print "    val context = androidx.compose.ui.platform.LocalContext.current"
    print $0
    next
}
1' app/src/main/java/com/example/features/profile/ui/UserProfileComponent.kt > temp.kt && mv temp.kt app/src/main/java/com/example/features/profile/ui/UserProfileComponent.kt
