package com.qlillil.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Paid
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.qlillil.app.BiliApi
import com.qlillil.app.DmItem
import com.qlillil.app.FeedItem
import com.qlillil.app.PlayInfo
import com.qlillil.app.ReplyItem
import com.qlillil.app.VideoCache
import com.qlillil.app.VideoDetail
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 单视频沉浸播放页（从首页/搜索/创作者页进入）。支持全屏横屏观看、点击 UP 名进入创作者主页。
 */
@Composable
fun SingleWatchScreen(
    api: BiliApi,
    bvid: String,
    onBack: () -> Unit,
    onOpenUser: (Long, String) -> Unit = { _, _ -> }
) {
    SystemBarStyle(light = false)
    var fullscreen by remember { mutableStateOf(false) }
    val item = remember(bvid) { FeedItem(bvid = bvid, title = "", pic = "", author = "") }
    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        WatchPage(
            api = api,
            item = item,
            active = true,
            onFullscreenChange = { fullscreen = it },
            onOpenUser = onOpenUser
        )
        if (!fullscreen) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(110.dp)
                    .background(Brush.verticalGradient(listOf(Color(0x99000000), Color.Transparent)))
            )
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color(0x4D000000))
                        .glassChip(true, CircleShape)
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "返回",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

/**
 * 视频播放页核心：播放器 / 弹幕 / 互动 / 清晰度 / 分P / 全屏。
 * 竖屏时画面 16:9 居中于黑色背景；全屏时横屏铺满并隐藏系统栏。
 */
