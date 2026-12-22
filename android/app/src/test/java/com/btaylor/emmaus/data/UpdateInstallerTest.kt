package com.btaylor.emmaus.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateInstallerTest {

    @Test
    fun rejectsEmptySignerSetsOnEitherSide() {
        assertFalse(UpdateInstaller.signingCertificatesMatch(emptySet(), emptySet()))
        assertFalse(UpdateInstaller.signingCertificatesMatch(emptySet(), setOf("cert-a")))
        assertFalse(UpdateInstaller.signingCertificatesMatch(setOf("cert-a"), emptySet()))
    }

    @Test
    fun rejectsMismatchedSignerCertificates() {
        assertFalse(UpdateInstaller.signingCertificatesMatch(setOf("cert-a"), setOf("cert-b")))
        assertFalse(UpdateInstaller.signingCertificatesMatch(setOf("cert-a"), setOf("cert-a", "cert-b")))
        assertFalse(UpdateInstaller.signingCertificatesMatch(setOf("cert-a", "cert-b"), setOf("cert-a")))
    }

    @Test
    fun acceptsMatchingNonEmptySignerCertificates() {
        assertTrue(UpdateInstaller.signingCertificatesMatch(setOf("cert-a"), setOf("cert-a")))
        assertTrue(
            UpdateInstaller.signingCertificatesMatch(
                setOf("cert-a", "cert-b"),
                setOf("cert-b", "cert-a")
            )
        )
    }
}
