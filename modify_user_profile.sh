awk '
/\/\/ Video Gallery/ {
    print "        // Action Buttons"
    print "        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {"
    print "            Button("
    print "                onClick = { /* Follow action */ },"
    print "                modifier = Modifier.weight(1f).height(40.dp),"
    print "                colors = ButtonDefaults.buttonColors(containerColor = Gold500, contentColor = Slate950),"
    print "                shape = RoundedCornerShape(8.dp)"
    print "            ) {"
    print "                Text(\"Follow\", fontWeight = FontWeight.Bold)"
    print "            }"
    print "            Button("
    print "                onClick = onMessageClick,"
    print "                modifier = Modifier.weight(1f).height(40.dp),"
    print "                colors = ButtonDefaults.buttonColors(containerColor = Slate800, contentColor = Slate50),"
    print "                shape = RoundedCornerShape(8.dp)"
    print "            ) {"
    print "                Text(\"Message\", fontWeight = FontWeight.Bold)"
    print "            }"
    print "        }"
    print "        Spacer(modifier = Modifier.height(24.dp))"
    print $0
    next
} 1' app/src/main/java/com/example/features/profile/ui/UserProfileComponent.kt > temp.kt && mv temp.kt app/src/main/java/com/example/features/profile/ui/UserProfileComponent.kt
