package com.example.data

import android.content.Context
import com.example.model.ExtractedVoter
import com.example.model.Gender
import com.example.model.PdfImport
import com.example.model.Voter
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Date
import java.util.UUID

private const val LOCAL_STORE_FILE = "local_voter_store.json"
private const val LOCAL_SESSION_PREFS = "app_session_prefs"
private const val KEY_LOCAL_MODE = "local_mode_enabled"
private const val KEY_LOCAL_NAME = "local_profile_name"

class LocalSessionManager(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(LOCAL_SESSION_PREFS, Context.MODE_PRIVATE)

    fun isLocalModeEnabled(): Boolean = prefs.getBoolean(KEY_LOCAL_MODE, false)

    fun getLocalProfileName(): String =
        prefs.getString(KEY_LOCAL_NAME, "ওয়ার্ড ব্যবহারকারী").orEmpty().ifBlank { "ওয়ার্ড ব্যবহারকারী" }

    fun enableLocalMode(profileName: String) {
        prefs.edit()
            .putBoolean(KEY_LOCAL_MODE, true)
            .putString(KEY_LOCAL_NAME, profileName.trim().ifBlank { "ওয়ার্ড ব্যবহারকারী" })
            .apply()
    }

    fun disableLocalMode() {
        prefs.edit()
            .putBoolean(KEY_LOCAL_MODE, false)
            .apply()
    }
}

class LocalVoterRepository(context: Context) : VoterDataSource {
    private val appContext = context.applicationContext
    private val storeFile = File(appContext.filesDir, LOCAL_STORE_FILE)
    private val mutex = Mutex()

    private val _voters = MutableStateFlow<List<Voter>>(emptyList())
    private val _pdfImports = MutableStateFlow<List<PdfImport>>(emptyList())
    private var loaded = false

    init {
        loadFromDiskSync()
    }

    override fun observeVoters(): Flow<List<Voter>> = _voters.asStateFlow()

    override fun observePdfImports(): Flow<List<PdfImport>> = _pdfImports.asStateFlow()

