package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import android.util.Log
import com.example.data.AppDatabase
import com.example.data.FcmNotificationRepository
import com.google.firebase.FirebaseApp

class FcmApplication : Application() {

    companion object {
        private const val TAG = "FcmApplication"
        const val CHANNEL_ID = "fcm_default_channel"
        
        lateinit var instance: FcmApplication
            private set
            
        lateinit var repository: FcmNotificationRepository
            private set

        var isFirebaseInitialized: Boolean = false
            private set

        var firebaseInitError: String? = null
            private set

        fun initializeFirebaseDynamic(apiKey: String, appId: String, projectId: String, senderId: String): Boolean {
            return try {
                val options = com.google.firebase.FirebaseOptions.Builder()
                    .setApiKey(apiKey)
                    .setApplicationId(appId)
                    .setProjectId(projectId)
                    .setGcmSenderId(senderId)
                    .build()
                
                // Clear existing app if any to allow re-initialization
                val apps = FirebaseApp.getApps(instance)
                if (apps.isNotEmpty()) {
                    // FirebaseApp.getInstance().delete() // Note: can delete if needed, but FirebaseApp has standard delete
                    for (app in apps) {
                        if (app.name == FirebaseApp.DEFAULT_APP_NAME) {
                            app.delete()
                        }
                    }
                }

                FirebaseApp.initializeApp(instance, options)
                isFirebaseInitialized = true
                firebaseInitError = null
                Log.d(TAG, "Dynamic Firebase initialization succeeded!")
                true
            } catch (e: Exception) {
                firebaseInitError = e.message ?: e.toString()
                Log.e(TAG, "Dynamic Firebase initialization failed", e)
                false
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        instance = this

        // Initialize Room Database & Repository
        val database = AppDatabase.getDatabase(this)
        repository = FcmNotificationRepository(database.fcmNotificationDao())

        // Try standard default Firebase initialization
        try {
            FirebaseApp.initializeApp(this)
            isFirebaseInitialized = true
            Log.d(TAG, "Standard default Firebase initialized successfully.")
        } catch (e: Exception) {
            isFirebaseInitialized = false
            firebaseInitError = e.message ?: e.toString()
            Log.w(TAG, "Standard default Firebase init failed (expected if google-services.json is missing): ${e.message}")
        }

        // Create Notification Channel
        createNotificationChannel()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "Firebase Cloud Messages"
            val descriptionText = "Default channel for FCM push notifications and testing"
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
                description = descriptionText
                enableLights(true)
                enableVibration(true)
            }
            val notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
            Log.d(TAG, "Notification channel created: $CHANNEL_ID")
        }
    }
}
