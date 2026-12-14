package com.supperpos.app

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertTrue
import org.junit.Test

class BanglaStringParityTest {

    @Test
    fun `verifies every string resource key in values strings xml exists in values-bn strings xml`() {
        val rootDir = File(".").canonicalFile.parentFile ?: File(".")
        val stringFiles = rootDir.walkTopDown().filter {
            it.name == "strings.xml" && it.parentFile?.name == "values"
        }.toList()

        assertTrue("Found strings.xml files across project modules", stringFiles.isNotEmpty())

        val missingKeys = mutableListOf<String>()

        stringFiles.forEach { enFile ->
            val parent = enFile.parentFile?.parentFile
            if (parent != null) {
                val bnFile = File(parent, "values-bn/strings.xml")
                if (!bnFile.exists()) {
                    missingKeys.add("Missing values-bn/strings.xml for module ${enFile.path}")
                } else {
                    val enKeys = extractStringKeys(enFile)
                    val bnKeys = extractStringKeys(bnFile)
                    val unlocalized = enKeys - bnKeys
                    if (unlocalized.isNotEmpty()) {
                        missingKeys.add("Module ${parent.name} missing BN keys: $unlocalized")
                    }
                }
            }
        }

        assertTrue("All string keys must be localized in values-bn/strings.xml: $missingKeys", missingKeys.isEmpty())
    }

    private fun extractStringKeys(xmlFile: File): Set<String> {
        val keys = mutableSetOf<String>()
        runCatching {
            val dbFactory = DocumentBuilderFactory.newInstance()
            val dBuilder = dbFactory.newDocumentBuilder()
            val doc = dBuilder.parse(xmlFile)
            doc.documentElement.normalize()

            val nodeList = doc.getElementsByTagName("string")
            for (i in 0 until nodeList.length) {
                val node = nodeList.item(i)
                val nameAttr = node.attributes?.getNamedItem("name")?.nodeValue
                if (nameAttr != null) {
                    keys.add(nameAttr)
                }
            }
        }
        return keys
    }
}
