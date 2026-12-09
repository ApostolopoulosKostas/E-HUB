package com.example.e_hub


import android.content.Context
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object DepartmentTracker {

    // THIS PHONE OPENED A DEPARTMENT SCREEN
    fun set(context: Context, department: String) = save(context, department)

    // THIS PHONE LEFT THE DEPARTMENT SCREEN
    fun clear(context: Context) = save(context, null)

    private fun save(context: Context, department: String?) {
        context.applicationContext
            .getSharedPreferences("ehub", Context.MODE_PRIVATE)
            .edit()
            .apply {
                if (department == null) remove("department")
                else putString("department", department)
            }
            .apply()

        FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    SupabaseClient.saveDeviceToken(token, department)
                } catch (e: Exception) {
                    // IGNORED: IT IS SAVED AGAIN THE NEXT TIME A SCREEN OPENS
                }
            }
        }
    }
}