package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "local_prompts")
data class LocalPromptEntity(
    @PrimaryKey val id: String,
    val title: String,
    val content: String,
    val description: String,
    val category: String,
    val roleType: String,
    val tagsSerialized: String,
    val pinned: Boolean,
    val usageCount: Long,
    val createdAtMs: Long,
    val updatedAtMs: Long
)

@Entity(tableName = "local_sessions")
data class LocalSessionEntity(
    @PrimaryKey val id: String,
    val title: String,
    val modelId: String,
    val thinkingLevel: String,
    val systemPrompt: String,
    val systemPromptTitle: String,
    val temperature: Double,
    val topP: Double,
    val maxOutputTokens: Long,
    val outputMode: String,
    val messageCount: Long,
    val pinned: Boolean,
    val createdAtMs: Long,
    val updatedAtMs: Long
)

@Entity(
    tableName = "local_messages",
    foreignKeys = [
        ForeignKey(
            entity = LocalSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["sessionId"])]
)
data class LocalMessageEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val role: String,
    val text: String,
    val modelId: String,
    val thinkingLevel: String,
    val hasAttachment: Boolean,
    val ttftMs: Long,
    val totalMs: Long,
    val outputMode: String,
    val createdAtMs: Long
)

@Dao
interface LocalStudioDao {
    // --- Prompts ---
    @Query("SELECT * FROM local_prompts ORDER BY pinned DESC, updatedAtMs DESC")
    fun observePrompts(): Flow<List<LocalPromptEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPrompt(prompt: LocalPromptEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPrompts(prompts: List<LocalPromptEntity>)

    @Query(
        """
        UPDATE local_prompts
        SET title = :title,
            content = :content,
            description = :description,
            category = :category,
            roleType = :roleType,
            tagsSerialized = :tagsSerialized,
            pinned = :pinned,
            updatedAtMs = :updatedAtMs
        WHERE id = :promptId
        """
    )
    suspend fun updatePrompt(
        promptId: String,
        title: String,
        content: String,
        description: String,
        category: String,
        roleType: String,
        tagsSerialized: String,
        pinned: Boolean,
        updatedAtMs: Long
    )

    @Query("UPDATE local_prompts SET pinned = :pinned, updatedAtMs = :updatedAtMs WHERE id = :promptId")
    suspend fun updatePromptPin(promptId: String, pinned: Boolean, updatedAtMs: Long)

    @Query("UPDATE local_prompts SET usageCount = usageCount + 1, updatedAtMs = :updatedAtMs WHERE id = :promptId")
    suspend fun incrementPromptUsage(promptId: String, updatedAtMs: Long)

    @Query("DELETE FROM local_prompts WHERE id = :promptId")
    suspend fun deletePrompt(promptId: String)

    // --- Sessions ---
    @Query("SELECT * FROM local_sessions ORDER BY pinned DESC, updatedAtMs DESC")
    fun observeSessions(): Flow<List<LocalSessionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: LocalSessionEntity)

    @Query(
        """
        UPDATE local_sessions
        SET modelId = :modelId,
            thinkingLevel = :thinkingLevel,
            systemPrompt = :systemPrompt,
            systemPromptTitle = :systemPromptTitle,
            temperature = :temperature,
            topP = :topP,
            maxOutputTokens = :maxOutputTokens,
            outputMode = :outputMode,
            updatedAtMs = :updatedAtMs
        WHERE id = :sessionId
        """
    )
    suspend fun updateSessionConfig(
        sessionId: String,
        modelId: String,
        thinkingLevel: String,
        systemPrompt: String,
        systemPromptTitle: String,
        temperature: Double,
        topP: Double,
        maxOutputTokens: Long,
        outputMode: String,
        updatedAtMs: Long
    )

    @Query("UPDATE local_sessions SET title = :title, pinned = :pinned, updatedAtMs = :updatedAtMs WHERE id = :sessionId")
    suspend fun updateSessionTitleAndPin(
        sessionId: String,
        title: String,
        pinned: Boolean,
        updatedAtMs: Long
    )

    @Query("UPDATE local_sessions SET messageCount = messageCount + :delta, updatedAtMs = :updatedAtMs WHERE id = :sessionId")
    suspend fun bumpSessionCount(sessionId: String, delta: Long, updatedAtMs: Long)

    @Query("UPDATE local_sessions SET title = :title, messageCount = messageCount + :delta, updatedAtMs = :updatedAtMs WHERE id = :sessionId")
    suspend fun bumpSessionCountAndTitle(
        sessionId: String,
        title: String,
        delta: Long,
        updatedAtMs: Long
    )

    @Query("DELETE FROM local_sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: String)

    // --- Messages ---
    @Query("SELECT * FROM local_messages WHERE sessionId = :sessionId ORDER BY createdAtMs ASC")
    fun observeMessages(sessionId: String): Flow<List<LocalMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: LocalMessageEntity)

    @Query("DELETE FROM local_messages WHERE sessionId = :sessionId AND id = :messageId")
    suspend fun deleteMessage(sessionId: String, messageId: String)
}

@Database(
    entities = [
        LocalPromptEntity::class,
        LocalSessionEntity::class,
        LocalMessageEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class LingshuLocalDatabase : RoomDatabase() {
    abstract fun studioDao(): LocalStudioDao

    companion object {
        @Volatile
        private var INSTANCE: LingshuLocalDatabase? = null

        fun getInstance(context: Context): LingshuLocalDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LingshuLocalDatabase::class.java,
                    "lingshu_local_studio.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
