package com.btaylor.emmaus.data

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/**
 * Copies a pack into its staging file while enforcing a hard size cap, so an
 * oversized picker file or download cannot fill the app's storage.
 */
internal fun copyPackLimited(
    input: InputStream,
    output: OutputStream,
    limit: Long = PackCatalog.MAX_PACK_BYTES,
    message: String = "That file is larger than the allowed pack size."
) {
    val buffer = ByteArray(1 shl 16)
    var copied = 0L
    while (true) {
        val read = input.read(buffer)
        if (read <= 0) break
        copied += read
        if (copied > limit) throw IOException(message)
        output.write(buffer, 0, read)
    }
}
