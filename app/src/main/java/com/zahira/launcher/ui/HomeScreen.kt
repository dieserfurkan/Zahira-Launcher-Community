package com.zahira.launcher.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import com.zahira.launcher.WeatherState
import com.zahira.launcher.data.AppEntry
import com.zahira.launcher.data.LauncherSettings
import com.zahira.launcher.data.SystemStats

data class QuickAction(
    val id: String,
    val title: String,
    val subtitle: String?,
    val icon: ImageVector,
    val highlighted: Boolean = false,
    val onClick: () -> Unit,
)

@Composable
fun HomeScreen(
    settings: LauncherSettings,
    apps: List<AppEntry>?,
    weather: WeatherState,
    stats: SystemStats?,
    quickActions: List<QuickAction>,
    initialFocus: FocusRequester,
    onAppClick: (AppEntry) -> Unit,
    onAppLongClick: (AppEntry) -> Unit,
    onWeatherClick: () -> Unit,
    onAddFavorites: () -> Unit,
    movingPackage: String?,
    onMoveFavorite: (String, Int) -> Unit,
    onMoveDone: () -> Unit,
) {
    CinemaHome(settings, apps, weather, stats, quickActions, initialFocus, onAppClick, onAppLongClick,
        onWeatherClick, onAddFavorites, movingPackage, onMoveFavorite, onMoveDone)
}
