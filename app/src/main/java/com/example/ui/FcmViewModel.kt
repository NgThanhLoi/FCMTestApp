package com.example.ui

import android.app.Application
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.FcmApplication
import com.example.MainActivity
import com.example.data.FcmNotificationEntity
import com.example.service.MyFirebaseMessagingService
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class FcmViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val TAG = "FcmViewModel"
    }

    private val repository = FcmApplication.repository

    // Local state for live received messages (Flow from Room database)
    val notifications: StateFlow<List<FcmNotificationEntity>> = repository.allNotifications
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _fcmToken = MutableStateFlow<String?>(null)
    val fcmToken: StateFlow<String?> = _fcmToken.asStateFlow()

    private val _isFirebaseInit = MutableStateFlow(FcmApplication.isFirebaseInitialized)
    val isFirebaseInit: StateFlow<Boolean> = _isFirebaseInit.asStateFlow()

    private val _firebaseError = MutableStateFlow(FcmApplication.firebaseInitError)
    val firebaseError: StateFlow<String?> = _firebaseError.asStateFlow()

    init {
        // Load initial cached token if exists
        val cached = MyFirebaseMessagingService.getCachedToken(application)
        if (cached != null) {
            _fcmToken.value = cached
        } else {
            if (!_isFirebaseInit.value) {
                val randomMockToken = "sandbox_fcm_token_" + java.util.UUID.randomUUID().toString().replace("-", "").take(16) + "_test_mode"
                _fcmToken.value = randomMockToken
                MyFirebaseMessagingService.saveTokenToCache(application, randomMockToken)
            } else {
                fetchFcmToken()
            }
        }
    }

    fun fetchFcmToken() {
        if (!_isFirebaseInit.value) {
            val cached = MyFirebaseMessagingService.getCachedToken(getApplication())
            if (cached != null && cached.startsWith("sandbox_")) {
                _fcmToken.value = cached
            } else {
                val randomMockToken = "sandbox_fcm_token_" + java.util.UUID.randomUUID().toString().replace("-", "").take(16) + "_test_mode"
                _fcmToken.value = randomMockToken
                MyFirebaseMessagingService.saveTokenToCache(getApplication(), randomMockToken)
            }
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            try {
                FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                    if (!task.isSuccessful) {
                        Log.w(TAG, "Fetching FCM registration token failed", task.exception)
                        _fcmToken.value = "Failed to fetch token: ${task.exception?.message}"
                        return@addOnCompleteListener
                    }

                    // Get new FCM registration token
                    val token = task.result
                    _fcmToken.value = token
                    Log.d(TAG, "FCM token retrieved: $token")
                    
                    // Save to persistent preferences
                    MyFirebaseMessagingService.saveTokenToCache(getApplication(), token)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error fetching FCM token", e)
                _fcmToken.value = "Error: ${e.message}"
            }
        }
    }

    fun clearAllNotifications() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.clearAll()
        }
    }

    fun deleteNotification(id: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteById(id)
        }
    }

    fun updateTokenDirectly(token: String) {
        _fcmToken.value = token
    }

    fun initializeCustomFirebase(apiKey: String, appId: String, projectId: String, senderId: String): Boolean {
        val success = FcmApplication.initializeFirebaseDynamic(apiKey, appId, projectId, senderId)
        _isFirebaseInit.value = FcmApplication.isFirebaseInitialized
        _firebaseError.value = FcmApplication.firebaseInitError
        if (success) {
            fetchFcmToken()
        }
        return success
    }

    fun simulateIncomingNotification(title: String, body: String, rawPayload: String) {
        val context = getApplication<Application>().applicationContext
        val finalTitle = title.ifBlank { "Simulated Notification" }
        val finalBody = body.ifBlank { "This is a local simulation of a Firebase Message." }
        val finalPayload = rawPayload.ifBlank { "sender=fcm_simulator, priority=high" }

        viewModelScope.launch(Dispatchers.IO) {
            // Save to DB
            val entity = FcmNotificationEntity(
                title = finalTitle,
                body = finalBody,
                dataPayload = finalPayload,
                timestamp = System.currentTimeMillis(),
                isSimulated = true
            )
            repository.insert(entity)
            
            // Build real system notification so user gets visual feedback
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra("noti_title", finalTitle)
                putExtra("noti_body", finalBody)
                putExtra("noti_data", finalPayload)
            }
            
            val pendingIntentFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
            } else {
                PendingIntent.FLAG_ONE_SHOT
            }

            val pendingIntent = PendingIntent.getActivity(
                context, 
                System.currentTimeMillis().toInt(), 
                intent, 
                pendingIntentFlags
            )

            val builder = NotificationCompat.Builder(context, FcmApplication.CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle(finalTitle)
                .setContentText(finalBody)
                .setAutoCancel(true)
                .setStyle(NotificationCompat.BigTextStyle().bigText("$finalBody\n\nPayload: $finalPayload"))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(pendingIntent)

            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.notify(System.currentTimeMillis().toInt(), builder.build())
        }
    }
}
