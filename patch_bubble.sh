awk '
/                Text\(/ {
    print "                if (message.isVoiceNote) {"
    print "                    Row(verticalAlignment = Alignment.CenterVertically) {"
    print "                        Icon(Icons.Default.PlayArrow, contentDescription = \"Play\", tint = Slate50, modifier = Modifier.size(24.dp))"
    print "                        Spacer(modifier = Modifier.width(8.dp))"
    print "                        Box(modifier = Modifier.weight(1f, fill = false).widthIn(min = 100.dp, max = 200.dp).height(4.dp).background(Slate400, CircleShape)) {"
    print "                            Box(modifier = Modifier.fillMaxHeight().fillMaxWidth(0.3f).background(Slate50, CircleShape))"
    print "                        }"
    print "                        Spacer(modifier = Modifier.width(8.dp))"
    print "                        Text(message.voiceNoteDuration, color = Slate50, fontSize = 12.sp, fontWeight = FontWeight.Bold)"
    print "                    }"
    print "                } else {"
    print $0
    next
}
/                    fontSize = 15.sp/ {
    print $0
    next
}
/                \)/ {
    if (in_text_block == 1) {
        print $0
        print "                }"
        in_text_block = 0
        next
    }
    print $0
    next
}
/                    text = message.text,/ {
    in_text_block = 1
    print $0
    next
}
1' app/src/main/java/com/example/features/chat/ui/ChatScreen.kt > temp.kt && mv temp.kt app/src/main/java/com/example/features/chat/ui/ChatScreen.kt
