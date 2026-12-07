package com.example

import com.example.core.data.SocialProfileRepository
import com.example.core.data.VideoEntity
import com.example.core.data.toVideoModel
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SocialProfileFollowTest {

    @Before
    fun setUp() {
        SocialProfileRepository.resetForTest()
    }

    @After
    fun tearDown() {
        SocialProfileRepository.resetForTest()
    }

    @Test
    fun `saveProfile and addLink normalize and persist profile edits and links`() = runTest {
        val saved = SocialProfileRepository.saveProfile(
            displayName = "  JapX Founder  ",
            bio = "Building real-time social + Web3",
            profilePicture = "https://example.com/avatar.jpg",
            accountType = "Creator",
            bioLinks = listOf("japx.app", "  ", "https://docs.japx.app", "japx.app")
        )

        assertEquals("JapX Founder", saved.displayName)
        assertEquals("Building real-time social + Web3", saved.bio)
        assertEquals(listOf("https://japx.app", "https://docs.japx.app"), saved.bioLinks)
        assertTrue(saved.lastSavedAt > 0L)

        val addedValid = SocialProfileRepository.addLink("studio.japx.app")
        assertTrue(addedValid)
        assertEquals(
            listOf("https://japx.app", "https://docs.japx.app", "https://studio.japx.app"),
            SocialProfileRepository.profileState.value.bioLinks
        )

        val addedInvalid = SocialProfileRepository.addLink("not_a_domain")
        assertFalse(addedInvalid)

        SocialProfileRepository.removeLink("https://docs.japx.app")
        assertEquals(
            listOf("https://japx.app", "https://studio.japx.app"),
            SocialProfileRepository.profileState.value.bioLinks
        )
    }

    @Test
    fun `seedFromVideos and toggleFollow keep following list, handles, and creator counts synced in real time`() = runTest {
        val v1 = VideoEntity(
            id = "v1",
            videoUri = "https://example.com/1.mp4",
            authorName = "Aris.Crypto",
            description = "Crypto deep dive",
            likesCount = 12_000,
            isFollowingAuthor = true
        ).toVideoModel()
        val v2 = VideoEntity(
            id = "v2",
            videoUri = "https://example.com/2.mp4",
            authorName = "Jap.Community",
            description = "Web3 community update",
            likesCount = 6_000,
            isFollowingAuthor = false
        ).toVideoModel()

        SocialProfileRepository.seedFromVideos(listOf(v1, v2))

        assertTrue(SocialProfileRepository.isFollowing("Aris.Crypto"))
        assertTrue(SocialProfileRepository.isFollowing("@aris.crypto"))
        assertFalse(SocialProfileRepository.isFollowing("Jap.Community"))
        assertEquals(1, SocialProfileRepository.following.value.size)

        val nowFollowing = SocialProfileRepository.toggleFollow("Jap.Community")
        assertTrue(nowFollowing)
        assertTrue(SocialProfileRepository.isFollowing("Jap.Community"))
        assertEquals(2, SocialProfileRepository.following.value.size)

        val creatorResolved = SocialProfileRepository.resolveCreatorProfile("Jap.Community", listOf(v1, v2))
        assertEquals("@Jap.Community", creatorResolved.handle)
        assertTrue(creatorResolved.followersCount >= 501)

        val afterUnfollow = SocialProfileRepository.toggleFollow("@jap.community")
        assertFalse(afterUnfollow)
        assertFalse(SocialProfileRepository.isFollowing("Jap.Community"))
        assertEquals(1, SocialProfileRepository.following.value.size)
    }
}
