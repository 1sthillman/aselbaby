package com.atel

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.navigation.NavOptions
import androidx.navigation.fragment.NavHostFragment
import com.atel.core.AselSettings
import com.atel.core.PrefsKV
import com.atel.core.Role
import com.atel.service.BabyService
import com.atel.service.ParentService
import com.google.android.material.color.MaterialColors

class MainActivity : AppCompatActivity() {

    private val settings by lazy { AselSettings(PrefsKV(this)) }

    private data class DockTab(
        val destinationId: Int,
        val container: View,
        val pill: View,
        val icon: ImageView,
        val label: TextView
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(
            if (settings.darkModeEnabled) AppCompatDelegate.MODE_NIGHT_YES
            else AppCompatDelegate.MODE_NIGHT_NO
        )

        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }

        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_main_new)

        val navHostFragment = supportFragmentManager
            .findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        val navController = navHostFragment.navController
        val navCard: View = findViewById(R.id.nav_card)

        val tabs = listOf(
            DockTab(
                R.id.navigation_dashboard,
                findViewById(R.id.tab_dashboard),
                findViewById(R.id.pill_dashboard),
                findViewById(R.id.icon_dashboard),
                findViewById(R.id.label_dashboard)
            ),
            DockTab(
                R.id.navigation_stats,
                findViewById(R.id.tab_stats),
                findViewById(R.id.pill_stats),
                findViewById(R.id.icon_stats),
                findViewById(R.id.label_stats)
            ),
            DockTab(
                R.id.navigation_listen,
                findViewById(R.id.tab_listen),
                findViewById(R.id.pill_listen),
                findViewById(R.id.icon_listen),
                findViewById(R.id.label_listen)
            ),
            DockTab(
                R.id.navigation_reminders,
                findViewById(R.id.tab_reminders),
                findViewById(R.id.pill_reminders),
                findViewById(R.id.icon_reminders),
                findViewById(R.id.label_reminders)
            ),
            DockTab(
                R.id.navigation_settings,
                findViewById(R.id.tab_settings),
                findViewById(R.id.pill_settings),
                findViewById(R.id.icon_settings),
                findViewById(R.id.label_settings)
            )
        )

        val navOptions = NavOptions.Builder()
            .setLaunchSingleTop(true)
            .setRestoreState(true)
            .setPopUpTo(R.id.navigation_dashboard, inclusive = false, saveState = true)
            .build()

        tabs.forEach { tab ->
            tab.container.setOnClickListener { view ->
                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                tab.pill.animate()
                    .scaleX(1.12f).scaleY(1.12f).setDuration(90)
                    .withEndAction {
                        tab.pill.animate().scaleX(1f).scaleY(1f)
                            .setDuration(160).setInterpolator(OvershootInterpolator(2f)).start()
                    }.start()
                if (navController.currentDestination?.id != tab.destinationId) {
                    runCatching { navController.navigate(tab.destinationId, null, navOptions) }
                }
            }
        }

        val activeColor = MaterialColors.getColor(
            this,
            androidx.appcompat.R.attr.colorPrimary,
            getColor(R.color.md_theme_light_primary)
        )
        val inactiveColor = MaterialColors.getColor(
            this,
            com.google.android.material.R.attr.colorOnSurfaceVariant,
            getColor(R.color.md_theme_light_onSurfaceVariant)
        )

        navController.addOnDestinationChangedListener { _, destination, _ ->
            navCard.visibility = if (destination.id == R.id.navigation_qr_scanner) {
                View.GONE
            } else {
                View.VISIBLE
            }
            tabs.forEach { tab ->
                val selected = destination.id == tab.destinationId
                tab.pill.setBackgroundResource(if (selected) R.drawable.bg_nav_active_pill else 0)
                val tint = if (selected) activeColor else inactiveColor
                tab.icon.imageTintList = ColorStateList.valueOf(tint)
                tab.label.setTextColor(tint)
                tab.label.setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
            }
        }

        val root = findViewById<View>(R.id.main_root)
        val baseBottomMargin = (12 * resources.displayMetrics.density).toInt()
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            navHostFragment.view?.setPadding(0, sysBars.top, 0, 0)
            navCard.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                bottomMargin = baseBottomMargin + sysBars.bottom
            }
            insets
        }

        if (intent?.getBooleanExtra("open_reminders", false) == true) {
            runCatching { navController.navigate(R.id.navigation_reminders) }
        }
    }

    override fun onResume() {
        super.onResume()
        if (settings.wantRunning && settings.code != null && settings.role != Role.NONE) {
            val svc = Intent(
                this,
                if (settings.role == Role.BABY) BabyService::class.java else ParentService::class.java
            )
            runCatching { startForegroundService(svc) }
        }
    }
}
