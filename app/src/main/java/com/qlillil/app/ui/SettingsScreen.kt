package com.qlillil.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.qlillil.app.BiliApi
import com.qlillil.app.ImageLoader
import com.qlillil.app.QrCodeInfo
import com.qlillil.app.User
import com.qlillil.app.VideoCache
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(api: BiliApi, onBack: () -> Unit) {
    SystemBarStyle(light = true)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var user by remember { mutableStateOf<User?>(null) }
    var loading by remember { mutableStateOf(true) }
    var showLogin by remember { mutableStateOf(false) }
    var dmDefault by remember { mutableStateOf(api.danmakuDefaultOn()) }
    val vc = remember { VideoCache.get(context) }
    val cacheVer = vc.version
    var cacheCount by remember { mutableIntStateOf(0) }
    var cacheBytes by remember { mutableStateOf(0L) }
    var autoCache by remember { mutableStateOf(vc.autoCache()) }
    var wifiOnly by remember { mutableStateOf(vc.wifiOnly()) }

    LaunchedEffect(cacheVer) {
        cacheCount = vc.count()
        cacheBytes = vc.totalBytes()
    }

    fun refresh() {
        scope.launch {
            loading = true
            user = runCatching { api.nav() }.getOrNull() ?: User(0, "", "", false)
            loading = false
        }
    }

    LaunchedEffect(Unit) { refresh() }

    val backdrop = rememberGlassBackdrop()
    Box(modifier = Modifier.fillMaxSize().background(BgGray)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .glassSource(backdrop)
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFFFBE4EC), Color(0xFFF4F5F8), BgGray)
                    )
                )
        ) {
        Spacer(modifier = Modifier.statusBarsPadding().padding(vertical = 4.dp).height(48.dp))

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(14.dp)
        ) {
            // 账号
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White)
                    .padding(16.dp)
            ) {
                val u = user
                when {
                    loading && u == null -> Text("正在读取登录状态…", color = TextHint, fontSize = 13.sp)
                    u != null && u.isLogin -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            NetImage(url = u.face, modifier = Modifier.size(48.dp).clip(CircleShape))
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(u.uname, color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(2.dp))
                                Text("UID ${u.mid}", color = TextHint, fontSize = 12.sp)
                            }
                            TextButton(onClick = {
                                scope.launch {
                                    api.logout()
                                    user = User(0, "", "", false)
                                }
                            }) { Text("退出登录", color = TextSub, fontSize = 13.sp) }
                        }
                    }
                    else -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("未登录", color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(2.dp))
                                Text("扫码登录后可点赞、投币、收藏、评论、关注", color = TextHint, fontSize = 12.sp)
                            }
                            Button(
                                onClick = { showLogin = true },
                                shape = RoundedCornerShape(18.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = BiliPink)
                            ) { Text("扫码登录", fontSize = 13.sp) }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // 播放
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("默认开启弹幕", color = TextMain, fontSize = 15.sp)
                        Spacer(Modifier.height(2.dp))
                        Text("进入视频时自动显示弹幕", color = TextHint, fontSize = 12.sp)
                    }
                    Switch(
                        checked = dmDefault,
                        onCheckedChange = {
                            dmDefault = it
                            api.setDanmakuDefault(it)
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = BiliPink,
                            uncheckedThumbColor = Color.White,
                            uncheckedTrackColor = Color(0xFFCBD0D6)
                        )
                    )
                }
                HorizontalDivider(color = DividerGray, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 16.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            ImageLoader.clear()
                            scope.launch {
                                api.clearCache()
                                android.widget.Toast.makeText(context, "缓存已清除（图片 + 接口）", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("清除缓存", color = TextMain, fontSize = 15.sp)
                        Spacer(Modifier.height(2.dp))
                        Text("图片缓存 + 接口缓存（推荐 / 搜索 / 视频信息 / 弹幕 / 评论）", color = TextHint, fontSize = 12.sp)
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = TextHint)
                }
            }

            Spacer(Modifier.height(12.dp))

            // 离线缓存
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("离线缓存", color = TextMain, fontSize = 15.sp)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "已缓存 $cacheCount 个视频 · 占用 ${VideoCache.formatSize(cacheBytes)}（上限 2GB）",
                            color = TextHint,
                            fontSize = 12.sp
                        )
                    }
                }
                HorizontalDivider(color = DividerGray, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("自动预缓存", color = TextMain, fontSize = 15.sp)
                        Spacer(Modifier.height(2.dp))
                        Text("首页加载后自动缓存前 3 个视频（480P），看完前先下好", color = TextHint, fontSize = 12.sp)
                    }
                    Switch(
                        checked = autoCache,
                        onCheckedChange = {
                            autoCache = it
                            vc.setAutoCache(it)
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = BiliPink,
                            uncheckedThumbColor = Color.White,
                            uncheckedTrackColor = Color(0xFFCBD0D6)
                        )
                    )
                }
                HorizontalDivider(color = DividerGray, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("仅 Wi-Fi 缓存", color = TextMain, fontSize = 15.sp)
                        Spacer(Modifier.height(2.dp))
                        Text("关闭后移动网络也会下载视频，注意流量消耗", color = TextHint, fontSize = 12.sp)
                    }
                    Switch(
                        checked = wifiOnly,
                        onCheckedChange = {
                            wifiOnly = it
                            vc.setWifiOnly(it)
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = BiliPink,
                            uncheckedThumbColor = Color.White,
                            uncheckedTrackColor = Color(0xFFCBD0D6)
                        )
                    )
                }
                HorizontalDivider(color = DividerGray, thickness = 0.5.dp, modifier = Modifier.padding(horizontal = 16.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (cacheCount > 0 || vc.tasks.isNotEmpty()) {
                                vc.clearAll()
                                android.widget.Toast.makeText(context, "已清空全部视频缓存", android.widget.Toast.LENGTH_SHORT).show()
                            } else {
                                android.widget.Toast.makeText(context, "还没有缓存的视频", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("清空全部缓存", color = TextMain, fontSize = 15.sp)
                        Spacer(Modifier.height(2.dp))
                        Text("删除所有已下载的视频、弹幕与进行中的任务", color = TextHint, fontSize = 12.sp)
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = TextHint)
                }
            }

            Spacer(Modifier.height(12.dp))

            // 关于
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("版本", color = TextMain, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Text("Qlillil 轻量版 0.8.1", color = TextHint, fontSize = 13.sp)
            }
        }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .height(48.dp)
                .glassSurface(backdrop, RoundedCornerShape(24.dp), bar = true)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = TextMain)
            }
            Text("设置", color = TextMain, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        }
    }

    if (showLogin) {
        LoginDialog(
            api = api,
            onDismiss = { showLogin = false },
            onSuccess = {
                showLogin = false
                scope.launch { runCatching { api.clearCache() } }
                refresh()
            }
        )
    }
}

