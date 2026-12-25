package com.example.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.PdfVoterExtractor
import com.example.data.VoterDataSource
import com.example.firebase.friendlyFirestoreMessage
import com.example.model.ExtractedVoter
import com.example.model.Gender
import com.example.model.PdfDocumentInfo
import com.example.model.PdfImport
import com.example.model.SearchField
import com.example.model.Voter
import com.example.model.matchesQuery
import com.example.model.normalizeForSearch
import com.example.model.toBn
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "VoterViewModel"

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface ImportState {
    data object Idle : ImportState
    data object Inspecting : ImportState
    data class Ready(
        val pdfInfo: PdfDocumentInfo,
        val startPage: Int,
        val endPage: Int,
        val wardName: String,
        val targetGender: Gender? = null
    ) : ImportState

    data class Extracting(
        val pdfInfo: PdfDocumentInfo,
        val currentPage: Int,
        val startPage: Int,
        val endPage: Int,
        val extractedSoFar: Int,
        val wardName: String,
        val targetGender: Gender? = null
    ) : ImportState

    data class Review(
        val pdfInfo: PdfDocumentInfo,
        val processedPages: Int,
        val wardName: String,
        val voters: List<ExtractedVoter>,
        val targetGender: Gender? = null,
        val pageWarnings: List<String> = emptyList()
    ) : ImportState

    data class Saving(val count: Int) : ImportState
    data class Saved(val count: Int, val fileName: String, val targetGender: Gender? = null) : ImportState
    data class Error(val message: String, val pdfInfo: PdfDocumentInfo? = null) : ImportState
}

data class VoterStats(
    val total: Int = 0,
    val male: Int = 0,
    val female: Int = 0,
    val other: Int = 0,
    val wards: List<String> = emptyList()
)

