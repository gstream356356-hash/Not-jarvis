package com.example.data

import kotlinx.coroutines.flow.Flow
import java.util.Locale

class EchoRepository(
    private val chatSessionDao: ChatSessionDao,
    private val chatMessageDao: ChatMessageDao,
    private val memoryMomentDao: MemoryMomentDao
) {
    // Session operations
    val allSessions: Flow<List<ChatSession>> = chatSessionDao.getAllSessions()

    suspend fun createSession(title: String): Long {
        return chatSessionDao.insertSession(ChatSession(title = title))
    }

    suspend fun deleteSession(sessionId: Int) {
        chatMessageDao.deleteMessagesForSession(sessionId)
        chatSessionDao.deleteSessionById(sessionId)
    }

    // Message operations
    fun getMessagesForSession(sessionId: Int): Flow<List<ChatMessage>> {
        return chatMessageDao.getMessagesForSession(sessionId)
    }

    suspend fun getMessagesForSessionSync(sessionId: Int): List<ChatMessage> {
        return chatMessageDao.getMessagesForSessionSync(sessionId)
    }

    suspend fun insertMessage(message: ChatMessage): Long {
        return chatMessageDao.insertMessage(message)
    }

    // Memory operations
    val allMemoryMoments: Flow<List<MemoryMoment>> = memoryMomentDao.getAllMemoryMoments()

    suspend fun insertMemoryMoment(content: String, emotionalTone: String = "neutral"): Long {
        // Extract keywords for basic indexing (lowercase, filter short words/stopwords)
        val stopWords = setOf("the", "a", "an", "and", "or", "but", "if", "then", "else", "to", "for", "in", "on", "at", "by", "from", "of", "with", "that", "thing", "about", "remember", "my", "you", "your", "is", "was", "are", "were")
        val keywords = content.lowercase(Locale.ROOT)
            .replace(Regex("[^a-zA-Z0-9\\s]"), "")
            .split("\\s+".toRegex())
            .filter { it.length > 2 && it !in stopWords }
            .distinct()
            .joinToString(" ")

        return memoryMomentDao.insertMemoryMoment(
            MemoryMoment(content = content, emotionalTone = emotionalTone, keywords = keywords)
        )
    }

    suspend fun deleteMemoryMoment(id: Int) {
        memoryMomentDao.deleteMemoryMomentById(id)
    }

    suspend fun clearAllMemory() {
        memoryMomentDao.clearAllMemory()
    }

    /**
     * Local Offline Semantic Memory Search
     * Scores memory moments based on keyword matches, term frequencies, and tag overlaps.
     */
    suspend fun searchMemory(query: String): List<MemoryMoment> {
        val allMoments = memoryMomentDao.getMemoryMomentsSync()
        if (allMoments.isEmpty()) return emptyList()

        val cleanQuery = query.lowercase(Locale.ROOT)
            .replace(Regex("remember that thing about|remember about|remember that|remember"), "")
            .trim()
        val queryTokens = cleanQuery.split("\\s+".toRegex())
            .filter { it.length > 2 }
            .distinct()

        if (queryTokens.isEmpty()) return allMoments.take(3)

        // Score each moment based on keyword match
        val scoredMoments = allMoments.map { moment ->
            var score = 0.0
            val contentLower = moment.content.lowercase(Locale.ROOT)
            val keywordsLower = moment.keywords.lowercase(Locale.ROOT)

            for (token in queryTokens) {
                if (contentLower.contains(token)) {
                    score += 1.5 // Standard content match
                    if (keywordsLower.contains(token)) {
                        score += 0.5 // Extra index match
                    }
                }
                // Check if exact phrase is matched
                if (contentLower.contains(cleanQuery)) {
                    score += 5.0
                }
            }
            Pair(moment, score)
        }

        return scoredMoments
            .filter { it.second > 0.0 }
            .sortedByDescending { it.second }
            .map { it.first }
    }
}
