awk '/\/\/ Chat List/ {
    print "            // Livestream Rewards Tracker"
    print "            Card("
    print "                modifier = Modifier.fillMaxWidth(0.75f).padding(bottom = 8.dp),"
    print "                colors = CardDefaults.cardColors(containerColor = Slate900.copy(alpha = 0.85f)),"
    print "                border = androidx.compose.foundation.BorderStroke(1.dp, Gold500.copy(alpha = 0.5f)),"
    print "                shape = RoundedCornerShape(16.dp)"
    print "            ) {"
    print "                Column(modifier = Modifier.padding(12.dp)) {"
    print "                    Row(verticalAlignment = Alignment.CenterVertically) {"
    print "                        Icon(Icons.Default.Stars, contentDescription = \"Rewards\", tint = Gold400, modifier = Modifier.size(16.dp))"
    print "                        Spacer(modifier = Modifier.width(6.dp))"
    print "                        Text(\"Rewards Tracker (Solana)\", color = Slate300, fontSize = 12.sp, fontWeight = FontWeight.Bold)"
    print "                    }"
    print "                    Spacer(modifier = Modifier.height(4.dp))"
    print "                    Row(verticalAlignment = Alignment.CenterVertically) {"
    print "                        Text(\"${String.format(\"%.1f\", earnedJap)} JAP\", color = Gold400, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)"
    print "                    }"
    print "                }"
    print "            }"
    print ""
    print $0
    next
} 1' app/src/main/java/com/example/features/livestream/ui/LivestreamInteraction.kt > temp.kt && mv temp.kt app/src/main/java/com/example/features/livestream/ui/LivestreamInteraction.kt
