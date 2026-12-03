package com.postpole.dartlane

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CopyRulesTest {
    // Patterns stay escaped so this file doesn't trip its own scan.
    private val banned = listOf(
        "arrow",
        "puzzle\\s*escape",
        "arrowscape",
        "\\bamaze\\b",
        "lessmore",
        "easybrain",
        "off\\x6cine",
        "n\\x6f\\s+(internet|wi-?fi|connection)\\s+(needed|required)",
        "works\\s+without\\s+(internet|a\\s+connection)",
        "n\\x6f\\s+ads",
        "ad[-\\s]?free",
        "without\\s+ads",
        "limited\\s+time",
        "%\\s*off",
        "coming\\s+soon",
    ).map { Regex(it, RegexOption.IGNORE_CASE) }

    private val main = File("src/main")
    private val stringFiles = main.resolve("res").listFiles { f -> f.name.startsWith("values") }.orEmpty()
        .map { it.resolve("strings.xml") }.filter { it.exists() }
    private val entry = Regex("<string\\s+name=\"([^\"]+)\"[^>]*>(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
    private val literal = Regex("\"((?:[^\"\\\\\\n]|\\\\.)*)\"")

    private fun kotlinFiles() = main.resolve("kotlin").walkTopDown()
        .filter { it.isFile && it.extension == "kt" && it.name != "CopyRulesTest.kt" }.toList()

    private fun scan(source: String, text: String): List<String> =
        banned.filter { it.containsMatchIn(text) }.map { "$source: /${it.pattern}/ in \"$text\"" }

    @Test fun stringsXml() {
        assertTrue("no strings.xml found", stringFiles.isNotEmpty())
        val hits = stringFiles.flatMap { f ->
            entry.findAll(f.readText()).flatMap { m -> scan(f.path, m.groupValues[1] + " " + m.groupValues[2]) }.toList()
        }
        assertTrue("Banned wording in strings: $hits", hits.isEmpty())
    }

    @Test fun kotlinStringLiterals() {
        val files = kotlinFiles()
        assertTrue("no kotlin sources found", files.isNotEmpty())
        val hits = files.flatMap { f ->
            literal.findAll(f.readText()).flatMap { scan(f.path, it.groupValues[1]) }.toList()
        }
        assertTrue("Banned wording in code literals: $hits", hits.isEmpty())
    }

    @Test fun fileAndFolderNames() {
        val hits = main.walkTopDown().flatMap { scan(it.path, it.name) }.toList()
        assertTrue("Banned wording in file names: $hits", hits.isEmpty())
    }

    @Test fun privacyLine() {
        val values = stringFiles.flatMap { f ->
            entry.findAll(f.readText()).filter { it.groupValues[1] == "privacy_line" }.toList()
        }
        assertTrue("privacy_line missing", values.isNotEmpty())
        values.forEach { assertEquals("Your data is stored on your device.", it.groupValues[2]) }
    }

    @Test fun appNameLiteralOnlyInAppName() {
        val name = "Dartlane"
        val stringHits = stringFiles.flatMap { f ->
            entry.findAll(f.readText())
                .filter { it.groupValues[1] != "app_name" && it.groupValues[2].contains(name, ignoreCase = true) }
                .map { "${f.path}: ${it.groupValues[1]}" }.toList()
        }
        val codeHits = kotlinFiles().flatMap { f ->
            literal.findAll(f.readText())
                .filter { it.groupValues[1].contains(name, ignoreCase = true) }
                .map { "${f.path}: ${it.value}" }.toList()
        }
        val all = stringHits + codeHits
        assertTrue("Name literal outside app_name: $all", all.isEmpty())
        assertTrue(
            "app_name must be $name",
            stringFiles.any { f ->
                entry.findAll(f.readText()).any { it.groupValues[1] == "app_name" && it.groupValues[2] == name }
            },
        )
    }
}
