package dev.parsely.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.ContextCompat
import dev.parsely.app.ui.ParselyApp
import dev.parsely.app.ui.ParselyTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ParselyTheme {
                ParselyApp(
                    hasSmsPermission = {
                        ContextCompat.checkSelfPermission(this, Manifest.permission.READ_SMS) ==
                            PackageManager.PERMISSION_GRANTED
                    },
                )
            }
        }
    }
}
