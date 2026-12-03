package com.postpole.dartlane

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class NoHardcodedPriceTest {
    private val patterns = listOf(
        Regex("[\\u0024\\u20AC\\u00A3\\u00A5\\u20B9]\\s?\\d"),
        Regex("\\d[\\d.,]*\\s?(USD|EUR|GBP|INR|JPY)\\b"),
        Regex("\\b(USD|EUR|GBP|INR|JPY)\\s?\\d"),
    )

    private fun sources(): List<File> =
        File("src/main").walkTopDown().filter {
            it.isFile && (it.extension == "kt" || (it.name == "strings.xml" && it.parentFile?.name.orEmpty().startsWith("values")))
        }.toList()

    @Test fun noPricesOrCurrencies() {
        val files = sources()
        assertTrue("no sources found", files.isNotEmpty())
        val hits = files.flatMap { f ->
            val text = f.readText()
            patterns.flatMap { p -> p.findAll(text).map { "${f.path}: ${it.value}" }.toList() }
        }
        assertTrue("Hardcoded price/currency: $hits", hits.isEmpty())
    }
}
