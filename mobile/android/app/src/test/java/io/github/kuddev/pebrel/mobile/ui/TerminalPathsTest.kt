package io.github.kuddev.pebrel.mobile.ui

import org.junit.Assert.*
import org.junit.Test

class TerminalPathsTest {
    @Test fun extractsLocationsAndBoundsTheList() {
        assertEquals(listOf("src/main.kt", "./chart.png", "/home/论文.md"),
            TerminalPaths.scan("输出：/home/论文.md， (./chart.png) src/main.kt:11:4"))
        assertEquals(listOf("D:\\my files\\实验.md", "C:\\src\\a.py"),
            TerminalPaths.scan("C:\\src\\a.py:4 \"D:\\my files\\实验.md\""))
        assertEquals(listOf("a.md", "b.md"), TerminalPaths.scan("a.md b.md a.md"))
        assertEquals(40, TerminalPaths.scan((1..200).joinToString(" ") { "f$it.md" }).size)
    }

    @Test fun requiresCompatibleBase() {
        assertEquals("D:\\src\\lib\\main.kt", TerminalPaths.resolve("lib/main.kt", "D:\\src", false))
        assertEquals("/home/me/src/a.py", TerminalPaths.resolve("src/a.py", "/home/me", true))
        assertEquals("/tmp/a.png", TerminalPaths.resolve("/tmp/a.png", "", true))
        assertNull(TerminalPaths.resolve("foo.md", "", true))
        assertNull(TerminalPaths.resolve("/tmp/a", "C:\\src", false))
        assertNull(TerminalPaths.resolve("D:\\a.txt", "/tmp", true))
        assertNull(TerminalPaths.resolve("a.txt", "D:\\src", true))
    }

    @Test fun ignoresNetworkPathsUrlsAndControlCharacters() {
        assertTrue(TerminalPaths.scan("https://example.org/file.md //host/a.md \\\\host\\f.md").isEmpty())
        for (value in listOf("a\nb.md", "file:///tmp/x", "\\\\host\\share", "//host/path", "x:abc.md")) {
            assertNull(TerminalPaths.resolve(value, "C:\\project", false))
        }
    }
}
