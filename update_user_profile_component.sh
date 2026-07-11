awk '
/    bio: String,/ {
    print $0
    print "    websiteUrl: String? = null,"
    next
}
/import androidx.compose.ui.unit.sp/ {
    print $0
    print "import androidx.compose.ui.platform.LocalUriHandler"
    print "import androidx.compose.foundation.clickable"
    print "import androidx.compose.material.icons.filled.Link"
    next
}
/                lineHeight = 20.sp/ {
    print $0
    print "            )"
    print "            if (!websiteUrl.isNullOrEmpty()) {"
    print "                Spacer(modifier = Modifier.height(8.dp))"
    print "                val uriHandler = LocalUriHandler.current"
    print "                Row("
    print "                    verticalAlignment = Alignment.CenterVertically,"
    print "                    modifier = Modifier.clickable { uriHandler.openUri(websiteUrl) }"
    print "                ) {"
    print "                    Icon("
    print "                        imageVector = Icons.Default.Link,"
    print "                        contentDescription = \"Website\","
    print "                        tint = Gold400,"
    print "                        modifier = Modifier.size(16.dp)"
    print "                    )"
    print "                    Spacer(modifier = Modifier.width(4.dp))"
    print "                    Text("
    print "                        text = websiteUrl,"
    print "                        color = Gold400,"
    print "                        fontSize = 14.sp,"
    print "                        fontWeight = FontWeight.Medium"
    print "                    )"
    print "                }"
    print "            }"
    next_is_paren = 1
    next
}
/            \)/ {
    if (next_is_paren == 1) {
        next_is_paren = 0
        next
    }
    print $0
    next
}
1' app/src/main/java/com/example/features/profile/ui/UserProfileComponent.kt > temp.kt && mv temp.kt app/src/main/java/com/example/features/profile/ui/UserProfileComponent.kt
