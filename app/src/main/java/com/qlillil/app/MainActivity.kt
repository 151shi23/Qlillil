package com.qlillil.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.qlillil.app.ui.DynamicScreen
import com.qlillil.app.ui.HomeScreen
import com.qlillil.app.ui.QlillilTheme
import com.qlillil.app.ui.SearchScreen
import com.qlillil.app.ui.SettingsScreen
import com.qlillil.app.ui.SingleWatchScreen
import com.qlillil.app.ui.UserScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ImageLoader.init(applicationContext)
        val jar = PersistentCookieJar(applicationContext)
        val api = BiliApi(jar, applicationContext)
        setContent {
            QlillilTheme {
                QlillilApp(api)
            }
        }
    }
}

sealed interface Route {
    data object Home : Route
    data object Dynamic : Route
    data object Search : Route
    data object Settings : Route
    data class Watch(val bvid: String, val back: Route = Route.Home) : Route
    data class User(val mid: Long, val uname: String, val back: Route = Route.Home) : Route
}

@Composable
fun QlillilApp(api: BiliApi) {
    var route by remember { mutableStateOf<Route>(Route.Home) }

    LaunchedEffect(Unit) {
        // 启动只打 3 个必要请求：访客标识 → nav（登录态 + WBI key）→ bili_ticket；全部失败可降级
        runCatching {
            api.ensureBuvid()
            api.nav()
            api.ensureTicket()
        }
    }

    BackHandler(enabled = route !is Route.Home) {
        route = when (val r = route) {
            is Route.Watch -> r.back
            is Route.User -> r.back
            else -> Route.Home
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        when (val r = route) {
            is Route.Home -> HomeScreen(
                api = api,
                onOpen = { bvid -> route = Route.Watch(bvid, Route.Home) },
                onOpenSearch = { route = Route.Search },
                onOpenSettings = { route = Route.Settings },
                onOpenDynamic = { route = Route.Dynamic }
            )
            is Route.Dynamic -> DynamicScreen(
                api = api,
                onBack = { route = Route.Home },
                onOpenVideo = { bvid -> route = Route.Watch(bvid, Route.Dynamic) },
                onOpenUser = { mid, uname -> route = Route.User(mid, uname, Route.Dynamic) },
                onOpenSettings = { route = Route.Settings }
            )
            is Route.Search -> SearchScreen(
                api = api,
                onBack = { route = Route.Home },
                onOpen = { bvid -> route = Route.Watch(bvid, Route.Search) },
                onOpenUser = { mid, uname -> route = Route.User(mid, uname, Route.Search) }
            )
            is Route.User -> UserScreen(
                api = api,
                mid = r.mid,
                uname = r.uname,
                onBack = { route = r.back },
                onOpen = { bvid -> route = Route.Watch(bvid, r) }
            )
            is Route.Settings -> SettingsScreen(
                api = api,
                onBack = { route = Route.Home }
            )
            is Route.Watch -> SingleWatchScreen(
                api = api,
                bvid = r.bvid,
                onBack = { route = r.back },
                onOpenUser = { mid, uname -> route = Route.User(mid, uname, r) }
            )
        }
    }
}
