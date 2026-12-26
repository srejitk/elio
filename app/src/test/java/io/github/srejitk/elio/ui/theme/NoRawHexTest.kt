package io.github.srejitk.elio.ui.theme

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class NoRawHexTest {
    @Test
    fun noRawHex() {
        val root = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }
        val offenders = root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { !it.invariantSeparatorsPath.contains("/ui/theme/") }
            .filter { f -> f.readLines().any { it.contains("Color(0x") } }
            .map { it.invariantSeparatorsPath }
            .toList()
        assertTrue("Raw Color(0x outside ui/theme: $offenders", offenders.isEmpty())
    }
}
