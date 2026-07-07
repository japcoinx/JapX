awk '
/import kotlinx.coroutines.delay/ {
    print $0
    print "import com.example.core.data.RecommendationEngine"
    print "import com.example.core.data.InteractionManager"
    next
}
/        return baseVideos.map \{ it.copy\(id = "\$\{it.id\}_page_\$page"\) \}/ {
    print "        val mapped = baseVideos.map { it.copy(id = \"${it.id}_page_$page\") }"
    print "        val prefs = InteractionManager.getUserPreferences()"
    print "        return RecommendationEngine.rankVideos(mapped, prefs)"
    next
}
1' app/src/main/java/com/example/services/video/VideoService.kt > temp.kt && mv temp.kt app/src/main/java/com/example/services/video/VideoService.kt
