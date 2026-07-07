awk '
/import androidx.compose.ui.text.font.FontWeight/ {
    print $0
    print "import androidx.compose.ui.text.style.TextOverflow"
    print "import androidx.compose.animation.animateContentSize"
    print "import androidx.compose.material.icons.filled.TrendingUp"
    next
}
/    var isFetchingNextPage by remember { mutableStateOf\(false\) }/ {
    print $0
    print "    val topHashtags = remember(videos) {"
    print "        videos.flatMap { video ->"
    print "            Regex(\"#\\\\w+\").findAll(video.description).map { it.value }.toList()"
    print "        }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(5).map { it.key }"
    print "    }"
    next
}
/        \/\/ Overlaid UI Elements/ {
    print "        TrendingHashtagsSidebar("
    print "            trendingHashtags = topHashtags,"
    print "            onHashtagClick = { searchQuery = it },"
    print "            modifier = Modifier.align(Alignment.CenterStart).padding(bottom = 100.dp)"
    print "        )"
    print ""
    print $0
    next
}
1' app/src/main/java/com/example/features/feed/ui/FeedScreen.kt > temp.kt && mv temp.kt app/src/main/java/com/example/features/feed/ui/FeedScreen.kt
