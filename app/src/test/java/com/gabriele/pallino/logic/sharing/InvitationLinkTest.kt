package com.gabriele.pallino.logic.sharing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InvitationLinkTest {
    private val secret = "Ab3_-" + "x".repeat(38)
    private val link = "http://localhost:8080/invite#$secret"

    @Test fun theQrCodeCarriesOnlyTheSecretForTheApp() {
        assertEquals("pallino://invite#$secret", InvitationLink.forApp(link))
        assertNull(InvitationLink.forApp("https://cloud.example.org/invite#short"))
    }

    @Test fun aScannedCodeIsTheLinkOnTheAccountsServer() {
        val scanned = InvitationLink.forApp(link)!!
        assertTrue(InvitationLink.isForApp(scanned))
        assertFalse(InvitationLink.isForApp(link))
        assertEquals("https://cloud.example.org/invite#$secret", InvitationLink.onServer(scanned, "https://cloud.example.org/"))
        assertEquals(secret, InvitationLink.secretOf(scanned))
    }

    @Test fun somethingElseStaysAsItIs() {
        assertFalse(InvitationLink.isForApp("pallino://invite#nope"))
        assertEquals("pallino://invite#nope", InvitationLink.onServer("pallino://invite#nope", "https://cloud.example.org"))
    }
}
