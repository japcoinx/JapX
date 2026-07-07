awk '/\/\/ Top Status Bar/ {
    print "            // Search Filter Overlay"
    print "            if (searchQuery != null) {"
    print "                Row("
    print "                    modifier = Modifier.fillMaxWidth().background(Slate900.copy(alpha = 0.9f)).padding(horizontal = 16.dp, vertical = 12.dp),"
    print "                    verticalAlignment = Alignment.CenterVertically,"
    print "                    horizontalArrangement = Arrangement.SpaceBetween"
    print "                ) {"
    print "                    Text(\"Showing results for ${searchQuery}\", color = Slate50, fontSize = 14.sp, fontWeight = FontWeight.Bold)"
    print "                    IconButton(onClick = { searchQuery = null }, modifier = Modifier.size(24.dp)) {"
    print "                        Icon(Icons.Default.Close, contentDescription = \"Clear search\", tint = Slate400)"
    print "                    }"
    print "                }"
    print "            }"
    print $0
    next
} 1' app/src/main/java/com/example/features/feed/ui/FeedScreen.kt > temp.kt && mv temp.kt app/src/main/java/com/example/features/feed/ui/FeedScreen.kt
