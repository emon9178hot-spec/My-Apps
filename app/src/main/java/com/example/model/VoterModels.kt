package com.example.model

import android.net.Uri
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class Gender(val labelBn: String) {
    MALE("পুরুষ"),
    FEMALE("মহিলা"),
    OTHER("অন্যান্য"),
    UNKNOWN("অজানা");

    companion object {
        fun fromRaw(raw: String?): Gender {
            val cleaned = raw?.trim().orEmpty()
            return entries.firstOrNull { it.name.equals(cleaned, ignoreCase = true) }
                ?: when {
                    cleaned.contains("পুরুষ") || cleaned.equals("M", ignoreCase = true) -> MALE
                    cleaned.contains("মহিলা") || cleaned.contains("নারী") || cleaned.equals("F", ignoreCase = true) -> FEMALE
                    cleaned.contains("হিজড়া") || cleaned.contains("তৃতীয়") || cleaned.contains("অন্যান্য") -> OTHER
                    else -> UNKNOWN
                }
        }
    }
}

enum class SearchField(val labelBn: String) {
    ALL("সব"),
    NAME("নাম"),
    FATHER("পিতা"),
    MOTHER("মাতা"),
    VOTER_NO("ভোটার নং")
}

@Keep
@IgnoreExtraProperties
data class Voter(
    @DocumentId val id: String = "",
    val userId: String = "",
    val serialNo: String = "",
    val voterNo: String = "",
    val name: String = "",
    val fatherName: String = "",
    val motherName: String = "",
    val dateOfBirth: String = "",
    val occupation: String = "",
    val address: String = "",
    val gender: String = Gender.UNKNOWN.name,
    val wardName: String = "",
    val pdfImportId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedGender: Gender
        get() = Gender.fromRaw(gender)

    fun toShareText(): String = buildString {
        appendLine("ভোটারের তথ্য")
        appendLine("──────────────")
        if (serialNo.isNotBlank()) appendLine("ক্রমিক নং: $serialNo")
        appendLine("নাম: $name")
        if (fatherName.isNotBlank()) appendLine("পিতা/স্বামী: $fatherName")
        if (motherName.isNotBlank()) appendLine("মাতা: $motherName")
        if (voterNo.isNotBlank()) appendLine("ভোটার নং: $voterNo")
        if (dateOfBirth.isNotBlank()) appendLine("জন্ম তারিখ: $dateOfBirth")
        if (occupation.isNotBlank()) appendLine("পেশা: $occupation")
        appendLine("লিঙ্গ: ${parsedGender.labelBn}")
        if (wardName.isNotBlank()) appendLine("ওয়ার্ড/এলাকা: $wardName")
        if (address.isNotBlank()) appendLine("ঠিকানা: $address")
    }.trimEnd()
}

@Keep
@IgnoreExtraProperties
data class PdfImport(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fileName: String = "",
    val wardName: String = "",
    val totalPages: Long = 0L,
    val processedPages: Long = 0L,
    val voterCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class ExtractedVoter(
    val localId: String,
    val serialNo: String = "",
    val voterNo: String = "",
    val name: String = "",
    val fatherName: String = "",
    val motherName: String = "",
    val dateOfBirth: String = "",
    val occupation: String = "",
    val address: String = "",
    val gender: Gender = Gender.UNKNOWN,
    val wardName: String = ""
)

data class PdfDocumentInfo(
    val uri: Uri,
    val fileName: String,
    val sizeBytes: Long,
    val pageCount: Int
)

private val BENGALI_TO_ASCII_DIGITS = mapOf(
    '০' to '0', '১' to '1', '২' to '2', '৩' to '3', '৪' to '4',
    '৫' to '5', '৬' to '6', '৭' to '7', '৮' to '8', '৯' to '9'
)

private val WHITESPACE_REGEX = Regex("\\s+")

fun String.toBengaliDigits(): String {
    val sb = StringBuilder(length)
    for (ch in this) {
        sb.append(
            when (ch) {
                in '0'..'9' -> ('০' + (ch - '0'))
                else -> ch
            }
        )
    }
    return sb.toString()
}

fun Int.toBn(): String = toString().toBengaliDigits()
fun Long.toBn(): String = toString().toBengaliDigits()

fun normalizeForSearch(input: String): String {
    if (input.isBlank()) return ""
    val sb = StringBuilder(input.length)
    for (ch in input.lowercase()) {
        val mapped = BENGALI_TO_ASCII_DIGITS[ch] ?: ch
        // Ignore zero-width joiners/non-joiners that vary between Bijoy/Unicode conversions
        if (mapped != '\u200C' && mapped != '\u200D') {
            sb.append(mapped)
        }
    }
    return sb.toString().replace(WHITESPACE_REGEX, " ").trim()
}

fun Voter.matchesQuery(normalizedQuery: String, field: SearchField): Boolean {
    if (normalizedQuery.isEmpty()) return true
    val tokens = normalizedQuery.split(" ").filter { it.isNotEmpty() }
    val target = when (field) {
        SearchField.ALL -> normalizeForSearch("$name $fatherName $motherName $voterNo $serialNo $address $wardName")
        SearchField.NAME -> normalizeForSearch(name)
        SearchField.FATHER -> normalizeForSearch(fatherName)
        SearchField.MOTHER -> normalizeForSearch(motherName)
        SearchField.VOTER_NO -> normalizeForSearch("$voterNo $serialNo")
    }
    return tokens.all { token -> target.contains(token) }
}
