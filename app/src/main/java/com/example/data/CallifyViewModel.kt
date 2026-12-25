package com.example.data

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class CallifyTab {
    CHATS, UPDATES, COMMUNITIES, CALLS, SETTINGS
}

class CallifyViewModel(
    val repository: CallifyRepository,
    val adminRepository: CallifyAdminRepository,
    val currentUserId: String,
    val deviceId: String = "default_device"
) : ViewModel() {

    private companion object {
        const val TAG = "CallifyVM"
        const val STOP_TIMEOUT = 5000L
    }

    private fun <T> Flow<T>.toUiState(label: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val fsError = error.unwrapFirestoreError()
                if (fsError !is com.google.firebase.firestore.FirebaseFirestoreException && error is CancellationException) {
                    throw error
                }
                Log.w(TAG, "Stream error ($label)", fsError)
                emit(UiState.Error(fsError.message ?: "Failed to load $label"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT),
                initialValue = UiState.Loading
            )

    private val _selectedTab = MutableStateFlow(CallifyTab.CHATS)
    val selectedTab: StateFlow<CallifyTab> = _selectedTab.asStateFlow()

    private val _activeChatId = MutableStateFlow<String?>(null)
    val activeChatId: StateFlow<String?> = _activeChatId.asStateFlow()

    private val _activeCommunityId = MutableStateFlow<String?>(null)
    val activeCommunityId: StateFlow<String?> = _activeCommunityId.asStateFlow()

    private val _activeProfileUserId = MutableStateFlow<String?>(null)
    val activeProfileUserId: StateFlow<String?> = _activeProfileUserId.asStateFlow()

    private val _showAdminDashboard = MutableStateFlow(false)
    val showAdminDashboard: StateFlow<Boolean> = _showAdminDashboard.asStateFlow()

    private val _activeCallId = MutableStateFlow<String?>(null)
    val activeCallId: StateFlow<String?> = _activeCallId.asStateFlow()

    private val _isAdmin = MutableStateFlow(
        CallifyConstants.isSuperAdminUser(Firebase.auth.currentUser)
    )
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    val isSuperAdmin: Boolean
        get() = CallifyConstants.isSuperAdminUser(Firebase.auth.currentUser)

    private val _snackbarMessage = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessage: SharedFlow<String> = _snackbarMessage.asSharedFlow()

    private val _isOffline = MutableStateFlow(false)
    val isOffline: StateFlow<Boolean> = _isOffline.asStateFlow()

    val profileState: StateFlow<UiState<UserProfile?>> =
        repository.observeProfile(currentUserId).toUiState("profile")

    val directoryState: StateFlow<UiState<List<DirectoryEntry>>> =
        repository.observeDirectory().toUiState("directory")

    val platformSettingsState: StateFlow<UiState<PlatformSettings?>> =
        repository.observePlatformSettings().toUiState("settings")

    val chatsState: StateFlow<UiState<List<Chat>>> =
        repository.observeChats(currentUserId).toUiState("chats")

    val statusesState: StateFlow<UiState<List<StatusUpdate>>> = combine(
        repository.observePublicStatuses(),
        repository.observeMyStatuses(currentUserId)
    ) { pub, mine ->
        (pub + mine)
            .distinctBy { it.id }
            .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
    }.toUiState("statuses")

    val communitiesState: StateFlow<UiState<List<Community>>> = combine(
        repository.observePublicCommunities(),
        repository.observeMyCommunities(currentUserId)
    ) { pub, mine ->
        (pub + mine)
            .distinctBy { it.id }
            .sortedByDescending { it.followerCount }
    }.toUiState("communities")

    val callsState: StateFlow<UiState<List<CallRecord>>> =
        repository.observeCalls(currentUserId).toUiState("calls")

    val contactsState: StateFlow<UiState<List<ContactEntry>>> =
        repository.observeContacts(currentUserId).toUiState("contacts")

    val blockedState: StateFlow<UiState<List<BlockedEntry>>> =
        repository.observeBlocked(currentUserId).toUiState("blocked")

    val friendRequestsState: StateFlow<UiState<List<FriendRequest>>> =
        repository.observeFriendRequests(currentUserId).toUiState("friend_requests")

    init {
        viewModelScope.launch {
            Firebase.auth.currentUser?.let { user ->
                repository.ensureUserProfile(user).onFailure { err ->
                    notify(err.message ?: "Could not sync profile.")
                }
                try {
                    com.google.firebase.messaging.FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
                        if (!token.isNullOrBlank()) {
                            viewModelScope.launch {
                                repository.updateFcmToken(user.uid, deviceId, token)
                            }
                        }
                    }
                } catch (_: Exception) {}
            }
            _isAdmin.value = repository.checkIsAdmin(currentUserId)
        }
    }

    suspend fun clearCurrentDeviceToken() {
        repository.removeDeviceFcmToken(currentUserId, deviceId)
    }

    fun selectTab(tab: CallifyTab) {
        _selectedTab.value = tab
    }

    fun openChat(chatId: String?) {
        _activeChatId.value = chatId
    }

    fun openCommunity(communityId: String?) {
        _activeCommunityId.value = communityId
    }

    fun openUserProfile(userId: String?) {
        _activeProfileUserId.value = userId?.takeIf { it.isNotBlank() }
    }

    fun openAdminDashboard(open: Boolean) {
        if (open && !_isAdmin.value) {
            notify("Admin access denied.")
            return
        }
        _showAdminDashboard.value = open
    }

    fun setActiveCall(callId: String?) {
        _activeCallId.value = callId
    }

    fun setOffline(offline: Boolean) {
        _isOffline.value = offline
    }

    fun notify(message: String) {
        _snackbarMessage.tryEmit(message)
    }

    fun runAction(successMessage: String? = null, block: suspend () -> Result<*>) {
        viewModelScope.launch {
            val result = block()
            result.onSuccess {
                if (!successMessage.isNullOrBlank()) notify(successMessage)
            }.onFailure { err ->
                notify(err.localizedMessage ?: "Action failed")
            }
        }
    }

    fun observeMessages(chatId: String): Flow<UiState<List<Message>>> =
        repository.observeMessages(chatId, currentUserId)
            .map<List<Message>, UiState<List<Message>>> { UiState.Success(it) }
            .catch { error ->
                val fsError = error.unwrapFirestoreError()
                if (fsError !is com.google.firebase.firestore.FirebaseFirestoreException && error is CancellationException) {
                    throw error
                }
                emit(UiState.Error(fsError.message ?: "Failed to load messages"))
            }

    fun observeTyping(chatId: String): Flow<List<TypingIndicator>> =
        repository.observeTyping(chatId, currentUserId)
            .catch { error ->
                val fsError = error.unwrapFirestoreError()
                if (fsError !is com.google.firebase.firestore.FirebaseFirestoreException && error is CancellationException) {
                    throw error
                }
                emit(emptyList())
            }

    fun observeCommunityPosts(community: Community): Flow<UiState<List<CommunityPost>>> =
        repository.observeCommunityPosts(community, currentUserId)
            .map<List<CommunityPost>, UiState<List<CommunityPost>>> { UiState.Success(it) }
            .catch { error ->
                val fsError = error.unwrapFirestoreError()
                if (fsError !is com.google.firebase.firestore.FirebaseFirestoreException && error is CancellationException) {
                    throw error
                }
                emit(UiState.Error(fsError.message ?: "Failed to load posts"))
            }

    fun startVoiceOrVideoCall(calleeIds: List<String>, callType: String) {
        val callerName = (profileState.value as? UiState.Success)?.data?.displayName ?: "Callify User"
        viewModelScope.launch {
            repository.startCall(callerName, calleeIds, callType)
                .onSuccess { id -> _activeCallId.value = id }
                .onFailure { notify(it.message ?: "Failed to start call") }
        }
    }

    fun deleteCallHistory(callId: String) {
        runAction("Call log deleted") {
            repository.deleteCallHistory(callId)
        }
    }

    fun deleteMultipleCallHistories(callIds: List<String>) {
        viewModelScope.launch {
            var successCount = 0
            for (id in callIds) {
                repository.deleteCallHistory(id).onSuccess { successCount++ }
            }
            if (successCount > 0) {
                notify("Deleted $successCount call log(s)")
            }
        }
    }
}
