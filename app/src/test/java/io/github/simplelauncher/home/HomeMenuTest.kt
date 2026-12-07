package io.github.simplelauncher.home

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.settings.Appearance
import io.github.simplelauncher.settings.GeneralSettings
import io.github.simplelauncher.ui.LocalAppearance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class HomeMenuTest {

    @get:Rule val rule = createComposeRule()

    private val calls = mutableListOf<String>()

    /** [atDp] is the long-press point in dp; HomeMenu takes it in px. */
    private fun show(atDp: Offset = Offset(160f, 400f), locked: Boolean = false) {
        rule.setContent {
            CompositionLocalProvider(LocalAppearance provides Appearance(general = GeneralSettings(lockLayout = locked))) {
                HomeMenu(
                    at = atDp * rule.density.density,
                    onDismiss = { calls += "dismiss" },
                    onWidgets = { calls += "widgets" },
                    onWallpaper = { calls += "wallpaper" },
                    onSettings = { calls += "settings" },
                )
            }
        }
        rule.waitForIdle()
    }

    @Test fun showsThreeOptionsInOrder() {
        show()
        val lefts = listOf("Widgets", "Wallpaper", "Settings").map { rule.onNodeWithText(it).getUnclippedBoundsInRoot().left }
        assertEquals(lefts.sorted(), lefts)
        assertEquals(3, lefts.distinct().size)
    }

    @Test fun wallpaperCallsDismissThenAction() {
        show()
        rule.onNodeWithText("Wallpaper").performClick()
        assertEquals(listOf("dismiss", "wallpaper"), calls)
    }

    @Test fun widgetsAndSettingsCallTheirActions() {
        show()
        rule.onNodeWithText("Widgets").performClick()
        rule.onNodeWithText("Settings").performClick()
        assertEquals(listOf("dismiss", "widgets", "dismiss", "settings"), calls)
    }

    @Test fun tapOutsideDismisses() {
        show()
        rule.onRoot().performTouchInput { click(Offset(5f, 5f)) }
        assertEquals(listOf("dismiss"), calls)
    }

    @Test fun cardSitsAboveFinger() {
        show(Offset(160f, 400f))
        val card = rule.onNodeWithTag(HOME_MENU_CARD).getUnclippedBoundsInRoot()
        assertTrue("card bottom ${card.bottom} above finger", card.bottom < 400.dp)
        assertTrue("card spans the finger: ${card.left}..${card.right}", card.left < 160.dp && card.right > 160.dp)
    }

    @Test fun cardOpensBelowNearTop() {
        show(Offset(160f, 20f))
        val card = rule.onNodeWithTag(HOME_MENU_CARD).getUnclippedBoundsInRoot()
        assertTrue("card top ${card.top} below finger", card.top > 20.dp)
    }

    @Test fun cardIsCentredOnFinger() {
        show(Offset(160f, 400f))
        val card = rule.onNodeWithTag(HOME_MENU_CARD).getUnclippedBoundsInRoot()
        val centre = (card.left + card.right) / 2
        assertTrue("card centre $centre near finger at 160dp", centre > 158.dp && centre < 162.dp)
    }

    @Test fun lockedCardFollowsFingerToTheRight() {
        show(Offset(250f, 400f), locked = true)
        val card = rule.onNodeWithTag(HOME_MENU_CARD).getUnclippedBoundsInRoot()
        assertTrue("two-button card ${card.left}..${card.right} reaches the finger at 250dp", card.left > 50.dp && card.right > 250.dp)
    }

    @Test fun tapBetweenButtonsKeepsMenuOpen() {
        show()
        val card = rule.onNodeWithTag(HOME_MENU_CARD).getUnclippedBoundsInRoot()
        val d = rule.density.density
        rule.onRoot().performTouchInput { click(Offset((card.left.value + 3f) * d, ((card.top.value + card.bottom.value) / 2) * d)) }
        assertEquals(emptyList<String>(), calls)
    }
}
