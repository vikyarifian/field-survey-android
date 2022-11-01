package com.example.fieldsurveyandroid.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.fieldsurveyandroid.data.SurveyRepository
import com.example.fieldsurveyandroid.data.SyncManager
import com.example.fieldsurveyandroid.domain.AssetLookup
import com.example.fieldsurveyandroid.domain.ChecklistField
import com.example.fieldsurveyandroid.domain.DynamicTemplate
import com.example.fieldsurveyandroid.domain.SurveyDraft
import com.example.fieldsurveyandroid.domain.SyncState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

class SurveyViewModel(
    private val repository: SurveyRepository,
    private val syncManager: SyncManager,
    application: Application
) : AndroidViewModel(application) {

    private val templates = mapOf(
        "AC" to DynamicTemplate(
            tipeAset = "AC",
            fields = listOf(
                ChecklistField("kondisi_fisik", "Kondisi Fisik Unit AC", "TEXT", true),
                ChecklistField("suhu_hembusan", "Suhu Hembusan (C)", "NUMBER", true),
                ChecklistField("arus_kompresor", "Arus Kompresor (Ampere)", "NUMBER", false),
                ChecklistField("cuci_filter", "Sudah Dicuci Filternya?", "BOOLEAN", true)
            )
        ),
        "GENSET" to DynamicTemplate(
            tipeAset = "GENSET",
            fields = listOf(
                ChecklistField("tegangan_aki", "Tegangan Aki (V)", "NUMBER", true),
                ChecklistField("level_oli", "Level Oli (Kurang/Cukup/Baik)", "TEXT", true),
                ChecklistField("level_solar", "Persentase Solar (%)", "NUMBER", true),
                ChecklistField("running_test", "Uji Coba Running Sukses?", "BOOLEAN", true)
            )
        ),
        "POMPA" to DynamicTemplate(
            tipeAset = "POMPA",
            fields = listOf(
                ChecklistField("tekanan_pipa", "Tekanan Pipa (Bar)", "NUMBER", true),
                ChecklistField("valve_open", "Semua Valve Utama Terbuka?", "BOOLEAN", true),
                ChecklistField("kondisi_dinamo", "Kondisi Fisik Dinamo & Pompa", "TEXT", false)
            )
        ),
        "PANEL" to DynamicTemplate(
            tipeAset = "PANEL",
            fields = listOf(
                ChecklistField("tegangan_rs", "Tegangan Fase R-S (V)", "NUMBER", true),
                ChecklistField("tegangan_st", "Tegangan Fase S-T (V)", "NUMBER", true),
                ChecklistField("suhu_kabel", "Suhu Kabel Utama (C)", "NUMBER", false),
                ChecklistField("panel_bersih", "Panel Bersih dan Bebas Debu?", "BOOLEAN", true)
            )
        )
    )

    private val genericTemplate = DynamicTemplate(
        tipeAset = "GENERIC",
        fields = listOf(
            ChecklistField("catatan_umum", "Catatan Pemeriksaan Umum", "TEXT", true),
            ChecklistField("kondisi_baik", "Asset dalam Kondisi Baik?", "BOOLEAN", true)
        )
    )

    private val _barcodeInput = MutableStateFlow("")
    val barcodeInput: StateFlow<String> = _barcodeInput.asStateFlow()

    private val _lookupResult = MutableStateFlow<AssetLookup?>(null)
    val lookupResult: StateFlow<AssetLookup?> = _lookupResult.asStateFlow()

    private val _currentAsset = MutableStateFlow<AssetLookup?>(null)
    val currentAsset: StateFlow<AssetLookup?> = _currentAsset.asStateFlow()

    private val _currentTemplate = MutableStateFlow<DynamicTemplate?>(null)
    val currentTemplate: StateFlow<DynamicTemplate?> = _currentTemplate.asStateFlow()

    private val _currentDraftId = MutableStateFlow("")
    val currentDraftId: StateFlow<String> = _currentDraftId.asStateFlow()

    private val _formAnswers = MutableStateFlow<Map<String, String>>(emptyMap())
    val formAnswers: StateFlow<Map<String, String>> = _formAnswers.asStateFlow()

    private val _gpsCoordinates = MutableStateFlow("-")
    val gpsCoordinates: StateFlow<String> = _gpsCoordinates.asStateFlow()

    private val _photoUri = MutableStateFlow<String?>(null)
    val photoUri: StateFlow<String?> = _photoUri.asStateFlow()

    private val _showPreview = MutableStateFlow(false)
    val showPreview: StateFlow<Boolean> = _showPreview.asStateFlow()

    private val _allDrafts = MutableStateFlow<List<SurveyDraft>>(emptyList())
    private val _filteredDrafts = MutableStateFlow<List<SurveyDraft>>(emptyList())
    val filteredDrafts: StateFlow<List<SurveyDraft>> = _filteredDrafts.asStateFlow()

    private val _statusFilter = MutableStateFlow("ALL")
    val statusFilter: StateFlow<String> = _statusFilter.asStateFlow()

    private val _dateFilter = MutableStateFlow("ALL")
    val dateFilter: StateFlow<String> = _dateFilter.asStateFlow()

    val syncState: StateFlow<SyncState> = syncManager.syncState

    private var searchJob: Job? = null

    init {
        loadDrafts()
        
        viewModelScope.launch {
            syncManager.syncState.collect { state ->
                if (state is SyncState.Success || state is SyncState.Idle) {
                    loadDrafts()
                } 
            } 
        }
    }

    fun onBarcodeInputChanged(newBarcode: String) { 
        _barcodeInput.value = newBarcode
        searchJob?.cancel()
        searchJob = viewModelScope.launch(Dispatchers.IO) { 
            val asset = repository.lookupAsset(newBarcode)
            _lookupResult.value = asset
        }
    }

    fun loadAssetAndTemplate(assetTag: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val asset = repository.lookupAsset(assetTag)
            _currentAsset.value = asset
            if (asset != null) {
                val template = templates[asset.tipeAset] ?: genericTemplate
                _currentTemplate.value = template

                val existingDraft = repository.getUnsyncedDraftByAssetTag(assetTag)
                if (existingDraft != null) {
                    _currentDraftId.value = existingDraft.id
                    _gpsCoordinates.value = existingDraft.coordinates
                    val answers = parseJsonToMap(existingDraft.answers)
                    _photoUri.value = answers["_photo_uri_internal"]
                    _formAnswers.value = answers.filterKeys { it != "_photo_uri_internal" }
                } else {
                    _currentDraftId.value = UUID.randomUUID().toString()
                    _gpsCoordinates.value = "-"
                    _formAnswers.value = emptyMap()
                    _photoUri.value = null
                }
            } 
        }
    }

    fun updateAnswer(fieldId: String, value: String) {
        val updated = _formAnswers.value.toMutableMap()
        updated[fieldId] = value
        _formAnswers.value = updated
    }

    fun capturePhotoWithGeotag(latitude: Double, longitude: Double, photoPath: String) {
        _gpsCoordinates.value = "$latitude,$longitude"
        _photoUri.value = photoPath
        saveCurrentDraftProgress()
    }

    fun saveCurrentDraftProgress() {
        viewModelScope.launch(Dispatchers.IO) {
            saveCurrentDraftProgressInternal()
            loadDrafts()
        }
    }

    private fun saveCurrentDraftProgressInternal() {
        val draftId = _currentDraftId.value
        if (draftId.isEmpty()) return
        
        val assetTag = _currentAsset.value?.barcode ?: return
        val surveyType = _currentAsset.value?.tipeAset ?: ""
        
        val answersMap = _formAnswers.value.toMutableMap()
        _photoUri.value?.let { answersMap["_photo_uri_internal"] = it }
        val answersJson = mapToJson(answersMap)
        val coordinates = _gpsCoordinates.value

        val draft = SurveyDraft(
            id = draftId,
            assetTag = assetTag,
            surveyType = surveyType,
            answers = answersJson,
            timestamp = System.currentTimeMillis(),
            coordinates = coordinates,
            isSynced = false
        )

        repository.saveDraft(draft)
    }

    fun setPreviewVisible(visible: Boolean) {
        _showPreview.value = visible
    }

    fun submitSurvey() {
        val draftId = _currentDraftId.value
        if (draftId.isEmpty()) return

        viewModelScope.launch(Dispatchers.IO) {
            saveCurrentDraftProgressInternal()
            syncManager.enqueueSync(draftId)

            withContext(Dispatchers.Main) {
                resetForm()
            }
            loadDrafts()
        }
    }

    fun resetForm() {
        _currentDraftId.value = ""
        _currentAsset.value = null
        _currentTemplate.value = null
        _formAnswers.value = emptyMap()
        _gpsCoordinates.value = "-"
        _photoUri.value = null
        _showPreview.value = false
    }

    fun manualSyncAll() {
        viewModelScope.launch(Dispatchers.IO) {
            syncManager.startProcessingQueue()
        }
    }

    fun setStatusFilter(status: String) {
        _statusFilter.value = status
        applyFilters()
    }

    fun setDateFilter(dateFilterVal: String) {
        _dateFilter.value = dateFilterVal
        applyFilters()
    }

    fun loadDrafts() {
        viewModelScope.launch(Dispatchers.IO) {
            val drafts = repository.getAllDrafts()
            _allDrafts.value = drafts
            applyFilters()
        }
    }

    private fun applyFilters() {
        val status = _statusFilter.value
        val dateFilterVal = _dateFilter.value
        val list = _allDrafts.value.filter { draft ->
            val matchesStatus = when (status) { 
                "SYNCED" -> draft.isSynced
                "PENDING" -> !draft.isSynced
                else -> true
            }

            val matchesDate = when (dateFilterVal) { 
                "TODAY" -> isToday(draft.timestamp)
                "WEEK" -> isThisWeek(draft.timestamp)
                else -> true
            }

            matchesStatus && matchesDate
        }
        _filteredDrafts.value = list
    }

    private fun isToday(timestamp: Long): Boolean {
        val zone = ZoneId.systemDefault()
        val date = Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate()
        val today = LocalDate.now(zone)
        return date.isEqual(today)
    }

    private fun isThisWeek(timestamp: Long): Boolean {
        val calToday = Calendar.getInstance()
        val calDate = Calendar.getInstance().apply { timeInMillis = timestamp }
        return calToday.get(Calendar.YEAR) == calDate.get(Calendar.YEAR) &&
                calToday.get(Calendar.WEEK_OF_YEAR) == calDate.get(Calendar.WEEK_OF_YEAR)
    }

    private fun parseJsonToMap(json: String): Map<String, String> {
        if (json.isBlank()) return emptyMap()
        val map = mutableMapOf<String, String>()
        try {
            val jsonObject = org.json.JSONObject(json)
            val keys = jsonObject.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                map[key] = jsonObject.optString(key, "")
            } 
        } catch (e: Exception) {
            // Fail-safe default
        }
        return map
    }

    private fun mapToJson(map: Map<String, String>): String { 
        val jsonObject = org.json.JSONObject()
        for ((key, value) in map) {
            try {
                jsonObject.put(key, value)
            } catch (e: Exception) {
                // Ignore
            }
        }
        return jsonObject.toString()
    }
}