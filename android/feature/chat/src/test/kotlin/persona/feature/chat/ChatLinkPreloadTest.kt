package persona.feature.chat

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CompletableDeferred
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import persona.core.contracts.LarkFeatures

/** The pages loaded ahead for a chat's links, in a real activity that leaves the screen and comes back. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ChatLinkPreloadTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val link = "https://example.invalid/articles/ahead"
    private val pool by lazy {
        ChatWebViewPool(rule.activity, NoWebFeatures) { RecordingWebView(it) }.also {
            // Loading ahead waits for the engine, which starts on a thread of its own; here it counts as started.
            val _ = ReflectionHelpers.getField<CompletableDeferred<Unit>>(it, "startup").complete(Unit)
        }
    }

    @After fun close() = pool.destroy()

    private fun loadedAhead(): RecordingWebView {
        rule.waitUntil("a page loaded ahead", 5_000) { pool.existing(link) != null }
        return pool.existing(link) as RecordingWebView
    }

    @Test fun offTheScreenNothingIsKeptOrLoadedAheadUntilTheAppIsBack() {
        val scenario = rule.activityRule.scenario
        rule.setContent {
            val lifecycle = LocalLifecycleOwner.current.lifecycle
            ChatLinkHostEffects(pool, rule.activity, lifecycle, url = null) {}
            val state by lifecycle.currentStateAsState()
            ChatLinkPrefetch(listOf(link), isScrolling = false, scrolling = null, state, pool, mutableStateOf(null), LarkFeatures.All, manager = null)
        }
        val first = loadedAhead()

        // Leaving pauses the activity some time before it stops it, which begins the wait before loading anew.
        scenario.moveToState(Lifecycle.State.STARTED)
        rule.mainClock.advanceTimeBy(300)
        assertEquals(0, first.destroyCalls)
        scenario.moveToState(Lifecycle.State.CREATED)
        assertEquals(1, first.destroyCalls)
        rule.mainClock.advanceTimeBy(5_000)
        rule.waitForIdle()
        assertNull(pool.existing(link))

        scenario.moveToState(Lifecycle.State.RESUMED)
        assertEquals(0, loadedAhead().destroyCalls)
    }
}
