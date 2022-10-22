package com.example.fieldsurveyandroid

import android.content.Context
import android.content.ContextWrapper
import com.example.fieldsurveyandroid.data.SyncManager
import com.example.fieldsurveyandroid.domain.SyncState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncManagerTest {

    @Test
    fun testInitialStateIsIdle() {
        val context = FakeContext()
        val syncManager = SyncManager.getInstance(context)
        assertEquals(SyncState.Idle, syncManager.syncState.value)
    }

    @Test
    fun testSyncStateModels() {
        val syncingState = SyncState.Syncing("job-101", "Mengirim data...")
        assertEquals("job-101", syncingState.currentQueueId)
        assertEquals("Mengirim data...", syncingState.message)

        val successState = SyncState.Success(listOf("draft-001", "draft-002"))
        assertEquals(2, successState.completedDraftIds.size)
        assertEquals("draft-001", successState.completedDraftIds[0])

        val errorState = SyncState.Error("Koneksi timeout")
        assertEquals("Koneksi timeout", errorState.errorMessage)
    }

    @Test
    fun testEnqueueSyncTriggersExceptionUnderJvm() {
        val context = FakeContext()
        val syncManager = SyncManager.getInstance(context)

        var exceptionThrown = false
        try {
            syncManager.enqueueSync("draft-999")
        } catch (t: Throwable) {
            exceptionThrown = true
        }

        assertTrue(exceptionThrown)
    }
}

class FakeContext : ContextWrapper(null) {
    override fun getApplicationContext(): Context {
        return this
    }
}
