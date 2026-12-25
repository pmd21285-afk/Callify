package com.example.util

import android.content.Context
import android.provider.ContactsContract

data class DevicePhoneContact(
    val name: String,
    val phone: String
)

object ContactsReader {
    fun loadDeviceContacts(context: Context, limit: Int = 25): List<DevicePhoneContact> {
        val results = mutableListOf<DevicePhoneContact>()
        return try {
            val cursor = context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
            )
            cursor?.use { c ->
                val nameIdx = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val phoneIdx = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val seen = mutableSetOf<String>()
                while (c.moveToNext() && results.size < limit) {
                    val name = if (nameIdx >= 0) c.getString(nameIdx)?.trim().orEmpty() else ""
                    val phone = if (phoneIdx >= 0) c.getString(phoneIdx)?.trim().orEmpty() else ""
                    val key = "$name|$phone"
                    if (name.isNotBlank() && phone.isNotBlank() && seen.add(key)) {
                        results.add(DevicePhoneContact(name = name, phone = phone))
                    }
                }
            }
            results
        } catch (_: SecurityException) {
            emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }
}
