package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "qr_history")
data class QRHistory(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val content: String,
    val type: String, // TEXT, URL, WIFI, PHONE, EMAIL, SMS, CONTACT
    val timestamp: Long = System.currentTimeMillis(),
    val isGenerated: Boolean,
    val title: String,
    val foregroundColor: Int = -16777216, // Default black (Color.Black.toArgb())
    val backgroundColor: Int = -1,       // Default white (Color.White.toArgb())
    val syncedToCloud: Boolean = false,
    val cloudId: String? = null
)
