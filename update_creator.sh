awk '
/fun CreatePostTab\(\)/ {
    print $0
    print "    val context = androidx.compose.ui.platform.LocalContext.current"
    next
}
/            onClick = \{\},/ {
    if (next_is_publish == 1) {
        print "            onClick = {"
        print "                android.widget.Toast.makeText(context, \"Post published successfully!\", android.widget.Toast.LENGTH_SHORT).show()"
        print "                hasMedia = false"
        print "                musicCopyrightAccepted = false"
        print "            },"
        next_is_publish = 0
        next
    }
    print $0
    next
}
/            enabled = !hasMedia \|\| musicCopyrightAccepted,/ {
    print $0
    next
}
/        if \(hasMedia\) \{/ {
    next_is_publish = 1
    print $0
    next
}
1' app/src/main/java/com/example/features/creator/ui/CreatorScreen.kt > temp.kt && mv temp.kt app/src/main/java/com/example/features/creator/ui/CreatorScreen.kt
