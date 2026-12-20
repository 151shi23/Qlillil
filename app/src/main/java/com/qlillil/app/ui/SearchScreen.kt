package com.qlillil.app.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qlillil.app.BiliApi
import com.qlillil.app.FeedItem
import com.qlillil.app.UserItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.json.JSONArray

private const val SEARCH_COOLDOWN_MS = 500L
private const val SEARCH_HISTORY_MAX = 8

/** 内置热门关键词：无网络依赖，点击即搜。 */
private val HOT_KEYWORDS = listOf("原神", "搞笑", "音乐", "游戏", "美食", "科技", "生活", "动画", "教程", "旅行")

private fun loadSearchHistory(context: Context): List<String> {
    val raw = context.getSharedPreferences("qlillil_search", Context.MODE_PRIVATE)
        .getString("history", "").orEmpty()
    if (raw.isEmpty()) return emptyList()
    return runCatching {
        val arr = JSONArray(raw)
        (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotEmpty() }
    }.getOrDefault(emptyList())
}

private fun saveSearchKeyword(context: Context, kw: String): List<String> {
    val current = loadSearchHistory(context).toMutableList()
    current.remove(kw)
    current.add(0, kw)
    val out = current.take(SEARCH_HISTORY_MAX)
    context.getSharedPreferences("qlillil_search", Context.MODE_PRIVATE).edit()
        .putString("history", JSONArray(out).toString()).apply()
    return out
}

private fun clearSearchHistory(context: Context): List<String> {
    context.getSharedPreferences("qlillil_search", Context.MODE_PRIVATE).edit()
        .remove("history").apply()
    return emptyList()
}

/**
 * 搜索页：视频 / 用户（创作者）两个分类，手动提交 + 手动「加载更多」分页，
 * 同一关键词 500ms 内不重复请求，新搜索会取消未完成的旧请求（对服务器友好）。
 */
