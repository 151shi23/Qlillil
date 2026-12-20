package com.qlillil.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qlillil.app.BiliApi
import com.qlillil.app.DynamicItem
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val DYNAMIC_REFRESH_COOLDOWN_MS = 2500L

/**
 * 动态页（0.7.0）：关注动态流刷取，游标分页 + 下拉/顶栏刷新（2.5s 冷却）。
 * 动态流接口匿名返回 -101，必须登录；点赞走 x/dynamic/feed/dyn/thumb；
 * 视频动态长按点赞 = 动态点赞 + 视频赞/币/藏一键三连；评论跳转播放页（楼中楼在那里）。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun DynamicScreen(
    api: BiliApi,
    onBack: () -> Unit,
    onOpenVideo: (String) -> Unit,
    onOpenUser: (Long, String) -> Unit,
    onOpenSettings: () -> Unit
) {
    SystemBarStyle(light = true)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val items = remember { mutableStateListOf<DynamicItem>() }
    var offset by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var end by remember { mutableStateOf(false) }
    var retryTick by remember { mutableIntStateOf(0) }
    var lastRefreshAt by remember { mutableLongStateOf(0L) }
    val liked = remember { mutableStateMapOf<String, Boolean>() }
    val likeCounts = remember { mutableStateMapOf<String, Long>() }
    val listState = rememberLazyListState()

    fun toast(msg: String) {
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    fun load(reset: Boolean, force: Boolean = false) {
        if (loading) return
        if (!reset && (end || offset == null)) return
        scope.launch {
            loading = true
            runCatching { api.dynamicFeed(if (reset) null else offset, force) }
                .onSuccess { page ->
                    if (reset) {
                        items.clear()
                        liked.clear()
                        likeCounts.clear()
                        for (d in page.items) {
                            liked[d.id] = d.stat.liked
                            likeCounts[d.id] = d.stat.like
                        }
                    }
                    val exist = items.mapTo(HashSet()) { it.id }
                    items.addAll(page.items.filter { it.id.isNotEmpty() && exist.add(it.id) })
                    offset = page.offset
                    end = !page.hasMore || page.offset == null || page.items.isEmpty()
                    error = null
                }
                .onFailure { e ->
                    if (reset) error = e.message ?: "动态加载失败"
                    else toast(e.message ?: "加载失败")
                }
            loading = false
            refreshing = false
        }
    }

    fun refresh(isPull: Boolean) {
        if (refreshing) return
        val now = System.currentTimeMillis()
        if (now - lastRefreshAt < DYNAMIC_REFRESH_COOLDOWN_MS) {
            toast("刷新太快了，稍等一下")
            return
        }
        lastRefreshAt = now
        refreshing = true
        load(true, force = true)
    }

    LaunchedEffect(retryTick) {
        if (api.isLoggedIn && items.isEmpty()) load(true)
    }

    val nearEnd by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 4
        }
    }
    LaunchedEffect(nearEnd, items.size) {
        if (nearEnd && items.isNotEmpty()) load(false)
    }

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

        if (!api.isLoggedIn) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
                    Text("动态需要登录", color = TextMain, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "哔哩哔哩的动态流仅对登录用户开放，扫码登录后即可刷动态、点赞与一键三连。",
                        color = TextHint, fontSize = 13.sp, lineHeight = 19.sp
                    )
                    Spacer(Modifier.height(16.dp))
                    TextButton(onClick = onOpenSettings) {
                        Text("去设置页扫码登录", color = BiliPink, fontWeight = FontWeight.Medium)
                    }
                }
            }
        } else {
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = { refresh(true) },
            modifier = Modifier.fillMaxSize()
        ) {
            when {
                items.isEmpty() && error != null -> ErrorBox(
                    message = error ?: "",
                    onRetry = { retryTick += 1 },
                    modifier = Modifier.fillMaxSize()
                )
                items.isEmpty() -> LoadingBox(Modifier.fillMaxSize())
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().navigationBarsPadding(),
                    contentPadding = PaddingValues(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(items, key = { _, it -> it.id }) { _, item ->
                        DynamicCard(
                            item = item,
                            liked = liked[item.id] ?: item.stat.liked,
                            likeCount = likeCounts[item.id] ?: item.stat.like,
                            onOpenVideo = { item.video?.bvid?.let(onOpenVideo) },
                            onOpenUser = { onOpenUser(item.author.mid, item.author.name) },
                            onLike = {
                                scope.launch {
                                    val target = !(liked[item.id] ?: false)
                                    runCatching { api.dynamicLike(item.id, target) }
                                        .onSuccess {
                                            liked[item.id] = target
                                            likeCounts[item.id] = (likeCounts[item.id] ?: item.stat.like) + if (target) 1 else -1
                                        }
                                        .onFailure { toast(it.message ?: "操作失败") }
                                }
                            },
                            onTriple = {
                                val v = item.video
                                if (v == null) {
                                    // 非视频动态只支持点赞
                                    scope.launch {
                                        runCatching { api.dynamicLike(item.id, true) }
                                            .onSuccess { liked[item.id] = true; toast("已点赞") }
                                            .onFailure { toast(it.message ?: "操作失败") }
                                    }
                                    return@DynamicCard
                                }
                                scope.launch {
                                    var done = 0
                                    runCatching { api.dynamicLike(item.id, true) }.onSuccess { liked[item.id] = true; done++ }
                                    runCatching { api.like(v.aid, true) }.onSuccess { done++ }
                                    runCatching { api.coin(v.aid) }.onSuccess { done++ }
                                    runCatching { api.fav(v.aid, item.author.mid, true) }.onSuccess { done++ }
                                    likeCounts[item.id] = (likeCounts[item.id] ?: item.stat.like) + 1
                                    toast(if (done > 0) "一键三连成功 ⚡" else "已经三连过了")
                                }
                            },
                            onComment = {
                                if (item.video != null) {
                                    onOpenVideo(item.video.bvid)
                                    toast("在视频页查看 / 发表评论")
                                } else {
                                    toast("文字动态暂不支持评论")
                                }
                            },
                            onShare = {
                                val link = if (item.video != null) {
                                    "https://www.bilibili.com/video/${item.video.bvid}"
                                } else {
                                    "https://t.bilibili.com/${item.id}"
                                }
                                runCatching {
                                    val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("bilibili", link))
                                    toast("链接已复制")
                                }.onFailure { toast("复制失败") }
                            }
                        )
                    }
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            when {
                                loading -> Text("加载中…", color = TextHint, fontSize = 12.sp)
                                end -> Text("— 没有更多动态了 —", color = TextHint, fontSize = 12.sp)
                                else -> TextButton(onClick = { load(false) }) {
                                    Text("加载更多", color = BiliPink)
                                }
                            }
                        }
                    }
                }
            }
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
            Text("动态", color = TextMain, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            if (api.isLoggedIn) {
                IconButton(onClick = { refresh(false) }, enabled = !refreshing && !loading) {
                    Icon(
                        Icons.Rounded.Refresh,
                        contentDescription = "刷新",
                        tint = if (refreshing || loading) TextHint else TextMain
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DynamicCard(
    item: DynamicItem,
    liked: Boolean,
    likeCount: Long,
    onOpenVideo: () -> Unit,
    onOpenUser: () -> Unit,
    onLike: () -> Unit,
    onTriple: () -> Unit,
    onComment: () -> Unit,
    onShare: () -> Unit
) {
    val heart by animateColorAsState(if (liked) BiliPink else TextSub, label = "dynLike")
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White)
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFF0F1F3))
                    .clickable(onClick = onOpenUser),
                contentAlignment = Alignment.Center
            ) {
                val face = item.author.face
                if (face.isEmpty()) {
                    Text(item.author.name.take(1), color = BiliPink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                } else {
                    NetImage(url = face, modifier = Modifier.fillMaxSize().clip(CircleShape))
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    item.author.name.ifEmpty { "UP 主" },
                    color = TextMain, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable(onClick = onOpenUser)
                )
                Spacer(Modifier.height(2.dp))
                Text(timeAgo(item.author.pubTs), color = TextHint, fontSize = 11.sp)
            }
            Text(
                when {
                    item.type.contains("VIDEO") || item.video != null -> "投稿视频"
                    item.type.contains("FORWARD") -> "转发动态"
                    else -> "动态"
                },
                color = TextHint, fontSize = 11.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFFF6F7F8))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }

        if (item.text.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                item.text,
                color = TextMain, fontSize = 14.sp, lineHeight = 20.sp,
                maxLines = 4, overflow = TextOverflow.Ellipsis
            )
        }

        val v = item.video
        if (v != null) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFFF6F7F8))
                    .clickable(onClick = onOpenVideo)
            ) {
                Box(modifier = Modifier.size(width = 116.dp, height = 74.dp)) {
                    if (v.pic.isNotEmpty()) {
                        NetImage(
                            url = v.pic,
                            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp)),
                            contentScale = ContentScale.Crop
                        )
                    }
                    if (v.durationText.isNotEmpty()) {
                        Text(
                            v.durationText,
                            color = Color.White, fontSize = 10.sp,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(4.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(Color(0x99000000))
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f).padding(top = 6.dp, end = 8.dp)) {
                    Text(
                        v.title, color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                        maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "点击观看 · 支持一键三连",
                        color = TextHint, fontSize = 11.sp
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .combinedClickable(onClick = onLike, onLongClick = onTriple)
                    .padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "点赞（长按三连）",
                    tint = heart,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    if (likeCount > 0) BiliApi.formatCount(likeCount) else "点赞",
                    color = heart, fontSize = 12.sp
                )
            }
            Row(
                modifier = Modifier.weight(1f).clickable(onClick = onComment).padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.AutoMirrored.Rounded.Comment, contentDescription = "评论", tint = TextSub, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    if (item.stat.comment > 0) BiliApi.formatCount(item.stat.comment) else "评论",
                    color = TextSub, fontSize = 12.sp
                )
            }
            Row(
                modifier = Modifier.weight(1f).clickable(onClick = onShare).padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Share, contentDescription = "分享", tint = TextSub, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("分享", color = TextSub, fontSize = 12.sp)
            }
        }
    }
}

private fun timeAgo(ts: Long): String {
    if (ts <= 0L) return ""
    val diff = System.currentTimeMillis() - ts * 1000
    if (diff < 0) return "刚刚"
    return when {
        diff < 60_000 -> "刚刚"
        diff < 3_600_000 -> "${diff / 60_000} 分钟前"
        diff < 86_400_000 -> "${diff / 3_600_000} 小时前"
        diff < 7 * 86_400_000 -> "${diff / 86_400_000} 天前"
        else -> SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(ts * 1000))
    }
}
