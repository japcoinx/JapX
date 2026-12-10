package com.example.core.data

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "chat_sessions")
data class ChatSessionEntity(
    @PrimaryKey val contactName: String,
    val lastMessage: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "messages")
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val contactName: String,
    val text: String,
    val isFromMe: Boolean,
    val timestamp: Long = System.currentTimeMillis(),
    val status: String = "SENT",
    val tipAmount: Int = 0,
    val isPrivateMedia: Boolean = false,
    val mediaPrice: Int = 0,
    val mediaUrl: String = ""
)

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_sessions ORDER BY timestamp DESC")
    fun getAllSessions(): Flow<List<ChatSessionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: ChatSessionEntity)

    @Query("SELECT * FROM messages WHERE contactName = :contactName ORDER BY timestamp ASC")
    fun getMessagesForContact(contactName: String): Flow<List<MessageEntity>>

    @Insert
    suspend fun insertMessage(message: MessageEntity)
}

@Database(
    entities = [
        ChatSessionEntity::class,
        MessageEntity::class,
        VideoEntity::class,
        VideoCommentEntity::class,
        DaoCauseEntity::class,
        DaoVoteEntity::class
    ],
    version = 8,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao
    abstract fun videoDao(): VideoDao
    abstract fun daoGovernanceDao(): DaoGovernanceDao

    companion object {
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE short_videos ADD COLUMN publicId TEXT")
                db.execSQL("ALTER TABLE short_videos ADD COLUMN syncStatus TEXT NOT NULL DEFAULT 'PUBLISHED'")
                db.execSQL("ALTER TABLE short_videos ADD COLUMN cloudVideoUrl TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE short_videos ADD COLUMN viewsCount INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `dao_causes` (" +
                        "`id` TEXT NOT NULL, " +
                        "`proposalCode` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`summary` TEXT NOT NULL, " +
                        "`category` TEXT NOT NULL, " +
                        "`proposerJapId` TEXT NOT NULL, " +
                        "`proposerDisplay` TEXT NOT NULL, " +
                        "`impactHighlightsJson` TEXT NOT NULL, " +
                        "`votingFeeJap` TEXT NOT NULL, " +
                        "`votesFor` INTEGER NOT NULL, " +
                        "`votesAgainst` INTEGER NOT NULL, " +
                        "`quorumVotes` INTEGER NOT NULL, " +
                        "`totalFeeCollectedRaw` TEXT NOT NULL, " +
                        "`feeDecimals` INTEGER NOT NULL, " +
                        "`status` TEXT NOT NULL, " +
                        "`deadlineLabel` TEXT NOT NULL, " +
                        "`closesAtEpochMs` INTEGER NOT NULL, " +
                        "`updatedAtEpochMs` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`id`))"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `dao_votes` (" +
                        "`id` TEXT NOT NULL, " +
                        "`causeId` TEXT NOT NULL, " +
                        "`causeTitle` TEXT NOT NULL, " +
                        "`proposalCode` TEXT NOT NULL, " +
                        "`choice` TEXT NOT NULL, " +
                        "`voterJapId` TEXT NOT NULL, " +
                        "`voterWalletAddress` TEXT NOT NULL, " +
                        "`assetId` TEXT NOT NULL, " +
                        "`networkName` TEXT NOT NULL, " +
                        "`feeAmountJap` TEXT NOT NULL, " +
                        "`feeAmountRaw` TEXT NOT NULL, " +
                        "`feeDecimals` INTEGER NOT NULL, " +
                        "`transactionSignature` TEXT NOT NULL, " +
                        "`ballotSignatureProof` TEXT NOT NULL, " +
                        "`idempotencyKey` TEXT NOT NULL, " +
                        "`backendSyncStatus` TEXT NOT NULL, " +
                        "`createdAtEpochMs` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`id`))"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_dao_votes_causeId_voterJapId` " +
                        "ON `dao_votes` (`causeId`, `voterJapId`)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_dao_votes_transactionSignature` " +
                        "ON `dao_votes` (`transactionSignature`)"
                )
            }
        }

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "chat_database"
                )
                .addMigrations(MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8)
                .fallbackToDestructiveMigration(true)
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}

class ChatRepository(private val chatDao: ChatDao) {
    val allSessions: Flow<List<ChatSessionEntity>> = chatDao.getAllSessions()

    fun getMessages(contactName: String): Flow<List<MessageEntity>> {
        return chatDao.getMessagesForContact(contactName)
    }

    suspend fun sendMessage(contactName: String, text: String, isFromMe: Boolean, tipAmount: Int = 0, isPrivateMedia: Boolean = false, mediaPrice: Int = 0, mediaUrl: String = "") {
        val msg = MessageEntity(
            contactName = contactName,
            text = text,
            isFromMe = isFromMe,
            status = if(isFromMe) "SENT" else "DELIVERED",
            tipAmount = tipAmount,
            isPrivateMedia = isPrivateMedia,
            mediaPrice = mediaPrice,
            mediaUrl = mediaUrl
        )
        chatDao.insertMessage(msg)
        
        val lastMsg = if (tipAmount > 0) "Sent $tipAmount \$JAP" else if (isPrivateMedia) "\uD83D\uDD12 Locked Media" else text
        val session = ChatSessionEntity(
            contactName = contactName,
            lastMessage = lastMsg,
            timestamp = System.currentTimeMillis()
        )
        chatDao.insertSession(session)
    }
}
