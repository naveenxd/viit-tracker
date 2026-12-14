package com.vignan.tracker

import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.vignan.tracker.analytics.AnalyticsPinger
import com.vignan.tracker.update.UpdateOverlay
import com.vignan.tracker.update.WhatsNewOverlay

class MainActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        // Set before super.onCreate() so any code path that touches the credential
        // store during activity init already sees a valid context.
        AppContextProvider.context = applicationContext
        AppContextProvider.activity = this
        setHostActivity(this)
        CrashReporter.install(applicationContext)
        PeriodicWorker.enqueue(applicationContext)
        MorningDigestWorker.enqueue(applicationContext)

        // Synchronous, before the first frame: the saved theme and the device's
        // dark-mode flag decide what the very first composition paints, and the
        // encrypted store is too slow to answer in time.
        val nightMask = resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK
        AppSettings.primeSystemDark(
            nightMask == android.content.res.Configuration.UI_MODE_NIGHT_YES
        )
        AppSettings.primeThemeMode()

        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Otherwise 3-button navigation gets a tinted scrim behind the bar.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false

        // Display-only channel label for Settings. Update behavior is chosen
        // at compile time by the github/play flavor, not by this string.
        AppDistribution.label = when (BuildConfig.DISTRIBUTION) {
            "play" -> "Play Store"
            else -> "APK"
        }

        // Fire-and-forget; debug builds and builds without a key are no-ops.
        AnalyticsPinger.pingIfDue(applicationContext)

        // Keep the widget on the same snapshot as the app: render the cache now
        // and observe later app fetches. No-op when no widget is placed.
        WidgetUpdater.updateAll(applicationContext)

        setContent {
            TrackerTheme {
                // "What's new" sits above the updater so the post-update sheet
                // owns the screen on the first launch after an update.
                WhatsNewOverlay {
                    // Flavor-specific updater: GitHub APK uses the in-app manifest
                    // flow; Play Store uses Google Play's update flow.
                    UpdateOverlay { App() }
                }
            }
        }
    }

    /**
     * Notifications are requested later, when the dashboard has data or the
     * user turns an alert on — never as a cold-start permission prompt.
     */
    override fun onDestroy() {
        // A static Activity must not outlive its window (rotation destroys one
        // instance while the process keeps running).
        if (AppContextProvider.activity === this) {
            setHostActivity(null)
        }
        super.onDestroy()
    }
}

@Preview
@Composable
fun AppAndroidPreview() {
    App()
}