@Composable
internal fun WatchPage(
    api: BiliApi,
    item: FeedItem,
    active: Boolean,
    onFullscreenChange: (Boolean) -> Unit = {},
    onOpenUser: (Long, String) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val view = LocalView.current
    val activity = remember(context) { context.findActivity() }
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("qlillil_session", Context.MODE_PRIVATE) }

    var detail by remember { mutableStateOf<VideoDetail?>(null) }
    var detailError by remember { mutableStateOf<String?>(null) }
    var pageIndex by remember { mutableIntStateOf(0) }
    var qn by remember { mutableIntStateOf(80) }
    var playInfo by remember { mutableStateOf<PlayInfo?>(null) }
    var playError by remember { mutableStateOf<String?>(null) }
    var dms by remember { mutableStateOf<List<DmItem>>(emptyList()) }
    var showDm by remember { mutableStateOf(prefs.getBoolean("danmaku_default", true)) }

    var liked by remember { mutableStateOf(false) }
    var coined by remember { mutableIntStateOf(0) }
    var faved by remember { mutableStateOf(false) }
    var likeCount by remember { mutableLongStateOf(0L) }
    var coinCount by remember { mutableLongStateOf(0L) }
    var favCount by remember { mutableLongStateOf(0L) }

    var showComments by remember { mutableStateOf(false) }
    var showQuality by remember { mutableStateOf(false) }
    var showPages by remember { mutableStateOf(false) }
    var showShare by remember { mutableStateOf(false) }
    var followed by remember { mutableStateOf(false) }
    var mutual by remember { mutableStateOf(false) }
    var followBusy by remember { mutableStateOf(false) }
    var tripleBusy by remember { mutableStateOf(false) }
    var localMode by remember { mutableStateOf(false) }
    var reloadTick by remember { mutableIntStateOf(0) }
    var progress by remember { mutableFloatStateOf(0f) }
    var playing by remember { mutableStateOf(true) }
    var fullscreen by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    var posMs by remember { mutableLongStateOf(0L) }
    var durMs by remember { mutableLongStateOf(0L) }

    fun toast(msg: String) {
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    fun requireLogin(): Boolean {
        if (!api.isLoggedIn) {
            toast("请先到设置页扫码登录")
            return false
        }
        return true
    }

    fun openOwner() {
        val d = detail
        if (d != null && d.ownerMid != 0L) {
            onOpenUser(d.ownerMid, d.ownerName)
        } else {
            toast("视频信息加载中，请稍候")
        }
    }

    fun toggleFollow() {
        if (!requireLogin()) return
        val d = detail ?: return
        if (followBusy) return
        followBusy = true
        scope.launch {
            val target = !followed
            runCatching { api.follow(d.ownerMid, target) }
                .onSuccess {
                    followed = target
                    if (!target) mutual = false
                    toast(if (target) "已关注 ${d.ownerName}" else "已取消关注")
                }
                .onFailure { toast(it.message ?: "操作失败") }
            followBusy = false
        }
    }

    /** 长按点赞：一键三连（点赞 + 投币 + 收藏），已完成的项自动跳过。 */
    fun triple() {
        if (!requireLogin()) return
        val d = detail ?: return
        if (tripleBusy) return
        tripleBusy = true
        scope.launch {
            var done = 0
            if (!liked) {
                runCatching { api.like(d.aid, true) }.onSuccess { liked = true; likeCount += 1; done++ }
            }
            if (coined == 0) {
                runCatching { api.coin(d.aid) }.onSuccess { coined = 1; coinCount += 1; done++ }
            }
            if (!faved) {
                runCatching { api.fav(d.aid, d.ownerMid, true) }.onSuccess { faved = true; favCount += 1; done++ }
            }
            toast(if (done > 0) "一键三连成功 ⚡" else "已经三连过了")
            tripleBusy = false
        }
    }

    fun copyLink() {
        val link = "https://www.bilibili.com/video/${item.bvid}"
        runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("bilibili", link))
            toast("链接已复制")
        }.onFailure { toast("复制失败") }
    }

    fun shareSystem() {
        val d = detail
        val title = d?.title?.ifEmpty { item.title } ?: item.title
        val link = "https://www.bilibili.com/video/${item.bvid}"
        runCatching {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, title)
                putExtra(Intent.EXTRA_TEXT, "$title\n$link")
            }
            context.startActivity(Intent.createChooser(intent, "分享到"))
        }.onFailure { toast("没有可用的分享应用") }
    }

    /** 登录状态下静默同步点赞/投币/收藏/关注（命中 60 秒状态缓存；离线失败忽略）。 */
    fun syncInteractionStates(d: VideoDetail) {
        if (!api.isLoggedIn) {
            followed = false
            mutual = false
            return
        }
        scope.launch { runCatching { liked = api.likeState(d.aid) } }
        scope.launch { runCatching { coined = api.coinState(d.aid) } }
        scope.launch { runCatching { faved = api.favState(d.aid) } }
        scope.launch {
            runCatching { api.followState(d.ownerMid) }.onSuccess { attr ->
                followed = attr == 2 || attr == 6
                mutual = attr == 6
            }
        }
    }

    // 全屏状态通知父级（隐藏顶部栏）
    LaunchedEffect(fullscreen) {
        onFullscreenChange(fullscreen)
    }

    // 全屏：横屏 + 隐藏系统栏；退出恢复
    DisposableEffect(fullscreen) {
        if (!fullscreen) {
            onDispose { }
        } else {
            val prevOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            runCatching { activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE }
            val controller = activity?.window?.let { WindowCompat.getInsetsController(it, view) }
            controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(WindowInsetsCompat.Type.systemBars())
            onDispose {
                runCatching { controller?.show(WindowInsetsCompat.Type.systemBars()) }
                runCatching {
                    activity?.requestedOrientation =
                        if (prevOrientation == ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED)
                            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                        else
                            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                }
            }
        }
    }

    BackHandler(enabled = fullscreen) { fullscreen = false }

    // 全屏控制栏 4 秒自动隐藏
    LaunchedEffect(fullscreen, controlsVisible, dragging) {
        if (fullscreen && controlsVisible && !dragging) {
            delay(4000)
            controlsVisible = false
        }
    }

    LaunchedEffect(active, item.bvid, reloadTick) {
        if (!active) return@LaunchedEffect
        if (detail != null && reloadTick == 0) return@LaunchedEffect
        detailError = null
        localMode = false
        // 1) 优先本地缓存：离线可看、不产生网络请求
        val local = runCatching { VideoCache.get(context).load(item.bvid) }.getOrNull()
        if (local != null) {
            localMode = true
            val d = local.detail
            detail = d
            likeCount = d.like
            coinCount = d.coin
            favCount = d.favorite
            dms = local.dms
            playError = null
            val fileUrl = Uri.fromFile(local.file).toString()
            playInfo = PlayInfo(url = fileUrl, quality = local.qn, accept = emptyList(), urls = listOf(fileUrl))
            syncInteractionStates(d)
            return@LaunchedEffect
        }
        // 2) 未缓存：走网络（带缓存）
        runCatching { api.view(item.bvid) }
            .onSuccess { d ->
                detail = d
                likeCount = d.like
                coinCount = d.coin
                favCount = d.favorite
                syncInteractionStates(d)
            }
            .onFailure { detailError = it.message ?: "视频信息加载失败" }
    }

    LaunchedEffect(active, detail?.cid, pageIndex, qn, reloadTick) {
        if (!active || localMode) return@LaunchedEffect
        val d = detail ?: return@LaunchedEffect
        val cid = d.pages.getOrNull(pageIndex)?.cid ?: d.cid
        playError = null
        playInfo = null
        runCatching { api.playurl(item.bvid, cid, qn) }
            .onSuccess { playInfo = it }
            .onFailure { playError = it.message ?: "取流失败" }
    }

    LaunchedEffect(active, detail?.aid, pageIndex) {
        if (!active || localMode) return@LaunchedEffect
        val d = detail ?: return@LaunchedEffect
        val cid = d.pages.getOrNull(pageIndex)?.cid ?: d.cid
        val dur = d.pages.getOrNull(pageIndex)?.duration ?: d.duration
        dms = runCatching { api.danmaku(cid, d.aid, dur) }.getOrDefault(emptyList())
    }

    val player: ExoPlayer? = remember(active, playInfo?.url) {
        val url = playInfo?.url
        if (!active || url == null) {
            null
        } else {
            val http = DefaultHttpDataSource.Factory()
                .setUserAgent(BiliApi.UA)
                .setDefaultRequestProperties(mapOf("Referer" to "https://www.bilibili.com/"))
            val source = ProgressiveMediaSource.Factory(DefaultDataSource.Factory(context, http))
                .createMediaSource(MediaItem.fromUri(url))
            ExoPlayer.Builder(context).build().apply {
                setMediaSource(source)
                prepare()
                playWhenReady = true
            }
        }
    }

    DisposableEffect(player) {
        onDispose { player?.release() }
    }

    LaunchedEffect(player) {
        val p = player ?: return@LaunchedEffect
        while (true) {
            delay(200)
            runCatching {
                val d = p.duration
                val pos = p.currentPosition
                durMs = if (d > 0) d else 0L
                posMs = pos.coerceAtLeast(0L)
                progress = if (d > 0) (pos.toFloat() / d).coerceIn(0f, 1f) else 0f
                playing = p.isPlaying
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        val p = player
        if (p != null) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        setShutterBackgroundColor(android.graphics.Color.BLACK)
                    }
                },
                update = { v -> v.player = p },
                modifier = Modifier.fillMaxSize()
            )
            DanmakuOverlay(
                dms = dms,
                player = p,
                enabled = showDm,
                modifier = if (fullscreen) Modifier.fillMaxSize()
                else Modifier.fillMaxSize().padding(top = 72.dp, bottom = 130.dp)
            )

            if (!fullscreen) {
                // 竖屏：单击暂停/播放
                Box(
                    modifier = Modifier.fillMaxSize().pointerInput(p) {
                        detectTapGestures {
                            runCatching { if (p.isPlaying) p.pause() else p.play() }
                        }
                    }
                )
                if (!playing) {
                    Box(
                        modifier = Modifier.align(Alignment.Center).size(64.dp).clip(CircleShape).background(Color(0x66000000)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(40.dp))
                    }
                }
            } else {
                // 全屏：单击切换控制栏
                Box(
                    modifier = Modifier.fillMaxSize().pointerInput(p) {
                        detectTapGestures { controlsVisible = !controlsVisible }
                    }
                )
                if (controlsVisible) {
                    // 顶部
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(90.dp)
                            .background(Brush.verticalGradient(listOf(Color(0xAA000000), Color.Transparent)))
                    )
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { fullscreen = false }) {
                            Icon(Icons.Rounded.FullscreenExit, contentDescription = "退出全屏", tint = Color.White)
                        }
                        Text(
                            text = detail?.title?.ifEmpty { item.title } ?: item.title,
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 12.dp)
                        )
                    }

                    // 中央暂停/播放
                    if (!playing) {
                        Box(
                            modifier = Modifier.align(Alignment.Center).size(64.dp).clip(CircleShape).background(Color(0x66000000)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(40.dp))
                        }
                    }

                    // 底部控制栏
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(110.dp)
                            .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000))))
                    )
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { runCatching { if (p.isPlaying) p.pause() else p.play() } }) {
                            Icon(
                                if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = "播放/暂停",
                                tint = Color.White
                            )
                        }
                        Text(formatDuration(posMs / 1000), color = Color.White, fontSize = 11.sp)
                        Slider(
                            value = if (dragging) dragValue else progress,
                            onValueChange = {
                                dragging = true
                                dragValue = it
                            },
                            onValueChangeFinished = {
                                if (durMs > 0) runCatching { p.seekTo((dragValue * durMs).toLong()) }
                                dragging = false
                            },
                            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                            colors = SliderDefaults.colors(
                                thumbColor = BiliPink,
                                activeTrackColor = BiliPink,
                                inactiveTrackColor = Color(0x66FFFFFF)
                            )
                        )
                        Text(formatDuration(durMs / 1000), color = Color.White, fontSize = 11.sp)
                        IconButton(onClick = {
                            showDm = !showDm
                            prefs.edit().putBoolean("danmaku_default", showDm).apply()
                        }) {
                            Icon(
                                Icons.Rounded.Subtitles,
                                contentDescription = "弹幕",
                                tint = if (showDm) BiliPink else Color.White.copy(alpha = 0.6f)
                            )
                        }
                    }
                } else if (!playing) {
                    Box(
                        modifier = Modifier.align(Alignment.Center).size(56.dp).clip(CircleShape).background(Color(0x66000000)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(34.dp))
                    }
                }
            }
        } else if (playError != null || detailError != null) {
            Column(
                modifier = Modifier.align(Alignment.Center).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = playError ?: detailError ?: "",
                    color = Color.White.copy(alpha = 0.8f),
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(10.dp))
                TextButton(onClick = { reloadTick += 1 }) { Text("重试", color = BiliPink) }
            }
        } else {
            CircularProgressIndicator(
                color = BiliPink,
                strokeWidth = 3.dp,
                modifier = Modifier.align(Alignment.Center).size(32.dp)
            )
        }

        if (!fullscreen) {
            // 底部渐变遮罩
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(260.dp)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xD9000000))))
            )

            // 播放进度
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(Color(0x33FFFFFF))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress.coerceIn(0f, 1f))
                        .height(2.dp)
                        .background(BiliPink)
                )
            }

            // 右侧互动栏：UP 头像（点击进主页，角标关注/取关）+ 点赞（长按三连）+ 投币 + 收藏 + 评论 + 分享
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 6.dp, bottom = 40.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(15.dp)
            ) {
                // UP 头像 + 关注角标
                Box(modifier = Modifier.clickable(onClick = { openOwner() })) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(Color(0x40FFFFFF))
                            .border(1.5.dp, Color.White, CircleShape)
                    ) {
                        NetImage(
                            url = detail?.ownerFace ?: "",
                            modifier = Modifier.fillMaxSize().clip(CircleShape)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .offset(y = 7.dp)
                            .size(19.dp)
                            .clip(CircleShape)
                            .background(if (followed) Color(0xCC8A8A8A) else BiliPink)
                            .clickable(onClick = { toggleFollow() }),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (followed) Icons.Rounded.Check else Icons.Rounded.Add,
                            contentDescription = if (followed) "取消关注" else "关注",
                            tint = Color.White,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                ActionIcon(
                    icon = Icons.Rounded.ThumbUp,
                    label = if (liked) "已赞" else "点赞",
                    count = BiliApi.formatCount(likeCount),
                    active = liked,
                    onClick = {
                        if (requireLogin()) {
                            scope.launch {
                                val d = detail ?: return@launch
                                val target = !liked
                                runCatching { api.like(d.aid, target) }
                                    .onSuccess {
                                        liked = target
                                        likeCount = (likeCount + if (target) 1 else -1).coerceAtLeast(0)
                                    }
                                    .onFailure { toast(it.message ?: "操作失败") }
                            }
                        }
                    },
                    onLongClick = { triple() }
                )
                ActionIcon(
                    icon = Icons.Rounded.Paid,
                    label = if (coined > 0) "已投" else "投币",
                    count = BiliApi.formatCount(coinCount),
                    active = coined > 0,
                    onClick = {
                        if (requireLogin()) {
                            if (coined > 0) {
                                toast("已经投过币了")
                            } else {
                                scope.launch {
                                    val d = detail ?: return@launch
                                    runCatching { api.coin(d.aid) }
                                        .onSuccess {
                                            coined = 1
                                            coinCount += 1
                                            toast("投币成功")
                                        }
                                        .onFailure { toast(it.message ?: "投币失败") }
                                }
                            }
                        }
                    }
                )
                ActionIcon(
                    icon = Icons.Rounded.Star,
                    label = if (faved) "已藏" else "收藏",
                    count = BiliApi.formatCount(favCount),
                    active = faved,
                    onClick = {
                        if (requireLogin()) {
                            scope.launch {
                                val d = detail ?: return@launch
                                val target = !faved
                                runCatching { api.fav(d.aid, d.ownerMid, target) }
                                    .onSuccess {
                                        faved = target
                                        favCount = (favCount + if (target) 1 else -1).coerceAtLeast(0)
                                        toast(if (target) "已收藏" else "已取消收藏")
                                    }
                                    .onFailure { toast(it.message ?: "操作失败") }
                            }
                        }
                    }
                )
                ActionIcon(
                    icon = Icons.Rounded.ChatBubble,
                    label = "评论",
                    count = BiliApi.formatCount(detail?.reply ?: 0),
                    active = showComments,
                    onClick = {
                        if (detail == null) toast("视频信息加载中，请稍候") else showComments = true
                    }
                )
                Box {
                    ActionIcon(
                        icon = Icons.Rounded.Share,
                        label = "分享",
                        count = "",
                        active = showShare,
                        onClick = { showShare = true }
                    )
                    DropdownMenu(
                        expanded = showShare,
                        onDismissRequest = { showShare = false },
                        containerColor = Color(0xFF222222)
                    ) {
                        DropdownMenuItem(
                            text = { Text("复制链接", color = Color.White, fontSize = 13.sp) },
                            onClick = {
                                showShare = false
                                copyLink()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("系统分享", color = Color.White, fontSize = 13.sp) },
                            onClick = {
                                showShare = false
                                shareSystem()
                            }
                        )
                    }
                }
            }

            // 左下视频信息
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .navigationBarsPadding()
                    .padding(start = 14.dp, end = 78.dp, bottom = 22.dp)
            ) {
                val d = detail
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = { openOwner() })
                        .padding(vertical = 2.dp, horizontal = 0.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "@${d?.ownerName?.ifEmpty { item.author } ?: item.author}",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (followed) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (mutual) "互相关注" else "已关注",
                            color = Color.White,
                            fontSize = 9.sp,
                            modifier = Modifier
                                .background(Color(0x33FFFFFF), RoundedCornerShape(4.dp))
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                    Icon(
                        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "进入创作者主页",
                        tint = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(17.dp)
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = d?.title?.ifEmpty { item.title } ?: item.title,
                    color = Color.White,
                    fontSize = 14.sp,
                    lineHeight = 19.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetaChip(text = if (showDm) "弹幕 开" else "弹幕 关", active = showDm) {
                        showDm = !showDm
                        prefs.edit().putBoolean("danmaku_default", showDm).apply()
                    }
                    val accept = playInfo?.accept ?: emptyList()
                    if (accept.isNotEmpty()) {
                        Box {
                            val cur = playInfo?.quality ?: qn
                            val label = accept.firstOrNull { it.first == cur }?.second?.substringBefore(" ") ?: "${cur}P"
                            MetaChip(text = label, active = false) { showQuality = true }
                            DropdownMenu(
                                expanded = showQuality,
                                onDismissRequest = { showQuality = false },
                                containerColor = Color(0xFF222222)
                            ) {
                                accept.forEach { (q, desc) ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                desc,
                                                color = if (q == cur) BiliPink else Color.White,
                                                fontSize = 13.sp
                                            )
                                        },
                                        onClick = {
                                            qn = q
                                            showQuality = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                    val pages = d?.pages ?: emptyList()
                    if (pages.size > 1 && !localMode) {
                        Box {
                            MetaChip(text = "P${pageIndex + 1}/${pages.size}", active = false) { showPages = true }
                            DropdownMenu(
                                expanded = showPages,
                                onDismissRequest = { showPages = false },
                                containerColor = Color(0xFF222222)
                            ) {
                                pages.forEachIndexed { i, pg ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                "P${pg.page} ${pg.part}",
                                                color = if (i == pageIndex) BiliPink else Color.White,
                                                fontSize = 13.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        onClick = {
                                            pageIndex = i
                                            showPages = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                    MetaChip(text = "全屏", active = false) {
                        if (p != null) {
                            controlsVisible = true
                            fullscreen = true
                        } else {
                            toast("视频加载中，请稍候")
                        }
                    }
                }
            }

            // 右上角：离线缓存按钮（进度 / 已缓存 / 菜单）
            val vc = remember { VideoCache.get(context) }
            val cacheVer = vc.version
            val task = vc.tasks[item.bvid]
            val isCachedNow = remember(cacheVer, item.bvid) { vc.isCached(item.bvid) }
            var showCacheMenu by remember { mutableStateOf(false) }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(end = 10.dp, top = 6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color(0x4D000000))
                        .glassChip(true, CircleShape)
                        .clickable { showCacheMenu = true },
                    contentAlignment = Alignment.Center
                ) {
                    val t = task
                    when {
                        isCachedNow -> Icon(
                            Icons.Rounded.DownloadDone,
                            contentDescription = "已缓存",
                            tint = BiliPink,
                            modifier = Modifier.size(20.dp)
                        )
                        t != null && (t.status == 0 || t.status == 1) -> Text(
                            text = "${(t.progress * 100).toInt()}%",
                            color = Color.White,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                        else -> Icon(
                            Icons.Rounded.Download,
                            contentDescription = "缓存视频",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                DropdownMenu(
                    expanded = showCacheMenu,
                    onDismissRequest = { showCacheMenu = false },
                    containerColor = Color(0xFF222222)
                ) {
                    val t = task
                    when {
                        isCachedNow -> {
                            DropdownMenuItem(
                                text = { Text("已缓存，可离线观看", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp) },
                                onClick = {}
                            )
                            DropdownMenuItem(
                                text = { Text("删除缓存", color = Color.White, fontSize = 13.sp) },
                                onClick = {
                                    showCacheMenu = false
                                    vc.delete(item.bvid)
                                    if (localMode) {
                                        localMode = false
                                        reloadTick += 1
                                        toast("已删除缓存，已切换为在线播放")
                                    } else {
                                        toast("已删除缓存")
                                    }
                                }
                            )
                        }
                        t != null && (t.status == 0 || t.status == 1) -> {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "缓存中 ${(t.progress * 100).toInt()}% · ${t.message}",
                                        color = Color.White,
                                        fontSize = 13.sp
                                    )
                                },
                                onClick = {}
                            )
                            DropdownMenuItem(
                                text = { Text("取消缓存", color = Color.White, fontSize = 13.sp) },
                                onClick = {
                                    showCacheMenu = false
                                    vc.cancel(item.bvid)
                                    toast("已取消缓存")
                                }
                            )
                        }
                        else -> {
                            val curQ = playInfo?.quality ?: qn
                            val label = playInfo?.accept?.firstOrNull { it.first == curQ }?.second?.substringBefore(" ")
                                ?: "${curQ}P"
                            DropdownMenuItem(
                                text = { Text("缓存此视频（$label）", color = Color.White, fontSize = 13.sp) },
                                onClick = {
                                    showCacheMenu = false
                                    val err = vc.enqueue(api, item.bvid, qn, detail?.title ?: item.title, label)
                                    if (err != null) toast(err) else toast("开始后台缓存，可离线观看")
                                }
                            )
                            if (t != null && t.status == 3) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "上次失败：${t.message}",
                                            color = Color(0xFFFF8A80),
                                            fontSize = 11.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    onClick = {}
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val d = detail
    if (showComments && d != null) {
        CommentSheet(api = api, aid = d.aid, total = d.reply, onDismiss = { showComments = false })
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ActionIcon(
    icon: ImageVector,
    label: String,
    count: String,
    active: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val tint by animateColorAsState(if (active) BiliPink else Color.White, label = "actionTint")
    val scale by animateFloatAsState(if (active) 1.12f else 1f, label = "actionScale")
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(58.dp)
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = 3.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(28.dp).graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
        )
        if (count.isNotEmpty()) {
            Text(count, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        }
        if (label.isNotEmpty()) {
            Text(label, color = Color.White.copy(alpha = 0.85f), fontSize = 10.sp)
        }
    }
}

@Composable
private fun MetaChip(text: String, active: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(if (active) BiliPink.copy(alpha = 0.9f) else Color(0x66000000))
            .glassChip(true, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(text = text, color = Color.White, fontSize = 11.sp, maxLines = 1)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CommentSheet(api: BiliApi, aid: Long, total: Long, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val replies = remember { mutableStateListOf<ReplyItem>() }
    var nextOffset by remember { mutableStateOf<String?>(null) }
    var end by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var loaded by remember { mutableStateOf(false) }
    var commentText by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var replyTarget by remember { mutableStateOf<ReplyItem?>(null) }
    var replyRoot by remember { mutableLongStateOf(0L) }
    var expandedRoot by remember { mutableStateOf<Long?>(null) }
    var shownTotal by remember(total) { mutableLongStateOf(total) }
    val liked = remember { mutableStateMapOf<Long, Boolean>() }
    val counts = remember { mutableStateMapOf<Long, Int>() }
    val subMap = remember { mutableStateMapOf<Long, List<ReplyItem>>() }
    val subEnd = remember { mutableStateMapOf<Long, Boolean>() }
    val subLiked = remember { mutableStateMapOf<Long, Boolean>() }
    val subCounts = remember { mutableStateMapOf<Long, Int>() }

    fun toast(msg: String) {
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    fun load(reset: Boolean, force: Boolean = false) {
        if (loading) return
        if (!reset && (end || nextOffset == null)) return
        scope.launch {
            loading = true
            runCatching { api.replies(aid, if (reset) null else nextOffset, force) }
                .onSuccess { page ->
                    if (reset) {
                        replies.clear()
                        liked.clear()
                        counts.clear()
                    }
                    replies.addAll(page.items)
                    nextOffset = page.nextOffset
                    end = page.isEnd || page.nextOffset == null
                    loaded = true
                }
                .onFailure { toast(it.message ?: "评论加载失败") }
            loading = false
        }
    }

    /** 楼中楼：x/v2/reply/reply，按 root 分组，每页 20 条，展开后按需加载。 */
    fun loadSubs(root: Long, reset: Boolean) {
        if (reset) subMap[root] = emptyList()
        val pn = (subMap[root]?.size ?: 0) / 20 + 1
        if (!reset && subEnd[root] == true) return
        scope.launch {
            runCatching { api.subReplies(aid, root, pn) }
                .onSuccess { page ->
                    val cur = if (reset) emptyList() else subMap[root].orEmpty()
                    val exist = cur.mapTo(HashSet()) { it.rpid }
                    subMap[root] = cur + page.items.filter { exist.add(it.rpid) }
                    subEnd[root] = page.isEnd
                }
                .onFailure { toast(it.message ?: "楼中楼加载失败") }
        }
    }

    LaunchedEffect(aid) { load(true) }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.72f)
                .imePadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "评论 ${BiliApi.formatCount(shownTotal)}",
                    color = TextMain,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "关闭", tint = TextSub)
                }
            }
            HorizontalDivider(color = DividerGray, thickness = 0.5.dp)

            if (replies.isEmpty() && loaded && !loading) {
                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text("还没有评论，来抢沙发", color = TextHint, fontSize = 13.sp)
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    itemsIndexed(replies, key = { _, r -> r.rpid }) { _, r ->
                        val isLiked = liked[r.rpid] ?: false
                        val num = counts[r.rpid] ?: r.like
                        Column {
                            ReplyRow(
                                reply = r,
                                liked = isLiked,
                                likeCount = num,
                                hasSub = r.rcount > 0,
                                expanded = expandedRoot == r.rpid,
                                onToggleSub = {
                                    if (expandedRoot == r.rpid) {
                                        expandedRoot = null
                                    } else {
                                        expandedRoot = r.rpid
                                        if (subMap[r.rpid].isNullOrEmpty()) loadSubs(r.rpid, true)
                                    }
                                },
                                onLike = {
                                    if (api.isLoggedIn) {
                                        scope.launch {
                                            val target = !isLiked
                                            runCatching { api.replyLike(aid, r.rpid, target) }
                                                .onSuccess {
                                                    liked[r.rpid] = target
                                                    counts[r.rpid] = (num + if (target) 1 else -1).coerceAtLeast(0)
                                                }
                                                .onFailure { toast(it.message ?: "操作失败") }
                                        }
                                    } else {
                                        toast("请先到设置页扫码登录")
                                    }
                                },
                                onReply = {
                                    if (api.isLoggedIn) {
                                        replyTarget = r
                                        replyRoot = r.rpid
                                    } else {
                                        toast("请先到设置页扫码登录")
                                    }
                                }
                            )
                            if (expandedRoot == r.rpid) {
                                SubReplyBlock(
                                    items = subMap[r.rpid].orEmpty(),
                                    end = subEnd[r.rpid] == true,
                                    liked = subLiked,
                                    counts = subCounts,
                                    onLike = { sub ->
                                        if (api.isLoggedIn) {
                                            scope.launch {
                                                val target = !(subLiked[sub.rpid] ?: false)
                                                val n = subCounts[sub.rpid] ?: sub.like
                                                runCatching { api.replyLike(aid, sub.rpid, target) }
                                                    .onSuccess {
                                                        subLiked[sub.rpid] = target
                                                        subCounts[sub.rpid] = (n + if (target) 1 else -1).coerceAtLeast(0)
                                                    }
                                                    .onFailure { toast(it.message ?: "操作失败") }
                                            }
                                        } else {
                                            toast("请先到设置页扫码登录")
                                        }
                                    },
                                    onReply = { sub ->
                                        if (api.isLoggedIn) {
                                            replyTarget = sub
                                            replyRoot = r.rpid
                                        } else {
                                            toast("请先到设置页扫码登录")
                                        }
                                    },
                                    onMore = { loadSubs(r.rpid, false) }
                                )
                            }
                        }
                    }
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            when {
                                loading -> Text("加载中…", color = TextHint, fontSize = 12.sp)
                                end -> Text("— 没有更多评论了 —", color = TextHint, fontSize = 12.sp)
                                else -> TextButton(onClick = { load(false) }) { Text("加载更多", color = BiliPink) }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = DividerGray, thickness = 0.5.dp)
            if (api.isLoggedIn) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
                    val target = replyTarget
                    if (target != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "回复 @${target.uname}",
                                color = BiliPink,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .clickable { replyTarget = null },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "取消回复", tint = TextHint, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = commentText,
                            onValueChange = { commentText = it },
                            modifier = Modifier.weight(1f),
                            placeholder = {
                                Text(
                                    if (target != null) "回复 @${target.uname}…" else "说点什么…",
                                    color = TextHint,
                                    fontSize = 13.sp
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(20.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = BiliPink,
                                unfocusedBorderColor = DividerGray,
                                focusedContainerColor = Color(0xFFF6F7F8),
                                unfocusedContainerColor = Color(0xFFF6F7F8)
                            )
                        )
                        IconButton(
                            onClick = {
                                val text = commentText.trim()
                                if (text.isNotEmpty() && !sending) {
                                    sending = true
                                    val root = if (target != null) replyRoot else 0L
                                    val parent = target?.rpid ?: 0L
                                    scope.launch {
                                        runCatching { api.replyAdd(aid, text, root = root, parent = parent) }
                                            .onSuccess {
                                                commentText = ""
                                                replyTarget = null
                                                shownTotal += 1
                                                toast(if (root != 0L) "回复成功" else "评论成功")
                                                if (root != 0L) loadSubs(root, true)
                                                load(true, force = true)
                                            }
                                            .onFailure { toast(it.message ?: "发送失败") }
                                        sending = false
                                    }
                                }
                            }
                        ) {
                            if (sending) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = BiliPink)
                            } else {
                                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "发送", tint = BiliPink)
                            }
                        }
                    }
                }
            } else {
                Text(
                    text = "登录后可发表评论（设置 → 扫码登录）",
                    color = TextHint,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(16.dp)
                )
            }
        }
    }
}

@Composable
private fun ReplyRow(
    reply: ReplyItem,
    liked: Boolean,
    likeCount: Int,
    hasSub: Boolean = false,
    expanded: Boolean = false,
    onToggleSub: () -> Unit = {},
    onLike: () -> Unit,
    onReply: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().background(Color.White)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Top
        ) {
            NetImage(url = reply.avatar, modifier = Modifier.size(34.dp).clip(CircleShape))
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = reply.uname,
                        color = TextSub,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(formatDateTime(reply.ctime), color = TextHint, fontSize = 11.sp)
                }
                Spacer(Modifier.height(4.dp))
                Text(reply.message, color = TextMain, fontSize = 14.sp, lineHeight = 20.sp)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onLike)
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.ThumbUp,
                            contentDescription = "点赞",
                            tint = if (liked) BiliPink else TextHint,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(likeCount.toString(), color = if (liked) BiliPink else TextHint, fontSize = 11.sp)
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "回复",
                        color = TextHint,
                        fontSize = 11.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onReply)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                    if (hasSub) {
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "${reply.rcount} 条回复 ${if (expanded) "▴" else "▾"}",
                            color = BiliPink,
                            fontSize = 11.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClick = onToggleSub)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = DividerGray, thickness = 0.5.dp, modifier = Modifier.padding(start = 56.dp))
    }
}

