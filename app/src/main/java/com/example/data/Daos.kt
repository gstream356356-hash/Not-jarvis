package com.example.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatSessionDao {
    @Query("SELECT * FROM chat_sessions ORDER BY timestamp DESC")
    fun getAllSessions(): Flow<List<ChatSession>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: ChatSession): Long

    @Query("DELETE FROM chat_sessions WHERE id = :sessionId")
    suspend fun deleteSessionById(sessionId: Int)
}

@Dao
interface ChatMessageDao {
    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY timestamp ASC")
    fun getMessagesForSession(sessionId: Int): Flow<List<ChatMessage>>

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY timestamp ASC")
    suspend fun getMessagesForSessionSync(sessionId: Int): List<ChatMessage>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessage): Long

    @Query("DELETE FROM chat_messages WHERE sessionId = :sessionId")
    suspend fun deleteMessagesForSession(sessionId: Int)

    @Query("SELECT COUNT(*) FROM chat_messages")
    suspend fun getAllMessagesCount(): Int
}

@Dao
interface MemoryMomentDao {
    @Query("SELECT * FROM memory_moments ORDER BY timestamp DESC")
    fun getAllMemoryMoments(): Flow<List<MemoryMoment>>

    @Query("SELECT * FROM memory_moments ORDER BY timestamp DESC")
    suspend fun getMemoryMomentsSync(): List<MemoryMoment>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMemoryMoment(moment: MemoryMoment): Long

    @Query("DELETE FROM memory_moments WHERE id = :id")
    suspend fun deleteMemoryMomentById(id: Int)

    @Query("DELETE FROM memory_moments")
    suspend fun clearAllMemory()
}
