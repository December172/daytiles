package com.december172.daytiles.data

import android.content.Context
import androidx.core.content.edit
import com.december172.daytiles.domain.model.Money
import java.time.DayOfWeek
import java.time.temporal.WeekFields
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** `null` follows the device locale; otherwise the chosen first day of the week. */
enum class WeekStart(val day: DayOfWeek?) { SYSTEM(null), SUNDAY(DayOfWeek.SUNDAY), MONDAY(DayOfWeek.MONDAY) }

enum class StartTab(val route: String) { CALENDAR("calendar"), TASKS("tasks") }

/** Display preferences are independent of journals, tasks, stickers, and the Room schema. */
class PlannerSettings(context: Context) {
    private val preferences = context.getSharedPreferences("planner_settings", Context.MODE_PRIVATE)
    private val displayCurrency = MutableStateFlow(
        preferences.getString("ledger_currency", null)?.takeIf { it in Money.currencies } ?: "CNY",
    )
    val budgetDisplayCurrency = displayCurrency.asStateFlow()

    var budgetCurrency: String
        get() = displayCurrency.value
        set(value) {
            require(value in Money.currencies)
            preferences.edit { putString("ledger_currency", value) }
            displayCurrency.value = value
        }

    private val lunarDates = MutableStateFlow(preferences.getBoolean("show_lunar_dates", true))
    val showLunarDates = lunarDates.asStateFlow()

    fun setShowLunarDates(show: Boolean) {
        preferences.edit { putBoolean("show_lunar_dates", show) }
        lunarDates.value = show
    }

    private val theme = MutableStateFlow(enumPreference("theme_mode", ThemeMode.SYSTEM))
    val themeMode = theme.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        preferences.edit { putString("theme_mode", mode.name) }
        theme.value = mode
    }

    private val dynamic = MutableStateFlow(preferences.getBoolean("dynamic_color", false))
    val dynamicColor = dynamic.asStateFlow()

    fun setDynamicColor(enabled: Boolean) {
        preferences.edit { putBoolean("dynamic_color", enabled) }
        dynamic.value = enabled
    }

    private val weekStartPreference = MutableStateFlow(enumPreference("week_start", WeekStart.SYSTEM))
    val weekStart = weekStartPreference.asStateFlow()

    fun setWeekStart(start: WeekStart) {
        preferences.edit { putString("week_start", start.name) }
        weekStartPreference.value = start
    }

    private val startTabPreference = MutableStateFlow(enumPreference("start_tab", StartTab.CALENDAR))
    val startTab = startTabPreference.asStateFlow()

    fun setStartTab(tab: StartTab) {
        preferences.edit { putString("start_tab", tab.name) }
        startTabPreference.value = tab
    }

    private inline fun <reified T : Enum<T>> enumPreference(key: String, default: T): T =
        preferences.getString(key, null)?.let { name -> enumValues<T>().firstOrNull { it.name == name } } ?: default
}

/** Resolves the configured first day of the week for [locale]. */
fun WeekStart.resolve(locale: Locale): DayOfWeek = day ?: WeekFields.of(locale).firstDayOfWeek
