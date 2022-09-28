package com.example.fieldsurveyandroid.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.example.fieldsurveyandroid.domain.AssetLookup
import com.example.fieldsurveyandroid.domain.SurveyDraft
import com.example.fieldsurveyandroid.domain.SyncQueue

class SurveyRepository private constructor(context: Context) {

    private val dbHelper = DatabaseHelper(context)

    companion object {
        private const val DATABASE_NAME = "field_survey.db"
        private const val DATABASE_VERSION = 1

        @Volatile
        private var INSTANCE: SurveyRepository? = null

        fun getInstance(context: Context): SurveyRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: SurveyRepository(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    private fun <T> runInDbTransaction(action: () -> T): T {
        val db = dbHelper.writableDatabase
        db.beginTransaction()
        try {
            val result = action()
            db.setTransactionSuccessful()
            return result
        } finally {
            db.endTransaction()
        }
    }

    fun saveDraft(draft: SurveyDraft) {
        runInDbTransaction {
            val db = dbHelper.writableDatabase
            val values = ContentValues().apply {
                put("id", draft.id)
                put("asset_tag", draft.assetTag)
                put("survey_type", draft.surveyType)
                put("answers", draft.answers)
                put("timestamp", draft.timestamp)
                put("coordinates", draft.coordinates)
                put("is_synced", if (draft.isSynced) 1 else 0)
            }
            db.insertWithOnConflict("survey_draft", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    fun lookupAsset(barcode: String): AssetLookup? {
        val db = dbHelper.readableDatabase
        val cursor = db.rawQuery("SELECT * FROM asset_lookup WHERE barcode = ?", arrayOf(barcode))
        var asset: AssetLookup? = null
        if (cursor.moveToFirst()) {
            val namaAset = cursor.getString(cursor.getColumnIndexOrThrow("nama_aset"))
            val tipeAset = cursor.getString(cursor.getColumnIndexOrThrow("tipe_aset"))
            val deskripsi = cursor.getString(cursor.getColumnIndexOrThrow("deskripsi"))
            asset = AssetLookup(barcode, namaAset, tipeAset, deskripsi)
        }
        cursor.close()
        return asset
    }

    fun insertSyncQueue(item: SyncQueue) {
        val db = dbHelper.writableDatabase
        val values = ContentValues().apply {
            put("queue_id", item.queueId)
            put("survey_draft_id", item.surveyDraftId)
            put("retry_count", item.retryCount)
            put("state", item.state)
        }
        db.insertWithOnConflict("sync_queue", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getPendingSyncQueue(): List<SyncQueue> {
        val db = dbHelper.readableDatabase
        val cursor = db.rawQuery(
            "SELECT * FROM sync_queue WHERE state = 'PENDING' OR (state = 'FAILED' AND retry_count < 3) ORDER BY queue_id ASC",
            null
        )
        val list = mutableListOf<SyncQueue>()
        while (cursor.moveToNext()) {
            val queueId = cursor.getString(cursor.getColumnIndexOrThrow("queue_id"))
            val surveyDraftId = cursor.getString(cursor.getColumnIndexOrThrow("survey_draft_id"))
            val retryCount = cursor.getInt(cursor.getColumnIndexOrThrow("retry_count"))
            val state = cursor.getString(cursor.getColumnIndexOrThrow("state"))
            list.add(SyncQueue(queueId, surveyDraftId, retryCount, state)) 
        }
        cursor.close()
        return list
    }

    fun updateSyncQueue(item: SyncQueue) {
        val db = dbHelper.writableDatabase
        val values = ContentValues().apply {
            put("state", item.state)
            put("retry_count", item.retryCount)
        }
        db.update("sync_queue", values, "queue_id = ?", arrayOf(item.queueId))
    }

    fun getDraftById(id: String): SurveyDraft? {
        val db = dbHelper.readableDatabase
        val cursor = db.rawQuery("SELECT * FROM survey_draft WHERE id = ?", arrayOf(id))
        var draft: SurveyDraft? = null
        if (cursor.moveToFirst()) {
            val assetTag = cursor.getString(cursor.getColumnIndexOrThrow("asset_tag"))
            val surveyType = cursor.getString(cursor.getColumnIndexOrThrow("survey_type"))
            val answers = cursor.getString(cursor.getColumnIndexOrThrow("answers"))
            val timestamp = cursor.getLong(cursor.getColumnIndexOrThrow("timestamp"))
            val coordinates = cursor.getString(cursor.getColumnIndexOrThrow("coordinates"))
            val isSyncedInt = cursor.getInt(cursor.getColumnIndexOrThrow("is_synced"))
            draft = SurveyDraft(id, assetTag, surveyType, answers, timestamp, coordinates, isSyncedInt == 1)
        }
        cursor.close()
        return draft
    }

    fun updateDraftSynced(id: String, isSynced: Boolean) {
        val db = dbHelper.writableDatabase
        val values = ContentValues().apply {
            put("is_synced", if (isSynced) 1 else 0)
        }
        db.update("survey_draft", values, "id = ?", arrayOf(id))
    }

    fun getAllDrafts(): List<SurveyDraft> {
        val db = dbHelper.readableDatabase
        val cursor = db.rawQuery("SELECT * FROM survey_draft ORDER BY timestamp DESC", null)
        val list = mutableListOf<SurveyDraft>()
        while (cursor.moveToNext()) {
            val id = cursor.getString(cursor.getColumnIndexOrThrow("id"))
            val assetTag = cursor.getString(cursor.getColumnIndexOrThrow("asset_tag"))
            val surveyType = cursor.getString(cursor.getColumnIndexOrThrow("survey_type"))
            val answers = cursor.getString(cursor.getColumnIndexOrThrow("answers"))
            val timestamp = cursor.getLong(cursor.getColumnIndexOrThrow("timestamp"))
            val coordinates = cursor.getString(cursor.getColumnIndexOrThrow("coordinates"))
            val isSyncedInt = cursor.getInt(cursor.getColumnIndexOrThrow("is_synced"))
            list.add(SurveyDraft(id, assetTag, surveyType, answers, timestamp, coordinates, isSyncedInt == 1))
        }
        cursor.close()
        return list
    }

    private class DatabaseHelper(context: Context) :
        SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE survey_draft (
                    id TEXT PRIMARY KEY,
                    asset_tag TEXT,
                    survey_type TEXT,
                    answers TEXT,
                    timestamp INTEGER,
                    coordinates TEXT,
                    is_synced INTEGER
                )
                """.trimIndent()
            )

            db.execSQL(
                """
                CREATE TABLE asset_lookup (
                    barcode TEXT PRIMARY KEY,
                    nama_aset TEXT,
                    tipe_aset TEXT,
                    deskripsi TEXT
                )
                """.trimIndent()
            )

            db.execSQL(
                """
                CREATE TABLE sync_queue (
                    queue_id TEXT PRIMARY KEY,
                    survey_draft_id TEXT,
                    retry_count INTEGER,
                    state TEXT
                )
                """.trimIndent()
            )

            db.execSQL("INSERT OR IGNORE INTO asset_lookup (barcode, nama_aset, tipe_aset, deskripsi) VALUES ('AST001', 'AC Daikin Ruang Server 1', 'AC', 'Pendingin ruangan server utama kapasitas 2PK')")
            db.execSQL("INSERT OR IGNORE INTO asset_lookup (barcode, nama_aset, tipe_aset, deskripsi) VALUES ('AST002', 'Genset Cummins 150kVA', 'GENSET', 'Genset back-up daya gedung utama')")
            db.execSQL("INSERT OR IGNORE INTO asset_lookup (barcode, nama_aset, tipe_aset, deskripsi) VALUES ('AST003', 'Pompa Hydrant Ground Tank', 'POMPA', 'Pompa pemadam kebakaran area parkir basement')")
            db.execSQL("INSERT OR IGNORE INTO asset_lookup (barcode, nama_aset, tipe_aset, deskripsi) VALUES ('AST004', 'Panel Listrik SDP Lantai 2', 'PANEL', 'Panel distribusi daya utama lantai 2')")
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            db.execSQL("DROP TABLE IF EXISTS survey_draft")
            db.execSQL("DROP TABLE IF EXISTS asset_lookup")
            db.execSQL("DROP TABLE IF EXISTS sync_queue")
            onCreate(db)
        }
    }
}
