package com.postpole.dartlane.engine

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class EnginePurityTest {
    @Test
    fun engineHasNoPlatformOrRandomImports() {
        val dir = listOf(
            "src/main/kotlin/com/postpole/dartlane/engine",
            "app/src/main/kotlin/com/postpole/dartlane/engine",
        ).map(::File).first { it.isDirectory }
        val files = dir.walkTopDown().filter { it.extension == "kt" }.toList()
        assertTrue("no engine files found", files.isNotEmpty())
        val banned = listOf("import android", "import androidx", "kotlin.random", "java.util.Random")
        for (file in files) {
            val text = file.readText()
            for (token in banned) {
                assertTrue("${file.name} contains '$token'", !text.contains(token))
            }
        }
    }
}
