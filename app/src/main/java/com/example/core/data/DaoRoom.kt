package com.example.core.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import java.math.BigInteger

@Entity(tableName = "dao_causes")
data class DaoCauseEntity(
    @PrimaryKey val id: String,
    val proposalCode: String,
    val title: String,
    val summary: String,
    val category: String,
    val proposerJapId: String,
    val proposerDisplay: String,
    val impactHighlightsJson: String,
    val votingFeeJap: String,
    val votesFor: Int,
    val votesAgainst: Int,
    val quorumVotes: Int,
    val totalFeeCollectedRaw: String,
    val feeDecimals: Int,
    val status: String,
    val deadlineLabel: String,
    val closesAtEpochMs: Long,
    val updatedAtEpochMs: Long
)

@Entity(
    tableName = "dao_votes",
    indices = [
        Index(value = ["causeId", "voterJapId"], unique = true),
        Index(value = ["transactionSignature"], unique = true)
    ]
)
data class DaoVoteEntity(
    @PrimaryKey val id: String,
    val causeId: String,
    val causeTitle: String,
    val proposalCode: String,
    val choice: String,
    val voterJapId: String,
    val voterWalletAddress: String,
    val assetId: String,
    val networkName: String,
    val feeAmountJap: String,
    val feeAmountRaw: String,
    val feeDecimals: Int,
    val transactionSignature: String,
    val ballotSignatureProof: String,
    val idempotencyKey: String,
    val backendSyncStatus: String,
    val createdAtEpochMs: Long
)

@Dao
interface DaoGovernanceDao {

    @Query("SELECT * FROM dao_causes ORDER BY closesAtEpochMs ASC, proposalCode ASC")
    fun observeAllCauses(): Flow<List<DaoCauseEntity>>

    @Query("SELECT * FROM dao_causes ORDER BY closesAtEpochMs ASC, proposalCode ASC")
    suspend fun getAllCausesOnce(): List<DaoCauseEntity>

    @Query("SELECT * FROM dao_causes WHERE id = :causeId LIMIT 1")
    suspend fun getCauseById(causeId: String): DaoCauseEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCause(cause: DaoCauseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCauses(causes: List<DaoCauseEntity>)

    @Query("SELECT * FROM dao_votes ORDER BY createdAtEpochMs DESC")
    fun observeAllVotes(): Flow<List<DaoVoteEntity>>

    @Query("SELECT * FROM dao_votes WHERE causeId = :causeId AND voterJapId = :voterJapId LIMIT 1")
    suspend fun getVoteForCauseAndJapId(causeId: String, voterJapId: String): DaoVoteEntity?

    @Query("SELECT * FROM dao_votes WHERE causeId = :causeId ORDER BY createdAtEpochMs DESC LIMIT 1")
    suspend fun getLatestVoteForCause(causeId: String): DaoVoteEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertVote(vote: DaoVoteEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVotes(votes: List<DaoVoteEntity>)

    @Query("UPDATE dao_votes SET backendSyncStatus = :status WHERE id = :voteId")
    suspend fun updateVoteSyncStatus(voteId: String, status: String)

    @Query(
        "UPDATE dao_causes " +
            "SET votesFor = votesFor + 1, totalFeeCollectedRaw = :nextFeeRaw, updatedAtEpochMs = :updatedAtMs " +
            "WHERE id = :causeId"
    )
    suspend fun incrementForCountAndFee(causeId: String, nextFeeRaw: String, updatedAtMs: Long)

    @Query(
        "UPDATE dao_causes " +
            "SET votesAgainst = votesAgainst + 1, totalFeeCollectedRaw = :nextFeeRaw, updatedAtEpochMs = :updatedAtMs " +
            "WHERE id = :causeId"
    )
    suspend fun incrementAgainstCountAndFee(causeId: String, nextFeeRaw: String, updatedAtMs: Long)

    @Transaction
    suspend fun recordVoteAtomically(vote: DaoVoteEntity, feeRawAdded: BigInteger) {
        insertVote(vote)
        val cause = getCauseById(vote.causeId) ?: return
        val previousRaw = cause.totalFeeCollectedRaw.toBigIntegerOrNull() ?: BigInteger.ZERO
        val nextRaw = previousRaw.add(feeRawAdded.coerceAtLeast(BigInteger.ZERO)).toString()
        if (vote.choice.equals("FOR", ignoreCase = true)) {
            incrementForCountAndFee(vote.causeId, nextRaw, vote.createdAtEpochMs)
        } else {
            incrementAgainstCountAndFee(vote.causeId, nextRaw, vote.createdAtEpochMs)
        }
    }
}
