package com.atel

import android.Manifest
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.Activity
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.view.*
import android.view.animation.*
import android.widget.*
import androidx.core.view.isVisible
import com.atel.core.*
import com.atel.net.Pairing
import com.atel.service.*
import com.atel.ui.LampView
import com.atel.ui.MascotView.Mood

/**
 * Atel — Modern, Playful, Award-winning Baby Monitor
 * 
 * Design DNA:
 * - Warm, inviting color palette (deep night blue + sunshine yellow)
 * - Smooth, delightful animations (spring physics, bounce, fade)
 * - Tactile button design (3D effect with shadow "lip")
 * - Live mascot character (Atel) with expressive moods
 * - Non-aggressive but effective visual feedback
 * 
 * UX Principles:
 * - Zero learning curve: buttons tell exactly what they do
 * - Immediate visual response to every action
 * - Status always visible and understandable at a glance
 * - Calming aesthetics appropriate for nursery environment
 */
class MainActivity : Activity() {
    private val settings by lazy { AselSettings(PrefsKV(this)) }
    private lateinit var lamp: LampView
    private lateinit var titleView: TextView
    private lateinit var detailView: TextView
    private lateinit var mascotContainer: FrameLayout
    private lateinit var controlsContainer: LinearLayout
    private lateinit var statusCard: LinearLayout
    private var alarmShown = false
    private val ui = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() { refresh(); ui.postDelayed(this, 300) }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    
    private fun shape(color: Long, r: Int = 28) = GradientDrawable().apply { 
        setColor(color.toInt())
        cornerRadius = dp(r).toFloat() 
    }

