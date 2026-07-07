awk '
/package com.example.features.chat.ui/ {
    print $0
    print "import androidx.compose.runtime.collectAsState"
    next
}
/val blockedUsers by androidx.compose.runtime.collectAsState\(com.example.core.data.BlockManager.blockedUsers\)/ {
    print "    val blockedUsers by com.example.core.data.BlockManager.blockedUsers.collectAsState()"
    next
}
1' app/src/main/java/com/example/features/chat/ui/ChatListScreen.kt > temp.kt && mv temp.kt app/src/main/java/com/example/features/chat/ui/ChatListScreen.kt
