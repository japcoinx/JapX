awk '
/detectTapGestures\(/ {
    print $0
    next
}
/onDoubleTap = \{ offset ->/ {
    print $0
    print "                            com.example.core.data.InteractionManager.logInteraction(video.id, com.example.core.data.InteractionType.LIKE, video.authorName, video.description)"
    next
}
/                            isLiked = !isLiked/ {
    print $0
    print "                            if (isLiked) {"
    print "                                com.example.core.data.InteractionManager.logInteraction(video.id, com.example.core.data.InteractionType.LIKE, video.authorName, video.description)"
    print "                            }"
    next
}
1' app/src/main/java/com/example/features/feed/ui/FeedScreen.kt > temp.kt && mv temp.kt app/src/main/java/com/example/features/feed/ui/FeedScreen.kt
