package it.progetti.calendario

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Niente backup né trasferimento dei dati dell'app (scelta dell'utente del 17/12/2026): il manifest
 * lo vieta e le regole per Android 12+ escludono tutta l'area privata, sia dal cloud sia dal cambio di telefono.
 */
class BackupRulesTest {

    private fun xml(path: String) = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        .newDocumentBuilder().parse(File(path)).documentElement

    private val androidNs = "http://schemas.android.com/apk/res/android"

    @Test fun `il manifest vieta il backup e punta alle regole`() {
        val application = xml("src/main/AndroidManifest.xml").getElementsByTagName("application").item(0) as Element
        assertEquals("false", application.getAttributeNS(androidNs, "allowBackup"))
        assertEquals("@xml/data_extraction_rules", application.getAttributeNS(androidNs, "dataExtractionRules"))
    }

    @Test fun `cloud e cambio di telefono escludono tutta l'area privata`() {
        val rules = xml("src/main/res/xml/data_extraction_rules.xml")
        for (section in listOf("cloud-backup", "device-transfer")) {
            val element = rules.getElementsByTagName(section).item(0) as Element
            val excluded = (0 until element.getElementsByTagName("exclude").length)
                .map { element.getElementsByTagName("exclude").item(it) as Element }
                .map { it.getAttribute("domain") to it.getAttribute("path") }
            listOf("root", "device_root", "external").forEach { domain ->
                assertTrue("$section: manca l'esclusione di $domain ($excluded)", (domain to "./") in excluded)
            }
            assertEquals("$section: nessuna inclusione", 0, element.getElementsByTagName("include").length)
        }
    }
}
