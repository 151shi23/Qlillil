package com.qlillil.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qlillil.app.BiliApi
import com.qlillil.app.FeedItem
import com.qlillil.app.ImageLoader
import com.qlillil.app.UserItem

@Composable
fun NetImage(
    url: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val bmp by produceState<Bitmap?>(initialValue = null, key1 = url) {
        value = ImageLoader.load(url)
    }
    Box(modifier = modifier.background(Color(0xFFEEF0F2)), contentAlignment = Alignment.Center) {
        val b = bmp
        if (b != null) {
            Image(
                bitmap = b.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = contentScale
            )
        } else {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = TextHint
            )
        }
    }
}

/** 搜索结果行：左封面 16:9，右标题/UP/播放/弹幕。 */
@Composable
fun FeedRow(item: FeedItem, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .background(Color.White)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(modifier = Modifier.size(width = 142.dp, height = 86.dp)) {
            NetImage(
                url = item.pic,
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp))
            )
            if (item.durationText.isNotEmpty()) {
                Text(
                    text = item.durationText,
                    color = Color.White,
                    fontSize = 10.sp,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .background(Color(0x99000000), RoundedCornerShape(4.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                color = TextMain,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 19.sp
            )
            Spacer(Modifier.height(6.dp))
            Text("UP · ${item.author}", color = TextHint, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.PlayCircleOutline, null, modifier = Modifier.size(13.dp), tint = TextHint)
                Spacer(Modifier.width(2.dp))
                Text(BiliApi.formatCount(item.view), color = TextHint, fontSize = 11.sp)
                Spacer(Modifier.width(10.dp))
                Icon(Icons.Rounded.Subtitles, null, modifier = Modifier.size(13.dp), tint = TextHint)
                Spacer(Modifier.width(2.dp))
                Text(BiliApi.formatCount(item.danmaku), color = TextHint, fontSize = 11.sp)
            }
        }
    }
}

/** 双列网格卡片：16:9 封面 + 时长角标 + 标题两行 + UP + 播放/弹幕；已离线缓存时左上角显示标记。 */
@Composable
fun VideoCard(item: FeedItem, onClick: () -> Unit, modifier: Modifier = Modifier, cached: Boolean = false) {
    Column(
        modifier = modifier
            .shadow(2.dp, RoundedCornerShape(12.dp))
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White)
            .clickable(onClick = onClick)
    ) {
        Box(modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
            NetImage(url = item.pic, modifier = Modifier.fillMaxSize())
            // 底部渐变，让角标在任何封面上都清晰
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(34.dp)
                    .background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            listOf(Color.Transparent, Color(0x66000000))
                        )
                    )
            )
            if (cached) {
                Text(
                    text = "已缓存",
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(5.dp)
                        .background(Color(0xCC000000), RoundedCornerShape(4.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
            if (item.durationText.isNotEmpty()) {
                Text(
                    text = item.durationText,
                    color = Color.White,
                    fontSize = 10.sp,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(5.dp)
                        .background(Color(0x99000000), RoundedCornerShape(4.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        }
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)) {
            Text(
                text = item.title,
                color = TextMain,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                minLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 17.sp
            )
            Spacer(Modifier.height(5.dp))
            Text(
                text = "UP · ${item.author}",
                color = TextSub,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.PlayCircleOutline, null, modifier = Modifier.size(12.dp), tint = TextHint)
                Spacer(Modifier.width(2.dp))
                Text(BiliApi.formatCount(item.view), color = TextHint, fontSize = 10.sp)
                Spacer(Modifier.width(8.dp))
                Icon(Icons.Rounded.Subtitles, null, modifier = Modifier.size(12.dp), tint = TextHint)
                Spacer(Modifier.width(2.dp))
                Text(BiliApi.formatCount(item.danmaku), color = TextHint, fontSize = 10.sp)
            }
        }
    }
}

/** 用户 / 创作者搜索结果行：头像 + 昵称 + 等级 + 认证 + 签名 + 粉丝/投稿。 */
@Composable
fun UserRow(user: UserItem, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .background(Color.White)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top
    ) {
        NetImage(url = user.face, modifier = Modifier.size(52.dp).clip(CircleShape))
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = user.uname,
                    color = TextMain,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "LV${user.level}",
                    color = BiliPink,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .background(BiliPinkSoft, RoundedCornerShape(4.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
            if (user.verifiedDesc.isNotEmpty()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "✓ ${user.verifiedDesc}",
                    color = BiliPink,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = user.sign.ifEmpty { "这个人很神秘，什么都没写" },
                color = TextHint,
                fontSize = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 16.sp
            )
            Spacer(Modifier.height(5.dp))
            Text(
                text = "粉丝 ${BiliApi.formatCount(user.fans)}  ·  投稿 ${BiliApi.formatCount(user.videos)}",
                color = TextSub,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
fun LoadingBox(modifier: Modifier = Modifier, color: Color = BiliPink) {
    Box(modifier = modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = color, strokeWidth = 3.dp, modifier = Modifier.size(28.dp))
    }
}

@Composable
fun ErrorBox(
    message: String,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    textColor: Color = TextSub
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(text = message, color = textColor, fontSize = 13.sp)
        if (onRetry != null) {
            Spacer(Modifier.height(12.dp))
            Button(onClick = onRetry, shape = RoundedCornerShape(20.dp)) {
                Text("重试")
            }
        }
    }
}