class VoterViewModel(
    private val repository: VoterDataSource,
    private val extractor: PdfVoterExtractor = PdfVoterExtractor()
) : ViewModel() {

    private var extractionJob: Job? = null

    val votersState: StateFlow<UiState<List<Voter>>> = repository.observeVoters()
        .map<List<Voter>, UiState<List<Voter>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            emit(UiState.Error(friendlyFirestoreMessage(rootError)))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = UiState.Loading
        )

    val pdfImportsState: StateFlow<UiState<List<PdfImport>>> = repository.observePdfImports()
        .map<List<PdfImport>, UiState<List<PdfImport>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            emit(UiState.Error(friendlyFirestoreMessage(rootError)))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = UiState.Loading
        )

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchField = MutableStateFlow(SearchField.ALL)
    val searchField: StateFlow<SearchField> = _searchField.asStateFlow()

    private val _selectedWard = MutableStateFlow<String?>(null)
    val selectedWard: StateFlow<String?> = _selectedWard.asStateFlow()

    private val _selectedGender = MutableStateFlow<Gender?>(null)
    val selectedGender: StateFlow<Gender?> = _selectedGender.asStateFlow()

    private val _importState = MutableStateFlow<ImportState>(ImportState.Idle)
    val importState: StateFlow<ImportState> = _importState.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    val stats: StateFlow<VoterStats> = votersState
        .map { state ->
            val voters = (state as? UiState.Success)?.data.orEmpty()
            val male = voters.count { it.parsedGender == Gender.MALE }
            val female = voters.count { it.parsedGender == Gender.FEMALE }
            val other = voters.count { it.parsedGender == Gender.OTHER }
            val wards = voters.map { it.wardName.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .sorted()
            VoterStats(
                total = voters.size,
                male = male,
                female = female,
                other = other,
                wards = wards
            )
        }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = VoterStats()
        )

    val filteredVoters: StateFlow<List<Voter>> = combine(
        votersState,
        _searchQuery,
        _searchField,
        _selectedWard,
        _selectedGender
    ) { state, query, field, ward, gender ->
        val voters = (state as? UiState.Success)?.data.orEmpty()
        val normalized = normalizeForSearch(query)
        voters.filter { voter ->
            val wardMatches = ward == null || voter.wardName.trim() == ward
            val genderMatches = gender == null || voter.parsedGender == gender
            wardMatches && genderMatches && voter.matchesQuery(normalized, field)
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    fun updateSearchQuery(value: String) {
        _searchQuery.value = value
    }

    fun updateSearchField(field: SearchField) {
        _searchField.value = field
    }

    fun updateSelectedWard(ward: String?) {
        _selectedWard.value = ward
    }

    fun updateSelectedGender(gender: Gender?) {
        _selectedGender.value = gender
    }

    fun clearFilters() {
        _searchQuery.value = ""
        _searchField.value = SearchField.ALL
        _selectedWard.value = null
        _selectedGender.value = null
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun onPdfSelected(context: Context, uri: Uri, targetGender: Gender? = null) {
        extractionJob?.cancel()
        viewModelScope.launch {
            _importState.value = ImportState.Inspecting
            try {
                val info = extractor.inspectPdf(context, uri)
                if (info.pageCount <= 0) {
                    _importState.value = ImportState.Error("এই PDF ফাইলে কোনো পৃষ্ঠা পাওয়া যায়নি।")
                } else {
                    _importState.value = ImportState.Ready(
                        pdfInfo = info,
                        startPage = 1,
                        endPage = minOf(info.pageCount, 3),
                        wardName = "",
                        targetGender = targetGender
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to inspect PDF", e)
                _importState.value = ImportState.Error(
                    e.localizedMessage ?: "PDF ফাইলটি পড়া যায়নি। অনুগ্রহ করে সঠিক PDF নির্বাচন করুন।"
                )
            }
        }
    }

    fun updateReadyConfig(startPage: Int, endPage: Int, wardName: String) {
        val current = _importState.value as? ImportState.Ready ?: return
        val maxPage = current.pdfInfo.pageCount.coerceAtLeast(1)
        val clampedStart = startPage.coerceIn(1, maxPage)
        val clampedEnd = endPage.coerceIn(clampedStart, maxPage)
        _importState.value = current.copy(
            startPage = clampedStart,
            endPage = clampedEnd,
            wardName = wardName
        )
    }

    fun startExtraction(context: Context) {
        val ready = _importState.value as? ImportState.Ready ?: return
        extractionJob?.cancel()
        extractionJob = viewModelScope.launch {
            val collected = mutableListOf<ExtractedVoter>()
            val warnings = mutableListOf<String>()
            var resolvedWard = ready.wardName.trim()
            val tempFile = try {
                extractor.copyUriToTempFile(context, ready.pdfInfo.uri)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to copy PDF to cache", e)
                _importState.value = ImportState.Error(
                    "PDF ফাইলটি খোলা যায়নি। আবার নির্বাচন করুন।",
                    ready.pdfInfo
                )
                return@launch
            }

            try {
                for (pageNum in ready.startPage..ready.endPage) {
                    _importState.value = ImportState.Extracting(
                        pdfInfo = ready.pdfInfo,
                        currentPage = pageNum,
                        startPage = ready.startPage,
                        endPage = ready.endPage,
                        extractedSoFar = collected.size,
                        wardName = resolvedWard,
                        targetGender = ready.targetGender
                    )
                    val bitmap = extractor.renderPageToBitmap(tempFile, pageNum - 1)
                    try {
                        val pageResult = extractor.extractVotersFromPage(
                            pageBitmap = bitmap,
                            pageNumber = pageNum,
                            defaultWardName = resolvedWard,
                            forcedGender = ready.targetGender
                        )
                        if (resolvedWard.isBlank() && pageResult.wardName.isNotBlank()) {
                            resolvedWard = pageResult.wardName
                        }
                        collected.addAll(pageResult.voters)
                    } catch (e: TimeoutCancellationException) {
                        Log.e(TAG, "Page $pageNum extraction timed out", e)
                        warnings.add("পৃষ্ঠা ${pageNum.toBn()}: সময় শেষ হয়ে গেছে")
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "Page $pageNum extraction failed", e)
                        val msg = e.localizedMessage ?: "পড়া যায়নি"
                        // Surface App Check / auth / fatal errors immediately instead of silently skipping
                        if ("403" in msg || "app check" in msg.lowercase()) {
                            _importState.value = ImportState.Error(
                                "AI সার্ভিস যাচাইকরণে সমস্যা হয়েছে (App Check)। কিছুক্ষণ পর আবার চেষ্টা করুন।",
                                ready.pdfInfo
                            )
                            return@launch
                        }
                        warnings.add("পৃষ্ঠা ${pageNum.toBn()}: $msg")
                    } finally {
                        bitmap.recycle()
                    }
                }

                if (collected.isEmpty() && warnings.isNotEmpty()) {
                    _importState.value = ImportState.Error(
                        warnings.joinToString("\n"),
                        ready.pdfInfo
                    )
                } else {
                    _importState.value = ImportState.Review(
                        pdfInfo = ready.pdfInfo,
                        processedPages = (ready.endPage - ready.startPage + 1),
                        wardName = resolvedWard,
                        voters = collected,
                        targetGender = ready.targetGender,
                        pageWarnings = warnings
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                tempFile.delete()
            }
        }
    }

    fun cancelExtraction() {
        extractionJob?.cancel()
        extractionJob = null
        val current = _importState.value
        if (current is ImportState.Extracting) {
            _importState.value = ImportState.Ready(
                pdfInfo = current.pdfInfo,
                startPage = current.startPage,
                endPage = current.endPage,
                wardName = current.wardName,
                targetGender = current.targetGender
            )
        }
    }

    fun updateReviewWardName(wardName: String) {
        _importState.update { state ->
            if (state is ImportState.Review) state.copy(wardName = wardName) else state
        }
    }

    fun removeExtractedVoter(localId: String) {
        _importState.update { state ->
            if (state is ImportState.Review) {
                state.copy(voters = state.voters.filterNot { it.localId == localId })
            } else {
                state
            }
        }
    }

    fun updateExtractedVoter(updated: ExtractedVoter) {
        _importState.update { state ->
            if (state is ImportState.Review) {
                state.copy(
                    voters = state.voters.map { if (it.localId == updated.localId) updated else it }
                )
            } else {
                state
            }
        }
    }

    fun saveReviewedVoters() {
        val review = _importState.value as? ImportState.Review ?: return
        if (review.voters.isEmpty()) {
            _snackbarMessage.value = "সংরক্ষণ করার মতো কোনো ভোটার নেই।"
            return
        }
        viewModelScope.launch {
            _importState.value = ImportState.Saving(review.voters.size)
            val result = repository.savePdfImportBatch(
                fileName = review.pdfInfo.fileName,
                wardName = review.wardName,
                totalPages = review.pdfInfo.pageCount,
                processedPages = review.processedPages,
                voters = review.voters
            )
            result.fold(
                onSuccess = { savedCount ->
                    _importState.value = ImportState.Saved(
                        count = savedCount,
                        fileName = review.pdfInfo.fileName,
                        targetGender = review.targetGender
                    )
                    _snackbarMessage.value = "${savedCount.toBn()} জন ভোটার সফলভাবে সংরক্ষণ করা হয়েছে!"
                },
                onFailure = { error ->
                    _importState.value = review
                    _snackbarMessage.value = friendlyFirestoreMessage(error)
                }
            )
        }
    }

    fun resetImportState() {
        extractionJob?.cancel()
        extractionJob = null
        _importState.value = ImportState.Idle
    }

    fun addManualVoter(voter: Voter, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            val result = repository.addVoter(voter)
            result.fold(
                onSuccess = {
                    _snackbarMessage.value = "ভোটার সফলভাবে যুক্ত করা হয়েছে।"
                    onSuccess()
                },
                onFailure = { error ->
                    _snackbarMessage.value = friendlyFirestoreMessage(error)
                }
            )
        }
    }

    fun updateVoter(voterId: String, updated: Voter, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            val result = repository.updateVoter(voterId, updated)
            result.fold(
                onSuccess = {
                    _snackbarMessage.value = "ভোটারের তথ্য হালনাগাদ হয়েছে।"
                    onSuccess()
                },
                onFailure = { error ->
                    _snackbarMessage.value = friendlyFirestoreMessage(error)
                }
            )
        }
    }

    fun deleteVoter(voterId: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            val result = repository.deleteVoter(voterId)
            result.fold(
                onSuccess = {
                    _snackbarMessage.value = "ভোটার মুছে ফেলা হয়েছে।"
                    onSuccess()
                },
                onFailure = { error ->
                    _snackbarMessage.value = friendlyFirestoreMessage(error)
                }
            )
        }
    }

    fun deletePdfImport(importId: String, deleteVoters: Boolean) {
        viewModelScope.launch {
            val result = repository.deletePdfImport(importId, deleteVoters)
            result.fold(
                onSuccess = {
                    _snackbarMessage.value = if (deleteVoters) {
                        "PDF ফাইল এবং সংশ্লিষ্ট ভোটার মুছে ফেলা হয়েছে।"
                    } else {
                        "PDF রেকর্ড মুছে ফেলা হয়েছে।"
                    }
                },
                onFailure = { error ->
                    _snackbarMessage.value = friendlyFirestoreMessage(error)
                }
            )
        }
    }

    fun buildWardExportText(): String {
        val voters = (votersState.value as? UiState.Success)?.data.orEmpty()
        if (voters.isEmpty()) return ""
        return buildString {
            appendLine("ওয়ার্ড ভোটার তালিকা (মোট ${voters.size.toBn()} জন)")
            appendLine("════════════════════════")
            voters.forEachIndexed { index, v ->
                appendLine(
                    "${(index + 1).toBn()}. ${v.name}" +
                        (if (v.fatherName.isNotBlank()) " | পিতা: ${v.fatherName}" else "") +
                        (if (v.motherName.isNotBlank()) " | মাতা: ${v.motherName}" else "") +
                        (if (v.voterNo.isNotBlank()) " | ভোটার নং: ${v.voterNo}" else "") +
                        (if (v.wardName.isNotBlank()) " | ${v.wardName}" else "")
                )
            }
        }.trimEnd()
    }
}
