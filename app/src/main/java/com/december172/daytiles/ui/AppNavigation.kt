package com.december172.daytiles.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.DialogProperties
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.dialog
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.december172.daytiles.DayTilesApplication
import com.december172.daytiles.ui.calendar.CalendarRoute
import com.december172.daytiles.ui.day.DayEditorPopup
import com.december172.daytiles.ui.day.JournalQuickEntryPopup
import com.december172.daytiles.ui.day.TaskEditorRoute
import com.december172.daytiles.ui.day.TaskQuickEntryPopup
import com.december172.daytiles.ui.planner.BudgetScreen
import com.december172.daytiles.ui.planner.FullScheduleScreen
import com.december172.daytiles.ui.planner.MoreScreen
import com.december172.daytiles.ui.planner.PlannerArea
import com.december172.daytiles.ui.planner.RecycleBinScreen
import com.december172.daytiles.ui.planner.WidgetsScreen
import java.time.LocalDate

private const val CALENDAR_ROUTE = "calendar"
private const val JOURNAL_POPUP_ROUTE = "journal/{date}"
private const val TASK_EDITOR_ROUTE = "task/{date}?taskId={taskId}"

@Composable
fun AppNavigation(initialDate: LocalDate? = null, openJournal: Boolean = false) {
    val context = LocalContext.current
    val settings = (context.applicationContext as DayTilesApplication).settings
    val initialStartRoute = remember {
        if (initialDate != null) CALENDAR_ROUTE else settings.startTab.value.route
    }
    val navController = rememberNavController()
    val navigatePrimary: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.startDestinationId) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    val openRoute: (String) -> Unit = { route ->
        navController.navigate(route) { launchSingleTop = true }
    }

    NavHost(navController = navController, startDestination = initialStartRoute) {
        composable("full-schedule") {
            FullScheduleScreen(
                onBack = navController::navigateUp,
                onEdit = { task -> navController.navigate("task/${task.date}?taskId=${task.id}") },
                onAdd = { date -> navController.navigate("new-task/$date") },
            )
        }
        composable("recycle-bin") { RecycleBinScreen(onBack = navController::navigateUp) }
        composable("finance") { BudgetScreen(onBack = navController::navigateUp) }
        composable(CALENDAR_ROUTE) {
            CalendarRoute(
                onOpenDay = { date -> navController.navigate("day/$date") },
                onCreateTask = { date -> navController.navigate("new-task/$date") },
                onEditTask = { task -> navController.navigate("task/${task.date}?taskId=${task.id}") },
                onOpenJournal = { date -> navController.navigate("journal/$date") },
                initialDate = initialDate,
                openJournalInitially = openJournal,
                onNavigatePrimary = navigatePrimary,
            )
        }
        composable("tasks") {
            CalendarRoute(
                onOpenDay = { date -> navController.navigate("day/$date") },
                onCreateTask = { date -> navController.navigate("new-task/$date") },
                onEditTask = { task -> navController.navigate("task/${task.date}?taskId=${task.id}") },
                onOpenJournal = { date -> navController.navigate("journal/$date") },
                openTasksInitially = true,
                onNavigatePrimary = navigatePrimary,
            )
        }
        composable(
            route = "day/{date}",
            arguments = listOf(navArgument("date") { type = NavType.StringType }),
        ) { entry ->
            val date = LocalDate.parse(requireNotNull(entry.arguments?.getString("date")))
            DayEditorPopup(
                date = date,
                onDismiss = navController::navigateUp,
                onCreateTask = { d -> navController.navigate("new-task/$d") },
                onEditTask = { task -> navController.navigate("task/${task.date}?taskId=${task.id}") },
            )
        }
        dialog(
            route = "new-task/{date}",
            arguments = listOf(navArgument("date") { type = NavType.StringType }),
            dialogProperties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) { entry ->
            val date = LocalDate.parse(requireNotNull(entry.arguments?.getString("date")))
            TaskQuickEntryPopup(date = date, onDismiss = navController::navigateUp)
        }
        composable(
            route = TASK_EDITOR_ROUTE,
            arguments = listOf(
                navArgument("date") { type = NavType.StringType },
                // Navigation's LongType cannot represent null; use a sentinel for task creation.
                navArgument("taskId") { type = NavType.LongType; defaultValue = -1L },
            ),
        ) { entry ->
            val date = LocalDate.parse(requireNotNull(entry.arguments?.getString("date")))
            val taskId = entry.arguments?.getLong("taskId", -1L)?.takeIf { it > 0L }
            TaskEditorRoute(date = date, taskId = taskId, onBack = navController::navigateUp)
        }
        dialog(
            route = JOURNAL_POPUP_ROUTE,
            arguments = listOf(navArgument("date") { type = NavType.StringType }),
            dialogProperties = DialogProperties(usePlatformDefaultWidth = false),
        ) { entry ->
            val date = LocalDate.parse(requireNotNull(entry.arguments?.getString("date")))
            JournalQuickEntryPopup(date = date, onDismiss = navController::navigateUp)
        }
        listOf("goals", "quadrants", "week", "courses", "course_scheduler", "settings", "help", "tags", "focus").forEach { route ->
            composable(route) {
                PlannerArea(
                    route = route,
                    onNavigatePrimary = navigatePrimary,
                    onOpenDay = { date -> navController.navigate("day/$date") },
                    onEditTask = { task -> navController.navigate("task/${task.date}?taskId=${task.id}") },
                    onOpenRoute = openRoute,
                    onBack = navController::navigateUp,
                )
            }
        }
        composable("widgets") {
            WidgetsScreen(onBack = navController::navigateUp)
        }
        composable("more") {
            MoreScreen(onNavigatePrimary = navigatePrimary, onOpen = openRoute)
        }
    }
}
