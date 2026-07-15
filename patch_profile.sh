awk '
/                    Text\("Domains"\)/ {
    print $0
    print "                }"
    print "                Button("
    print "                    onClick = onNavigateToJapXConnect,"
    print "                    colors = ButtonDefaults.buttonColors("
    print "                        containerColor = Emerald600,"
    print "                        contentColor = Slate50"
    print "                    ),"
    print "                    modifier = Modifier.weight(1f),"
    print "                    shape = RoundedCornerShape(8.dp)"
    print "                ) {"
    print "                    Icon(Icons.Default.Favorite, contentDescription = null, modifier = Modifier.size(16.dp))"
    print "                    Spacer(modifier = Modifier.width(4.dp))"
    print "                    Text(\"Connect\")"
    next
}
1' app/src/main/java/com/example/features/profile/ui/ProfileScreen.kt > temp.kt && mv temp.kt app/src/main/java/com/example/features/profile/ui/ProfileScreen.kt
