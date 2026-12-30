package com.hurleywong.skipgram

import com.hurleywong.skipgram.update.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.security.MessageDigest

class UpdaterTest {
    private val payload = "test-package".toByteArray()
    private val hash = MessageDigest.getInstance("SHA-256").digest(payload).joinToString("") { "%02x".format(it) }
    private val json = """{"tag_name":"v1.10.2","body":"change","assets":[{"name":"app-release.apk",
        "size":12,"digest":"sha256:$hash",
        "browser_download_url":"https://github.com/HurleyWong/SkipGram/releases/download/v1.10.2/app-release.apk"}]}"""
    private fun parse(source: String) = parseRelease(source,"1.9.9",1_009_009)
    @Test fun comparesNumericVersions() {
        assertEquals(1_010_002,parse(json)!!.code)
        assertNull(parseRelease(json,"1.11.0",1))
        assertNull(parseRelease(json,"1.0.0",1_010_002))
        assertTrue(runCatching { versionCode("v1.1.2-rc1") }.isFailure)
    }
    @Test fun requiresSourceAndDigest() {
        assertTrue(runCatching { parse(json.replace("github.com","example.org")) }.isFailure)
        assertTrue(runCatching { parse(json.replace(hash,"")) }.isFailure)
    }
    @Test fun verifiedDownloadAndCleanup() {
        val dest = File.createTempFile("sg-test",".apk")
        try {
            val r = parse(json)!!
            copyVerified(payload.inputStream(),dest,r) {}
            assertArrayEquals(payload,dest.readBytes())
            for (input in listOf(payload.copyOf(2),payload.copyOf(30),ByteArray(12))) {
                assertTrue(runCatching { copyVerified(input.inputStream(),dest,r) {} }.isFailure)
                assertFalse(dest.exists())
            }
        } finally { dest.delete() }
    }
}
