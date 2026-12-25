package com.example.data

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class CallifyAdminViewModel(
    private val adminRepo: CallifyAdminRepository,
    val currentUserId: String
) : ViewModel() {

    val isSuperAdmin: Boolean
        get() = CallifyConstants.isSuperAdminUser(Firebase.auth.currentUser)

    private fun <T> Flow<T>.toAdminState(label: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val fsError = error.unwrapFirestoreError()
                if (fsError !is FirebaseFirestoreException && error is CancellationException) {
                    throw error
                }
                Log.w("AdminVM", "Admin stream error ($label)", fsError)
                emit(UiState.Error(fsError.message ?: "Unable to load $label"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val usersState = adminRepo.observeAllUsers().toAdminState("users")
    val chatsState = adminRepo.observeAllChats().toAdminState("chats")
    val communitiesState = adminRepo.observeAllCommunities().toAdminState("communities")
    val callsState = adminRepo.observeAllCalls().toAdminState("calls")
    val reportsState = adminRepo.observeAllReports().toAdminState("reports")
    val adminsState = adminRepo.observeAdmins().toAdminState("admins")
    val auditLogsState = adminRepo.observeAuditLogs().toAdminState("audit logs")

    fun moderateUser(targetUid: String, suspended: Boolean, banned: Boolean, onDone: (String) -> Unit) {
        viewModelScope.launch {
            adminRepo.setUserModeration(targetUid, suspended, banned)
                .onSuccess { onDone("User status updated.") }
                .onFailure { onDone(it.message ?: "Update failed.") }
        }
    }

    fun appointAdmin(adminUid: String, roleLabel: String, onDone: (String) -> Unit) {
        viewModelScope.launch {
            adminRepo.appointAdmin(adminUid, roleLabel)
                .onSuccess { onDone("Admin appointed.") }
                .onFailure { onDone(it.message ?: "Appointment failed.") }
        }
    }

    fun removeAdmin(adminUid: String, onDone: (String) -> Unit) {
        viewModelScope.launch {
            adminRepo.removeAdmin(adminUid)
                .onSuccess { onDone("Admin removed.") }
                .onFailure { onDone(it.message ?: "Removal failed.") }
        }
    }

    fun resolveReport(reportId: String, status: String, onDone: (String) -> Unit) {
        viewModelScope.launch {
            adminRepo.updateReportStatus(reportId, status)
                .onSuccess { onDone("Report marked $status.") }
                .onFailure { onDone(it.message ?: "Update failed.") }
        }
    }

    fun saveSettings(
        announcement: String,
        maintenanceMode: Boolean,
        allowNewGroups: Boolean,
        allowPublicChannels: Boolean,
        maxUploadMb: Long,
        onDone: (String) -> Unit
    ) {
        viewModelScope.launch {
            adminRepo.savePlatformSettings(
                announcement = announcement,
                maintenanceMode = maintenanceMode,
                allowNewGroups = allowNewGroups,
                allowPublicChannels = allowPublicChannels,
                maxUploadMb = maxUploadMb
            ).onSuccess { onDone("Platform settings saved.") }
                .onFailure { onDone(it.message ?: "Failed to save settings.") }
        }
    }

    fun publishOfficialStatus(
        content: String,
        bgHex: String,
        officialCategory: String,
        statusType: String = "text",
        caption: String = "",
        mediaDataUrl: String = "",
        onComplete: (Boolean, String) -> Unit
    ) {
        viewModelScope.launch {
            adminRepo.publishOfficialStatus(
                content = content,
                bgHex = bgHex,
                officialCategory = officialCategory,
                statusType = statusType,
                caption = caption,
                mediaDataUrl = mediaDataUrl
            ).onSuccess {
                onComplete(true, "Official $statusType update published!")
            }.onFailure { err ->
                onComplete(false, err.message ?: "Failed to publish announcement")
            }
        }
    }
}
