package com.example.util

import android.util.Log
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * Pure Kotlin / Java streaming binary delta patch engine for Callify.
 * Reconstructs the target APK using the installed base APK and a lightweight patch file
 * without requiring native C/C++ libraries.
 */
object CallifyDeltaPatcher {
    private const val TAG = "CallifyDeltaPatcher"
    private const val MAGIC = "CLFDELTA"
    private const val FORMAT_VERSION = 1

    private fun logI(msg: String) {
        runCatching { Log.i(TAG, msg) }.onFailure { println("[$TAG] $msg") }
    }

    private fun logE(msg: String, tr: Throwable? = null) {
        runCatching { Log.e(TAG, msg, tr) }.onFailure { println("[$TAG ERROR] $msg ${tr?.message.orEmpty()}") }
    }

    private fun logW(msg: String) {
        runCatching { Log.w(TAG, msg) }.onFailure { println("[$TAG WARN] $msg") }
    }

    private const val OP_COPY: Byte = 1
    private const val OP_DIFF: Byte = 2
    private const val OP_INSERT: Byte = 3
    private const val OP_END: Byte = 0

    private const val CHUNK_SIZE = 32768 // 32KB

    /**
     * Applies a delta patch to the base APK and generates the target APK.
     * @param baseApk The currently installed APK (from context.applicationInfo.sourceDir).
     * @param patchFile The downloaded delta patch file.
     * @param targetApk The output file where the reconstructed APK will be written.
     * @param onProgress Callback with progress from 0.0f to 1.0f.
     * @return true if successfully patched and reconstructed without error.
     */
    fun applyPatch(
        baseApk: File,
        patchFile: File,
        targetApk: File,
        onProgress: (Float) -> Unit = {}
    ): Boolean {
        if (!baseApk.exists() || !baseApk.canRead()) {
            logE("Base APK not accessible: ${baseApk.absolutePath}")
            return false
        }
        if (!patchFile.exists() || patchFile.length() < 16) {
            logE("Invalid patch file: ${patchFile.absolutePath}")
            return false
        }

        var baseRaf: RandomAccessFile? = null
        var patchIn: DataInputStream? = null
        var targetOut: BufferedOutputStream? = null
        val baseLen = baseApk.length()

        return try {
            baseRaf = RandomAccessFile(baseApk, "r")
            val rawPatchStream = BufferedInputStream(FileInputStream(patchFile))
            val headerBytes = ByteArray(8)
            val readMagic = rawPatchStream.read(headerBytes)
            if (readMagic != 8 || String(headerBytes) != MAGIC) {
                logE("Invalid patch magic header")
                return false
            }

            // GZIP compressed payload stream
            val gzipIn = GZIPInputStream(rawPatchStream)
            patchIn = DataInputStream(BufferedInputStream(gzipIn))

            val version = patchIn.readInt()
            if (version != FORMAT_VERSION) {
                logE("Unsupported patch format version: $version")
                return false
            }

            val expectedBaseSha256 = patchIn.readUTF()
            val targetSize = patchIn.readLong()
            if (targetSize <= 0L) {
                logE("Invalid target size in patch header: $targetSize")
                return false
            }

            // Verify base APK hash prerequisite
            if (expectedBaseSha256.isNotBlank()) {
                val actualBaseSha256 = CallifyUpdateCrypto.calculateSha256(baseApk)
                if (!actualBaseSha256.equals(expectedBaseSha256, ignoreCase = true)) {
                    logW("Base APK hash does not match patch prerequisite! (Expected: $expectedBaseSha256, Found: $actualBaseSha256)")
                    return false
                }
            }

            targetApk.parentFile?.mkdirs()
            if (targetApk.exists()) targetApk.delete()
            val out = BufferedOutputStream(FileOutputStream(targetApk))
            targetOut = out

            var totalBytesWritten = 0L
            val buffer = ByteArray(CHUNK_SIZE)
            val diffBuffer = ByteArray(CHUNK_SIZE)

            while (true) {
                val opcode = patchIn.readByte()
                if (opcode == OP_END) break

                when (opcode) {
                    OP_COPY -> {
                        val offset = patchIn.readLong()
                        var length = patchIn.readInt()
                        if (offset < 0L || length < 0 || offset + length > baseLen || totalBytesWritten + length > targetSize) {
                            logE("OP_COPY bounds violation (offset=$offset, length=$length, baseLen=$baseLen)")
                            cleanupPartial(out, targetApk)
                            targetOut = null
                            return false
                        }
                        baseRaf.seek(offset)
                        while (length > 0) {
                            val toRead = minOf(length, buffer.size)
                            baseRaf.readFully(buffer, 0, toRead)
                            out.write(buffer, 0, toRead)
                            totalBytesWritten += toRead
                            length -= toRead
                        }
                    }
                    OP_DIFF -> {
                        val offset = patchIn.readLong()
                        var length = patchIn.readInt()
                        if (offset < 0L || length < 0 || offset + length > baseLen || totalBytesWritten + length > targetSize) {
                            logE("OP_DIFF bounds violation (offset=$offset, length=$length, baseLen=$baseLen)")
                            cleanupPartial(out, targetApk)
                            targetOut = null
                            return false
                        }
                        baseRaf.seek(offset)
                        while (length > 0) {
                            val toRead = minOf(length, buffer.size)
                            baseRaf.readFully(buffer, 0, toRead)
                            patchIn.readFully(diffBuffer, 0, toRead)
                            for (i in 0 until toRead) {
                                buffer[i] = (buffer[i] + diffBuffer[i]).toByte()
                            }
                            out.write(buffer, 0, toRead)
                            totalBytesWritten += toRead
                            length -= toRead
                        }
                    }
                    OP_INSERT -> {
                        var length = patchIn.readInt()
                        if (length < 0 || totalBytesWritten + length > targetSize) {
                            logE("OP_INSERT bounds violation (length=$length, targetSize=$targetSize)")
                            cleanupPartial(out, targetApk)
                            targetOut = null
                            return false
                        }
                        while (length > 0) {
                            val toRead = minOf(length, buffer.size)
                            patchIn.readFully(buffer, 0, toRead)
                            out.write(buffer, 0, toRead)
                            totalBytesWritten += toRead
                            length -= toRead
                        }
                    }
                    else -> {
                        logE("Unknown delta opcode: $opcode")
                        cleanupPartial(out, targetApk)
                        targetOut = null
                        return false
                    }
                }

                val progress = (totalBytesWritten.toFloat() / targetSize).coerceIn(0f, 1f)
                onProgress(progress)
            }

            out.flush()
            out.close()
            targetOut = null

            if (totalBytesWritten != targetSize) {
                logE("Reconstructed size mismatch. Target: $targetSize, Written: $totalBytesWritten")
                if (targetApk.exists()) targetApk.delete()
                return false
            }

            logI("Delta patch applied successfully. Reconstructed size: $totalBytesWritten bytes")
            onProgress(1.0f)
            true
        } catch (e: Exception) {
            logE("Failed applying delta patch", e)
            cleanupPartial(targetOut, targetApk)
            targetOut = null
            false
        } finally {
            try { baseRaf?.close() } catch (_: Exception) {}
            try { patchIn?.close() } catch (_: Exception) {}
            try { targetOut?.close() } catch (_: Exception) {}
        }
    }

