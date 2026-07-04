package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "chat_sessions")
data class ChatSession(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val title: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "chat_messages")
data class ChatMessage(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val sessionId: Int,
    val sender: String, // "user" or "assistant"
    val text: String,
    val rawThought: String? = null, // Holds Chain-of-Thought (CoT)
    val timestamp: Long = System.currentTimeMillis(),
    val isToolCall: Boolean = false,
    val toolName: String? = null,
    val imagePath: String? = null // Path to local captured screen or photo file
)

@Entity(tableName = "memory_moments")
data class MemoryMoment(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val content: String,
    val emotionalTone: String = "neutral",
    val timestamp: Long = System.currentTimeMillis(),
    val keywords: String = "" // Space-separated tags for semantic keyword-matching search
)
