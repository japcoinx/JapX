awk '
BEGIN { skip=0 }
/Text\(/ {
    if (skip == 0) {
        # Check if the next line is "text = video.description,"
        getline nextLine
        if (nextLine ~ /text = video.description,/) {
            print "                com.example.ui.components.HashtagText("
            print "                    text = video.description,"
            print "                    textColor = Slate200,"
            print "                    hashtagColor = Gold400,"
            print "                    fontSize = 12.sp,"
            print "                    lineHeight = 18.sp,"
            print "                    maxLines = 2,"
            print "                    onHashtagClick = onHashtagClick"
            print "                )"
            skip = 5 # skip the next 5 lines
            next
        } else {
            print $0
            print nextLine
            next
        }
    }
}
{
    if (skip > 0) {
        skip--
    } else {
        print $0
    }
}' app/src/main/java/com/example/features/feed/ui/FeedScreen.kt > temp.kt && mv temp.kt app/src/main/java/com/example/features/feed/ui/FeedScreen.kt
