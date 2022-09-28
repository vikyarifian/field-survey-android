package com.example.fieldsurveyandroid.domain

/**
 * Represents an offline survey form draft that is autosaved.
 * Corresponds to the `survey_draft` SQLite table.
 */
data class SurveyDraft(
    val id: String,
    val assetTag: String,
    val surveyType: String,
    val answers: String, // JSON representation of key-value user inputs
    val timestamp: Long,
    val coordinates: String, // Format: "latitude,longitude" or "-" if not available
    val isSynced: Boolean
)

/**
 * Represents an asset lookup query result before starting a survey.
 * Corresponds to the `asset_lookup` SQLite table.
 */
data class AssetLookup(
    val barcode: String,
    val namaAset: String,
    val tipeAset: String,
    val deskripsi: String
)

/**
 * Represents an item in the offline synchronization queue.
 * Corresponds to the `sync_queue` SQLite table.
 */
data class SyncQueue(
    val queueId: String,
    val surveyDraftId: String,
    val retryCount: Int,
    val state: String // "PENDING", "PROCESSING", "FAILED", "SUCCESS"
)

/**
 * Sealed class representing states emitted by the SyncManager's reactive queue processor.
 */
sealed class SyncState {
    object Idle : SyncState()
    data class Syncing(val currentQueueId: String, val message: String) : SyncState()
    data class Success(val completedDraftIds: List<String>) : SyncState()
    data class Error(val errorMessage: String) : SyncState()
}

/**
 * Definitions of form checklist fields tailored dynamically based on the asset type (tipe_aset).
 */
data class ChecklistField(
    val id: String,
    val label: String,
    val type: String, // e.g. "TEXT", "NUMBER", "BOOLEAN"
    val required: Boolean
)

/**
 * Holds the template configuration containing dynamic fields for a specific type of asset.
 */
data class DynamicTemplate(
    val tipeAset: String,
    val fields: List<ChecklistField>
)
