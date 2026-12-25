package com.example

import com.example.data.CallifyConstants
import com.example.data.CallifyIdentityResolver
import com.example.data.ChatSearchFilter
import com.example.data.DirectoryEntry
import com.example.data.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CallifySecurityHardeningTest {

    @Test
    fun userProfileAndDirectoryEntry_defaultToNoPublicPhoneConsent() {
        val profile = UserProfile(userId = "u1", displayName = "Alice", username = "alice_r")
        val directoryEntry = DirectoryEntry(userId = "u1", displayName = "Alice", username = "alice_r")

        assertFalse(profile.phonePublicConsent)
        assertFalse(directoryEntry.phonePublicConsent)
        assertEquals("", directoryEntry.phone)
        assertEquals("", directoryEntry.phoneDigits)
    }

    @Test
    fun sanitizePublicDirectoryEntry_stripsPhoneAndDigitsWithoutExplicitConsent() {
        val legacyUnconsented = DirectoryEntry(
            userId = "u_legacy",
            displayName = "Tariq Hasan",
            username = "tariq_h",
            bio = "Callify user",
            phonePublicConsent = false,
            phone = "+8801712345678",
            phoneDigits = "8801712345678"
        )

        val sanitized = CallifyIdentityResolver.sanitizePublicDirectoryEntry(legacyUnconsented)
        assertFalse(sanitized.phonePublicConsent)
        assertEquals("", sanitized.phone)
        assertEquals("", sanitized.phoneDigits)
        assertEquals("tariq_h", sanitized.username)
        assertEquals("Tariq Hasan", sanitized.displayName)
    }

    @Test
    fun sanitizePublicDirectoryEntry_preservesPhoneWhenExplicitlyConsented_unlessEmail() {
        val consented = DirectoryEntry(
            userId = "u_optin",
            displayName = "Nadia Islam",
            username = "nadia_i",
            phonePublicConsent = true,
            phone = "+8801911223344",
            phoneDigits = "8801911223344"
        )
        val sanitizedConsented = CallifyIdentityResolver.sanitizePublicDirectoryEntry(consented)
        assertTrue(sanitizedConsented.phonePublicConsent)
        assertEquals("+8801911223344", sanitizedConsented.phone)
        assertEquals("8801911223344", sanitizedConsented.phoneDigits)

        val consentedWithEmail = consented.copy(phone = "nadia@gmail.com", phoneDigits = "12345")
        val sanitizedEmail = CallifyIdentityResolver.sanitizePublicDirectoryEntry(consentedWithEmail)
        assertEquals("", sanitizedEmail.phone)
        assertEquals("", sanitizedEmail.phoneDigits)
    }

    @Test
    fun privateSearch_blocksPhoneLookupWithoutConsentWhileKeepingUsernameSearchWorking() {
        val privatePhoneUser = DirectoryEntry(
            userId = "u_priv",
            displayName = "Sadia Karim",
            username = "sadia_karim",
            phonePublicConsent = false,
            phone = "+8801611002233",
            phoneDigits = "8801611002233"
        )

        // Cannot be found by phone number when consent is false
        assertFalse(ChatSearchFilter.matchesDirectoryEntryPrivate(privatePhoneUser, "01611002233"))
        assertFalse(ChatSearchFilter.matchesDirectoryEntryPrivate(privatePhoneUser, "+8801611002233"))

        // Still discoverable by @username and displayName
        assertTrue(ChatSearchFilter.matchesDirectoryEntryPrivate(privatePhoneUser, "@sadia_karim"))
        assertTrue(ChatSearchFilter.matchesDirectoryEntryPrivate(privatePhoneUser, "Sadia"))

        // Email queries remain blocked
        assertFalse(ChatSearchFilter.matchesDirectoryEntryPrivate(privatePhoneUser, "sadia@gmail.com"))

        // Becomes phone-searchable only after explicit consent
        val consentedUser = privatePhoneUser.copy(phonePublicConsent = true)
        assertTrue(ChatSearchFilter.matchesDirectoryEntryPrivate(consentedUser, "01611002233"))
    }

    @Test
    fun superAdminAuth_requiresNonAnonymousVerifiedPhoneOrVerifiedGoogleEmail() {
        // Null user denied
        assertFalse(CallifyConstants.isSuperAdminUser(null))

        // Anonymous user denied even if claims exist
        assertFalse(
            CallifyConstants.isSuperAdminClaims(
                isAnonymous = true,
                phoneNumber = CallifyConstants.SUPER_ADMIN_PHONE,
                email = CallifyConstants.SUPER_ADMIN_EMAIL,
                isEmailVerified = true
            )
        )

        // Unverified email denied
        assertFalse(
            CallifyConstants.isSuperAdminClaims(
                isAnonymous = false,
                phoneNumber = null,
                email = CallifyConstants.SUPER_ADMIN_EMAIL,
                isEmailVerified = false
            )
        )

        // Normal user denied
        assertFalse(
            CallifyConstants.isSuperAdminClaims(
                isAnonymous = false,
                phoneNumber = "+8801700000000",
                email = "someone@gmail.com",
                isEmailVerified = true
            )
        )

        // Verified Super Admin Phone allowed
        assertTrue(
            CallifyConstants.isSuperAdminClaims(
                isAnonymous = false,
                phoneNumber = CallifyConstants.SUPER_ADMIN_PHONE,
                email = null,
                isEmailVerified = false
            )
        )

        // Verified Super Admin Google Email (case-insensitive) allowed
        assertTrue(
            CallifyConstants.isSuperAdminClaims(
                isAnonymous = false,
                phoneNumber = null,
                email = "PMD21285@GMAIL.COM",
                isEmailVerified = true
            )
        )
    }
}
