package com.example.fieldsurveyandroid.data

import android.content.Context
import android.util.Log
import com.example.fieldsurveyandroid.domain.SyncQueue
import com.example.fieldsurveyandroid.domain.SyncState
import com.example.fieldsurveyandroid.domain.SurveyDraft
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.util.UUID

/**
 * Over-engineered reactive offline synchronization state machine.
 * Monitors queue and processes background uploads with retries.
 */
class SyncManager private constructor(private val context: Context) {

    private val repository by lazy { SurveyRepository.getInstance(context) }
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())

    private val _syncState = MutableStateFlow<SyncState>(SyncState.Idle)
    val syncState: StateFlow<SyncState> = _syncState.asStateFlow()

    private val processingLock = Any()
    private var isProcessing = false

    companion object {
        private const val TAG = "SyncManager"

        @Volatile
        private var INSTANCE: SyncManager? = null

        fun getInstance(context: Context): SyncManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: SyncManager(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    fun enqueueSync(draftId: String) {
        val queueId = UUID.randomUUID().toString()
        val newItem = SyncQueue(
            queueId = queueId,
            surveyDraftId = draftId,
            retryCount = 0,
            state = "PENDING"
        )
        
        // Insert queue record to SQLite via repository
        repository.insertSyncQueue(newItem)
        
        // Automatically trigger background queue processing
        startProcessingQueue()
    }

    fun startProcessingQueue(): Flow<SyncState> {
        scope.launch {
            synchronized(processingLock) {
                if (isProcessing) {
                    Log.d(TAG, "Sync already in progress, skipping trigger.")
                    return@launch
                }
                isProcessing = true
            }

            try {
                processQueueInternal()
            } finally {
                synchronized(processingLock) {
                    isProcessing = false
                }
            }
        }
        return syncState
    }

    private suspend fun processQueueInternal() {
        val pendingItems = repository.getPendingSyncQueue()
        if (pendingItems.isEmpty()) {
            _syncState.value = SyncState.Idle
            return
        }

        _syncState.value = SyncState.Syncing("SYSTEM", "Memulai sinkronisasi data...")
        val completedDraftIds = mutableListOf<String>()

        for (item in pendingItems) {
            _syncState.value = SyncState.Syncing(item.queueId, "Mengirim data draft: ${item.surveyDraftId}")
            
            // Update internal state to PROCESSING
            repository.updateSyncQueue(item.copy(state = "PROCESSING"))

            // Simulate real-world network latency and server response overhead
            delay(1500)

            val draft = repository.getDraftById(item.surveyDraftId)
            if (draft != null) {
                val success = mockApiUpload(draft)
                if (success) {
                    repository.updateDraftSynced(draft.id, true)
                    repository.updateSyncQueue(item.copy(state = "SUCCESS"))
                    completedDraftIds.add(draft.id)
                    Log.d(TAG, "Draft ${draft.id} successfully synchronized to server.")
                } else {
                    val nextRetry = item.retryCount + 1
                    val nextState = if (nextRetry >= 3) "FAILED" else "PENDING"
                    repository.updateSyncQueue(item.copy(state = nextState, retryCount = nextRetry))
                    
                    _syncState.value = SyncState.Error("Gagal mengirim draft ${draft.id}. Percobaan ke-${nextRetry}")
                    delay(1000) // Brief delay before trying next or exiting
                }
            } else {
                // Unresolvable queue item where original draft record does not exist
                val nextRetry = item.retryCount + 1
                val nextState = if (nextRetry >= 3) "FAILED" else "PENDING"
                repository.updateSyncQueue(item.copy(state = nextState, retryCount = nextRetry))
            }
        }

        if (completedDraftIds.isNotEmpty()) {
            _syncState.value = SyncState.Success(completedDraftIds)
        } else {
            _syncState.value = SyncState.Idle
        }
    }

    private fun mockApiUpload(draft: SurveyDraft): Boolean {
        // Random simulated network error rate of 15%
        return Math.random() > 0.15
    }
}
