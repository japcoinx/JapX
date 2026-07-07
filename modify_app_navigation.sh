awk '
/com.example.features.chat.ui.ChatScreen\(/ {
    print "            val context = androidx.compose.ui.platform.LocalContext.current"
    print "            val database = androidx.compose.runtime.remember { com.example.core.data.AppDatabase.getDatabase(context) }"
    print "            val repository = androidx.compose.runtime.remember { com.example.core.data.ChatRepository(database.chatDao()) }"
    print "            val viewModel: com.example.features.chat.ui.ChatViewModel = androidx.lifecycle.viewmodel.compose.viewModel(factory = com.example.features.chat.ui.ChatViewModelFactory(repository))"
    print $0
    next
}
/                contactName = creatorName,/ {
    print $0
    print "                viewModel = viewModel,"
    next
}
1' app/src/main/java/com/example/core/navigation/AppNavigation.kt > temp.kt && mv temp.kt app/src/main/java/com/example/core/navigation/AppNavigation.kt
