awk '
/                                if \(success\) \{/ {
    print $0
    print "                                    android.widget.Toast.makeText(context, \"Sent ${selectedAmount.toInt()} JAP to ${video.authorName}\", android.widget.Toast.LENGTH_SHORT).show()"
    next
}
1' app/src/main/java/com/example/features/feed/ui/FeedScreen.kt > temp.kt && mv temp.kt app/src/main/java/com/example/features/feed/ui/FeedScreen.kt