    override suspend fun addVoter(voter: Voter): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanName = voter.name.trim().take(200)
            require(cleanName.isNotEmpty()) { "ভোটারের নাম আবশ্যক।" }
            val newId = "local_${UUID.randomUUID()}"
            val now = Timestamp.now()
            mutex.withLock {
                ensureLoaded()
                val newVoter = voter.copy(
                    id = newId,
                    userId = "local_device",
                    serialNo = voter.serialNo.trim().take(40),
                    voterNo = voter.voterNo.trim().take(64),
                    name = cleanName,
                    fatherName = voter.fatherName.trim().take(200),
                    motherName = voter.motherName.trim().take(200),
                    dateOfBirth = voter.dateOfBirth.trim().take(64),
                    occupation = voter.occupation.trim().take(120),
                    address = voter.address.trim().take(400),
                    gender = Gender.fromRaw(voter.gender).name,
                    wardName = voter.wardName.trim().take(120),
                    createdAt = now,
                    updatedAt = now
                )
                val updatedList = sortVoters(_voters.value + newVoter)
                persistLocked(updatedList, _pdfImports.value)
                _voters.value = updatedList
            }
            newId
        }
    }

    override suspend fun updateVoter(voterId: String, updated: Voter): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanName = updated.name.trim().take(200)
                require(cleanName.isNotEmpty()) { "ভোটারের নাম আবশ্যক।" }
                val now = Timestamp.now()
                mutex.withLock {
                    ensureLoaded()
                    val updatedList = sortVoters(
                        _voters.value.map { existing ->
                            if (existing.id == voterId) {
                                existing.copy(
                                    serialNo = updated.serialNo.trim().take(40),
                                    voterNo = updated.voterNo.trim().take(64),
                                    name = cleanName,
                                    fatherName = updated.fatherName.trim().take(200),
                                    motherName = updated.motherName.trim().take(200),
                                    dateOfBirth = updated.dateOfBirth.trim().take(64),
                                    occupation = updated.occupation.trim().take(120),
                                    address = updated.address.trim().take(400),
                                    gender = Gender.fromRaw(updated.gender).name,
                                    wardName = updated.wardName.trim().take(120),
                                    updatedAt = now
                                )
                            } else {
                                existing
                            }
                        }
                    )
                    persistLocked(updatedList, _pdfImports.value)
                    _voters.value = updatedList
                }
            }
        }

    override suspend fun deleteVoter(voterId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                mutex.withLock {
                    ensureLoaded()
                    val updatedList = _voters.value.filterNot { it.id == voterId }
                    persistLocked(updatedList, _pdfImports.value)
                    _voters.value = updatedList
                }
            }
        }

    override suspend fun savePdfImportBatch(
        fileName: String,
        wardName: String,
        totalPages: Int,
        processedPages: Int,
        voters: List<ExtractedVoter>
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val validVoters = voters.filter { it.name.isNotBlank() }
            require(validVoters.isNotEmpty()) { "সংরক্ষণ করার মতো কোনো বৈধ ভোটার পাওয়া যায়নি।" }

            val importId = "imp_${UUID.randomUUID()}"
            val safeFileName = fileName.trim().ifEmpty { "voter_list.pdf" }.take(240)
            val safeWard = wardName.trim().take(120)
            val now = Timestamp.now()

            mutex.withLock {
                ensureLoaded()
                val newImport = PdfImport(
                    id = importId,
                    userId = "local_device",
                    fileName = safeFileName,
                    wardName = safeWard,
                    totalPages = totalPages.coerceIn(0, 2000).toLong(),
                    processedPages = processedPages.coerceIn(0, 2000).toLong(),
                    voterCount = validVoters.size.coerceIn(0, 50000).toLong(),
                    createdAt = now,
                    updatedAt = now
                )
                val newVoters = validVoters.map { extracted ->
                    Voter(
                        id = "local_${UUID.randomUUID()}",
                        userId = "local_device",
                        serialNo = extracted.serialNo.trim().take(40),
                        voterNo = extracted.voterNo.trim().take(64),
                        name = extracted.name.trim().take(200),
                        fatherName = extracted.fatherName.trim().take(200),
                        motherName = extracted.motherName.trim().take(200),
                        dateOfBirth = extracted.dateOfBirth.trim().take(64),
                        occupation = extracted.occupation.trim().take(120),
                        address = extracted.address.trim().take(400),
                        gender = extracted.gender.name,
                        wardName = extracted.wardName.trim().ifEmpty { safeWard }.take(120),
                        pdfImportId = importId,
                        createdAt = now,
                        updatedAt = now
                    )
                }
                val updatedVoters = sortVoters(_voters.value + newVoters)
                val updatedImports = sortImports(_pdfImports.value + newImport)
                persistLocked(updatedVoters, updatedImports)
                _voters.value = updatedVoters
                _pdfImports.value = updatedImports
            }
            validVoters.size
        }
    }

    override suspend fun deletePdfImport(
        importId: String,
        deleteAssociatedVoters: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            mutex.withLock {
                ensureLoaded()
                val updatedVoters = if (deleteAssociatedVoters) {
                    _voters.value.filterNot { it.pdfImportId == importId }
                } else {
                    _voters.value
                }
                val updatedImports = _pdfImports.value.filterNot { it.id == importId }
                persistLocked(updatedVoters, updatedImports)
                _voters.value = updatedVoters
                _pdfImports.value = updatedImports
            }
        }
    }

    private fun ensureLoaded() {
        if (!loaded) {
            loadFromDiskSync()
        }
    }

    private fun loadFromDiskSync() {
        loaded = true
        if (!storeFile.exists() || storeFile.length() == 0L) {
            _voters.value = emptyList()
            _pdfImports.value = emptyList()
            return
        }
        try {
            val root = JSONObject(storeFile.readText(Charsets.UTF_8))
            val votersJson = root.optJSONArray("voters") ?: JSONArray()
            val loadedVoters = ArrayList<Voter>(votersJson.length())
            for (i in 0 until votersJson.length()) {
                val obj = votersJson.optJSONObject(i) ?: continue
                loadedVoters.add(
                    Voter(
                        id = obj.optString("id"),
                        userId = "local_device",
                        serialNo = obj.optString("serialNo"),
                        voterNo = obj.optString("voterNo"),
                        name = obj.optString("name"),
                        fatherName = obj.optString("fatherName"),
                        motherName = obj.optString("motherName"),
                        dateOfBirth = obj.optString("dateOfBirth"),
                        occupation = obj.optString("occupation"),
                        address = obj.optString("address"),
                        gender = obj.optString("gender", Gender.UNKNOWN.name),
                        wardName = obj.optString("wardName"),
                        pdfImportId = obj.optString("pdfImportId").takeIf { it.isNotBlank() },
                        createdAt = obj.optLong("createdAtMs", 0L).takeIf { it > 0L }?.let { Timestamp(Date(it)) },
                        updatedAt = obj.optLong("updatedAtMs", 0L).takeIf { it > 0L }?.let { Timestamp(Date(it)) }
                    )
                )
            }

            val importsJson = root.optJSONArray("pdfImports") ?: JSONArray()
            val loadedImports = ArrayList<PdfImport>(importsJson.length())
            for (i in 0 until importsJson.length()) {
                val obj = importsJson.optJSONObject(i) ?: continue
                loadedImports.add(
                    PdfImport(
                        id = obj.optString("id"),
                        userId = "local_device",
                        fileName = obj.optString("fileName"),
                        wardName = obj.optString("wardName"),
                        totalPages = obj.optLong("totalPages", 0L),
                        processedPages = obj.optLong("processedPages", 0L),
                        voterCount = obj.optLong("voterCount", 0L),
                        createdAt = obj.optLong("createdAtMs", 0L).takeIf { it > 0L }?.let { Timestamp(Date(it)) },
                        updatedAt = obj.optLong("updatedAtMs", 0L).takeIf { it > 0L }?.let { Timestamp(Date(it)) }
                    )
                )
            }

            _voters.value = sortVoters(loadedVoters)
            _pdfImports.value = sortImports(loadedImports)
        } catch (_: Exception) {
            _voters.value = emptyList()
            _pdfImports.value = emptyList()
        }
    }

    private fun persistLocked(voters: List<Voter>, imports: List<PdfImport>) {
        val votersArray = JSONArray()
        for (v in voters) {
            votersArray.put(
                JSONObject().apply {
                    put("id", v.id)
                    put("serialNo", v.serialNo)
                    put("voterNo", v.voterNo)
                    put("name", v.name)
                    put("fatherName", v.fatherName)
                    put("motherName", v.motherName)
                    put("dateOfBirth", v.dateOfBirth)
                    put("occupation", v.occupation)
                    put("address", v.address)
                    put("gender", v.gender)
                    put("wardName", v.wardName)
                    put("pdfImportId", v.pdfImportId.orEmpty())
                    put("createdAtMs", v.createdAt?.toDate()?.time ?: System.currentTimeMillis())
                    put("updatedAtMs", v.updatedAt?.toDate()?.time ?: System.currentTimeMillis())
                }
            )
        }

        val importsArray = JSONArray()
        for (imp in imports) {
            importsArray.put(
                JSONObject().apply {
                    put("id", imp.id)
                    put("fileName", imp.fileName)
                    put("wardName", imp.wardName)
                    put("totalPages", imp.totalPages)
                    put("processedPages", imp.processedPages)
                    put("voterCount", imp.voterCount)
                    put("createdAtMs", imp.createdAt?.toDate()?.time ?: System.currentTimeMillis())
                    put("updatedAtMs", imp.updatedAt?.toDate()?.time ?: System.currentTimeMillis())
                }
            )
        }

        val root = JSONObject().apply {
            put("voters", votersArray)
            put("pdfImports", importsArray)
        }

        val tempFile = File(appContext.filesDir, "${LOCAL_STORE_FILE}.tmp")
        tempFile.writeText(root.toString(), Charsets.UTF_8)
        if (!tempFile.renameTo(storeFile)) {
            tempFile.copyTo(storeFile, overwrite = true)
            tempFile.delete()
        }
    }

    private fun sortVoters(list: List<Voter>): List<Voter> =
        list.sortedWith(compareBy<Voter>({ it.wardName }, { it.serialNo }, { it.name }))

    private fun sortImports(list: List<PdfImport>): List<PdfImport> =
        list.sortedByDescending { it.createdAt?.seconds ?: 0L }
}
