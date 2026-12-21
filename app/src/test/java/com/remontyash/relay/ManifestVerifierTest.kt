package com.remontyash.relay

import com.remontyash.relay.update.AppUpdater
import com.remontyash.relay.update.Ed25519Verifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64

class ManifestVerifierTest {
    @Test
    fun pinnedSpkiPublicKeyMatchesExpectedRawHex() {
        val spkiBytes = Base64.getDecoder().decode(AppUpdater.ED25519_MANIFEST_PUBLIC_KEY_SPKI_B64)
        val raw = Ed25519Verifier.extractRawPublicKey(spkiBytes)
        requireNotNull(raw)
        val hex = raw.joinToString("") { "%02x".format(it) }
        assertEquals("75fbbdc60657ba6bae25ef66d48977927b75a4b5e424811a364a8be8eaa3591a", hex)
    }

    @Test
    fun verifiesSignedManifestViaJcaAndPureFallbackAndRejectsTamperOrRollback() {
        val kpg = KeyPairGenerator.getInstance("Ed25519")
        val kp = kpg.generateKeyPair()
        val spkiB64 = Base64.getEncoder().encodeToString(kp.public.encoded)
        val rawPub = Ed25519Verifier.extractRawPublicKey(kp.public.encoded)!!

        val manifestJson = """
            {"version":"4.0.0","counter":40001,"assets":[{"name":"ASTAT-4.0.0-arm64-v8a-release.apk","sha256":"e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855","size":90000000,"abi":"arm64-v8a"}]}
        """.trimIndent().toByteArray(Charsets.UTF_8)

        val signer = Signature.getInstance("Ed25519")
        signer.initSign(kp.private)
        signer.update(manifestJson)
        val rawSig = signer.sign()
        val sigText = "ed25519:" + Base64.getEncoder().encodeToString(rawSig)

        assertTrue(Ed25519Verifier.verify(manifestJson, sigText, spkiB64))
        assertTrue(Ed25519Verifier.pureVerify(rawPub, manifestJson, rawSig))

        val ok = AppUpdater.verifyAndParseManifest(manifestJson, sigText, lastCounter = 40000L, spkiBase64 = spkiB64)
        assertTrue(ok.isSuccess)
        assertEquals("4.0.0", ok.getOrThrow().version)
        assertEquals(40001L, ok.getOrThrow().counter)

        // Counter rollback must fail closed
        val rollback = AppUpdater.verifyAndParseManifest(manifestJson, sigText, lastCounter = 40002L, spkiBase64 = spkiB64)
        assertTrue(rollback.isFailure)

        // Tampered payload must fail both JCA and pure RFC 8032 verifier
        val tampered = manifestJson.copyOf().also { it[it.size - 2] = '0'.code.toByte() }
        assertFalse(Ed25519Verifier.verify(tampered, sigText, spkiB64))
        assertFalse(Ed25519Verifier.pureVerify(rawPub, tampered, rawSig))
        assertTrue(AppUpdater.verifyAndParseManifest(tampered, sigText, lastCounter = 0L, spkiBase64 = spkiB64).isFailure)
    }

    @Test
    fun apiRedirectAllowlistSeparatesApiFromDownloads() {
        assertTrue(AppUpdater.isAllowedRedirectUrl("https://api.github.com/repos/TheFunder/ASTAT-Android/releases/latest", apiRequest = true))
        assertFalse(AppUpdater.isAllowedRedirectUrl("https://api.github.com/repos/TheFunder/ASTAT-Android/releases/latest", apiRequest = false))
        assertTrue(AppUpdater.isAllowedRedirectUrl("https://objects.githubusercontent.com/abc/app.apk", apiRequest = false))
        assertFalse(AppUpdater.isAllowedRedirectUrl("https://evil.example/app.apk", apiRequest = false))
    }
}
