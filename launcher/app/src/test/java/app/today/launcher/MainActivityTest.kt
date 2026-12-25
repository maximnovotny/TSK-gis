package app.today.launcher

import android.content.Intent
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Skutečná aktivita s manifestem, ViewModelem a systémovými službami. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [28, 35], qualifiers = "cs-rCZ-w411dp-h914dp-420dpi")
class MainActivityTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun `domu a zpet zaviraji prekryti`() {
        compose.onNodeWithContentDescription("Aplikace").performClick()
        compose.waitUntil(5_000) { visible("Hledat aplikaci") }
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitUntil(5_000) { !visible("Hledat aplikaci") }

        compose.onNodeWithText("Nastavit město").performClick()
        compose.waitUntil(5_000) { visible("Hledat město") }
        compose.activityRule.scenario.onActivity {
            androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
                .callActivityOnNewIntent(it, Intent(Intent.ACTION_MAIN))
        }
        compose.waitUntil(5_000) { !visible("Hledat město") }
    }

    @Test fun `stavovy radek jde prepnout`() {
        compose.onNodeWithText("Nastavit město").performClick()
        compose.onNodeWithText("Skrytý").performClick()
        compose.onNodeWithText("Zobrazený").assertExists()
    }

    private fun visible(description: String) =
        compose.onAllNodes(hasContentDescription(description)).fetchSemanticsNodes().isNotEmpty()
}
