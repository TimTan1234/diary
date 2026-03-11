package com.example.diary.navigation

sealed class Screen(val route: String) {
    object Home : Screen("home")
    object Editor : Screen("editor/{entryId}") {
        fun createRoute(entryId: String) = "editor/$entryId"
    }
    object Calendar : Screen("calendar")
    object Media : Screen("media")
    object Stats : Screen("stats")
    object Search : Screen("search")
    object Profile : Screen("profile")
    object Settings : Screen("settings")
    object Security : Screen("security")
    object CategoryManager : Screen("categories")
}
