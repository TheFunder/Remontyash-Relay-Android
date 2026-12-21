package com.remontyash.relay.update

import java.math.BigInteger
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.NoSuchAlgorithmException
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/**
 * Verifies RFC 8032 Ed25519 signatures over arbitrary bytes.
 *
 * Uses the platform JCA `"Ed25519"` provider when available (JVM 17+, Android 14+ / API 34+)
 * and falls back to a self-contained pure-Kotlin RFC 8032 verifier on Android 8–13 (API 26–33).
 */
internal object Ed25519Verifier {
    private val SPKI_PREFIX = byteArrayOf(
        0x30, 0x2a, 0x30, 0x05, 0x06, 0x03, 0x2b, 0x65, 0x70, 0x03, 0x21, 0x00,
    )

    fun verify(message: ByteArray, signatureText: String, spkiBase64: String): Boolean {
        val rawSig = parseSignature(signatureText) ?: return false
        val spkiBytes = runCatching { Base64.getDecoder().decode(spkiBase64.trim()) }.getOrNull() ?: return false
        val rawPub = extractRawPublicKey(spkiBytes) ?: return false

        val jcaResult = tryJcaVerify(message, rawSig, spkiBytes)
        if (jcaResult != null) return jcaResult

        return pureVerify(rawPub, message, rawSig)
    }

    internal fun parseSignature(signatureText: String): ByteArray? {
        val trimmed = signatureText.trim()
        if (!trimmed.startsWith("ed25519:", ignoreCase = false)) return null
        val b64 = trimmed.removePrefix("ed25519:")
        val decoded = runCatching { Base64.getDecoder().decode(b64) }.getOrNull() ?: return null
        return decoded.takeIf { it.size == 64 }
    }

    internal fun extractRawPublicKey(spkiDer: ByteArray): ByteArray? {
        if (spkiDer.size != 44) return null
        for (i in SPKI_PREFIX.indices) {
            if (spkiDer[i] != SPKI_PREFIX[i]) return null
        }
        return spkiDer.copyOfRange(12, 44)
    }

    private fun tryJcaVerify(message: ByteArray, rawSig: ByteArray, spkiBytes: ByteArray): Boolean? {
        return try {
            val kf = KeyFactory.getInstance("Ed25519")
            val pub = kf.generatePublic(X509EncodedKeySpec(spkiBytes))
            val sig = Signature.getInstance("Ed25519")
            sig.initVerify(pub)
            sig.update(message)
            sig.verify(rawSig)
        } catch (_: NoSuchAlgorithmException) {
            null
        } catch (_: Exception) {
            false
        }
    }

    // ---- Pure-Kotlin RFC 8032 Ed25519 verification fallback (API 26–33) ----
    private val TWO = BigInteger.valueOf(2)
    private val P = TWO.pow(255).subtract(BigInteger.valueOf(19))
    private val L = TWO.pow(252).add(BigInteger("27742317777372353535851937790883648493"))
    private val D = BigInteger.valueOf(-121665)
        .multiply(BigInteger.valueOf(121666).modInverse(P)).mod(P)
    private val SQRT_M1 = TWO.modPow(P.subtract(BigInteger.ONE).divide(BigInteger.valueOf(4)), P)
    private val BY = BigInteger.valueOf(4).multiply(BigInteger.valueOf(5).modInverse(P)).mod(P)
    private val BX = recoverX(BY, 0)!!
    private val BASE = ExtPoint(BX, BY, BigInteger.ONE, BX.multiply(BY).mod(P))
    private val IDENTITY = ExtPoint(BigInteger.ZERO, BigInteger.ONE, BigInteger.ONE, BigInteger.ZERO)

    private data class ExtPoint(
        val x: BigInteger,
        val y: BigInteger,
        val z: BigInteger,
        val t: BigInteger,
    )

