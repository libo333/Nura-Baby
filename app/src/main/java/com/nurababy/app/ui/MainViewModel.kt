package com.nurababy.app.ui

import android.content.Context
import android.database.sqlite.SQLiteException
import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nurababy.app.BuildConfig
import com.nurababy.app.R
import com.nurababy.app.analytics.AnalyticsTracker
import com.nurababy.app.auth.AuthExchangeResult
import com.nurababy.app.auth.GoogleAuthApi
import com.nurababy.app.auth.GoogleAuthClient
import com.nurababy.app.auth.UnconfiguredGoogleAuthApi
import com.nurababy.app.auth.GoogleSignInResult
import com.nurababy.app.auth.SessionStore
import com.nurababy.app.auth.StoredAccount
import com.nurababy.app.data.AppException
import com.nurababy.app.data.BabyEntity
import com.nurababy.app.data.CareRecordEntity
import com.nurababy.app.data.CareRepository
import com.nurababy.app.data.CareType
import com.nurababy.app.data.SleepRecordEntity
import com.nurababy.app.data.SleepRepository
import com.nurababy.app.data.credit.CreditApi
import com.nurababy.app.data.credit.CreditResult
import com.nurababy.app.data.sync.SyncEngine
import com.nurababy.app.data.sync.SyncOutcome
import com.nurababy.app.data.sync.SyncScheduler
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val baby: BabyEntity? = null,
    val records: List<SleepRecordEntity> = emptyList(),
    val careRecords: List<CareRecordEntity> = emptyList(),
    val isLoading: Boolean = true
)

/**
 * A one-shot message for the snackbar. [undoRecordId] / [undoCareId] are set when the action can
 * be reverted, so the UI can offer an "Undo" action that restores the record.
 */
data class UiMessage(
    @param:StringRes val textRes: Int,
    val undoRecordId: String? = null,
    val undoCareId: String? = null
)

/** Signed-in Google account shown on the profile screen. */
data class AccountState(
    val uid: String? = null,
    val displayName: String? = null
) {
    val isSignedIn: Boolean get() = !uid.isNullOrBlank()
}

/** Cloud sync state shown on the profile screen (doc 5.4). */
data class SyncStatus(
    val syncing: Boolean = false,
    val lastSyncedAt: Long? = null,
    val pendingCount: Int = 0,
    val failedReason: String? = null
) {
    val hasFailed: Boolean get() = failedReason != null
}

/** Credit balance plus the AI assistant state (development doc 10.6). */
data class CreditState(
    val credits: Int? = null,
    val asking: Boolean = false,
    val question: String? = null,
    val answer: String? = null,
    val error: String? = null,
    val insufficient: Boolean = false
)