@Composable
private fun LoginDialog(api: BiliApi, onDismiss: () -> Unit, onSuccess: () -> Unit) {
    var qr by remember { mutableStateOf<QrCodeInfo?>(null) }
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var status by remember { mutableStateOf("正在生成二维码…") }
    var expired by remember { mutableStateOf(false) }
    var refreshTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(refreshTick) {
        expired = false
        status = "正在生成二维码…"
        qr = null
        bitmap = null
        runCatching { api.qrGenerate() }
            .onSuccess { info ->
                qr = info
                bitmap = runCatching { makeQrBitmap(info.url) }.getOrNull()
                status = "请使用哔哩哔哩 APP 扫码"
            }
            .onFailure { status = "二维码生成失败：${it.message}" }
    }

    LaunchedEffect(qr?.key, refreshTick) {
        val key = qr?.key ?: return@LaunchedEffect
        while (true) {
            delay(2000)
            val r = runCatching { api.qrPoll(key) }.getOrNull() ?: continue
            when (r.code) {
                86101 -> status = "请使用哔哩哔哩 APP 扫码"
                86090 -> status = "已扫码，请在手机上确认登录"
                86038 -> {
                    status = "二维码已过期，请点击刷新"
                    expired = true
                    break
                }
                0 -> {
                    status = "登录成功"
                    delay(300)
                    onSuccess()
                    break
                }
                else -> status = r.message.ifEmpty { "状态码 ${r.code}" }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        shape = RoundedCornerShape(16.dp),
        title = { Text("扫码登录", fontWeight = FontWeight.SemiBold, fontSize = 17.sp) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier.size(220.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFFF6F7F8)),
                    contentAlignment = Alignment.Center
                ) {
                    val b = bitmap
                    if (b != null) {
                        Image(
                            bitmap = b.asImageBitmap(),
                            contentDescription = "登录二维码",
                            modifier = Modifier.size(210.dp),
                            contentScale = ContentScale.Fit
                        )
                    } else {
                        Text("生成中…", color = TextHint, fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(status, color = if (expired) BiliPink else TextSub, fontSize = 13.sp)
                if (expired) {
                    Spacer(Modifier.height(4.dp))
                    TextButton(onClick = { refreshTick += 1 }) { Text("刷新二维码", color = BiliPink) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭", color = TextSub) }
        }
    )
}

private fun makeQrBitmap(text: String, size: Int = 520): Bitmap {
    val hints = mapOf(
        EncodeHintType.CHARACTER_SET to "UTF-8",
        EncodeHintType.MARGIN to 1
    )
    val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, hints)
    val w = matrix.width
    val h = matrix.height
    val pixels = IntArray(w * h)
    for (y in 0 until h) {
        for (x in 0 until w) {
            pixels[y * w + x] = if (matrix[x, y]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        }
    }
    return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
        setPixels(pixels, 0, w, 0, 0, w, h)
    }
}
