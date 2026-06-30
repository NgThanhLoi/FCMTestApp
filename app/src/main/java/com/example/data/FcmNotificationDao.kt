package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface FcmNotificationDao {
    @Query("SELECT * FROM fcm_notifications ORDER BY timestamp DESC")
    fun getAllNotifications(): Flow<List<FcmNotificationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNotification(notification: FcmNotificationEntity)

    @Query("DELETE FROM fcm_notifications WHERE id = :id")
    suspend fun deleteNotificationById(id: Int)

    @Query("DELETE FROM fcm_notifications")
    suspend fun clearAllNotifications()
}
