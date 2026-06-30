package com.example.data

import kotlinx.coroutines.flow.Flow

class FcmNotificationRepository(private val fcmNotificationDao: FcmNotificationDao) {
    val allNotifications: Flow<List<FcmNotificationEntity>> = fcmNotificationDao.getAllNotifications()

    suspend fun insert(notification: FcmNotificationEntity) {
        fcmNotificationDao.insertNotification(notification)
    }

    suspend fun deleteById(id: Int) {
        fcmNotificationDao.deleteNotificationById(id)
    }

    suspend fun clearAll() {
        fcmNotificationDao.clearAllNotifications()
    }
}
