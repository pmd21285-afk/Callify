package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.util.CallifyDeltaPatcher
import com.example.util.CallifyUpdateCrypto
import com.example.util.CallifyUpdateManager
import com.example.util.DeltaPatchInfo
import com.example.util.SavedAccount
import com.example.util.SavedAccountsStore
import com.example.util.UpdateManifest
import com.example.util.UpdateState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CallifySmartUpdateTest {

    private lateinit var context: Context
    private lateinit var testDir: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        testDir = File(context.cacheDir, "test_updates").apply {
            deleteRecursively()
            mkdirs()
        }
        File(context.cacheDir, "updates").deleteRecursively()
    }

    private fun buildValidBaseAndTarget(): Triple<File, File, File> {
        val baseFile = File(testDir, "base_v2.apk")
        val targetFile = File(testDir, "target_v3.apk")
        val patchFile = File(testDir, "patch_v2_to_v3.patch")

        val sharedHeader = ByteArray(40000) { (it % 256).toByte() }
        val oldSpecific = ByteArray(20000) { (it % 128).toByte() }
        val newSpecific = ByteArray(25000) { ((it * 3) % 256).toByte() }
        baseFile.writeBytes(sharedHeader + oldSpecific)
        targetFile.writeBytes(sharedHeader + newSpecific)

        val baseSha = CallifyUpdateCrypto.calculateSha256(baseFile)
        assertTrue(CallifyDeltaPatcher.createPatch(baseFile, targetFile, patchFile, baseSha))
        return Triple(baseFile, targetFile, patchFile)
    }

    private fun buildManifest(
        targetFile: File,
        patchFile: File? = null,
        fullUrl: String = "https://releases.callify-test.org/v1.5.2/Callify_v1.5.2.apk",
        patchUrl: String = "https://releases.callify-test.org/v1.5.2/patch_v3_to_v4.patch",
        versionCode: Int = 4,
        versionName: String = "1.5.2"
    ): UpdateManifest {
        val fullSha = CallifyUpdateCrypto.calculateSha256(targetFile)
        val deltas = if (patchFile != null) {
            listOf(
                DeltaPatchInfo(
                    fromVersionCode = 3,
                    patchUrl = patchUrl,
                    patchSha256 = CallifyUpdateCrypto.calculateSha256(patchFile),
                    patchSizeBytes = patchFile.length(),
                    targetApkSha256 = fullSha
                )
            )
        } else emptyList()

        return UpdateManifest(
            versionCode = versionCode,
            versionName = versionName,
            title = "Callify $versionName Update",
            releaseDate = "2026-12-25",
            releaseNotes = listOf("Delta verification update"),
            fullApkUrl = fullUrl,
            fullApkSha256 = fullSha,
            fullApkSizeBytes = targetFile.length(),
            deltaUpdates = deltas
        )
    }

    @Test
    fun testSha256ChecksumVerificationMatchesAndRejectsInvalidOrBlank() {
        val testFile = File(testDir, "test_payload.bin")
        testFile.writeText("CALLIFY_UPDATE_PAYLOAD_V1.5.1_AUTHENTIC")

        val actualSha256 = CallifyUpdateCrypto.calculateSha256(testFile)
        assertTrue(CallifyUpdateCrypto.isValidSha256(actualSha256))
        assertEquals(64, actualSha256.length)
        assertTrue(CallifyUpdateCrypto.verifyChecksum(testFile, actualSha256))
        assertTrue(CallifyUpdateCrypto.verifyChecksum(testFile, actualSha256.uppercase()))

        val tamperedHash = "0".repeat(64)
        assertFalse(CallifyUpdateCrypto.verifyChecksum(testFile, tamperedHash))
        assertFalse(CallifyUpdateCrypto.verifyChecksum(testFile, ""))
        assertFalse(CallifyUpdateCrypto.verifyChecksum(testFile, "short_hex_1234"))
    }

    @Test
    fun testCompareSignatureDigestsValidation() {
        val validDigestA = "a".repeat(64)
        val validDigestB = "b".repeat(64)

        assertTrue(CallifyUpdateCrypto.compareSignatureDigests(setOf(validDigestA), setOf(validDigestA.uppercase())))
        assertFalse(CallifyUpdateCrypto.compareSignatureDigests(setOf(validDigestA), setOf(validDigestB)))
        assertFalse(CallifyUpdateCrypto.compareSignatureDigests(emptySet(), setOf(validDigestA)))
        assertFalse(CallifyUpdateCrypto.compareSignatureDigests(setOf("not-a-hash"), setOf("not-a-hash")))
    }

    @Test
    fun testDeltaPatchGenerationAndApplicationSuccessful() {
        val (oldFile, newFile, patchFile) = buildValidBaseAndTarget()
        val reconstructedFile = File(testDir, "reconstructed_v1.5.1.apk")

        assertTrue(patchFile.exists())
        assertTrue("Patch should be smaller than target", patchFile.length() < newFile.length())

        var reportedProgress = 0f
        val patchApplied = CallifyDeltaPatcher.applyPatch(oldFile, patchFile, reconstructedFile) { p ->
            reportedProgress = p
        }

        assertTrue(patchApplied)
        assertEquals(newFile.length(), reconstructedFile.length())
        assertEquals(1.0f, reportedProgress, 0.01f)
        assertEquals(
            CallifyUpdateCrypto.calculateSha256(newFile),
            CallifyUpdateCrypto.calculateSha256(reconstructedFile)
        )
    }

    @Test
    fun testCorruptedDeltaPatchFailsGracefullyAndCleansOutput() {
        val oldFile = File(testDir, "base.apk").apply { writeBytes(ByteArray(10000) { 1 }) }
        val corruptedPatch = File(testDir, "corrupted.patch").apply { writeBytes(ByteArray(50) { 0xFF.toByte() }) }
        val targetFile = File(testDir, "failed_target.apk")

        val result = CallifyDeltaPatcher.applyPatch(oldFile, corruptedPatch, targetFile)
        assertFalse(result)
        assertFalse("Partial output must be cleaned up", targetFile.exists())
    }

    @Test
    fun testMismatchedBaseApkFailsGracefully() {
        val oldFile = File(testDir, "base.apk").apply { writeBytes(ByteArray(10000) { 1 }) }
        val newFile = File(testDir, "target.apk").apply { writeBytes(ByteArray(12000) { 2 }) }
        val patchFile = File(testDir, "patch.bin")
        val targetFile = File(testDir, "reconstructed.apk")

        CallifyDeltaPatcher.createPatch(oldFile, newFile, patchFile, baseSha256 = "f".repeat(64))

        val tamperedOldFile = File(testDir, "tampered_base.apk").apply { writeBytes(ByteArray(10000) { 9 }) }
        assertFalse(CallifyDeltaPatcher.applyPatch(tamperedOldFile, patchFile, targetFile))
        assertFalse(targetFile.exists())
    }

    @Test
    fun testLowStorageCheck() {
        val currentFree = testDir.freeSpace
        assertTrue(currentFree > 0)
        assertFalse(CallifyUpdateCrypto.hasSufficientSpace(testDir, currentFree + 100L * 1024 * 1024 * 1024L))
        assertTrue(CallifyUpdateCrypto.hasSufficientSpace(testDir, 1024L * 1024L, safetyBufferBytes = 0L))
        assertFalse(
            CallifyUpdateCrypto.hasSufficientSpace(
                directory = testDir,
                requiredBytes = 50L * 1024 * 1024,
                safetyBufferBytes = 30L * 1024 * 1024,
                availableBytesOverride = 60L * 1024 * 1024
            )
        )
    }

    @Test
    fun testManifestJsonParsingRejectsPlaceholderBlankHashAndNonHttps() {
        val manager = CallifyUpdateManager(context)
        val validSha = "a1b2c3d4e5f60718293a4b5c6d7e8f90a1b2c3d4e5f60718293a4b5c6d7e8f90"
        val validPatchSha = "11223344556677889900aabbccddeeff11223344556677889900aabbccddeeff"

        // Valid manifest parses cleanly
        val validJson = """
            {
              "versionCode": 4,
              "versionName": "1.5.2",
              "title": "Callify 1.5.2",
              "releaseDate": "2026-12-25",
              "releaseNotes": ["Verified delta update"],
              "fullApkUrl": "https://releases.callify-test.org/v1.5.2/Callify.apk",
              "fullApkSha256": "$validSha",
              "fullApkSizeBytes": 80114598,
              "deltaUpdates": [
                {
                  "fromVersionCode": 3,
                  "patchUrl": "https://releases.callify-test.org/v1.5.2/patch.bin",
                  "patchSha256": "$validPatchSha",
                  "patchSizeBytes": 4200000,
                  "targetApkSha256": "$validSha"
                }
              ],
              "isMandatory": false
            }
        """.trimIndent()
        val parsed = manager.parseManifestJson(validJson)
        assertNotNull(parsed)
        assertEquals(4, parsed!!.versionCode)
        assertEquals(1, parsed.deltaUpdates.size)

        // Placeholder GitHub URL MUST be rejected
        assertNull(manager.parseManifestJson(validJson.replace("releases.callify-test.org", "github.com/callify/releases")))
        // Blank SHA-256 MUST be rejected
        assertNull(manager.parseManifestJson(validJson.replace("\"fullApkSha256\": \"$validSha\"", "\"fullApkSha256\": \"\"")))
        // Plain HTTP URL MUST be rejected
        assertNull(manager.parseManifestJson(validJson.replace("https://releases.callify-test.org/v1.5.2/Callify.apk", "http://releases.callify-test.org/v1.5.2/Callify.apk")))
    }

    @Test
    fun testFirestoreParseManifestMapWithDeltaUpdates() {
        val manager = CallifyUpdateManager(context)
        val fullSha = "c".repeat(64)
        val patchSha = "d".repeat(64)

        val validMap = mapOf<String, Any?>(
            "versionCode" to 4L,
            "versionName" to "1.5.2",
            "title" to "Callify 1.5.2",
            "releaseDate" to "2026-12-25",
            "releaseNotes" to listOf("Spark read-only update feed"),
            "fullApkUrl" to "https://releases.callify-test.org/v1.5.2/Callify.apk",
            "fullApkSha256" to fullSha,
            "fullApkSizeBytes" to 80_000_000L,
            "isMandatory" to false,
            "deltaUpdates" to listOf(
                mapOf(
                    "fromVersionCode" to 3L,
                    "patchUrl" to "https://releases.callify-test.org/v1.5.2/patch_3_to_4.patch",
                    "patchSha256" to patchSha,
                    "patchSizeBytes" to 5_000_000L,
                    "targetApkSha256" to fullSha
                ),
                // Invalid delta (missing hash) should be filtered out safely
                mapOf(
                    "fromVersionCode" to 2L,
                    "patchUrl" to "https://releases.callify-test.org/v1.5.2/patch_2_to_4.patch",
                    "patchSha256" to "",
                    "patchSizeBytes" to 6_000_000L
                )
            )
        )

        val manifest = manager.parseManifestMap(validMap)
        assertNotNull(manifest)
        assertEquals(1, manifest!!.deltaUpdates.size)
        assertEquals(3, manifest.deltaUpdates[0].fromVersionCode)
        assertEquals(patchSha, manifest.deltaUpdates[0].patchSha256)
    }

    @Test
    fun testFullApkFallbackWhenDeltaDownloadFails() = runBlocking {
        val (baseFile, targetFile, patchFile) = buildValidBaseAndTarget()
        val manifest = buildManifest(targetFile, patchFile)
        val requestedUrls = mutableListOf<String>()

        val manager = CallifyUpdateManager(
            context = context,
            downloader = { url, outFile, _ ->
                requestedUrls.add(url)
                if (url.endsWith(".patch")) {
                    false // Simulate delta download failure
                } else {
                    targetFile.copyTo(outFile, overwrite = true)
                    true
                }
            },
            signatureVerifier = { _, _ -> true },
            installedApkFileProvider = { baseFile },
            storageFreeSpaceProvider = { 500L * 1024 * 1024 },
            currentVersionCodeOverride = 3,
            currentVersionNameOverride = "1.5.1",
            dispatcher = Dispatchers.Unconfined
        )

        manager.startUpdateSuspend(manifest, preferDelta = true)
        val state = manager.updateState.value
        assertTrue("Expected ReadyToInstall after Full APK fallback, got $state", state is UpdateState.ReadyToInstall)
        val ready = state as UpdateState.ReadyToInstall
        assertFalse("Should have used Full APK fallback", ready.isDeltaReconstructed)
        assertEquals(2, requestedUrls.size)
        assertTrue(requestedUrls[0].endsWith(".patch"))
        assertTrue(requestedUrls[1].endsWith(".apk"))
    }

    @Test
    fun testFullApkFallbackWhenDeltaPatchCorruptOrWrongBase() = runBlocking {
        val (_, targetFile, patchFile) = buildValidBaseAndTarget()
        val wrongBase = File(testDir, "wrong_base.apk").apply { writeBytes(ByteArray(20000) { 0x5A }) }
        val manifest = buildManifest(targetFile, patchFile)
        val requestedUrls = mutableListOf<String>()

        val manager = CallifyUpdateManager(
            context = context,
            downloader = { url, outFile, _ ->
                requestedUrls.add(url)
                if (url.endsWith(".patch")) {
                    // Valid patch bytes that don't match wrongBase
                    patchFile.copyTo(outFile, overwrite = true)
                } else {
                    targetFile.copyTo(outFile, overwrite = true)
                }
                true
            },
            signatureVerifier = { _, _ -> true },
            installedApkFileProvider = { wrongBase },
            storageFreeSpaceProvider = { 500L * 1024 * 1024 },
            currentVersionCodeOverride = 3,
            currentVersionNameOverride = "1.5.1",
            dispatcher = Dispatchers.Unconfined
        )

        manager.startUpdateSuspend(manifest, preferDelta = true)
        val state = manager.updateState.value
        assertTrue("Expected ReadyToInstall via Full APK fallback, got $state", state is UpdateState.ReadyToInstall)
        assertFalse((state as UpdateState.ReadyToInstall).isDeltaReconstructed)
        assertEquals(2, requestedUrls.size)
    }

    @Test
    fun testSignatureMismatchBlocksReconstructedApkWithoutFallback() = runBlocking {
        val (baseFile, targetFile, patchFile) = buildValidBaseAndTarget()
        val manifest = buildManifest(targetFile, patchFile)
        val requestedUrls = mutableListOf<String>()

        val manager = CallifyUpdateManager(
            context = context,
            downloader = { url, outFile, _ ->
                requestedUrls.add(url)
                if (url.endsWith(".patch")) patchFile.copyTo(outFile, overwrite = true)
                else targetFile.copyTo(outFile, overwrite = true)
                true
            },
            signatureVerifier = { _, _ -> false }, // Simulate forged signing certificate
            installedApkFileProvider = { baseFile },
            storageFreeSpaceProvider = { 500L * 1024 * 1024 },
            currentVersionCodeOverride = 3,
            currentVersionNameOverride = "1.5.1",
            dispatcher = Dispatchers.Unconfined
        )

        manager.startUpdateSuspend(manifest, preferDelta = true)
        val state = manager.updateState.value
        assertTrue("Signature mismatch must emit Error, got $state", state is UpdateState.Error)
        assertTrue((state as UpdateState.Error).message.contains("Security Alert"))
        assertFalse("Must NOT offer retry on signature mismatch", state.canRetryFull)
        assertEquals("Must NOT fall back to full APK after signature mismatch", 1, requestedUrls.size)
        val leftoverApk = File(context.cacheDir, "updates/Callify_v1.5.2_reconstructed.apk")
        assertFalse("Rejected reconstructed APK must be deleted", leftoverApk.exists())
    }

    @Test
    fun testSignatureMismatchBlocksFullApkAndDeletesFile() = runBlocking {
        val (baseFile, targetFile, _) = buildValidBaseAndTarget()
        val manifest = buildManifest(targetFile, patchFile = null)

        val manager = CallifyUpdateManager(
            context = context,
            downloader = { _, outFile, _ ->
                targetFile.copyTo(outFile, overwrite = true)
                true
            },
            signatureVerifier = { _, _ -> false },
            installedApkFileProvider = { baseFile },
            storageFreeSpaceProvider = { 500L * 1024 * 1024 },
            currentVersionCodeOverride = 3,
            currentVersionNameOverride = "1.5.1",
            dispatcher = Dispatchers.Unconfined
        )

        manager.startUpdateSuspend(manifest, preferDelta = false)
        val state = manager.updateState.value
        assertTrue(state is UpdateState.Error)
        assertFalse((state as UpdateState.Error).canRetryFull)
        assertFalse(File(context.cacheDir, "updates/Callify_v1.5.2_full.apk").exists())
    }

    @Test
    fun testLowStorageSkipsDeltaOrBlocksWhenInsufficient() = runBlocking {
        val (baseFile, targetFile, patchFile) = buildValidBaseAndTarget()
        val manifest = buildManifest(targetFile, patchFile)

        // Enough for full + 30MB safety, NOT enough for patch + full + 30MB safety
        val justEnoughForFull = targetFile.length() + CallifyUpdateManager.SAFETY_BUFFER_BYTES + 100L
        val requestedUrls = mutableListOf<String>()

        val skipDeltaManager = CallifyUpdateManager(
            context = context,
            downloader = { url, outFile, _ ->
                requestedUrls.add(url)
                targetFile.copyTo(outFile, overwrite = true)
                true
            },
            signatureVerifier = { _, _ -> true },
            installedApkFileProvider = { baseFile },
            storageFreeSpaceProvider = { justEnoughForFull },
            currentVersionCodeOverride = 3,
            currentVersionNameOverride = "1.5.1",
            dispatcher = Dispatchers.Unconfined
        )

        skipDeltaManager.startUpdateSuspend(manifest, preferDelta = true)
        assertEquals(1, requestedUrls.size)
        assertTrue("Should skip delta and download full APK directly", requestedUrls[0].endsWith(".apk"))
        assertTrue(skipDeltaManager.updateState.value is UpdateState.ReadyToInstall)

        // Insufficient even for full APK -> must abort safely before downloading
        val noDownloadUrls = mutableListOf<String>()
        val lowSpaceManager = CallifyUpdateManager(
            context = context,
            downloader = { url, _, _ ->
                noDownloadUrls.add(url)
                true
            },
            installedApkFileProvider = { baseFile },
            storageFreeSpaceProvider = { 1024L },
            currentVersionCodeOverride = 3,
            currentVersionNameOverride = "1.5.1",
            dispatcher = Dispatchers.Unconfined
        )

        lowSpaceManager.startUpdateSuspend(manifest, preferDelta = true)
        assertTrue(noDownloadUrls.isEmpty())
        assertTrue(lowSpaceManager.updateState.value is UpdateState.Error)
        assertTrue((lowSpaceManager.updateState.value as UpdateState.Error).message.contains("Insufficient storage"))
    }

    @Test
    fun testUnconfiguredManifestReturnsHonestErrorNotFakeUpdate() = runBlocking {
        val manager = CallifyUpdateManager(
            context = context,
            manifestProvider = { null },
            currentVersionCodeOverride = 3,
            currentVersionNameOverride = "1.5.1",
            dispatcher = Dispatchers.Unconfined
        )

        assertEquals("", CallifyUpdateManager.DEFAULT_GITHUB_MANIFEST_URL)
        manager.checkForUpdatesSuspend()
        assertTrue(manager.updateState.value is UpdateState.Error)
    }

    @Test
    fun testDynamicSavingsComputation() {
        val manager = CallifyUpdateManager(context)
        assertEquals(75, manager.computeSavingsPercent(100_000_000L, 25_000_000L))
        assertEquals(0, manager.computeSavingsPercent(100_000_000L, 120_000_000L))
        assertEquals(0, manager.computeSavingsPercent(0L, 1000L))
    }

    @Test
    fun testUserDataAndSavedAccountsPreserved() {
        SavedAccountsStore.upsertAccount(
            context,
            SavedAccount(
                uid = "test_user_uid",
                email = "test@callify.com",
                displayName = "Test User",
                photoUrl = "",
                phone = "+8801700000000",
                lastUsedAt = System.currentTimeMillis()
            )
        )

        val accounts = SavedAccountsStore.getAccounts(context)
        val saved = accounts.firstOrNull { it.uid == "test_user_uid" }
        assertNotNull("Saved account must be preserved intact", saved)
        assertEquals("Test User", saved?.displayName)

        SavedAccountsStore.removeAccount(context, "test_user_uid")
    }
}
