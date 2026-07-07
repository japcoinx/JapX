awk '
/^fun DashboardTab\(\) \{/ {
    print "@Composable"
    print "fun DashboardTab() {"
    print "    var showBoostDialog by remember { mutableStateOf(false) }"
    print "    var selectedPostToBoost by remember { mutableStateOf(\"\") }"
    next
}
/                        Text\("Views", color = Slate400, fontSize = 12.sp\)/ {
    print $0
    print "                    }"
    print "                    Spacer(modifier = Modifier.width(8.dp))"
    print "                    IconButton(onClick = { "
    print "                        selectedPostToBoost = \"Post \\\"Exclusive NFT Drop\\\"\""
    print "                        showBoostDialog = true "
    print "                    }) {"
    print "                        Icon(Icons.Default.RocketLaunch, contentDescription = \"Boost Post\", tint = Gold400)"
    next
}
/        item \{ Spacer\(modifier = Modifier.height\(100.dp\)\) \}/ {
    print $0
    print "    }"
    print ""
    print "    if (showBoostDialog) {"
    print "        BoostPostDialog("
    print "            postTitle = selectedPostToBoost,"
    print "            onDismiss = { showBoostDialog = false }"
    print "        )"
    next
}
1' app/src/main/java/com/example/features/creator/ui/CreatorScreen.kt > temp.kt && mv temp.kt app/src/main/java/com/example/features/creator/ui/CreatorScreen.kt
