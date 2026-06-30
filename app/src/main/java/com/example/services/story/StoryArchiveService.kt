package com.example.services.story

import android.content.Context
import android.content.SharedPreferences
import com.example.features.feed.ui.StoryModel
import org.json.JSONArray
import org.json.JSONObject

data class ArchivedStory(
    val id: String,
    val authorName: String,
    val authorImageUrl: String,
    val isCloseFriends: Boolean,
    val timestamp: Long
)

class StoryArchiveService(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("story_archive", Context.MODE_PRIVATE)

    fun archiveStory(story: StoryModel) {
        val currentJson = prefs.getString("archived_stories", "[]") ?: "[]"
        try {
            val jsonArray = JSONArray(currentJson)
            val newStory = JSONObject().apply {
                put("id", story.id)
                put("authorName", story.authorName)
                put("authorImageUrl", story.authorImageUrl)
                put("isCloseFriends", story.isCloseFriends)
                put("timestamp", System.currentTimeMillis())
            }
            jsonArray.put(newStory)
            prefs.edit().putString("archived_stories", jsonArray.toString()).apply()
        } catch (e: Exception) {
            val jsonArray = JSONArray()
            val newStory = JSONObject().apply {
                put("id", story.id)
                put("authorName", story.authorName)
                put("authorImageUrl", story.authorImageUrl)
                put("isCloseFriends", story.isCloseFriends)
                put("timestamp", System.currentTimeMillis())
            }
            jsonArray.put(newStory)
            prefs.edit().putString("archived_stories", jsonArray.toString()).apply()
        }
    }

    fun getArchivedStories(): List<ArchivedStory> {
        val currentJson = prefs.getString("archived_stories", "[]") ?: "[]"
        val list = mutableListOf<ArchivedStory>()
        try {
            val jsonArray = JSONArray(currentJson)
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                list.add(
                    ArchivedStory(
                        id = obj.getString("id"),
                        authorName = obj.getString("authorName"),
                        authorImageUrl = obj.getString("authorImageUrl"),
                        isCloseFriends = obj.getBoolean("isCloseFriends"),
                        timestamp = obj.getLong("timestamp")
                    )
                )
            }
        } catch (e: Exception) {
            // ignore
        }
        return list
    }
}