/** 楼中楼列表：展开在顶级评论下方，缩进卡片 + 点赞/回复 + 分页加载。 */
@Composable
private fun SubReplyBlock(
    items: List<ReplyItem>,
    end: Boolean,
    liked: Map<Long, Boolean>,
    counts: Map<Long, Int>,
    onLike: (ReplyItem) -> Unit,
    onReply: (ReplyItem) -> Unit,
    onMore: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 44.dp, end = 12.dp, bottom = 8.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFFF6F7F8))
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        if (items.isEmpty()) {
            Text("楼中楼加载中…", color = TextHint, fontSize = 11.sp, modifier = Modifier.padding(8.dp))
        }
        items.forEach { sub ->
            val subLiked = liked[sub.rpid] ?: false
            val subCount = counts[sub.rpid] ?: sub.like
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                verticalAlignment = Alignment.Top
            ) {
                NetImage(url = sub.avatar, modifier = Modifier.size(26.dp).clip(CircleShape))
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            sub.uname, color = TextSub, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(formatDateTime(sub.ctime), color = TextHint, fontSize = 10.sp)
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(sub.message, color = TextMain, fontSize = 13.sp, lineHeight = 18.sp)
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onLike(sub) }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.ThumbUp, contentDescription = "点赞",
                                tint = if (subLiked) BiliPink else TextHint,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(subCount.toString(), color = if (subLiked) BiliPink else TextHint, fontSize = 11.sp)
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(
                            "回复", color = TextHint, fontSize = 11.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onReply(sub) }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
        if (items.isNotEmpty() && !end) {
            TextButton(onClick = onMore, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("加载更多回复", color = BiliPink, fontSize = 12.sp)
            }
        }
    }
}