class MainViewModel(
    private val repository: SleepRepository,
    private val careRepository: CareRepository,
    private val sessionStore: SessionStore,
    private val authClient: GoogleAuthClient,
    private val authApi: GoogleAuthApi,
    private val syncEngine: SyncEngine? = null,
    private val creditApi: CreditApi? = null
) : ViewModel() {
    /** Sign-in is only offered when a server client id was configured for this build. */
    val isSignInAvailable: Boolean get() = authClient.isConfigured

    private val _account = MutableStateFlow(
        sessionStore.currentAccount()?.toAccountState() ?: AccountState()
    )
    val account: StateFlow<AccountState> = _account

    private val _syncStatus = MutableStateFlow(SyncStatus())
    val syncStatus: StateFlow<SyncStatus> = _syncStatus

    private val _creditState = MutableStateFlow(CreditState())
    val creditState: StateFlow<CreditState> = _creditState

    val uiState: StateFlow<HomeUiState> =
        combine(
            repository.observeBaby(),
            repository.observeRecords(),
            careRepository.observeRecords()
        ) { baby, records, careRecords ->
            HomeUiState(
                baby = baby,
                records = records,
                careRecords = careRecords,
                isLoading = false
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = HomeUiState()
        )

    private val _message = MutableStateFlow<UiMessage?>(null)
    val message: StateFlow<UiMessage?> = _message

    fun clearMessage() {
        _message.value = null
    }

    fun saveBaby(name: String, birthDate: LocalDate) = launchAction {
        repository.saveBaby(name, birthDate)
    }

    fun startSleep(babyId: String) = launchAction {
        repository.startSleep(babyId)
    }

    fun endSleep() = launchAction {
        repository.endSleep()
    }

    fun startNightWake(babyId: String) = launchAction {
        repository.startNightWake(babyId)
    }

    fun saveSleep(babyId: String, id: String?, startedAt: Long, endedAt: Long) =
        launchAction {
            repository.saveManualSleep(babyId, id, startedAt, endedAt)
        }

    fun deleteSleep(id: String) = launchAction(
        onSuccess = { _message.value = UiMessage(R.string.delete_sleep_done, undoRecordId = id) }
    ) {
        repository.deleteSleep(id)
    }

    fun restoreSleep(id: String) = launchAction {
        repository.restoreSleep(id)
    }

    fun addCare(
        babyId: String,
        type: CareType,
        at: Long,
        value: Double?,
        unit: String?,
        note: String?
    ) = launchAction {
        careRepository.addCare(babyId, type, at, value, unit, note)
    }

    fun deleteCare(id: String) = launchAction(
        onSuccess = { _message.value = UiMessage(R.string.delete_care_done, undoCareId = id) }
    ) {
        careRepository.deleteCare(id)
    }

    fun restoreCare(id: String) = launchAction {
        careRepository.restoreCare(id)
    }

    /** Google sign-in is optional; local records keep working without an account (doc 8.3). */
    fun signIn(context: Context) {
        viewModelScope.launch {
            when (val result = authClient.signIn(context)) {
                is GoogleSignInResult.Success -> {
                    // Doc 8.4: the Google ID token is what the business backend verifies. The
                    // local account is saved first so sign-in works even without a backend.
                    sessionStore.saveAccount(result.uid, result.displayName, result.idToken)
                    exchangeSessionToken(result.idToken)
                    if (sessionStore.markRegistered(result.uid)) {
                        AnalyticsTracker.trackRegister(context, result.uid, result.displayName.orEmpty())
                    }
                    // Contract 3.2: right after register, send one more active carrying the uid.
                    AnalyticsTracker.trackActive(context)
                    _account.value = AccountState(uid = result.uid, displayName = result.displayName)
                    // Doc 8.3: attach the local profile to the account silently when the account
                    // has no data yet; only ask the user when both sides have records.
                    syncEngine?.attachLocalProfile(result.uid)
                    // Doc 5.4: sync right after sign-in, and register the periodic background sync.
                    SyncScheduler.syncNow(context)
                    SyncScheduler.schedulePeriodic(context)
                    // Doc 10.6: load the credit balance right after sign-in.
                    refreshCredits()
                }
                GoogleSignInResult.Cancelled -> Unit
                is GoogleSignInResult.Failed -> {
                    // Debug builds only: a misconfigured OAuth client (e.g. a missing SHA-1) is
                    // diagnosable from logcat; release builds never log sign-in details.
                    if (BuildConfig.DEBUG) Log.w(LOG_TAG, "Google sign-in failed: ${result.reason}")
                    _message.value = UiMessage(R.string.error_sign_in_failed)
                }
            }
        }
    }

    /**
     * Exchanges the Google ID token for a backend session (doc 8.4). While the business backend
     * is not configured this is a no-op: sign-in stays local-only and nothing is sent anywhere.
     * A backend failure never blocks sign-in; it is only logged in debug builds.
     */
    private suspend fun exchangeSessionToken(idToken: String?) {
        if (idToken.isNullOrBlank() || !authApi.isConfigured) return
        when (val result = authApi.exchange(idToken)) {
            is AuthExchangeResult.Success -> sessionStore.saveSessionToken(
                result.sessionToken,
                result.expiresAt
            )
            AuthExchangeResult.Unavailable -> Unit
            is AuthExchangeResult.Failed ->
                if (BuildConfig.DEBUG) Log.w(LOG_TAG, "Auth exchange failed: ${result.reason}")
        }
    }

    fun signOut() {
        sessionStore.clearAccount()
        _account.value = AccountState()
        _syncStatus.value = SyncStatus()
    }

    /** Manual "Sync now" from the profile screen (doc 5.4). No-op while signed out. */
    fun syncNow() {
        val token = sessionStore.currentSessionToken() ?: return
        val engine = syncEngine ?: return
        viewModelScope.launch {
            _syncStatus.value = _syncStatus.value.copy(syncing = true, failedReason = null)
            when (val outcome = engine.sync(token)) {
                is SyncOutcome.Synced -> _syncStatus.value = SyncStatus(
                    syncing = false,
                    lastSyncedAt = System.currentTimeMillis(),
                    pendingCount = engine.pendingCount()
                )
                SyncOutcome.Unauthorized -> _syncStatus.value = SyncStatus(
                    syncing = false,
                    failedReason = REASON_SESSION_EXPIRED
                )
                SyncOutcome.NotConfigured -> _syncStatus.value = SyncStatus(syncing = false)
                is SyncOutcome.Failed -> _syncStatus.value = SyncStatus(
                    syncing = false,
                    failedReason = outcome.reason
                )
            }
        }
    }

    /** Refreshes the pending count shown on the profile screen. */
    fun refreshSyncStatus() {
        val engine = syncEngine ?: return
        viewModelScope.launch {
            _syncStatus.value = _syncStatus.value.copy(pendingCount = engine.pendingCount())
        }
    }

    /** Fetches the current credit balance (doc 10.6). No-op while signed out. */
    fun refreshCredits() {
        val token = sessionStore.currentSessionToken() ?: return
        val api = creditApi ?: return
        viewModelScope.launch {
            when (val result = api.balance(token)) {
                is CreditResult.Success -> _creditState.value =
                    _creditState.value.copy(credits = result.value, error = null)
                CreditResult.Unauthorized -> _creditState.value =
                    _creditState.value.copy(error = REASON_SESSION_EXPIRED)
                is CreditResult.InsufficientCredits -> Unit
                is CreditResult.Failed -> _creditState.value =
                    _creditState.value.copy(error = result.reason)
            }
        }
    }

    /**
     * Sends one question to the AI assistant. The server charges 2 credits per answer
     * (doc 10.6.4); `402` is surfaced as [CreditState.insufficient] so the UI can prompt to
     * subscribe (doc 10.3).
     */
    fun askAi(question: String) {
        val trimmed = question.trim()
        if (trimmed.isEmpty()) return
        val token = sessionStore.currentSessionToken() ?: return
        val api = creditApi ?: return
        viewModelScope.launch {
            _creditState.value = _creditState.value.copy(
                asking = true,
                question = trimmed,
                answer = null,
                error = null,
                insufficient = false
            )
            val requestId = UUID.randomUUID().toString()
            when (val result = api.ask(token, requestId, trimmed)) {
                is CreditResult.Success -> _creditState.value = _creditState.value.copy(
                    asking = false,
                    answer = result.value.answer,
                    credits = result.value.credits
                )
                CreditResult.Unauthorized -> _creditState.value = _creditState.value.copy(
                    asking = false,
                    error = REASON_SESSION_EXPIRED
                )
                is CreditResult.InsufficientCredits -> _creditState.value = _creditState.value.copy(
                    asking = false,
                    insufficient = true,
                    credits = result.credits
                )
                is CreditResult.Failed -> _creditState.value = _creditState.value.copy(
                    asking = false,
                    error = result.reason
                )
            }
        }
    }

    fun clearAiAnswer() {
        _creditState.value = _creditState.value.copy(answer = null, question = null, error = null)
    }

    private fun StoredAccount.toAccountState(): AccountState =
        AccountState(uid = uid, displayName = displayName)

    private fun launchAction(
        onSuccess: (() -> Unit)? = null,
        action: suspend () -> Unit
    ) {
        viewModelScope.launch {
            try {
                action()
                _message.value = null
                onSuccess?.invoke()
            } catch (error: CancellationException) {
                throw error
            } catch (error: AppException) {
                _message.value = UiMessage(error.error.messageRes())
            } catch (error: SQLiteException) {
                Log.e("NuraBaby", "Local database operation failed", error)
                _message.value = UiMessage(R.string.error_local_save_failed)
            } catch (error: Exception) {
                Log.e("NuraBaby", "Unexpected failure", error)
                _message.value = UiMessage(R.string.error_unknown)
            }
        }
    }

    private companion object {
        const val LOG_TAG = "NuraBaby"
        const val REASON_SESSION_EXPIRED = "session_expired"
    }

    class Factory(
        private val repository: SleepRepository,
        private val careRepository: CareRepository,
        private val sessionStore: SessionStore,
        private val authClient: GoogleAuthClient,
        private val authApi: GoogleAuthApi = UnconfiguredGoogleAuthApi(),
        private val syncEngine: SyncEngine? = null,
        private val creditApi: CreditApi? = null
    ) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (!modelClass.isAssignableFrom(MainViewModel::class.java)) {
                throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
            }
            return requireNotNull(
                modelClass.cast(
                    MainViewModel(
                        repository,
                        careRepository,
                        sessionStore,
                        authClient,
                        authApi,
                        syncEngine,
                        creditApi
                    )
                )
            )
        }
    }
}
