package com.qlillil.app

data class User(
    val mid: Long,
    val uname: String,
    val face: String,
    val isLogin: Boolean
)

/** 推荐流 / 搜索结果 / 播放流共用的视频条目。 */
data class FeedItem(
    val bvid: String,
    val title: String,
    val pic: String,
    val author: String,
    val durationText: String = "",
    val view: Long = 0L,
    val like: Long = 0L,
    val danmaku: Long = 0L
)

/** 搜索结果里的用户 / 创作者（UP 主）。 */
data class UserItem(
    val mid: Long,
    val uname: String,
    val face: String,
    val sign: String,
    val fans: Long,
    val videos: Long,
    val level: Int,
    val verifiedDesc: String = ""
)

/** 创作者名片（x/web-interface/card）。 */
data class UserCard(
    val mid: Long,
    val name: String,
    val face: String,
    val sign: String,
    val level: Int,
    val fans: Long,
    val archiveCount: Long,
    val likeNum: Long,
    val verifiedDesc: String = ""
)

data class VideoPage(
    val cid: Long,
    val page: Int,
    val part: String,
    val duration: Long
)

data class VideoDetail(
    val bvid: String,
    val aid: Long,
    val cid: Long,
    val title: String,
    val desc: String,
    val ownerName: String,
    val ownerMid: Long,
    val view: Long,
    val danmaku: Long,
    val reply: Long,
    val like: Long,
    val coin: Long,
    val favorite: Long,
    val share: Long,
    val duration: Long,
    val pages: List<VideoPage>,
    val ownerFace: String = ""
)

data class PlayInfo(
    val url: String,
    val quality: Int,
    val accept: List<Pair<Int, String>>,
    /** 全部分段地址（durl 顺序），离线缓存按顺序下载拼接；在线播放只用 url。 */
    val urls: List<String> = emptyList()
)

data class DmItem(
    val id: Long,
    val progressMs: Long,
    val mode: Int,
    val color: Int,
    val content: String,
    val weight: Int
)

data class ReplyItem(
    val rpid: Long,
    val uname: String,
    val avatar: String,
    val message: String,
    val like: Int,
    val ctime: Long,
    val rcount: Int
)

data class ReplyPage(
    val items: List<ReplyItem>,
    val nextOffset: String?,
    val isEnd: Boolean
)

/** 动态作者信息（modules.module_author）。 */
data class DynamicAuthor(
    val mid: Long,
    val name: String,
    val face: String,
    val pubTs: Long
)

/** 动态里携带的视频（module_dynamic.major.archive）。 */
data class DynamicVideo(
    val bvid: String,
    val aid: Long,
    val title: String,
    val pic: String,
    val desc: String,
    val durationText: String
)

/** 动态互动计数（modules.module_stat）。 */
data class DynamicStat(
    val like: Long,
    val comment: Long,
    val forward: Long,
    val liked: Boolean = false
)

/** 一条动态（x/polymer/web-dynamic/v1/feed/all 的 items[]）。 */
data class DynamicItem(
    val id: String,
    val type: String,
    val author: DynamicAuthor,
    val text: String,
    val video: DynamicVideo?,
    val stat: DynamicStat
)

data class DynamicPage(
    val items: List<DynamicItem>,
    val offset: String?,
    val hasMore: Boolean
)

data class QrCodeInfo(
    val url: String,
    val key: String
)

data class QrPollResult(
    val code: Int,
    val message: String
)
