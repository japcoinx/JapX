awk '
/            \/\/ Search Filter Overlay/ {
    print "            // Search Bar"
    print "            Box("
    print "                modifier = Modifier"
    print "                    .fillMaxWidth()"
    print "                    .statusBarsPadding()"
    print "                    .padding(horizontal = 16.dp, vertical = 8.dp)"
    print "            ) {"
    print "                OutlinedTextField("
    print "                    value = searchQuery ?: \"\","
    print "                    onValueChange = { searchQuery = if (it.isEmpty()) null else it },"
    print "                    placeholder = { Text(\"Search by username or Jap ID\", color = Slate400, fontSize = 14.sp) },"
    print "                    modifier = Modifier.fillMaxWidth().height(50.dp),"
    print "                    colors = OutlinedTextFieldDefaults.colors("
    print "                        focusedContainerColor = Slate900.copy(alpha = 0.6f),"
    print "                        unfocusedContainerColor = Slate900.copy(alpha = 0.4f),"
    print "                        focusedBorderColor = Gold500,"
    print "                        unfocusedBorderColor = Slate700.copy(alpha = 0.5f),"
    print "                        focusedTextColor = Slate50,"
    print "                        unfocusedTextColor = Slate50"
    print "                    ),"
    print "                    shape = RoundedCornerShape(25.dp),"
    print "                    leadingIcon = { Icon(androidx.compose.material.icons.Icons.Default.Search, contentDescription = \"Search\", tint = Slate400) },"
    print "                    trailingIcon = {"
    print "                        if (!searchQuery.isNullOrEmpty()) {"
    print "                            IconButton(onClick = { searchQuery = null }, modifier = Modifier.size(20.dp)) {"
    print "                                Icon(Icons.Default.Close, contentDescription = \"Clear\", tint = Slate400)"
    print "                            }"
    print "                        }"
    print "                    },"
    print "                    singleLine = true"
    print "                )"
    print "            }"
    skip = 1
    next
}
/            \/\/ Top Status Bar/ {
    if (skip == 1) {
        skip = 0
    }
    print $0
    next
}
{
    if (skip == 1) {
        next
    }
    print $0
}
' app/src/main/java/com/example/features/feed/ui/FeedScreen.kt > temp.kt && mv temp.kt app/src/main/java/com/example/features/feed/ui/FeedScreen.kt
