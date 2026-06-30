package com.example.service

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.FcmApplication
import com.example.MainActivity
import com.example.data.FcmNotificationEntity
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MyFirebaseMessagingService : FirebaseMessagingService() {

    companion object {
        private const val TAG = "MyFirebaseMessaging"
        private const val PREFS_NAME = "fcm_tester_prefs"
        private const val KEY_TOKEN = "fcm_token"

        fun getCachedToken(context: Context): String? {
            return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_TOKEN, null)
        }

        fun saveTokenToCache(context: Context, token: String) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_TOKEN, token)
                .apply()
        }
    }

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.d(TAG, "Refreshed token: $token")
        saveTokenToCache(applicationContext, token)
        
        // Broadcast token update if MainActivity is listening
        val intent = Intent("com.example.fcm.TOKEN_UPDATE").apply {
            putExtra("token", token)
            setPackage(packageName)
        }
        sendBroadcast(intent)
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)
        Log.d(TAG, "From: ${remoteMessage.from}")

        // 1. Extract notification and data payload
        val title = remoteMessage.notification?.title ?: remoteMessage.data["title"] ?: "FCM Data Message"
        val body = remoteMessage.notification?.body ?: remoteMessage.data["body"] ?: "Received payload without visual text"
        
        // Format the full data payload map as string
        val dataStr = if (remoteMessage.data.isNotEmpty()) {
            remoteMessage.data.entries.joinToString(separator = ", ") { "${it.key}=${it.value}" }
        } else {
            "No extra data payload"
        }

        Log.d(TAG, "Message Title: $title")
        Log.d(TAG, "Message Body: $body")
        Log.d(TAG, "Message Data: $dataStr")

        // 2. Save to Room database asynchronously
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val entity = FcmNotificationEntity(
                    title = title,
                    body = body,
                    dataPayload = dataStr,
                    timestamp = System.currentTimeMillis(),
                    isSimulated = false
                )
                FcmApplication.repository.insert(entity)
                Log.d(TAG, "Saved FCM notification to Room database successfully.")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to save FCM message to DB", e)
            }
        }

        // 3. Show System Notification
        showNotification(title, body, dataStr)
        
        // 4. Send Local Broadcast to update foreground UI immediately
        val intent = Intent("com.example.fcm.MESSAGE_RECEIVED").apply {
            putExtra("title", title)
            putExtra("body", body)
            putExtra("data", dataStr)
            setPackage(packageName)
        }
        sendBroadcast(intent)
    }

    private fun showNotification(title: String, body: String, dataStr: String) {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("noti_title", title)
            putExtra("noti_body", body)
            putExtra("noti_data", dataStr)
        }
        
        val pendingIntentFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_ONE_SHOT
        }

        val pendingIntent = PendingIntent.getActivity(
            this, 
            System.currentTimeMillis().toInt(), 
            intent, 
            pendingIntentFlags
        )

        val builder = NotificationCompat.Builder(this, FcmApplication.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info) // Fallback standard system drawable icon
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$body\n\nPayload: $dataStr"))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)

        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(System.currentTimeMillis().toInt(), builder.build())
    }
}
