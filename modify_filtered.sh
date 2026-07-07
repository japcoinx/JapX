sed -i 's/} else if (videos.isNotEmpty()) {/} else if (filteredVideos.isNotEmpty()) {/g' app/src/main/java/com/example/features/feed/ui/FeedScreen.kt
sed -i 's/videos = videos,/videos = filteredVideos,/g' app/src/main/java/com/example/features/feed/ui/FeedScreen.kt
