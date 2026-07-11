awk '
/    val coroutineScope = rememberCoroutineScope\(\)/ {
    print $0
    print "    val context = androidx.compose.ui.platform.LocalContext.current"
    next
}
/                                if \(success\) \{/ {
    print $0
    print "                                    android.widget.Toast.makeText(context, \"Purchased rights for ${asset.title}\", android.widget.Toast.LENGTH_SHORT).show()"
    next
}
1' app/src/main/java/com/example/features/marketplace/ui/MarketplaceScreen.kt > temp.kt && mv temp.kt app/src/main/java/com/example/features/marketplace/ui/MarketplaceScreen.kt
