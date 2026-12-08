
package com.example.e_hub

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.e_hub.departments.DepartmentsActivity
import kotlinx.coroutines.launch
import androidx.appcompat.app.AlertDialog
import java.io.File
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.google.firebase.messaging.FirebaseMessaging


class MainActivity : AppCompatActivity() {

    private var pendingApkFile: File? = null

    private val installPermissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) {
            if (packageManager.canRequestPackageInstalls()) {
                pendingApkFile?.let { apkFile ->
                    ApkDownloader.installApk(this, apkFile)
                    pendingApkFile = null
                }
            } else {
                Toast.makeText(
                    this,
                    "Δεν δόθηκε άδεια εγκατάστασης.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

    // ----- NOTIFICATION PERMISSION POP-UP (ANDROID 13+) -----
    private val notificationPermissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            if (!granted) {
                Toast.makeText(
                    this,
                    "Δεν θα λαμβάνεις ειδοποιήσεις για νέα αιτήματα.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

    // ----- PREPARE NOTIFICATIONS: CHANNEL, PERMISSION AND DEVICE TOKEN -----
    private fun setupNotifications() {
        EhubMessagingService.createChannel(this)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        // THE MAIN SCREEN HAS NO DEPARTMENT OPEN, SO CLEAR THE SAVED ONE.
        getSharedPreferences("ehub", MODE_PRIVATE)
            .edit()
            .remove("department")
            .apply()

        FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
            if (!task.isSuccessful) return@addOnCompleteListener

            val token = task.result
            Log.d("EHUB_TOKEN", token) // TEMPORARY: FOR TESTING, REMOVE LATER

            lifecycleScope.launch {
                try {
                    SupabaseClient.saveDeviceToken(token, null)
                } catch (e: Exception) {
                    // IGNORED: IT IS SAVED AGAIN THE NEXT TIME THE APP OPENS
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        setupNotifications()

        // ----- CHECK THE SERVER FOR A NEWER APP VERSION -----
        lifecycleScope.launch {
            try {
                val latestVersion = SupabaseClient.getLatestApkVersion()

                // --- COMPARE THE VERSION CODE FROM SUPABASE WITH THE INSTALLED APP VERSION.---
                val installedVersion = androidx.core.content.pm.PackageInfoCompat
                    .getLongVersionCode(packageManager.getPackageInfo(packageName, 0))

                if (latestVersion.version_code > installedVersion) {

                    // PROMPT THE USER WHEN A NEWER VERSION IS AVAILABLE.
                    AlertDialog.Builder(this@MainActivity)
                        .setTitle("Nέα έκδοση διαθέσιμη")
                        .setMessage(
                            "Υπάρχει διαθέσιμη έκδοση ${latestVersion.version_name} του E-HUB.\n"
                                    + "${latestVersion.release_notes ?: "Βελτιώσεις και διορθώσεις σφαλμάτων"}"
                        )
                        .setPositiveButton("Ενημέρωση") { _, _ ->
                            lifecycleScope.launch {
                                try {
                                    val apkUrl = SupabaseClient.getApkDownloadUrl()


                                    // DOWNLOAD THE APK FROM SUPABASE TO THE PHONE.
                                    pendingApkFile = ApkDownloader.downloadApk(
                                        this@MainActivity,
                                        apkUrl
                                    )

                                    // INFORM THE USER THAT THE DOWNLOAD IS COMPLETE.
                                    Toast.makeText(
                                        this@MainActivity,
                                        "Η λήψη της ενημέρωσης ολοκληρώθηκε!",
                                        Toast.LENGTH_LONG
                                    ).show()

                                    // ----- CHECK INSTALLATION PERMISSION AND CONTINUE THE UPDATE -----

                                    // CHECK IF E-HUB IS ALLOWED TO INSTALL APK FILES.
                                    if (packageManager.canRequestPackageInstalls()) {

                                        // PERMISSION ALREADY EXISTS, SO OPEN ANDROID'S INSTALLER.
                                        pendingApkFile?.let { apkFile ->
                                            ApkDownloader.installApk(this@MainActivity, apkFile)
                                            pendingApkFile = null
                                        }

                                    } else {

                                        // PERMISSION IS MISSING, SO PREPARE TO OPEN ANDROID SETTINGS.
                                        val settingsIntent = Intent(
                                            android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES
                                        )

                                        // OPEN THE SETTINGS PAGE FOR E-HUB SPECIFICALLY.
                                        settingsIntent.data =
                                            android.net.Uri.parse("package:$packageName")

                                        // OPEN SETTINGS THROUGH OUR LAUNCHER.
                                        // THIS ALLOWS E-HUB TO CONTINUE WHEN THE EMPLOYEE RETURNS.
                                        installPermissionLauncher.launch(settingsIntent)
                                    }

                                } catch (e: Exception) {
                                    Toast.makeText(
                                        this@MainActivity,
                                        "Αποτυχία λήψης: ${e.message}",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                        }
                        .setNegativeButton("Αργότερα", null)
                        .show()

                } else {

                    // --- INFORM THE USER WHEN THE INSTALLED VERSION IS CURRENT.---
                    Toast.makeText(
                        this@MainActivity,
                        "To E-HUB ειναι στη τελευταία version",
                        Toast.LENGTH_LONG
                    ).show()
                }

                Toast.makeText(
                    this@MainActivity,
                    "Latest version: ${latestVersion.version_name}",
                    Toast.LENGTH_LONG
                ).show()

            } catch (e: Exception) {
                Toast.makeText(
                    this@MainActivity,
                    "Version check failed: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }


        // ----- OPEN THE EMPLOYEE REGISTRATION SCREEN -----
        val registerText = findViewById<TextView>(R.id.registerText)
        registerText.setOnClickListener {
            val intent = Intent(this, RegisterActivity::class.java)
            startActivity(intent)
        }

        // ----- OPEN THE DEPARTMENT MENU FROM THE TEST BUTTON -----
        val testModeButton = findViewById<Button>(R.id.testModeButton)

        testModeButton.setOnClickListener {
            val intent = Intent(this, DepartmentsActivity::class.java)
            startActivity(intent)
        }
    }
}