    /** Modern button with 3D depth effect */
    private fun button(text: String, face: Long, lip: Long, tap: () -> Unit) = Button(this).apply {
        this.text = text
        isAllCaps = false
        textSize = 18f
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setTextColor(0xFF2D2A5A.toInt())
        stateListAnimator = null
        background = LayerDrawable(arrayOf(shape(lip), shape(face))).apply { 
            setLayerInset(1, 0, 0, 0, dp(5)) 
        }
        setPadding(dp(24), dp(18), dp(24), dp(23))
        elevation = dp(4).toFloat()
        
        // Touch feedback animation
        setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    animate().scaleX(0.96f).scaleY(0.96f).setDuration(100).start()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    animate().scaleX(1f).scaleY(1f).setDuration(150)
                        .setInterpolator(OvershootInterpolator()).start()
                }
            }
            false
        }
        
        setOnClickListener { 
            // Haptic feedback
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            tap() 
        }
    }

    private fun label(size: Float, color: Long, bold: Boolean = false) = TextView(this).apply {
        textSize = size
        setTextColor(color.toInt())
        gravity = Gravity.CENTER
        if (bold) typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        
        // Modern window insets - API 30+
        window.setDecorFitsSystemWindows(false)
        
        setupViews()
        build()
        
        // Entrance animation
        window.decorView.alpha = 0f
        window.decorView.animate()
            .alpha(1f)
            .setDuration(400)
            .setInterpolator(DecelerateInterpolator())
            .start()
    }
    
    private fun setupViews() {
        // Main container
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            setBackgroundColor(0xFF2D2A5A.toInt())
            setPadding(dp(24), dp(32), dp(24), dp(32))
        }
        
        // Mascot and lamp container
        mascotContainer = FrameLayout(this).apply {
            background = shape(0x10FFE680, 999)
            elevation = dp(8).toFloat()
        }
        
        lamp = LampView(this)
        mascotContainer.addView(lamp)
        
        // Status card
        statusCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(24))
            background = shape(0x30FFFFFF, 24)
            elevation = dp(2).toFloat()
        }
        
        titleView = label(28f, 0xFFFFF8EA, true)
        detailView = label(16f, 0xFFC9C4F0)
        
        statusCard.addView(titleView, LinearLayout.LayoutParams(-1, -2).apply {
            bottomMargin = dp(8)
        })
        statusCard.addView(detailView)
        
        // Controls container
        controlsContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        
        // Assemble layout
        root.addView(mascotContainer, LinearLayout.LayoutParams(-1, 0, 1f).apply {
            bottomMargin = dp(24)
        })
        root.addView(statusCard, LinearLayout.LayoutParams(-1, -2).apply {
            bottomMargin = dp(20)
        })
        root.addView(controlsContainer)
        
        setContentView(root)
    }

    private fun add(v: View) = controlsContainer.addView(v, LinearLayout.LayoutParams(-1, -2).apply { 
        topMargin = dp(12)
    })
    
    private fun primary(t: String, tap: () -> Unit) = add(button(t, 0xFFFFC93C, 0xFFF0A500, tap).apply {
        // Entrance animation
        alpha = 0f
        translationY = dp(20).toFloat()
        animate().alpha(1f).translationY(0f).setDuration(300)
            .setInterpolator(DecelerateInterpolator()).start()
    })
    
    private fun soft(t: String, tap: () -> Unit) = add(button(t, 0xFFC9C4F0, 0xFF8F89C9, tap).apply {
        alpha = 0f
        translationY = dp(20).toFloat()
        animate().alpha(1f).translationY(0f).setDuration(300)
            .setInterpolator(DecelerateInterpolator()).start()
    })
    
    private fun service() = Intent(this, if (settings.role == Role.BABY) BabyService::class.java else ParentService::class.java)

    private fun build() {
        // Fade out old controls
        for (i in 0 until controlsContainer.childCount) {
            controlsContainer.getChildAt(i)?.animate()
                ?.alpha(0f)
                ?.setDuration(150)
                ?.withEndAction { controlsContainer.removeAllViews(); buildContent() }
                ?.start()
            return
        }
        buildContent()
    }
    
    private fun buildContent() {
        val role = settings.role
        when {
            role == Role.NONE -> {
                titleView.text = "Merhaba, ben Asel 🌟"
                detailView.text = "Bu telefon nerede duracak?"
                
                primary("Bu telefon bebeğin yanında 👶") {
                    settings.role = Role.BABY
                    settings.code = Pairing.generate()
                    build()
                }
                soft("Bu telefon bende kalacak 🧑‍🍼") {
                    settings.role = Role.PARENT
                    settings.code = null
                    build()
                }
            }
            
            role == Role.PARENT && settings.code == null -> {
                titleView.text = "Telefonları eşleştir"
                detailView.text = "İki telefon aynı Wi-Fi/Hotspot ağında olmalı"
                
                val input = EditText(this).apply {
                    hint = "Bebek telefonundaki kod"
                    gravity = Gravity.CENTER
                    textSize = 22f
                    isSingleLine = true
                    setTextColor(0xFFFFFFFF.toInt())
                    setHintTextColor(0xFF8F89C9.toInt())
                    background = shape(0xFF3D3A6A, 20)
                    typeface = Typeface.MONOSPACE
                    setPadding(dp(20), dp(16), dp(20), dp(16))
                    alpha = 0f
                    translationY = dp(20).toFloat()
                    animate().alpha(1f).translationY(0f).setDuration(300)
                        .setInterpolator(DecelerateInterpolator()).start()
                }
                add(input)
                
                primary("Eşleştir") {
                    val code = Pairing.normalize(input.text.toString())
                    if (code == null) {
                        input.error = "Kod 12 karakter olmalı"
                        // Shake animation
                        val shake = ObjectAnimator.ofFloat(input, "translationX", 0f, 25f, -25f, 25f, -25f, 15f, -15f, 6f, -6f, 0f)
                        shake.duration = 500
                        shake.start()
                    } else {
                        settings.code = code
                        build()
                    }
                }
                
                soft("Geri") {
                    settings.role = Role.NONE
                    build()
                }
            }
            
            else -> {
                // Show pairing code for baby phone
                if (role == Role.BABY) {
                    val codeDisplay = TextView(this).apply {
                        text = Pairing.format(settings.code!!)
                        setTextIsSelectable(true)
                        textSize = 26f
                        setTextColor(0xFFFFE680.toInt())
                        gravity = Gravity.CENTER
                        typeface = Typeface.MONOSPACE
                        setPadding(dp(24), dp(20), dp(24), dp(20))
                        background = LayerDrawable(arrayOf(
                            shape(0xFF3D3A6A, 24),
                            shape(0x40FFC93C, 24)
                        )).apply { 
                            setLayerInset(1, dp(2), dp(2), dp(2), dp(2))
                        }
                        elevation = dp(4).toFloat()
                        alpha = 0f
                        scaleX = 0.8f
                        scaleY = 0.8f
                        animate()
                            .alpha(1f)
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(400)
                            .setInterpolator(OvershootInterpolator())
                            .start()
                    }
                    add(codeDisplay)
                }
                
                // Alarm controls
                if (Hub.alarm && role == Role.PARENT) {
                    primary("Sustur") {
                        startService(service().setAction("mute"))
                    }
                    soft("Evet, ağlıyor") {
                        startService(service().setAction("yes"))
                    }
                    soft("Yanlış alarm") {
                        startService(service().setAction("no"))
                    }
                }
                
                // Start/Stop controls
                if (settings.wantRunning) {
                    soft("Durdur") {
                        settings.wantRunning = false
                        stopService(service())
                        Hub.set(Mood.SLEEP, "Asel uyuyor")
                        Hub.level = 0f
                        build()
                    }
                } else {
                    primary("Başlat") { start() }
                    soft("Rolü sıfırla") {
                        settings.role = Role.NONE
                        build()
                    }
                }
            }
        }
    }

    private fun start() {
        val wanted = mutableListOf<String>()
        if (settings.role == Role.BABY) wanted += Manifest.permission.RECORD_AUDIO
        if (Build.VERSION.SDK_INT >= 33) wanted += Manifest.permission.POST_NOTIFICATIONS
        if (Build.VERSION.SDK_INT >= 29) wanted += Manifest.permission.ACCESS_FINE_LOCATION
        
        val missing = wanted.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) {
            requestPermissions(missing.toTypedArray(), 1)
            return
        }
        
        val pkg = Uri.parse("package:$packageName")
        if (settings.role == Role.PARENT && Build.VERSION.SDK_INT >= 34 &&
            !getSystemService(NotificationManager::class.java).canUseFullScreenIntent()) {
            Toast.makeText(this, "Tam ekran alarma izin verin, sonra Başlat'a dokunun", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkg))
            return
        }
        
        settings.wantRunning = true
        startForegroundService(service())
        
        if (!getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName))
            startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg))
        
        build()
    }

    override fun onRequestPermissionsResult(code: Int, p: Array<String>, r: IntArray) {
        if (r.isNotEmpty() && r.all { it == PackageManager.PERMISSION_GRANTED }) start()
        else Toast.makeText(this, "Asel'in çalışması için izinleri Ayarlar'dan açın", Toast.LENGTH_LONG).show()
    }

    private fun refresh() {
        lamp.mascot.mood = Hub.mood
        lamp.level = Hub.level
        
        val none = settings.role == Role.NONE
        titleView.text = if (none) "Merhaba, ben Asel 🌟" else Hub.head
        detailView.text = if (none) "Bu telefon nerede duracak?" else Hub.sub
        
        // Status card color based on mood
        val cardColor = when (Hub.mood) {
            Mood.ALERT -> 0x30FF4D6DL
            Mood.HAPPY, Mood.CALM -> 0x30FFFFFFL
            Mood.LOST -> 0x30FFB800L
            Mood.SLEEP -> 0x20FFFFFFL
        }
        statusCard.background = shape(cardColor, 24)
        
        setShowWhenLocked(Hub.alarm)
        setTurnScreenOn(Hub.alarm)
        
        if (alarmShown != Hub.alarm) {
            alarmShown = Hub.alarm
            build()
            
            // Pulse animation on alarm
            if (Hub.alarm) {
                val pulse = ObjectAnimator.ofFloat(statusCard, "scaleX", 1f, 1.05f, 1f)
                pulse.duration = 500
                pulse.repeatCount = ValueAnimator.INFINITE
                pulse.repeatMode = ValueAnimator.REVERSE
                pulse.start()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (settings.wantRunning && settings.code != null) {
            startForegroundService(service())
        }
        tick.run()
    }

    override fun onPause() {
        ui.removeCallbacks(tick)
        super.onPause()
    }
}
