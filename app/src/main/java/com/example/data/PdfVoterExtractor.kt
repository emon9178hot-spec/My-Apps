package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.Log
import com.example.model.ExtractedVoter
import com.example.model.Gender
import com.example.model.PdfDocumentInfo
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

private const val TAG = "PdfVoterExtractor"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_PAGE_RENDER_DIM = 1600

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class PageExtractionResult(
    val wardName: String,
    val voters: List<ExtractedVoter>
)

class PdfVoterExtractor {

    private val voterPageSchema = Schema.obj(
        properties = mapOf(
            "wardName" to Schema.string(
                description = "Ward number, voter area, or village/moholla name printed at the top header if visible, otherwise empty string."
            ),
            "voters" to Schema.array(
                description = "Every individual voter entry found on this page.",
                items = Schema.obj(
                    properties = mapOf(
                        "serialNo" to Schema.string(description = "Serial number (ক্রমিক নং) as printed."),
                        "voterNo" to Schema.string(description = "Voter number or NID (ভোটার নং) as printed."),
                        "name" to Schema.string(description = "Voter full name (নাম) in clean Unicode Bengali or English as printed."),
                        "fatherName" to Schema.string(description = "Father or husband name (পিতা/স্বামীর নাম)."),
                        "motherName" to Schema.string(description = "Mother name (মাতার নাম)."),
                        "dateOfBirth" to Schema.string(description = "Date of birth (জন্ম তারিখ) if printed."),
                        "occupation" to Schema.string(description = "Occupation (পেশা) if printed."),
                        "address" to Schema.string(description = "Address / house / village (ঠিকানা) if printed."),
                        "gender" to Schema.enumeration(
                            values = listOf("MALE", "FEMALE", "OTHER", "UNKNOWN"),
                            description = "Gender from header (পুরুষ -> MALE, মহিলা -> FEMALE, হিজড়া -> OTHER) or row text."
                        )
                    )
                )
            )
        )
    )

    private val systemPrompt = content {
        text(
            """
            You are an expert OCR and structured data extraction specialist for Bangladesh Election Commission voter lists (বাংলাদেশ নির্বাচন কমিশনের ভোটার তালিকা) and ward voter PDF sheets.
            Extract EVERY SINGLE voter entry visible in the page image accurately in clean Unicode Bengali (if the page is in Bengali) or English (if the page is in English).
            Pay special attention to multi-column tables/boxes where each voter cell contains:
            - ক্রমিক নং (serialNo)
            - নাম (name)
            - ভোটার নং (voterNo)
            - পিতা / স্বামী (fatherName)
            - মাতা (motherName)
            - পেশা (occupation)
            - জন্ম তারিখ (dateOfBirth)
            - ঠিকানা (address)
            Also inspect the page header for the ward/area name (ওয়ার্ড নং / ভোটার এলাকা) and gender (পুরুষ ভোটার / মহিলা ভোটার).
            Preserve exact spelling of Bengali names and conjunct letters (যুক্তাক্ষর). Never invent, guess, or duplicate voters. If a field is missing or illegible, return an empty string "".
            If the page is only a cover/summary page with no individual voters, return an empty "voters" array.
            """.trimIndent()
        )
    }

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = voterPageSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun inspectPdf(context: Context, uri: Uri): PdfDocumentInfo = withContext(Dispatchers.IO) {
        var displayName = "voter_list.pdf"
        var sizeBytes = 0L

        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) cursor.getString(nameIdx)?.let { displayName = it }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) sizeBytes = cursor.getLong(sizeIdx)
                }
            }

        val tempFile = copyUriToTempFile(context, uri)
        try {
            ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    PdfDocumentInfo(
                        uri = uri,
                        fileName = displayName,
                        sizeBytes = if (sizeBytes > 0L) sizeBytes else tempFile.length(),
                        pageCount = renderer.pageCount
                    )
                }
            }
        } finally {
            tempFile.delete()
        }
    }

    suspend fun copyUriToTempFile(context: Context, uri: Uri): File = withContext(Dispatchers.IO) {
        val tempFile = File.createTempFile("voter_import_", ".pdf", context.cacheDir)
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(tempFile).use { output ->
                input.copyTo(output)
            }
        } ?: throw IllegalStateException("নির্বাচিত PDF ফাইলটি খোলা যায়নি।")
        tempFile
    }

    suspend fun renderPageToBitmap(tempPdfFile: File, pageIndex: Int): Bitmap = withContext(Dispatchers.IO) {
        ParcelFileDescriptor.open(tempPdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                require(pageIndex in 0 until renderer.pageCount) {
                    "অবৈধ পৃষ্ঠা নম্বর: ${pageIndex + 1}"
                }
                renderer.openPage(pageIndex).use { page ->
                    val scale = minOf(
                        MAX_PAGE_RENDER_DIM.toFloat() / page.width.coerceAtLeast(1),
                        MAX_PAGE_RENDER_DIM.toFloat() / page.height.coerceAtLeast(1),
                        2.5f
                    ).coerceAtLeast(1.0f)

                    val width = (page.width * scale).toInt().coerceAtLeast(1)
                    val height = (page.height * scale).toInt().coerceAtLeast(1)
                    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bitmap)
                    canvas.drawColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bitmap
                }
            }
        }
    }

    suspend fun extractVotersFromPage(
        pageBitmap: Bitmap,
        pageNumber: Int,
        defaultWardName: String,
        forcedGender: Gender? = null
    ): PageExtractionResult {
        val genderHint = when (forcedGender) {
            Gender.MALE -> " All voters on this page are MALE."
            Gender.FEMALE -> " All voters on this page are FEMALE."
            else -> ""
        }
        val prompt = content {
            image(pageBitmap)
            text(
                "Extract all voters from page $pageNumber of this voter list PDF into the JSON schema. " +
                    "Preserve Bengali Unicode spelling accurately.$genderHint"
            )
        }

        val jsonText = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("পৃষ্ঠা $pageNumber থেকে কোনো তথ্য পাওয়া যায়নি।")
        }

        return parseExtractionJson(jsonText, defaultWardName, forcedGender)
    }

    private fun parseExtractionJson(
        jsonText: String,
        defaultWardName: String,
        forcedGender: Gender? = null
    ): PageExtractionResult {
        val root = JSONObject(jsonText)
        val detectedWard = root.optString("wardName", "").trim()
        val effectiveWard = defaultWardName.trim().ifEmpty { detectedWard }
        val votersArray = root.optJSONArray("voters") ?: return PageExtractionResult(detectedWard, emptyList())

        val result = ArrayList<ExtractedVoter>(votersArray.length())
        for (i in 0 until votersArray.length()) {
            val item = votersArray.optJSONObject(i) ?: continue
            val name = item.optString("name", "").trim()
            if (name.isEmpty()) continue
            result.add(
                ExtractedVoter(
                    localId = UUID.randomUUID().toString(),
                    serialNo = item.optString("serialNo", "").trim(),
                    voterNo = item.optString("voterNo", "").trim(),
                    name = name,
                    fatherName = item.optString("fatherName", "").trim(),
                    motherName = item.optString("motherName", "").trim(),
                    dateOfBirth = item.optString("dateOfBirth", "").trim(),
                    occupation = item.optString("occupation", "").trim(),
                    address = item.optString("address", "").trim(),
                    gender = forcedGender ?: Gender.fromRaw(item.optString("gender", "UNKNOWN")),
                    wardName = effectiveWard
                )
            )
        }
        return PageExtractionResult(wardName = detectedWard, voters = result)
    }
}
