package com.gabriele.pallino.logic.sharing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The QR codes of invitations. The fixture is what another encoder (python-qrcode 8.2, byte mode, level M, mask 2)
 * makes of the same link; module for module the same, the code was also read back by OpenCV for every version.
 */
class QrCodeTest {
    private val link = "https://cloud.pallino.me/invite#Q2xhdWRlIG1hZGUgdGhpcyBmaXh0dXJlIG9uIHB1cnB"

    private fun QrCode.rows() = (0 until size).map { y -> (0 until size).joinToString("") { x -> if (this[x, y]) "1" else "0" } }

    @Test fun anInvitationLinkIsTheCodeAnotherEncoderMakes() {
        val qr = QrCode.of(link, mask = 2)
        assertEquals(5, qr.version)
        assertEquals(FIXTURE, qr.rows())
    }

    @Test fun theSmallestVersionThatHoldsTheTextIsChosen() {
        assertEquals(1, QrCode.of("a".repeat(14)).version)
        assertEquals(2, QrCode.of("a".repeat(15)).version)
        assertEquals(40, QrCode.of("a".repeat(QrCode.MAX_BYTES)).version)
        assertThrows(IllegalArgumentException::class.java) { QrCode.of("a".repeat(QrCode.MAX_BYTES + 1)) }
        // bytes, not characters: "€" is three
        assertEquals(QrCode.of("aaa".repeat(5)).version, QrCode.of("€".repeat(5)).version)
    }

    @Test fun theThreeFindersAreInTheirCorners() {
        val qr = QrCode.of(link)
        for ((cx, cy) in listOf(3 to 3, qr.size - 4 to 3, 3 to qr.size - 4)) {
            for (d in -3..3) {
                assertTrue(qr[cx + d, cy - 3] && qr[cx + d, cy + 3] && qr[cx - 3, cy + d] && qr[cx + 3, cy + d])
            }
            assertTrue(qr[cx, cy] && !qr[cx - 2, cy] && !qr[cx + 2, cy])
        }
    }

    @Test fun theMaskChosenIsOneWhoseFormatTheCodeCarries() {
        val qr = QrCode.of(link)
        val format = (0..5).map { qr[8, it] } + listOf(qr[8, 7], qr[8, 8], qr[7, 8]) + (9..14).map { qr[14 - it, 8] }
        val bits = format.withIndex().sumOf { (i, on) -> if (on) 1 shl i else 0 } xor 0x5412
        // level M is 00, then the mask
        assertEquals(0, bits ushr 13)
        val mask = (bits ushr 10) and 7
        assertEquals(QrCode.of(link, mask).rows(), qr.rows())
    }

    private companion object {
        val FIXTURE = listOf(
            "1111111001001100101010110000101111111",
            "1000001000010000011100100001001000001",
            "1011101010001110001111101011001011101",
            "1011101011101110110110111110001011101",
            "1011101010111111000101011100101011101",
            "1000001011101011101011100001001000001",
            "1111111010101010101010101010101111111",
            "0000000011001000100001100001000000000",
            "1011111001000000001001100101101111100",
            "1010100000111101110000011111110101110",
            "0000001100111110001001000011101001111",
            "0100100110011010101101110001010010001",
            "1011001000001010010010101111111011011",
            "1000110111101101111010010000100100011",
            "1100001100100101110011000001001111011",
            "1010000000011011011101100000101110001",
            "1101011110100000100001111110011010100",
            "1100010010001011011010000100100100010",
            "0111001000010011101000100011110110111",
            "0001000100111101001111001001101100001",
            "0010001010101101010100111110011010000",
            "1110000100011111101100110000000001000",
            "1100011000101101001011001011001111011",
            "0111110110101011100011010001110110011",
            "0101111110010010001001111011011000101",
            "1101010010000101100111000110110100000",
            "1010101000010100000010101001010000011",
            "1011110010000110101101000010010100010",
            "1000011100001110000000111111111111100",
            "0000000011011010110111011101100011010",
            "1111111001110011010000000000101010101",
            "1000001011110010011011010000100011010",
            "1011101011100011100000011011111110111",
            "1011101011101001001110110100011010001",
            "1011101010110001110011001110010000111",
            "1000001001001111000001111001000010001",
            "1111111011100011100010111110011011111",
        )
    }
}
