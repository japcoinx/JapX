package com.example

import com.example.core.navigation.DeepLinkRouter
import com.example.core.navigation.DeepLinkTarget
import com.example.core.navigation.Destinations
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DeepLinkRouterTest {

    @Test
    fun parsesCustomJapxSchemeLinks() {
        assertEquals(DeepLinkTarget.PagerTab(0), DeepLinkRouter.parse("japx://feed"))
        assertEquals(DeepLinkTarget.PagerTab(1), DeepLinkRouter.parse("japx://messages"))
        assertEquals(DeepLinkTarget.PagerTab(2), DeepLinkRouter.parse("japx://wallet"))
        assertEquals(DeepLinkTarget.PagerTab(3), DeepLinkRouter.parse("japx://profile"))
        assertEquals(
            DeepLinkTarget.Route("user_profile/japcoinx"),
            DeepLinkRouter.parse("japx://user/japcoinx")
        )
        assertEquals(
            DeepLinkTarget.Route("chat/alice%20smith"),
            DeepLinkRouter.parse("japx://chat/alice smith")
        )
        assertEquals(
            DeepLinkTarget.Route(Destinations.LIVESTREAM),
            DeepLinkRouter.parse("japx://live")
        )
    }

    @Test
    fun parsesVerifiedWebAppLinks() {
        assertEquals(DeepLinkTarget.PagerTab(0), DeepLinkRouter.parse("https://japx.app/"))
        assertEquals(
            DeepLinkTarget.Route("user_profile/creator_1"),
            DeepLinkRouter.parse("https://www.japx.app/u/creator_1")
        )
        assertEquals(
            DeepLinkTarget.Route(Destinations.MEDIA_STUDIO),
            DeepLinkRouter.parse("https://japx.app/studio")
        )
        assertEquals(
            DeepLinkTarget.Route("upload_video?record=true"),
            DeepLinkRouter.parse("https://japx.app/upload?record=true")
        )
        assertEquals(
            DeepLinkTarget.Route(Destinations.MARKETPLACE),
            DeepLinkRouter.parse("https://japx.app/marketplace")
        )
        assertEquals(
            DeepLinkTarget.Route(Destinations.DAO),
            DeepLinkRouter.parse("https://japx.app/dao")
        )
        assertEquals(
            DeepLinkTarget.Route(Destinations.JAP_ID),
            DeepLinkRouter.parse("https://japx.app/japid")
        )
        assertEquals(
            DeepLinkTarget.Route(Destinations.JAPX_CONNECT),
            DeepLinkRouter.parse("https://japx.app/connect")
        )
    }

    @Test
    fun ignoresUnknownDomainsAndBlankUris() {
        assertNull(DeepLinkRouter.parse(null))
        assertNull(DeepLinkRouter.parse(""))
        assertNull(DeepLinkRouter.parse("https://evil.example.com/wallet"))
        assertNull(DeepLinkRouter.parse("mailto:japcoinx@gmail.com"))
    }

    @Test
    fun digitalAssetLinksMatchesPackageAndPlaySigningCert() {
        val candidates = listOf(
            File("public/.well-known/assetlinks.json"),
            File("../public/.well-known/assetlinks.json"),
            File("JapX-AWS-Deployment-V1/well-known/assetlinks.json"),
            File("../JapX-AWS-Deployment-V1/well-known/assetlinks.json")
        )
        val existing = candidates.filter { it.exists() }
        assertTrue("Expected assetlinks.json to exist", existing.isNotEmpty())
        existing.forEach { file ->
            val content = file.readText()
            assertTrue(content.contains("delegate_permission/common.handle_all_urls"))
            assertTrue(content.contains("com.aistudio.japx.rxtz"))
            assertTrue(content.contains(DeepLinkRouter.PLAY_SIGNING_SHA256))
        }
    }
}
