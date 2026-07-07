awk '
/Text\("Download", color = Slate300, fontSize = 11.sp, fontWeight = FontWeight.Bold\)/ {
    print $0
    print "                    }"
    print "                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { "
    print "                        android.widget.Toast.makeText(androidx.compose.ui.platform.LocalContext.current, \"Content reported\", android.widget.Toast.LENGTH_SHORT).show()"
    print "                    }) {"
    print "                        Text(\"🚩\", fontSize = 16.sp)"
    print "                        Spacer(modifier = Modifier.width(4.dp))"
    print "                        Text(\"Report\", color = Slate300, fontSize = 11.sp, fontWeight = FontWeight.Bold)"
    skip = 1
    next
}
{
    if (skip == 1 && /}/) {
        print $0
        skip = 0
        next
    }
    if (skip == 0) {
        print $0
    }
}' app/src/main/java/com/example/features/feed/ui/FeedScreen.kt > temp.kt && mv temp.kt app/src/main/java/com/example/features/feed/ui/FeedScreen.kt
