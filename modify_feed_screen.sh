awk '
/                    var isFollowing by remember \{ mutableStateOf\(false\) \}/ {
    print $0
    print "                    com.example.ui.components.AnimatedFollowButton("
    print "                        isFollowing = isFollowing,"
    print "                        onClick = {"
    print "                            isFollowing = !isFollowing"
    print "                            if (isFollowing) {"
    print "                                notificationService?.notifyNewFollower(video.authorName)"
    print "                            }"
    print "                        }"
    print "                    )"
    in_button = 1
    next
}
in_button == 1 && /                    \} \{/ {
    in_button = 2
    next
}
in_button == 2 && /                    \}/ {
    in_button = 0
    next
}
in_button {
    next
}
1' app/src/main/java/com/example/features/feed/ui/FeedScreen.kt > temp.kt && mv temp.kt app/src/main/java/com/example/features/feed/ui/FeedScreen.kt
