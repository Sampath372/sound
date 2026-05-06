package com.example.sound

import android.app.*
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.*
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.lifecycle.*
import androidx.savedstate.*

class FloatingSoundService : Service(), LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

    private lateinit var windowManager: WindowManager
    private lateinit var floatingView: View
    private lateinit var params: WindowManager.LayoutParams
    private lateinit var soundManager: SoundManager

    // Lifecycle boilerplate required to host Compose in a Service
    private val lifecycleRegistry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = lifecycleRegistry

    private val store = ViewModelStore()
    override val viewModelStore: ViewModelStore get() = store

    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    override val savedStateRegistry: SavedStateRegistry get() = savedStateRegistryController.savedStateRegistry

    // ── Shared state so drag logic can update the window position ───────────
    private var initialX = 0
    private var initialY = 0
    private var initialTouchX = 0f
    private var initialTouchY = 0f

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)

        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        soundManager = SoundManager(this)

        // Load the two test sounds
        soundManager.loadSound("😂 Fahh", R.raw.fahh)
        soundManager.loadSound("🤫 STFU", R.raw.ishowspeedstfu)

        createNotificationChannel()
        startForeground(1, createNotification())

        initFloatingView()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        return START_NOT_STICKY
    }

    private fun initFloatingView() {
        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE,
            // FLAG_NOT_FOCUSABLE lets touches pass through to the app below,
            // while still receiving touch events on our view.
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        params.gravity = Gravity.TOP or Gravity.START
        params.x = 16
        params.y = 200

        val composeView = ComposeView(this).apply {
            setContent {
                FloatingRoot(soundManager = soundManager)
            }
        }

        composeView.setViewTreeLifecycleOwner(this)
        composeView.setViewTreeViewModelStoreOwner(this)
        composeView.setViewTreeSavedStateRegistryOwner(this)

        floatingView = composeView

        // Drag handler — only active when touching the drag handle area.
        // We use the raw touch listener on the root view so it works
        // even when Compose consumes clicks internally.
        floatingView.setOnTouchListener(object : View.OnTouchListener {
            override fun onTouch(v: View, event: MotionEvent): Boolean {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        initialX = params.x
                        initialY = params.y
                        initialTouchX = event.rawX
                        initialTouchY = event.rawY
                        return false   // Don't consume — let Compose handle clicks
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (event.rawX - initialTouchX).toInt()
                        val dy = (event.rawY - initialTouchY).toInt()
                        // Only start dragging after a small threshold so taps still work
                        if (Math.abs(dx) > 8 || Math.abs(dy) > 8) {
                            params.x = initialX + dx
                            params.y = initialY + dy
                            windowManager.updateViewLayout(floatingView, params)
                            return true
                        }
                        return false
                    }
                }
                return false
            }
        })

        windowManager.addView(floatingView, params)
    }

    @Composable
    fun FloatingRoot(soundManager: SoundManager) {
        var isExpanded by remember { mutableStateOf(false) }

        if (isExpanded) {
            SoundBoardPanel(
                soundManager = soundManager,
                onClose = { isExpanded = false }
            )
        } else {
            FloatingBubble(onClick = { isExpanded = true })
        }
    }

    @Composable
    fun FloatingBubble(onClick: () -> Unit) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(
                    brush = androidx.compose.ui.graphics.Brush.radialGradient(
                        colors = listOf(Color(0xFF7C4DFF), Color(0xFF311B92))
                    )
                )
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { onClick() })
                },
            contentAlignment = Alignment.Center
        ) {
            Text(text = "🔊", fontSize = 26.sp)
        }
    }

    @Composable
    fun SoundBoardPanel(soundManager: SoundManager, onClose: () -> Unit) {
        var micMode by remember { mutableStateOf(false) }
        val sounds = soundManager.getSoundNames()

        Surface(
            modifier = Modifier.width(230.dp),
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF1A1A2E),
            tonalElevation = 12.dp,
            shadowElevation = 12.dp
        ) {
            Column(modifier = Modifier.padding(12.dp)) {

                // ── Header row ──────────────────────────────────────────────
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "🎵 Soundboard",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF3D3D5C))
                            .pointerInput(Unit) {
                                detectTapGestures(onTap = { onClose() })
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = "✕", color = Color.White, fontSize = 12.sp)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // ── Mic Overlay toggle ──────────────────────────────────────
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF2A2A45))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "Mic Inject",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Teammates hear sounds",
                            color = Color(0xFF9E9EBE),
                            fontSize = 10.sp
                        )
                    }
                    Switch(
                        checked = micMode,
                        onCheckedChange = {
                            micMode = it
                            soundManager.enableCommunicationMode(it)
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = Color(0xFF7C4DFF),
                            uncheckedTrackColor = Color(0xFF3D3D5C)
                        )
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                HorizontalDivider(color = Color(0xFF3D3D5C))

                Spacer(modifier = Modifier.height(10.dp))

                // ── Sound buttons ───────────────────────────────────────────
                if (sounds.isEmpty()) {
                    Text(
                        text = "No sounds loaded",
                        color = Color(0xFF9E9EBE),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else {
                    sounds.forEach { name ->
                        SoundButton(name = name, onClick = { soundManager.playSound(name) })
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                }
            }
        }
    }

    @Composable
    fun SoundButton(name: String, onClick: () -> Unit) {
        var pressed by remember { mutableStateOf(false) }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(
                    if (pressed) Color(0xFF7C4DFF) else Color(0xFF2A2A45)
                )
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = {
                            pressed = true
                            tryAwaitRelease()
                            pressed = false
                        },
                        onTap = { onClick() }
                    )
                }
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Text(
                text = name,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }

    // ── Notification ─────────────────────────────────────────────────────────

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Floating Soundboard",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps the floating soundboard active"
            }
            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(channel)
        }
    }

    private fun createNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("🔊 Soundboard Active")
            .setContentText("Tap the floating icon to play sounds")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setOngoing(true)
            .build()
    }

    // ── Service lifecycle ────────────────────────────────────────────────────

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        if (::floatingView.isInitialized) {
            windowManager.removeView(floatingView)
        }
        soundManager.release()
        store.clear()
    }

    companion object {
        private const val CHANNEL_ID = "FloatingSoundChannel"
    }
}
