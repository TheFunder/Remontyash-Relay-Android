package com.remontyash.relay

import com.remontyash.relay.core.PulseEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

class StunLeakPacketTest {
    @Test
    fun buildsValidRfc5389BindingRequestAndParsesXorMappedIpv4AndIpv6() {
        val txId = ByteArray(12) { (it + 1).toByte() }
        val req = PulseEngine.buildStunBindingRequest(txId)
        assertEquals(20, req.size)
        assertEquals(0x00, req[0].toInt() and 0xFF)
        assertEquals(0x01, req[1].toInt() and 0xFF)
        assertEquals(0x21, req[4].toInt() and 0xFF)
        assertEquals(0x12, req[5].toInt() and 0xFF)
        assertEquals(0xA4, req[6].toInt() and 0xFF)
        assertEquals(0x42, req[7].toInt() and 0xFF)
        assertTrue(req.copyOfRange(8, 20).contentEquals(txId))

        // Build Binding Success Response with XOR-MAPPED-ADDRESS IPv4 203.0.113.42
        val targetIp = byteArrayOf(203.toByte(), 0, 113, 42)
        val resp4 = ByteArray(32)
        resp4[0] = 0x01; resp4[1] = 0x01 // Binding Success
        resp4[2] = 0x00; resp4[3] = 0x0C // attr len 12
        System.arraycopy(req, 4, resp4, 4, 4)
        System.arraycopy(txId, 0, resp4, 8, 12)
        resp4[20] = 0x00; resp4[21] = 0x20 // XOR-MAPPED-ADDRESS
        resp4[22] = 0x00; resp4[23] = 0x08
        resp4[24] = 0x00; resp4[25] = 0x01 // IPv4
        resp4[26] = 0x12; resp4[27] = 0x34 // XORed port (unused)
        for (i in 0 until 4) {
            resp4[28 + i] = ((targetIp[i].toInt() and 0xFF) xor (resp4[4 + i].toInt() and 0xFF)).toByte()
        }
        assertEquals("203.0.113.42", PulseEngine.parseStunMappedAddress(resp4, resp4.size, txId))

        // Mismatched transaction ID must be rejected
        val wrongTx = ByteArray(12) { 0x55 }
        assertNull(PulseEngine.parseStunMappedAddress(resp4, resp4.size, wrongTx))

        // Build IPv6 XOR-MAPPED-ADDRESS response
        val v6 = InetAddress.getByName("2001:db8::42").address
        val mask = ByteArray(16).also {
            System.arraycopy(resp4, 4, it, 0, 4)
            System.arraycopy(txId, 0, it, 4, 12)
        }
        val resp6 = ByteArray(44)
        resp6[0] = 0x01; resp6[1] = 0x01
        resp6[2] = 0x00; resp6[3] = 24
        System.arraycopy(resp4, 4, resp6, 4, 16)
        resp6[20] = 0x00; resp6[21] = 0x20
        resp6[22] = 0x00; resp6[23] = 20
        resp6[24] = 0x00; resp6[25] = 0x02 // IPv6
        for (i in 0 until 16) {
            resp6[28 + i] = ((v6[i].toInt() and 0xFF) xor (mask[i].toInt() and 0xFF)).toByte()
        }
        assertEquals(
            InetAddress.getByName("2001:db8::42").hostAddress,
            PulseEngine.parseStunMappedAddress(resp6, resp6.size, txId),
        )
    }
}