    private fun cleanupPartial(out: BufferedOutputStream?, file: File) {
        try { out?.close() } catch (_: Exception) {}
        if (file.exists()) file.delete()
    }

    /**
     * Generates a compressed delta patch between oldFile and newFile.
     * Can be invoked from tests, Gradle tasks, or release workflows.
     */
    fun createPatch(
        oldFile: File,
        newFile: File,
        patchFile: File,
        baseSha256: String = CallifyUpdateCrypto.calculateSha256(oldFile)
    ): Boolean {
        if (!oldFile.exists() || !newFile.exists()) return false

        var oldRaf: RandomAccessFile? = null
        var newIn: BufferedInputStream? = null
        var patchOut: DataOutputStream? = null

        return try {
            oldRaf = RandomAccessFile(oldFile, "r")
            val oldLen = oldFile.length()
            val newLen = newFile.length()

            // Index old file in 32KB block checksums for fast matching
            val oldBlockMap = HashMap<Int, MutableList<Long>>()
            val blockBuf = ByteArray(CHUNK_SIZE)
            var scanOffset = 0L
            while (scanOffset < oldLen) {
                val toRead = minOf(CHUNK_SIZE.toLong(), oldLen - scanOffset).toInt()
                oldRaf.seek(scanOffset)
                oldRaf.readFully(blockBuf, 0, toRead)
                val hash = blockHash(blockBuf, toRead)
                oldBlockMap.getOrPut(hash) { ArrayList() }.add(scanOffset)
                scanOffset += toRead
            }

            patchFile.parentFile?.mkdirs()
            val rawOut = BufferedOutputStream(FileOutputStream(patchFile))
            rawOut.write(MAGIC.toByteArray())

            val gzipOut = GZIPOutputStream(rawOut)
            patchOut = DataOutputStream(BufferedOutputStream(gzipOut))

            patchOut.writeInt(FORMAT_VERSION)
            patchOut.writeUTF(baseSha256)
            patchOut.writeLong(newLen)

            newIn = BufferedInputStream(FileInputStream(newFile))
            val newBuf = ByteArray(CHUNK_SIZE)
            var newOffset = 0L

            while (newOffset < newLen) {
                val toRead = minOf(CHUNK_SIZE.toLong(), newLen - newOffset).toInt()
                var readTotal = 0
                while (readTotal < toRead) {
                    val r = newIn.read(newBuf, readTotal, toRead - readTotal)
                    if (r == -1) break
                    readTotal += r
                }
                if (readTotal <= 0) break

                val hash = blockHash(newBuf, readTotal)
                val candidateOffsets = oldBlockMap[hash]
                var matchedOffset: Long? = null

                if (candidateOffsets != null) {
                    val compareBuf = ByteArray(readTotal)
                    for (cand in candidateOffsets) {
                        oldRaf.seek(cand)
                        oldRaf.readFully(compareBuf, 0, readTotal)
                        if (newBuf.sliceArray(0 until readTotal).contentEquals(compareBuf)) {
                            matchedOffset = cand
                            break
                        }
                    }
                }

                if (matchedOffset != null) {
                    patchOut.writeByte(OP_COPY.toInt())
                    patchOut.writeLong(matchedOffset)
                    patchOut.writeInt(readTotal)
                } else {
                    patchOut.writeByte(OP_INSERT.toInt())
                    patchOut.writeInt(readTotal)
                    patchOut.write(newBuf, 0, readTotal)
                }

                newOffset += readTotal
            }

            patchOut.writeByte(OP_END.toInt())
            patchOut.flush()
            gzipOut.finish()
            rawOut.flush()

            logI("Patch generated: ${patchFile.length()} bytes (Old: $oldLen, New: $newLen)")
            true
        } catch (e: Exception) {
            logE("Error generating delta patch", e)
            if (patchFile.exists()) patchFile.delete()
            false
        } finally {
            try { oldRaf?.close() } catch (_: Exception) {}
            try { newIn?.close() } catch (_: Exception) {}
            try { patchOut?.close() } catch (_: Exception) {}
        }
    }

    private fun blockHash(bytes: ByteArray, length: Int): Int {
        var h = 1
        for (i in 0 until length) {
            h = 31 * h + bytes[i]
        }
        return h
    }
}
