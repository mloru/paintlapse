package it.mirkolorusso.paintlapse.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class UpdateManifestTest {
    private val sha = "A".repeat(64)
    private fun json(
        code: String = "2",
        sha: String = this.sha,
        url: String = "paintlapse-2.apk",
        extra: String = "",
    ) = """{"versionCode":$code,"versionName":"1.1","apkUrl":"$url","sha256":"$sha","notes":"ciao"$extra}"""

    @Test fun manifestValidoRisolveUrlRelativoENormalizzaSha() {
        val m = parseManifest(json(), "http://127.0.0.1:8000/update.json")
        assertEquals(2L, m.versionCode)
        assertEquals("http://127.0.0.1:8000/paintlapse-2.apk", m.apkUrl)
        assertEquals("a".repeat(64), m.sha256)
        assertEquals("ciao", m.notes)
    }

    @Test fun urlAssolutoRestaCosi() {
        val u = "https://github.com/x/y/releases/download/v2/paintlapse-2.apk"
        assertEquals(u, parseManifest(json(url = u), "https://github.com/x/y/releases/latest/download/update.json").apkUrl)
    }

    @Test fun campiSconosciutiIgnorati() {
        parseManifest(json(extra = ""","futuro":{"a":1}"""), "https://h/update.json")
    }

    @Test fun notesFacoltative() {
        val t = """{"versionCode":3,"versionName":"x","apkUrl":"a.apk","sha256":"${"b".repeat(64)}"}"""
        assertEquals("", parseManifest(t, "https://h/u.json").notes)
    }

    @Test fun rifiuta() {
        val base = "https://h/u.json"
        listOf(
            "non json",
            "",
            """{"versionCode":1}""",
            json(code = "0"),
            json(code = "-4"),
            json(code = "\"due\""),
            json(sha = "abc"),
            json(sha = "z".repeat(64)),
            json(url = "ftp://h/a.apk"),
            json(url = "file:///sdcard/a.apk"),
            json(url = "http://h/a.apk"), // http con manifest https
        ).forEach { t ->
            assertThrows(t, ManifestInvalidException::class.java) { parseManifest(t, base) }
        }
    }

    // Stesso formato che stampa scripts/rilascia.sh (json.dumps con indent=2, non ASCII invariato).
    @Test fun manifestNelFormatoDelloScriptDiRilascio() {
        val t = """
            {
              "versionCode": 11,
              "versionName": "1.0-prova",
              "apkUrl": "https://example.invalid/paintlapse/paintlapse-1.0-prova.apk",
              "sha256": "393d3275f7c6766b33e0a2b1db752dc1e4058c33e012cfeb43aa5d34762d24e0",
              "notes": "Nuova versione: più veloce"
            }
        """.trimIndent()
        val m = parseManifest(t, "https://example.invalid/paintlapse/update.json")
        assertEquals(11L, m.versionCode)
        assertEquals("https://example.invalid/paintlapse/paintlapse-1.0-prova.apk", m.apkUrl)
        assertEquals("Nuova versione: più veloce", m.notes)
    }

    @Test fun changelogFacoltativoENonFermaMaiLAggiornamento() {
        fun changelog(extra: String) = parseManifest(json(extra = extra), "https://h/u.json").changelogText
        assertEquals("## 1.6.0", changelog(""","changelog":"## 1.6.0""""))
        assertEquals("", changelog(""))
        for (strano in listOf("null", "3", "{}", "[\"a\"]")) assertEquals(strano, "", changelog(""","changelog":$strano"""))
    }
}
