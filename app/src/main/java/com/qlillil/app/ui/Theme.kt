package com.qlillil.app.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

val BiliPink = Color(0xFFFB7299)
val BiliPinkSoft = Color(0xFFFFE8EF)
val BiliBlue = Color(0xFF00AEEC)
val TextMain = Color(0xFF18191C)
val TextSub = Color(0xFF61666D)
val TextHint = Color(0xFF9499A0)
val BgGray = Color(0xFFF6F7F8)
val DividerGray = Color(0xFFE3E5E7)

private val LightColors = lightColorScheme(
    primary = BiliPink,
    onPrimary = Color.White,
    primaryContainer = BiliPinkSoft,
    onPrimaryContainer = Color(0xFF8A2248),
    secondary = BiliBlue,
    onSecondary = Color.White,
    background = BgGray,
    onBackground = TextMain,
    surface = Color.White,
    onSurface = TextMain,
    surfaceVariant = Color(0xFFF1F2F3),
    onSurfaceVariant = TextSub,
    outline = DividerGray
)

@Composable
fun QlillilTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        typography = Typography(),
        content = content
    )
}

/** 切换状态栏/导航栏图标深浅：沉浸播放页用白色图标（light=false），浅色页用深色图标。 */
@Composable
fun SystemBarStyle(light: Boolean) {
    val view = LocalView.current
    DisposableEffect(light) {
        val window = view.context.findActivity()?.window
        if (window == null) {
            onDispose { }
        } else {
            val controller = WindowCompat.getInsetsController(window, view)
            val prevStatus = controller.isAppearanceLightStatusBars
            val prevNav = controller.isAppearanceLightNavigationBars
            controller.isAppearanceLightStatusBars = light
            controller.isAppearanceLightNavigationBars = light
            onDispose {
                controller.isAppearanceLightStatusBars = prevStatus
                controller.isAppearanceLightNavigationBars = prevNav
            }
        }
    }
}

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