@Composable
fun SearchScreen(
    api: BiliApi,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
    onOpenUser: (Long, String) -> Unit
) {
    SystemBarStyle(light = true)
    val context = LocalContext.current
    var history by remember { mutableStateOf(loadSearchHistory(context)) }
    var query by remember { mutableStateOf("") }
    var tab by remember { mutableIntStateOf(0) } // 0 = 视频，1 = 用户 / 创作者
    val videos = remember { mutableStateListOf<FeedItem>() }
    val users = remember { mutableStateListOf<UserItem>() }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var page by remember { mutableIntStateOf(1) }
    var end by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf(false) }
    var searchedKw by remember { mutableStateOf("") }
    var lastRequestAt by remember { mutableLongStateOf(0L) }
    var searchJob by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current

    fun doSearch(reset: Boolean, forTab: Int = tab, kw: String = query.trim(), force: Boolean = false) {
        if (kw.isEmpty()) return
        if (!force) {
            if (loading) return
            if (System.currentTimeMillis() - lastRequestAt < SEARCH_COOLDOWN_MS) return
        }
        lastRequestAt = System.currentTimeMillis()
        searchJob?.cancel()
        searchJob = scope.launch {
            keyboard?.hide()
            loading = true
            error = null
            val targetPage = if (reset) 1 else page + 1
            if (reset) {
                videos.clear()
                users.clear()
                page = 1
                end = false
                searched = true
                searchedKw = kw
                history = saveSearchKeyword(context, kw)
            }
            try {
                if (forTab == 0) {
                    val list = api.search(kw, targetPage)
                    if (list.isEmpty()) end = true else {
                        videos.addAll(list)
                        page = targetPage
                    }
                } else {
                    val list = api.searchUsers(kw, targetPage)
                    if (list.isEmpty()) end = true else {
                        users.addAll(list)
                        page = targetPage
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: "搜索失败"
            } finally {
                loading = false
            }
        }
    }

    fun switchTab(t: Int) {
        if (tab == t) return
        tab = t
        if (searched && searchedKw.isNotEmpty()) {
            doSearch(reset = true, forTab = t, kw = searchedKw, force = true)
        }
    }

    val currentEmpty = if (tab == 0) videos.isEmpty() else users.isEmpty()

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
        Spacer(modifier = Modifier.statusBarsPadding().padding(vertical = 6.dp).height(52.dp))

        Row(modifier = Modifier.fillMaxWidth().background(Color.White)) {
            SearchTab(label = "视频", selected = tab == 0, modifier = Modifier.weight(1f)) { switchTab(0) }
            SearchTab(label = "用户 / 创作者", selected = tab == 1, modifier = Modifier.weight(1f)) { switchTab(1) }
        }
        HorizontalDivider(color = DividerGray, thickness = 0.5.dp)

        if (!searched) {
            KeywordSection(
                history = history,
                onPick = { kw ->
                    query = kw
                    doSearch(reset = true, forTab = tab, kw = kw, force = true)
                },
                onClearHistory = { history = clearSearchHistory(context) }
            )
        }

        when {
            loading && currentEmpty -> LoadingBox(Modifier.fillMaxSize())
            error != null && currentEmpty -> ErrorBox(
                message = error ?: "",
                onRetry = { doSearch(reset = true, forTab = tab, kw = searchedKw.ifEmpty { query.trim() }, force = true) },
                modifier = Modifier.fillMaxSize()
            )
            !searched -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("点击上方关键词，或输入关键词搜索", color = TextHint, fontSize = 13.sp)
            }
            tab == 0 && videos.isEmpty() && !loading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("没有找到相关视频", color = TextHint, fontSize = 13.sp)
            }
            tab == 1 && users.isEmpty() && !loading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("没有找到相关用户", color = TextHint, fontSize = 13.sp)
            }
            tab == 0 -> LazyColumn(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
                itemsIndexed(videos, key = { _, it -> it.bvid }) { index, item ->
                    FeedRow(item = item, onClick = { onOpen(item.bvid) })
                    if (index < videos.size - 1) {
                        HorizontalDivider(color = DividerGray, thickness = 0.5.dp, modifier = Modifier.padding(start = 164.dp))
                    }
                }
                item { SearchFooter(loading = loading, end = end, onMore = { doSearch(false) }) }
            }
            else -> LazyColumn(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
                itemsIndexed(users, key = { _, it -> it.mid }) { index, user ->
                    UserRow(user = user, onClick = { onOpenUser(user.mid, user.uname) })
                    if (index < users.size - 1) {
                        HorizontalDivider(color = DividerGray, thickness = 0.5.dp, modifier = Modifier.padding(start = 76.dp))
                    }
                }
                item { SearchFooter(loading = loading, end = end, onMore = { doSearch(false) }) }
            }
        }
        }

        // SURFACE：玻璃搜索栏
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .height(52.dp)
                .glassSurface(backdrop, RoundedCornerShape(24.dp), bar = true)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = TextMain)
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.weight(1f).padding(end = 4.dp),
                placeholder = { Text("搜索视频 / 用户 / UP主", color = TextHint, fontSize = 14.sp) },
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = BiliPink,
                    unfocusedBorderColor = Color.Transparent,
                    focusedContainerColor = Color(0x33FFFFFF),
                    unfocusedContainerColor = Color(0x33FFFFFF)
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { doSearch(true) }),
                trailingIcon = {
                    IconButton(onClick = { doSearch(true) }) {
                        Icon(Icons.Rounded.Search, contentDescription = "搜索", tint = BiliPink)
                    }
                }
            )
        }
    }
}

@Composable
private fun SearchTab(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier = modifier.clickable(onClick = onClick).padding(top = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            color = if (selected) BiliPink else TextSub,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .width(24.dp)
                .height(2.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(if (selected) BiliPink else Color.Transparent)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KeywordSection(
    history: List<String>,
    onPick: (String) -> Unit,
    onClearHistory: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.White)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        if (history.isNotEmpty()) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("搜索历史", color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onClearHistory) {
                    Text("清空", color = TextHint, fontSize = 12.sp)
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                history.forEach { kw -> KeywordChip(text = kw, onClick = { onPick(kw) }) }
            }
            Spacer(Modifier.height(10.dp))
        }
        Text("热门关键词", color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            HOT_KEYWORDS.forEach { kw -> KeywordChip(text = kw, onClick = { onPick(kw) }) }
        }
    }
}

@Composable
private fun KeywordChip(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        color = TextSub,
        fontSize = 12.sp,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFFF6F7F8))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    )
}

@Composable
private fun SearchFooter(loading: Boolean, end: Boolean, onMore: () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
        when {
            loading -> Text("加载中…", color = TextHint, fontSize = 12.sp)
            end -> Text("— 没有更多了 —", color = TextHint, fontSize = 12.sp)
            else -> TextButton(onClick = onMore) {
                Text("加载更多", color = BiliPink, fontWeight = FontWeight.Medium)
            }
        }
    }
}
