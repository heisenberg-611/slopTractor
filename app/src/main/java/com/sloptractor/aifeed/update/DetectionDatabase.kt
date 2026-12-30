package com.sloptractor.aifeed.update

import android.content.Context
import android.util.AtomicFile
import com.sloptractor.aifeed.logic.DatabaseFile
import com.sloptractor.aifeed.logic.DetectionData
import java.io.File
import java.io.IOException
import java.security.KeyFactory
import java.security.PublicKey
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/** The detection data in use: the downloaded database if there is a valid one, else the built-in one. */
object DetectionDatabase {

    /** Its private half signs updates and never leaves the maintainer's computer. */
    const val PUBLIC_KEY = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEFGJXdoozgoxsw9G0S8cfWlUT640GCGXxwgOp23WltPZiEZuXTOaDKd2bZXscZi29ll32xAxMczb25SNwEzk5og=="

    private const val FILE_NAME = "detection.db"

    private var cached = DetectionData.BUILT_IN
    private var cachedStamp: Pair<Long, Long>? = null

    /**
     * Cheap when nothing changed. The updater runs in another process, so a new file is noticed by
     * its time and size. The signature is checked again here rather than trusting the stored file.
     */
    @Synchronized
    fun current(context: Context): DetectionData {
        val file = fileIn(context)
        val stamp = file.lastModified() to file.length()
        if (stamp != cachedStamp) {
            cachedStamp = stamp
            cached = read(file) ?: DetectionData.BUILT_IN
        }
        return cached
    }

    /** Stores [bytes] if they are signed, valid and newer than what is in use. */
    internal fun install(context: Context, bytes: ByteArray): UpdateOutcome {
        val update = DatabaseFile.open(bytes, publicKey()) ?: return UpdateOutcome.REJECTED
        // Also stops someone from serving an old, correctly signed file again.
        if (update.version <= current(context).version) return UpdateOutcome.UP_TO_DATE
        val file = AtomicFile(fileIn(context))
        val stream = file.startWrite()
        try {
            stream.write(bytes)
            file.finishWrite(stream)
        } catch (e: IOException) {
            file.failWrite(stream)
            throw e
        }
        return UpdateOutcome.UPDATED
    }

    fun publicKey(): PublicKey =
        KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(PUBLIC_KEY)))

    private fun read(file: File): DetectionData? =
        try {
            if (file.length() in 1..DatabaseFile.MAX_BYTES) DatabaseFile.open(file.readBytes(), publicKey()) else null
        } catch (_: IOException) {
            null
        }

    private fun fileIn(context: Context) = File(context.filesDir, FILE_NAME)
}
