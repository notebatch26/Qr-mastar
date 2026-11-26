package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val highScore: Long = 0L,
    val totalGamesPlayed: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudQRHistory(
    @DocumentId val id: String = "",
    val userId: String = "",
    val content: String = "",
    val type: String = "TEXT",
    val generated: Boolean = false,
    val title: String = "",
    val foregroundColor: Long = -16777216L,
    val backgroundColor: Long = -1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudAiArtifact(
    @DocumentId val id: String = "",
    val userId: String = "",
    val category: String = "CHAT",
    val prompt: String = "",
    val response: String = "",
    val modelName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GameScore(
    @DocumentId val id: String = "",
    val userId: String = "",
    val score: Long = 0L,
    val level: Long = 1L,
    val blocksCollected: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)