/**
 * 弹幕层：Canvas 自绘。mode 1/2/3 滚动、6 逆向、5 顶部、4 底部。
 */
@Composable
fun DanmakuOverlay(dms: List<DmItem>, player: ExoPlayer, enabled: Boolean, modifier: Modifier = Modifier) {
    if (!enabled || dms.isEmpty()) return
    val textMeasurer = rememberTextMeasurer()
    val style = remember { TextStyle(color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
    val layouts = remember(dms) {
        dms.map { dm -> runCatching { textMeasurer.measure(dm.content, style) }.getOrNull() }
    }
    val density = LocalDensity.current
    val laneHeight = with(density) { 24.dp.toPx() }
    var positionMs by remember { mutableLongStateOf(0L) }
    var playing by remember { mutableStateOf(false) }

    LaunchedEffect(player) {
        while (true) {
            withFrameMillis {
                runCatching {
                    positionMs = player.currentPosition
                    playing = player.isPlaying
                }
            }
        }
    }

    Canvas(modifier = modifier) {
        if (!playing) return@Canvas
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val lanes = ((h - laneHeight) / laneHeight).toInt().coerceAtLeast(1)
        val durMs = 8000f
        for (i in dms.indices) {
            val dm = dms[i]
            val mode = dm.mode
            val t = positionMs - dm.progressMs
            val layout = layouts[i] ?: continue
            val tw = layout.size.width.toFloat()
            val rgb = dm.color and 0xFFFFFF
            val c = if (rgb == 0) Color.White else Color(0xFF000000.toInt() or rgb)
            when (mode) {
                1, 2, 3, 6 -> {
                    if (t < 0 || t > durMs) continue
                    val x = if (mode == 6) ((t / durMs) * (w + tw)) - tw else w - (t / durMs) * (w + tw)
                    val y = (i % lanes) * laneHeight + 4f
                    drawText(layout, topLeft = Offset(x + 1f, y + 1f), color = Color(0xCC000000))
                    drawText(layout, topLeft = Offset(x, y), color = c)
                }
                4, 5 -> {
                    if (t < 0 || t > 4000) continue
                    val x = (w - tw) / 2f
                    val y = if (mode == 5) 4f + (i % 3) * laneHeight else h - laneHeight * (1 + (i % 3))
                    drawText(layout, topLeft = Offset(x + 1f, y + 1f), color = Color(0xCC000000))
                    drawText(layout, topLeft = Offset(x, y), color = c)
                }
            }
        }
    }
}

private fun formatDuration(sec: Long): String {
    val h = sec / 3600
    val m = (sec % 3600) / 60
    val s = sec % 60
    return if (h > 0) String.format("%d:%02d:%02d", h, m, s) else String.format("%02d:%02d", m, s)
}

private fun formatDateTime(sec: Long): String {
    if (sec <= 0) return ""
    return SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(sec * 1000))
}
