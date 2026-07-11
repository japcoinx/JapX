awk '
/    val filteredVideos = remember\(videos, searchQuery\) \{/ {
    print $0
    print "        if (searchQuery.isNullOrEmpty()) videos else videos.filter { it.description.contains(searchQuery!!, ignoreCase = true) || it.authorName.contains(searchQuery!!, ignoreCase = true) }"
    skip = 1
    next
}
/    \}/ {
    if (skip == 1) {
        print $0
        skip = 0
        next
    }
    print $0
    next
}
1' app/src/main/java/com/example/features/feed/ui/FeedScreen.kt > temp.kt && mv temp.kt app/src/main/java/com/example/features/feed/ui/FeedScreen.kt
