package com.btaylor.emmaus.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException

class PackStoreLimitTest {

    @Test
    fun copiesWithinTheLimit() {
        val payload = ByteArray(1024) { it.toByte() }
        val output = ByteArrayOutputStream()
        copyPackLimited(ByteArrayInputStream(payload), output, limit = 1024)
        assertEquals(payload.toList(), output.toByteArray().toList())
    }

    @Test
    fun rejectsFilesAboveTheLimit() {
        val payload = ByteArray(1025) { it.toByte() }
        val output = ByteArrayOutputStream()
        val error = assertThrows(IOException::class.java) {
            copyPackLimited(ByteArrayInputStream(payload), output, limit = 1024)
        }
        assertTrue(error.message.orEmpty().contains("larger"))
    }
}
