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
    entities = [ChatSessionEntity::class, MessageEntity::class, VideoEntity::class, VideoCommentEntity::class],
    version = 7,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao
    abstract fun videoDao(): VideoDao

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

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "chat_database"
                )
                .addMigrations(MIGRATION_5_6, MIGRATION_6_7)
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
