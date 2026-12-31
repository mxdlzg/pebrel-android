package io.github.kuddev.pebrel.mobile.connection

import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class PaneFileTest {
    @Test fun requestPinsTheSshSourceAndRejectsLocalResponses() = runTest {
        val source = DesktopPane(2, 5, "shell", "/home", "tmux", "running", 3, "dev", tabId = "source")
        var count = 0
        val client = DesktopTabs({ method, params ->
            count++
            assertEquals("tab.open", method)
            assertEquals(2L, params.getLong("window_id"))
            assertEquals("/work/a.md", params.getString("path"))
            val ssh = params.getJSONObject("ssh")
            assertEquals(5L, ssh.getLong("pane_id"))
            assertEquals("source", ssh.getString("tab_id"))
            assertEquals("dev", ssh.getString("destination"))
            JSONObject("""{"action":{"tab_id":"doc"},"snapshot":{"windows":[{"id":2,"tabs":[
                {"tab_id":"doc","panes":[],"kind":"document","file":{"path":"/work/a.md","remote":${count == 1}}}
            ]}]}}""")
        }, { _, _ -> null })
        assertTrue(client.openFile(2, "/work/a.md", source).file?.remote == true)
        assertTrue(runCatching { client.openFile(2, "/work/a.md", source) }.exceptionOrNull() is DesktopRpcFailure)
        assertTrue(runCatching { client.openFile(3, "/work/a.md", source) }.isFailure)
        assertEquals(2, count)
    }
}
