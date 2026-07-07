sed -i '/modifier = Modifier.padding(bottom = 8.dp)/d' app/src/main/java/com/example/features/feed/ui/FeedScreen.kt
sed -i 's/onHashtagClick = onHashtagClick/onHashtagClick = onHashtagClick,\n                    modifier = Modifier.padding(bottom = 8.dp)/g' app/src/main/java/com/example/features/feed/ui/FeedScreen.kt
