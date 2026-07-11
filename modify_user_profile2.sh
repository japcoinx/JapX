awk '
/    val isBlocked = blockedUsers.contains\(userId\)/ {
    print $0
    print "    var isFollowing by remember { mutableStateOf(false) }"
    next
}
/                Button\(/ {
    if (in_button == 0 && button_count == 0 && is_follow_branch == 1) {
        # This is the follow button
        in_button = 1
        button_count = 1
        print "                com.example.ui.components.AnimatedFollowButton("
        print "                    isFollowing = isFollowing,"
        print "                    onClick = { isFollowing = !isFollowing },"
        print "                    modifier = Modifier.weight(1f),"
        print "                    height = 40.dp,"
        print "                    unfollowedWidth = 100.dp,"
        print "                    followedWidth = 100.dp,"
        print "                    fontSize = 14.sp,"
        print "                    shape = RoundedCornerShape(8.dp)"
        print "                )"
        next
    }
}
/            \} else \{/ {
    print $0
    is_follow_branch = 1
    next
}
in_button == 1 && /                \}/ {
    in_button = 0
    next
}
in_button {
    next
}
1' app/src/main/java/com/example/features/profile/ui/UserProfileComponent.kt > temp.kt && mv temp.kt app/src/main/java/com/example/features/profile/ui/UserProfileComponent.kt
