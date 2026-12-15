package com.voxlive.captions

import com.voxlive.captions.data.model.LanguageCatalog
import com.voxlive.captions.engine.speech.VoskModelManager
import com.voxlive.captions.engine.translation.OnlineTranslator
import com.voxlive.captions.engine.translation.TranslationLruCache
import com.voxlive.captions.engine.translation.TranslationResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class CoreEngineUnitTest {

    @Test
    fun languageCatalog_supportsMlKitIndicAndVoskModels() {
        assertEquals(59, LanguageCatalog.mlKitLanguages.size)
        assertTrue(LanguageCatalog.isMlKitSupported("hi"))
        assertTrue(LanguageCatalog.isMlKitSupported("en-IN"))
        assertEquals("en", LanguageCatalog.baseLangCode("en-IN"))
        assertNotNull(LanguageCatalog.findVoskModelForLang("en"))
        assertNotNull(LanguageCatalog.findVoskModelForLang("hi"))
        assertTrue(LanguageCatalog.search("malayalam").any { it.code == "ml" })
        assertTrue(LanguageCatalog.search("", includeAuto = true).first().code == "auto")
    }

    @Test
    fun onlineTranslator_parsesMyMemoryAndLibreTranslateJson() {
        val mm = OnlineTranslator.parseMyMemoryJson(
            """{"responseStatus":200,"responseData":{"translatedText":"Buenos d&#39;as &amp; hola","detectedLanguage":"en"}}"""
        )
        assertNull(mm.error)
        assertEquals("Buenos d'as & hola", mm.text)
        assertEquals("MyMemory", mm.engine)

        val lt = OnlineTranslator.parseLibreTranslateJson(
            """{"translatedText":"Bonjour le monde","detectedLanguage":{"language":"en","confidence":98}}"""
        )
        assertNull(lt.error)
        assertEquals("Bonjour le monde", lt.text)
        assertEquals("LibreTranslate", lt.engine)
    }

    @Test
    fun lruCache_evictsOldestEntryWhenBounded() {
        val cache = TranslationLruCache(maxEntries = 2)
        cache.put("a", TranslationResult("1", engine = "ML Kit"))
        cache.put("b", TranslationResult("2", engine = "ML Kit"))
        assertNotNull(cache.get("a")) // access "a" so "b" becomes LRU
        cache.put("c", TranslationResult("3", engine = "ML Kit"))
        assertEquals(2, cache.size())
        assertNotNull(cache.get("a"))
        assertNull(cache.get("b"))
        assertNotNull(cache.get("c"))
    }

    @Test(expected = SecurityException::class)
    fun voskModelManager_blocksZipSlipPathTraversal() {
        val tmp = Files.createTempDirectory("voxlive-zip-test").toFile()
        try {
            VoskModelManager.resolveSafeZipEntry(tmp, "../../etc/passwd")
        } finally {
            tmp.deleteRecursively()
        }
    }

    @Test
    fun voskModelManager_allowsSafeNestedEntry() {
        val tmp = Files.createTempDirectory("voxlive-zip-safe").toFile()
        try {
            val safe = VoskModelManager.resolveSafeZipEntry(tmp, "model/am/final.mdl")
            assertTrue(safe.canonicalPath.startsWith(tmp.canonicalPath + File.separator))
        } finally {
            tmp.deleteRecursively()
        }
    }
}
