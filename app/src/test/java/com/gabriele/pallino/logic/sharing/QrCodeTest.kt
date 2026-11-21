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
    private val link = "https://pallino-cloud.onrender.com/invite#Q2xhdWRlIG1hZGUgdGhpcyBmaXh0dXJlIG9uIHB1cnB"

    private fun QrCode.rows() = (0 until size).map { y -> (0 until size).joinToString("") { x -> if (this[x, y]) "1" else "0" } }

    @Test fun anInvitationLinkIsTheCodeAnotherEncoderMakes() {
        val qr = QrCode.of(link, mask = 2)
        assertEquals(6, qr.version)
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
            "11111110010110001101110001111011101111111",
            "10000010010010010100110011111010001000001",
            "10111010101001100110011011010000001011101",
            "10111010110011011001010110110010001011101",
            "10111010101000111110101101001001101011101",
            "10000010100001000100001011110010101000001",
            "11111110101010101010101010101010101111111",
            "00000000101100111010111010011011100000000",
            "10111110001100111101001111110101101111100",
            "01101000100011011101101100001111111110101",
            "10001010011000111010110010111010110100010",
            "00001101001001110001110000110001111111011",
            "00010011000011001001101111001101010001110",
            "11000100110000010010000001010010110111000",
            "01010010000001000000100110011111010000000",
            "10111001111001100000010100010001101101010",
            "11011110001110111000101101110101110100111",
            "00001000001100000011000000001101101110111",
            "00100010011011101010101010011100010010100",
            "01101001010010100001100000111110001011011",
            "11001011100010000010011000001001000010001",
            "11101100100101010001110101101011011110011",
            "10001011111000010110011011111010100001000",
            "01011101010011001011011110110000110101000",
            "00100010111000101100001011000101000000100",
            "10110101001001000011110100001111010111010",
            "11011111001111000100011001010100101110000",
            "01110000111101011001110110111011111111010",
            "01101110011100100111011000100101101001111",
            "10111100110110100100101011111100010011011",
            "10011010001010010011011000000010111001000",
            "10001001011011000001110010001000011011000",
            "10001011110011101001011011000000111111110",
            "00000000100010000110110101101010100011011",
            "11111110000110101100110011110011101011100",
            "10000010110100001110011011000001100011000",
            "10111010101010100001110000110010111111000",
            "10111010101011101110111111001101110100000",
            "10111010110010010110111000110001011111100",
            "10000010001000101001110010101010101011010",
            "11111110101010100100000011110101001110100",
        )
    }
}
