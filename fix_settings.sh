awk '
/    if \(showDomainMarketplace\)/ {
    print "    if (showSettingsSheet) {"
    print "        val settingsSheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)"
    print "        SettingsBottomSheet("
    print "            onDismiss = { showSettingsSheet = false },"
    print "            sheetState = settingsSheetState"
    print "        )"
    print "    }"
    print ""
    print $0
    next
}
1' app/src/main/java/com/example/features/profile/ui/ProfileScreen.kt > temp.kt && mv temp.kt app/src/main/java/com/example/features/profile/ui/ProfileScreen.kt
