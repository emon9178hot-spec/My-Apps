package com.example.data

import com.example.model.ExtractedVoter
import com.example.model.PdfImport
import com.example.model.Voter
import kotlinx.coroutines.flow.Flow

interface VoterDataSource {
    fun observeVoters(): Flow<List<Voter>>
    fun observePdfImports(): Flow<List<PdfImport>>
    suspend fun addVoter(voter: Voter): Result<String>
    suspend fun updateVoter(voterId: String, updated: Voter): Result<Unit>
    suspend fun deleteVoter(voterId: String): Result<Unit>
    suspend fun savePdfImportBatch(
        fileName: String,
        wardName: String,
        totalPages: Int,
        processedPages: Int,
        voters: List<ExtractedVoter>
    ): Result<Int>
    suspend fun deletePdfImport(importId: String, deleteAssociatedVoters: Boolean): Result<Unit>
}
