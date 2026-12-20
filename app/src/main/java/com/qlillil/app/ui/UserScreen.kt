package com.qlillil.app.ui

import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qlillil.app.BiliApi
import com.qlillil.app.BiliException
import com.qlillil.app.FeedItem
import com.qlillil.app.UserCard
import kotlinx.coroutines.launch

private const val USER_PAGE_COOLDOWN_MS = 1200L

/**
 * 创作者（UP 主）主页：
 *  - 渐变名片头部：头像 / 昵称 / 等级 / 认证 / 签名 / 粉丝·关注·获赞·投稿；
 *  - 关注 / 取消关注（登录后可用，互关显示「互相关注」）；
 *  - 双列投稿网格，滑到底自动翻页（1.2 秒冷却、防重入），数据源 x/space/wbi/arc/search。
 */
@Composable
fun UserScreen(
    api: BiliApi,
    mid: Long,
    uname: String,
    onBack: () -> Unit,
    onOpen: (String) -> Unit
) {
    SystemBarStyle(light = false)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val videos = remember { mutableStateListOf<FeedItem>() }
    var card by remember { mutableStateOf<UserCard?>(null) }
    var followingCount by remember { mutableStateOf<Long?>(null) }
    var followed by remember { mutableStateOf(false) }
    var mutual by remember { mutableStateOf(false) }
    var followBusy by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var loadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var page by remember { mutableIntStateOf(1) }
    var end by remember { mutableStateOf(false) }
    var retryTick by remember { mutableIntStateOf(0) }
    var order by remember { mutableStateOf("pubdate") }
    var lastMoreAt by remember { mutableLongStateOf(0L) }
    val gridState = rememberLazyGridState()

    fun toast(msg: String) {
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    // 名片（缓存 30 分钟，失败不阻塞投稿加载）
    LaunchedEffect(mid) {
        runCatching { api.card(mid) }.onSuccess { card = it }
    }

    // 关注数 + 关注关系
    LaunchedEffect(mid) {
        runCatching { api.followingCount(mid) }.onSuccess { followingCount = it }
        if (api.isLoggedIn) {
            runCatching { api.followState(mid) }.onSuccess { attr ->
                followed = attr == 2 || attr == 6
                mutual = attr == 6
            }
        }
    }

    // 投稿首屏：排序切换或重试时重置列表并回源（不同 order 的缓存 key 隔离）
    LaunchedEffect(order, retryTick) {
        loading = true
        error = null
        videos.clear()
        page = 1
        end = false
        try {
            val list = api.userVideos(mid, 1, order = order)
            videos.addAll(list)
            end = list.size < 30
        } catch (e: Exception) {
            error = friendlyError(e)
        }
        loading = false
    }

    fun loadMore() {
        if (loading || loadingMore || end || videos.isEmpty()) return
        val now = System.currentTimeMillis()
        if (now - lastMoreAt < USER_PAGE_COOLDOWN_MS) return
        lastMoreAt = now
        loadingMore = true
        scope.launch {
            try {
                val next = page + 1
                val list = api.userVideos(mid, next, order = order)
                if (list.isEmpty()) {
                    end = true
                } else {
                    val existing = videos.mapTo(HashSet()) { it.bvid }
                    val add = list.filter { existing.add(it.bvid) }
                    if (add.isNotEmpty()) videos.addAll(add)
                    page = next
                    if (list.size < 30) end = true
                }
            } catch (e: Exception) {
                toast(e.message ?: "加载失败")
            }
            loadingMore = false
        }
    }

    fun toggleFollow() {
        if (!api.isLoggedIn) {
            toast("请先到设置页扫码登录")
            return
        }
        if (followBusy) return
        followBusy = true
        scope.launch {
            val target = !followed
            runCatching { api.follow(mid, target) }
                .onSuccess {
                    followed = target
                    if (!target) mutual = false
                    card = card?.let { c ->
                        c.copy(fans = (c.fans + if (target) 1 else -1).coerceAtLeast(0))
                    }
                    toast(if (target) "已关注" else "已取消关注")
                }
                .onFailure { toast(it.message ?: "操作失败") }
            followBusy = false
        }
    }

    val nearEnd by remember {
        derivedStateOf {
            val info = gridState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 4
        }
    }

    LaunchedEffect(nearEnd, videos.size) {
        if (nearEnd && videos.isNotEmpty()) loadMore()
    }

    Column(modifier = Modifier.fillMaxSize().background(BgGray)) {
        CreatorHeader(
            card = card,
            fallbackName = uname,
            followingCount = followingCount,
            followed = followed,
            mutual = mutual,
            followBusy = followBusy,
            onBack = onBack,
            onToggleFollow = { toggleFollow() }
        )

        when {
            videos.isEmpty() && loading -> LoadingBox(Modifier.fillMaxSize())
            videos.isEmpty() && error != null -> ErrorBox(
                message = error ?: "",
                onRetry = { retryTick += 1 },
                modifier = Modifier.fillMaxSize()
            )
            videos.isEmpty() -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("TA 还没有投稿视频", color = TextHint, fontSize = 13.sp)
            }
            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                state = gridState,
                modifier = Modifier.fillMaxSize().navigationBarsPadding(),
                contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 3.dp, height = 14.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(BiliPink)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("TA 的投稿", color = TextMain, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        val total = card?.archiveCount ?: 0L
                        if (total > 0) {
                            Spacer(Modifier.width(6.dp))
                            Text("共 ${BiliApi.formatCount(total)} 个", color = TextHint, fontSize = 11.sp)
                        }
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = { order = "pubdate" }, enabled = order != "pubdate") {
                            Text(
                                "最新",
                                color = if (order == "pubdate") BiliPink else TextHint,
                                fontSize = 12.sp,
                                fontWeight = if (order == "pubdate") FontWeight.Bold else FontWeight.Normal
                            )
                        }
                        TextButton(onClick = { order = "click" }, enabled = order != "click") {
                            Text(
                                "最热",
                                color = if (order == "click") BiliPink else TextHint,
                                fontSize = 12.sp,
                                fontWeight = if (order == "click") FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
                itemsIndexed(videos, key = { _, it -> it.bvid }) { _, item ->
                    VideoCard(item = item, onClick = { onOpen(item.bvid) })
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            loadingMore -> Text("加载中…", color = TextHint, fontSize = 12.sp)
                            end -> Text("— 没有更多了 —", color = TextHint, fontSize = 12.sp)
                            else -> TextButton(onClick = {
                                lastMoreAt = 0L
                                loadMore()
                            }) {
                                Text("加载更多", color = BiliPink, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreatorHeader(
    card: UserCard?,
    fallbackName: String,
    followingCount: Long?,
    followed: Boolean,
    mutual: Boolean,
    followBusy: Boolean,
    onBack: () -> Unit,
    onToggleFollow: () -> Unit
) {
    val name = card?.name?.ifEmpty { fallbackName } ?: fallbackName.ifEmpty { "UP 主" }
    val btnBg by animateColorAsState(
        if (followed) Color(0x33FFFFFF) else Color.White,
        label = "followBg"
    )
    val btnFg by animateColorAsState(
        if (followed) Color.White else BiliPink,
        label = "followFg"
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(Brush.linearGradient(listOf(Color(0xFFFB7299), Color(0xFFC56BE0), Color(0xFF8E7CFF))))
    ) {
        // 装饰光斑
        Box(
            modifier = Modifier
                .size(170.dp)
                .offset(x = 240.dp, y = (-50).dp)
                .clip(CircleShape)
                .background(Color(0x1FFFFFFF))
        )
        Box(
            modifier = Modifier
                .size(100.dp)
                .offset(x = (-24).dp, y = 150.dp)
                .clip(CircleShape)
                .background(Color(0x14FFFFFF))
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(top = 4.dp, bottom = 16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color(0x33FFFFFF))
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
                Spacer(Modifier.weight(1f))
                Text("创作者主页", color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp)
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(Color(0x40FFFFFF))
                        .border(2.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    val face = card?.face ?: ""
                    if (face.isEmpty()) {
                        Text(name.take(1), color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    } else {
                        NetImage(url = face, modifier = Modifier.fillMaxSize().clip(CircleShape))
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = name,
                            color = Color.White,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        val lv = card?.level ?: 0
                        if (lv > 0) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "LV$lv",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .background(Color(0x33FFFFFF), RoundedCornerShape(4.dp))
                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                    val verified = card?.verifiedDesc ?: ""
                    if (verified.isNotEmpty()) {
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = "✓ $verified",
                            color = Color.White.copy(alpha = 0.95f),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = card?.sign?.ifEmpty { "这个人很神秘，什么都没写" } ?: "这个人很神秘，什么都没写",
                        color = Color.White.copy(alpha = 0.88f),
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                HeaderStat("粉丝", card?.fans, Modifier.weight(1f))
                HeaderStat("关注", followingCount, Modifier.weight(1f))
                HeaderStat("获赞", card?.likeNum, Modifier.weight(1f))
                HeaderStat("投稿", card?.archiveCount, Modifier.weight(1f))
            }
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(btnBg)
                    .glassChip(true, RoundedCornerShape(20.dp))
                    .border(1.dp, if (followed) Color(0x55FFFFFF) else Color.Transparent, RoundedCornerShape(20.dp))
                    .clickable(enabled = !followBusy, onClick = onToggleFollow),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (followed) Icons.Rounded.Check else Icons.Rounded.Add,
                    contentDescription = null,
                    tint = btnFg,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = when {
                        followed && mutual -> "互相关注"
                        followed -> "已关注 · 点击取消"
                        else -> "关注"
                    },
                    color = btnFg,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun HeaderStat(label: String, value: Long?, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = if (value == null) "—" else BiliApi.formatCount(value),
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(1.dp))
        Text(text = label, color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp)
    }
}

private fun friendlyError(e: Exception): String {
    return if (e is BiliException && (e.code == -352 || e.code == -799 || e.code == -412 || e.code == -509)) {
        "该 UP 主的投稿暂时不可见（${e.message}），请稍后重试"
    } else {
        e.message ?: "加载失败"
    }
}
