awk '
/import androidx.compose.ui.text.font.FontWeight/ {
    print "import androidx.compose.material.icons.filled.Mic"
    print "import androidx.compose.material.icons.filled.PlayArrow"
    print "import androidx.compose.material.icons.filled.Stop"
    print "import androidx.compose.animation.core.animateFloatAsState"
    print "import androidx.compose.foundation.gestures.detectTapGestures"
    print "import androidx.compose.ui.input.pointer.pointerInput"
    print "import kotlinx.coroutines.delay"
    print $0
    next
}
/data class Message\(/ {
    print $0
    next
}
/val isEncrypted: Boolean = true,/ {
    print $0
    print "    val isVoiceNote: Boolean = false,"
    print "    val voiceNoteDuration: String = \"\","
    next
}
/var messageText by remember/ {
    print "    var isRecording by remember { mutableStateOf(false) }"
    print "    var recordingDuration by remember { mutableStateOf(0) }"
    print "    LaunchedEffect(isRecording) {"
    print "        while (isRecording) {"
    print "            delay(1000)"
    print "            recordingDuration++"
    print "        }"
    print "    }"
    print $0
    next
}
/                            placeholder = \{ Text\("Encrypted DM...", color = Slate400\) \},/ {
    print "                            placeholder = {"
    print "                                if (isRecording) {"
    print "                                    val mins = recordingDuration / 60"
    print "                                    val secs = recordingDuration % 60"
    print "                                    Text(\"Recording... %d:%02d\".format(mins, secs), color = Emerald400)"
    print "                                } else {"
    print "                                    Text(\"Encrypted DM...\", color = Slate400)"
    print "                                }"
    print "                            },"
    print "                            enabled = !isRecording,"
    next
}
/                        Spacer\(modifier = Modifier.width\(8.dp\)\)/ {
    print $0
    print "                        val isMic = messageText.isBlank()"
    print "                        val scale by animateFloatAsState(if (isRecording) 1.2f else 1f)"
    print "                        Box("
    print "                            modifier = Modifier"
    print "                                .size(48.dp)"
    print "                                .scale(scale)"
    print "                                .background(if (isRecording) Emerald500 else Gold600, CircleShape)"
    print "                                .pointerInput(isMic) {"
    print "                                    if (isMic) {"
    print "                                        detectTapGestures("
    print "                                            onPress = {"
    print "                                                isRecording = true"
    print "                                                recordingDuration = 0"
    print "                                                tryAwaitRelease()"
    print "                                                isRecording = false"
    print "                                                if (recordingDuration > 0) {"
    print "                                                    val mins = recordingDuration / 60"
    print "                                                    val secs = recordingDuration % 60"
    print "                                                    viewModel.sendMessage(contactName, \"[VOICE_NOTE] %d:%02d\".format(mins, secs), true)"
    print "                                                }"
    print "                                                recordingDuration = 0"
    print "                                            }"
    print "                                        )"
    print "                                    }"
    print "                                },"
    print "                            contentAlignment = Alignment.Center"
    print "                        ) {"
    print "                            if (isMic) {"
    print "                                Icon(Icons.Default.Mic, contentDescription = \"Record\", tint = Slate50)"
    print "                            } else {"
    print "                                IconButton(onClick = {"
    print "                                    viewModel.sendMessage(contactName, messageText, true)"
    print "                                    messageText = \"\""
    print "                                }) {"
    print "                                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = \"Send\", tint = Slate50)"
    print "                                }"
    print "                            }"
    print "                        }"
    skip_icon_button = 1
    next
}
/                        IconButton\(/ {
    if (skip_icon_button == 1) {
        skip_icon_button_level = 1
        next
    }
}
/                        \)/ {
    if (skip_icon_button_level == 1) {
        next
    }
}
/                        \} \{/ {
    if (skip_icon_button_level == 1) {
        next
    }
}
/                            Icon\(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = Slate50\)/ {
    if (skip_icon_button_level == 1) {
        next
    }
}
/                        \}/ {
    if (skip_icon_button_level == 1) {
        skip_icon_button_level = 0
        skip_icon_button = 0
        next
    }
    print $0
    next
}
/                MessageBubble\(message = Message\(/ {
    print "                val isVoice = entity.text.startsWith(\"[VOICE_NOTE]\")"
    print "                val text = if (isVoice) \"\" else entity.text"
    print "                val duration = if (isVoice) entity.text.removePrefix(\"[VOICE_NOTE]\").trim() else \"\""
    print "                MessageBubble(message = Message("
    next
}
/                    text = entity.text,/ {
    print "                    text = text,"
    next
}
/                    status = status/ {
    print "                    status = status,"
    print "                    isVoiceNote = isVoice,"
    print "                    voiceNoteDuration = duration"
    next
}
1' app/src/main/java/com/example/features/chat/ui/ChatScreen.kt > temp.kt && mv temp.kt app/src/main/java/com/example/features/chat/ui/ChatScreen.kt
