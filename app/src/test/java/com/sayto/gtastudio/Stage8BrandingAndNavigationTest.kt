package com.sayto.gtastudio

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.R
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Stage8BrandingAndNavigationTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `supplied branding drawables and launcher mipmaps decode cleanly`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val splash = BitmapFactory.decodeResource(ctx.resources, R.drawable.sayto_brand_splash)
        val internalBg = BitmapFactory.decodeResource(ctx.resources, R.drawable.sayto_internal_bg)
        val launcherArt = BitmapFactory.decodeResource(ctx.resources, R.drawable.ic_launcher_foreground_art)

        assertNotNull(splash)
        assertNotNull(internalBg)
        assertNotNull(launcherArt)
        assertTrue(splash.width >= 256 && splash.height >= 256)
        assertTrue(internalBg.width >= 256 && internalBg.height >= 512)
        assertTrue(launcherArt.width >= 256 && launcherArt.height >= 256)
    }

    @Test
    fun `dashboard renders brand hero card and navigates to World Studio via More sheet`() {
        composeTestRule.onNodeWithTag("dashboard_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_brand_hero_card").assertIsDisplayed()

        composeTestRule.onNodeWithTag("nav_more").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("more_open_world_studio").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("world_studio_screen").assertIsDisplayed()
    }
}
