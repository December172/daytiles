package com.december172.daytiles

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.december172.daytiles.ui.AppNavigation
import com.december172.daytiles.ui.theme.DayTilesTheme
import com.december172.daytiles.ui.theme.resolveDarkTheme
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val openDate = intent.getStringExtra(EXTRA_OPEN_DATE)
        val openJournal = intent.getBooleanExtra(EXTRA_OPEN_JOURNAL, false)
        val settings = (application as DayTilesApplication).settings
        setContent {
            val themeMode by settings.themeMode.collectAsStateWithLifecycle()
            val dynamicColor by settings.dynamicColor.collectAsStateWithLifecycle()
            val dark = resolveDarkTheme(themeMode)
            DisposableEffect(dark) {
                // Keep system bar icons readable when the in-app theme differs from the system theme.
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }
            DayTilesTheme(darkTheme = dark, dynamicColor = dynamicColor) {
                AppNavigation(initialDate = openDate?.let(LocalDate::parse), openJournal = openJournal)
            }
        }
    }

    companion object {
        const val EXTRA_OPEN_DATE = "com.december172.daytiles.OPEN_DATE"
        const val EXTRA_OPEN_JOURNAL = "com.december172.daytiles.OPEN_JOURNAL"
    }
}
