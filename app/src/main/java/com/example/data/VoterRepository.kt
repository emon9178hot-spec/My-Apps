package com.example.data

import android.content.Context
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.example.model.ExtractedVoter
import com.example.model.Gender
import com.example.model.PdfImport
import com.example.model.Voter
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

private const val MAX_BATCH_SIZE = 400

class VoterRepository(private val db: FirebaseFirestore) : VoterDataSource {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("অনুগ্রহ করে প্রথমে Google দিয়ে সাইন ইন করুন।")
    }

    private fun votersCollection(uid: String) =
        db.collection("users").document(uid).collection("voters")

    private fun pdfImportsCollection(uid: String) =
        db.collection("users").document(uid).collection("pdfImports")

    override fun observeVoters(): Flow<List<Voter>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/voters"
        emitAll(
            votersCollection(uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Voter::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(compareBy<Voter>({ it.wardName }, { it.serialNo }, { it.name }))
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    override fun observePdfImports(): Flow<List<PdfImport>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/pdfImports"
        emitAll(
            pdfImportsCollection(uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PdfImport::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    private fun buildVoterCreatePayload(
        uid: String,
        voter: Voter,
        pdfImportId: String?
    ): Map<String, Any> {
        val cleanName = voter.name.trim().take(200)
        require(cleanName.isNotEmpty()) { "ভোটারের নাম আবশ্যক।" }
        val base = mutableMapOf<String, Any?>(
            "userId" to uid,
            "serialNo" to voter.serialNo.trim().take(40),
            "voterNo" to voter.voterNo.trim().take(64),
            "name" to cleanName,
            "fatherName" to voter.fatherName.trim().take(200),
            "motherName" to voter.motherName.trim().take(200),
            "dateOfBirth" to voter.dateOfBirth.trim().take(64),
            "occupation" to voter.occupation.trim().take(120),
            "address" to voter.address.trim().take(400),
            "gender" to Gender.fromRaw(voter.gender).name,
            "wardName" to voter.wardName.trim().take(120),
            "pdfImportId" to pdfImportId?.trim()?.take(128)?.takeIf { it.isNotEmpty() },
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        return base.filterValues { it != null }.mapValues { it.value as Any }
    }

    override suspend fun addVoter(voter: Voter): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/voters"
        return try {
            val uid = requireUserId()
            val docRef = votersCollection(uid).document()
            docPath = docRef.path
            val payload = buildVoterCreatePayload(uid, voter, voter.pdfImportId)
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun updateVoter(voterId: String, updated: Voter): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/voters/$voterId"
        return try {
            val uid = requireUserId()
            require(voterId.isNotBlank()) { "Voter ID must not be blank" }
            val cleanName = updated.name.trim().take(200)
            require(cleanName.isNotEmpty()) { "ভোটারের নাম আবশ্যক।" }

            val docRef = votersCollection(uid).document(voterId)
            docPath = docRef.path
            val payload = mapOf(
                "serialNo" to updated.serialNo.trim().take(40),
                "voterNo" to updated.voterNo.trim().take(64),
                "name" to cleanName,
                "fatherName" to updated.fatherName.trim().take(200),
                "motherName" to updated.motherName.trim().take(200),
                "dateOfBirth" to updated.dateOfBirth.trim().take(64),
                "occupation" to updated.occupation.trim().take(120),
                "address" to updated.address.trim().take(400),
                "gender" to Gender.fromRaw(updated.gender).name,
                "wardName" to updated.wardName.trim().take(120),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteVoter(voterId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/voters/$voterId"
        return try {
            val uid = requireUserId()
            require(voterId.isNotBlank()) { "Voter ID must not be blank" }
            val docRef = votersCollection(uid).document(voterId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun savePdfImportBatch(
        fileName: String,
        wardName: String,
        totalPages: Int,
        processedPages: Int,
        voters: List<ExtractedVoter>
    ): Result<Int> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/pdfImports"
        return try {
            val uid = requireUserId()
            val validVoters = voters.filter { it.name.isNotBlank() }
            require(validVoters.isNotEmpty()) { "সংরক্ষণ করার মতো কোনো বৈধ ভোটার পাওয়া যায়নি।" }

            val importDoc = pdfImportsCollection(uid).document()
            docPath = importDoc.path
            val safeFileName = fileName.trim().ifEmpty { "voter_list.pdf" }.take(240)
            val safeWard = wardName.trim().take(120)

            val importPayload = mapOf(
                "userId" to uid,
                "fileName" to safeFileName,
                "wardName" to safeWard,
                "totalPages" to totalPages.coerceIn(0, 2000),
                "processedPages" to processedPages.coerceIn(0, 2000),
                "voterCount" to validVoters.size.coerceIn(0, 50000),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            importDoc.set(importPayload).await()

            val chunks = validVoters.chunked(MAX_BATCH_SIZE)
            for (chunk in chunks) {
                val batch = db.batch()
                for (extracted in chunk) {
                    val voterDoc = votersCollection(uid).document()
                    val resolvedWard = extracted.wardName.trim().ifEmpty { safeWard }
                    val voterModel = Voter(
                        userId = uid,
                        serialNo = extracted.serialNo,
                        voterNo = extracted.voterNo,
                        name = extracted.name,
                        fatherName = extracted.fatherName,
                        motherName = extracted.motherName,
                        dateOfBirth = extracted.dateOfBirth,
                        occupation = extracted.occupation,
                        address = extracted.address,
                        gender = extracted.gender.name,
                        wardName = resolvedWard,
                        pdfImportId = importDoc.id
                    )
                    batch.set(voterDoc, buildVoterCreatePayload(uid, voterModel, importDoc.id))
                }
                batch.commit().await()
            }
            Result.success(validVoters.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deletePdfImport(importId: String, deleteAssociatedVoters: Boolean): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/pdfImports/$importId"
        return try {
            val uid = requireUserId()
            require(importId.isNotBlank()) { "Import ID must not be blank" }

            if (deleteAssociatedVoters) {
                val matchingDocs = votersCollection(uid)
                    .whereEqualTo("pdfImportId", importId)
                    .get()
                    .await()
                    .documents
                for (chunk in matchingDocs.chunked(MAX_BATCH_SIZE)) {
                    val batch = db.batch()
                    chunk.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }

            val importRef = pdfImportsCollection(uid).document(importId)
            docPath = importRef.path
            importRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
