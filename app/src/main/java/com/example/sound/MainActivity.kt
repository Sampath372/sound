package com.example.sound

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {

    // ── Permission launchers ─────────────────────────────────────────────────

    private val overlayPermLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (Settings.canDrawOverlays(this)) {
            launchService()
        } else {
            Toast.makeText(this, "⚠️ Overlay permission is required", Toast.LENGTH_LONG).show()
        }
    }

    private val runtimePermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        val audioOk = granted[android.Manifest.permission.RECORD_AUDIO] ?: false
        val notifOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
            granted[android.Manifest.permission.POST_NOTIFICATIONS] ?: false
        else true

        when {
            !audioOk -> Toast.makeText(this, "⚠️ Microphone permission needed for Mic Inject mode", Toast.LENGTH_LONG).show()
            !notifOk -> Toast.makeText(this, "⚠️ Notification permission needed to keep soundboard alive", Toast.LENGTH_LONG).show()
        }

        // Even if mic/notification denied, we can still show the floating panel
        // (mic inject just won't work). Always proceed.
        checkOverlayPermission()
    }

    // ── Activity lifecycle ───────────────────────────────────────────────────

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            // Dark background
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xFF0F0F1A), Color(0xFF1A1A2E))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                MainScreen()
            }
        }
    }

    // ── UI ───────────────────────────────────────────────────────────────────

    @Composable
    fun MainScreen() {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(32.dp)
        ) {

            Text(text = "🔊", fontSize = 64.sp)

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Floating Soundboard",
                color = Color.White,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Play sounds over your mic so teammates\nhear them in calls and games",
                color = Color(0xFF9E9EBE),
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                lineHeight = 20.sp
            )

            Spacer(modifier = Modifier.height(36.dp))

            // Info cards
            InfoCard(
                emoji = "🪟",
                title = "Floating Panel",
                desc = "Stays on top of any game or app. Drag it anywhere."
            )
            Spacer(modifier = Modifier.height(10.dp))
            InfoCard(
                emoji = "🎙️",
                title = "Mic Inject Mode",
                desc = "Enable in the panel to let teammates hear your sounds."
            )

            Spacer(modifier = Modifier.height(36.dp))

            // Launch button
            Button(
                onClick = { startAppFlow() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF7C4DFF)
                )
            ) {
                Text(
                    text = "Launch Floating Soundboard",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "You may be asked to grant permissions",
                color = Color(0xFF6E6E8E),
                fontSize = 11.sp
            )
        }
    }

    @Composable
    fun InfoCard(emoji: String, title: String, desc: String) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF2A2A45))
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = emoji, fontSize = 28.sp)
            Spacer(modifier = Modifier.width(14.dp))
            Column {
                Text(text = title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text(text = desc, color = Color(0xFF9E9EBE), fontSize = 11.sp, lineHeight = 15.sp)
            }
        }
    }

    // ── Permission flow ──────────────────────────────────────────────────────

    private fun startAppFlow() {
        val perms = mutableListOf(android.Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(android.Manifest.permission.POST_NOTIFICATIONS)
        }
        runtimePermLauncher.launch(perms.toTypedArray())
    }

    private fun checkOverlayPermission() {
        if (!Settings.canDrawOverlays(this)) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            overlayPermLauncher.launch(intent)
        } else {
            launchService()
        }
    }

    private fun launchService() {
        val intent = Intent(this, FloatingSoundService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
        // Move app to background instead of fully closing,
        // so the user can come back to stop the service later
        moveTaskToBack(true)
    }
}
