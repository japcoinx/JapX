awk '
/Text\("💬", fontSize = 20.sp\)/ {
    print $0
    next
}
/onClick = \{ \},/ {
    if (in_comment == 1) {
        print "                        onClick = { "
        print "                            com.example.core.data.InteractionManager.logInteraction(video.id, com.example.core.data.InteractionType.COMMENT, video.authorName, video.description)"
        print "                        },"
        in_comment = 0
        next
    }
    if (in_repost == 1) {
        print "                        onClick = { "
        print "                            com.example.core.data.InteractionManager.logInteraction(video.id, com.example.core.data.InteractionType.SHARE, video.authorName, video.description)"
        print "                        },"
        in_repost = 0
        next
    }
    print $0
    next
}
/Column\(horizontalAlignment = Alignment.CenterHorizontally\) \{/ {
    print $0
    in_col = 1
    next
}
/IconButton\(/ {
    print $0
    if (in_col == 1) {
        if (last_col_type == "comment") {
            in_comment = 1
        } else if (last_col_type == "repost") {
            in_repost = 1
        }
    }
    next
}
/Text\(video.comments/ {
    last_col_type = "repost" # next one is repost
    print $0
    next
}
/Text\(video.likes/ {
    last_col_type = "comment" # next one is comment
    print $0
    next
}
1' app/src/main/java/com/example/features/feed/ui/FeedScreen.kt > temp.kt && mv temp.kt app/src/main/java/com/example/features/feed/ui/FeedScreen.kt
