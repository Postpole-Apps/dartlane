package com.postpole.dartlane.engine

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class EnginePurityTest {
    @Test fun noPlatformOrRandomImports() {
        val dir = listOf(
            File("src/main/kotlin/com/postpole/dartlane/engine"),
            File("app/src/main/kotlin/com/postpole/dartlane/engine"),
        ).first { it.isDirectory }
        val files = dir.walkTopDown().filter { it.extension == "kt" }.toList()
        assertTrue(files.isNotEmpty())
        val banned = listOf("import android", "import androidx", "kotlin.random", "java.util.Random")
        for (f in files) {
            for (line in f.readLines()) {
                for (b in banned) assertTrue("${f.name} contains '$b'", !line.contains(b))
            }
        }
    }
}
