package com.qlillil.app.ui

import android.widget.Toast
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DynamicFeed
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qlillil.app.BiliApi
import com.qlillil.app.FeedItem
import com.qlillil.app.VideoCache
import kotlinx.coroutines.launch

private const val REFRESH_COOLDOWN_MS = 2500L
private const val LOAD_MORE_COOLDOWN_MS = 1200L

/**
 * 首页推荐：双列网格（不再自动播放视频流），用户自己挑着看。
 * 支持顶栏刷新 + 下拉刷新（2.5 秒冷却去抖）、滑到底自动加载下一批（1.2 秒冷却、防重入），
 * 每批 20 条、按 bvid 去重；首屏缓存 10 分钟，主动刷新才回源；只在点击卡片时才请求详情/取流/弹幕。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    api: BiliApi,
    onOpen: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDynamic: () -> Unit
) {
    SystemBarStyle(light = true)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val feed = remember { mutableStateListOf<FeedItem>() }
    var loading by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var freshIdx by remember { mutableIntStateOf(1) }
    var end by remember { mutableStateOf(false) }
    var retryTick by remember { mutableIntStateOf(0) }
    var lastRefreshAt by remember { mutableLongStateOf(0L) }
    var lastLoadMoreAt by remember { mutableLongStateOf(0L) }

    val gridState = rememberLazyGridState()
    val vc = remember { VideoCache.get(context) }
    val cacheVer = vc.version

    fun loadFirst(isRefresh: Boolean) {
        if (refreshing) return
        if (!isRefresh && loading) return
        val now = System.currentTimeMillis()
        if (isRefresh) {
            if (now - lastRefreshAt < REFRESH_COOLDOWN_MS) {
                Toast.makeText(context, "刷新太快了，稍等一下", Toast.LENGTH_SHORT).show()
                return
            }
            lastRefreshAt = now
            refreshing = true
        } else {
            loading = true
        }
        error = null
        scope.launch {
            // 首次进入/翻页走缓存优先；主动刷新（顶栏或下拉）强制回源，失败退回旧缓存
            runCatching { api.rcmd(1, forceRefresh = isRefresh) }
                .onSuccess { list ->
                    val items = list.distinctBy { it.bvid }
                    if (items.isNotEmpty()) {
                        feed.clear()
                        feed.addAll(items)
                        freshIdx = 2
                        end = false
                        if (isRefresh) runCatching { gridState.scrollToItem(0) }
                        // 自动预缓存：仅在用户开启且满足网络条件时，缓存首页前 3 个（480P 省流量）
                        if (vc.autoCache() && (!vc.wifiOnly() || vc.isWifi())) {
                            items.take(3).forEach { it ->
                                runCatching { vc.enqueue(api, it.bvid, 32, it.title, "480P") }
                            }
                        }
                    } else if (feed.isEmpty()) {
                        error = "暂时没有推荐视频，请稍后重试"
                    }
                }
                .onFailure { e ->
                    if (feed.isEmpty()) error = e.message ?: "推荐加载失败"
                    else Toast.makeText(context, e.message ?: "刷新失败", Toast.LENGTH_SHORT).show()
                }
            loading = false
            refreshing = false
        }
    }

    fun loadMore() {
        if (loading || refreshing || loadingMore || end || feed.isEmpty()) return
        val now = System.currentTimeMillis()
        if (now - lastLoadMoreAt < LOAD_MORE_COOLDOWN_MS) return
        lastLoadMoreAt = now
        loadingMore = true
        scope.launch {
            runCatching { api.rcmd(freshIdx) }
                .onSuccess { list ->
                    val existing = feed.mapTo(HashSet()) { it.bvid }
                    val add = list.filter { existing.add(it.bvid) }
                    if (add.isNotEmpty()) feed.addAll(add)
                    if (list.isEmpty()) end = true
                    freshIdx += 1
                }
                .onFailure { Toast.makeText(context, it.message ?: "加载失败", Toast.LENGTH_SHORT).show() }
            loadingMore = false
        }
    }

    LaunchedEffect(retryTick) {
        if (feed.isEmpty()) loadFirst(false)
    }

    val nearEnd by remember {
        derivedStateOf {
            val info = gridState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 5
        }
    }

    LaunchedEffect(nearEnd, feed.size) {
        if (nearEnd && feed.isNotEmpty()) loadMore()
    }

    val backdrop = rememberGlassBackdrop()
    Box(modifier = Modifier.fillMaxSize().background(BgGray)) {
        // SOURCE：内容层，必须与玻璃顶栏互为兄弟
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
            PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = { loadFirst(true) },
            modifier = Modifier.fillMaxSize()
        ) {
            when {
                feed.isEmpty() && error != null -> ErrorBox(
                    message = error ?: "",
                    onRetry = { retryTick += 1 },
                    modifier = Modifier.fillMaxSize()
                )
                feed.isEmpty() -> LoadingBox(Modifier.fillMaxSize())
                else -> LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    state = gridState,
                    modifier = Modifier.fillMaxSize().navigationBarsPadding(),
                    contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    itemsIndexed(feed, key = { _, it -> it.bvid }) { _, item ->
                        val cached = remember(cacheVer, item.bvid) { vc.isCached(item.bvid) }
                        VideoCard(item = item, onClick = { onOpen(item.bvid) }, cached = cached)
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
                                    lastLoadMoreAt = 0L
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

        // SURFACE：玻璃顶栏（与内容层兄弟，不与内容互为祖先）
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
            Text("推荐", color = TextMain, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(6.dp))
            Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(BiliPink))
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onOpenDynamic) {
                Icon(Icons.Rounded.DynamicFeed, contentDescription = "动态", tint = TextMain)
            }
            IconButton(onClick = { loadFirst(true) }, enabled = !refreshing && !loading) {
                Icon(
                    Icons.Rounded.Refresh,
                    contentDescription = "刷新",
                    tint = if (refreshing || loading) TextHint else TextMain
                )
            }
            IconButton(onClick = onOpenSearch) {
                Icon(Icons.Rounded.Search, contentDescription = "搜索", tint = TextMain)
            }
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Rounded.Settings, contentDescription = "设置", tint = TextMain)
            }
        }
    }
}
}
