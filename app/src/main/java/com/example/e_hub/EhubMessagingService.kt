package com.example.e_hub

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch


//RUNS IN THE BACKROUND WITHOUT A SCREEN
class EhubMessagingService : FirebaseMessagingService(){
    companion object{
        const val CHANNEL_ID ="new_requests"
        //CREATES THE NOTIFICATION CHANNEL (SAFE TO CALL MANY TIMES)
        fun createChannel(context: Context){
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Νέα αιτήματα",// THE EMPLOYEE SEES IT IN THE SETTINGS
                    NotificationManager.IMPORTANCE_HIGH
                )
                context.getSystemService(NotificationManager::class.java)
                    .createNotificationChannel(channel)
            }
        }
    }
    //FIREBASE GAVE THIS PHONE A NEW TOKEN
    override fun onNewToken(token:String){
        val department = getSharedPreferences("ehub",MODE_PRIVATE)
            .getString("department",null)

        CoroutineScope(Dispatchers.IO).launch {
            try{
                SupabaseClient.saveDeviceToken(token,department)
            }catch (e: Exception){
                //IGNORED: THE APP SAVES THE TOKEN AGAIN THE NEXT TIME IT OPENS
            }
        }
    }
    // A NOTIFICATION ARRIVED FROM THE SERVICE
    @SuppressLint("MissingPermission")
    override fun onMessageReceived(message: RemoteMessage){
        val title=message.data["title"]?: return
        val body = message.data["body"]?:""
        if (!NotificationManagerCompat.from(this).areNotificationsEnabled())return

        createChannel(this)

        val openApp= PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this,CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)//TEMPORARY ICON
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openApp)
            .build()

        NotificationManagerCompat.from(this)
            .notify(System.currentTimeMillis().toInt(),notification)
    }
}