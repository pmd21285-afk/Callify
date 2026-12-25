package com.example

import com.example.util.CallifyDeltaPatcher
import com.example.util.CallifyUpdateCrypto
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GenerateV15DeltaPatchTask {

    @Test
    fun generateRealV14ToV15DeltaPatch() {
        val oldApk = File("../backups/apk/Callify_V1.4.1_ScreenshotFixes_debug_2026-12-24.apk")
        val newApk = File("../backups/apk/Callify_V1.5_SmartUpdateSystem_debug_2026-12-24.apk")
        val patchOut = File("../backups/apk/patch_v1.4_to_v1.5.patch")

        if (oldApk.exists() && newApk.exists()) {
            println("Old APK: ${oldApk.length()} bytes (${CallifyUpdateCrypto.calculateSha256(oldApk)})")
            println("New APK: ${newApk.length()} bytes (${CallifyUpdateCrypto.calculateSha256(newApk)})")

            val ok = CallifyDeltaPatcher.createPatch(oldApk, newApk, patchOut)
            println("Patch generated successfully: $ok")
            if (patchOut.exists()) {
                println("Patch file size: ${patchOut.length()} bytes (~${patchOut.length() / (1024 * 1024)} MB)")
                println("Patch SHA-256: ${CallifyUpdateCrypto.calculateSha256(patchOut)}")
                val ratio = (1.0 - (patchOut.length().toDouble() / newApk.length().toDouble())) * 100.0
                println("Bandwidth savings: String.format('%.1f%%', ratio)")
            }
        }
    }
}