    internal fun pureVerify(publicKey: ByteArray, message: ByteArray, signature: ByteArray): Boolean {
        if (publicKey.size != 32 || signature.size != 64) return false
        val aPoint = decodePoint(publicKey) ?: return false
        val rBytes = signature.copyOfRange(0, 32)
        val rPoint = decodePoint(rBytes) ?: return false
        val s = fromLittleEndian(signature.copyOfRange(32, 64))
        if (s.signum() < 0 || s >= L) return false

        val md = MessageDigest.getInstance("SHA-512")
        md.update(rBytes)
        md.update(publicKey)
        md.update(message)
        val k = fromLittleEndian(md.digest()).mod(L)

        val lhs = scalarMul(BASE, s)
        val rhs = pointAdd(rPoint, scalarMul(aPoint, k))
        return pointsEqual(lhs, rhs)
    }

    private fun decodePoint(enc: ByteArray): ExtPoint? {
        if (enc.size != 32) return null
        val copy = enc.copyOf()
        val sign = (copy[31].toInt() ushr 7) and 1
        copy[31] = (copy[31].toInt() and 0x7F).toByte()
        val y = fromLittleEndian(copy)
        if (y >= P) return null
        val x = recoverX(y, sign) ?: return null
        return ExtPoint(x, y, BigInteger.ONE, x.multiply(y).mod(P))
    }

    private fun recoverX(y: BigInteger, sign: Int): BigInteger? {
        val y2 = y.multiply(y).mod(P)
        val u = y2.subtract(BigInteger.ONE).mod(P)
        val v = D.multiply(y2).add(BigInteger.ONE).mod(P)
        val x2 = u.multiply(v.modInverse(P)).mod(P)
        if (x2 == BigInteger.ZERO) {
            return if (sign == 1) null else BigInteger.ZERO
        }
        var x = x2.modPow(P.add(BigInteger.valueOf(3)).divide(BigInteger.valueOf(8)), P)
        if (x.multiply(x).mod(P) != x2) {
            x = x.multiply(SQRT_M1).mod(P)
        }
        if (x.multiply(x).mod(P) != x2) return null
        if ((x.testBit(0) && sign == 0) || (!x.testBit(0) && sign == 1)) {
            x = P.subtract(x)
        }
        return x
    }

    private fun pointAdd(p1: ExtPoint, p2: ExtPoint): ExtPoint {
        val a = p1.y.subtract(p1.x).multiply(p2.y.subtract(p2.x)).mod(P)
        val b = p1.y.add(p1.x).multiply(p2.y.add(p2.x)).mod(P)
        val c = p1.t.multiply(TWO).multiply(D).multiply(p2.t).mod(P)
        val d = p1.z.multiply(TWO).multiply(p2.z).mod(P)
        val e = b.subtract(a).mod(P)
        val f = d.subtract(c).mod(P)
        val g = d.add(c).mod(P)
        val h = b.add(a).mod(P)
        return ExtPoint(
            x = e.multiply(f).mod(P),
            y = g.multiply(h).mod(P),
            z = f.multiply(g).mod(P),
            t = e.multiply(h).mod(P),
        )
    }

    private fun scalarMul(point: ExtPoint, scalar: BigInteger): ExtPoint {
        var result = IDENTITY
        var addend = point
        var k = scalar
        while (k.signum() > 0) {
            if (k.testBit(0)) {
                result = pointAdd(result, addend)
            }
            addend = pointAdd(addend, addend)
            k = k.shiftRight(1)
        }
        return result
    }

    private fun pointsEqual(p1: ExtPoint, p2: ExtPoint): Boolean {
        val xEq = p1.x.multiply(p2.z).mod(P) == p2.x.multiply(p1.z).mod(P)
        val yEq = p1.y.multiply(p2.z).mod(P) == p2.y.multiply(p1.z).mod(P)
        return xEq && yEq
    }

    private fun fromLittleEndian(bytes: ByteArray): BigInteger {
        val be = ByteArray(bytes.size)
        for (i in bytes.indices) {
            be[bytes.size - 1 - i] = bytes[i]
        }
        return BigInteger(1, be)
    }
}
