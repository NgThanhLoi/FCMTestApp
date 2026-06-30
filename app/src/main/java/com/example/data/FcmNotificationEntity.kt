package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "fcm_notifications")
data class FcmNotificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val title: String,
    val body: String,
    val dataPayload: String, // Stored as a serialized string (e.g. key=val, key2=val2)
    val timestamp: Long = System.currentTimeMillis(),
    val isSimulated: Boolean = false
)
