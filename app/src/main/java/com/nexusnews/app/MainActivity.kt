package com.nexusnews.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.text.Html
import android.util.Xml
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

private data class FeedSource(val name: String, val url: String, val color: Color)
private data class NewsItem(
    val title: String, val link: String, val description: String,
    val published: String, val image: String?, val source: String
)
private data class ArticleBody(val text: String, val image: String?)
private val sources = listOf(
    FeedSource("BBC فارسی", "https://feeds.bbci.co.uk/persian/rss.xml", Color(0xFFE84A58)),
    FeedSource("صدای آمریکا", "https://ir.voanews.com/api/zbtpil-vomx-tpeqiyp", Color(0xFF4D9BFF)),
    FeedSource("ایران اینترنشنال", "https://www.iranintl.com/feed", Color(0xFFFF9F43))
)
private data class LiveChannel(val name: String, val url: String, val color: Color, val detail: String, val fallbackUrl: String? = null)
private val liveChannels = listOf(
    LiveChannel("BBC فارسی", "https://www.bbc.com/persian/watch/bbc_persian_tv/live", Color(0xFFE84A58), "پخش زنده رسمی BBC Persian TV"),
    LiveChannel("VOA فارسی", "https://ir.voanews.com/live/video/86", Color(0xFF4D9BFF), "پخش زنده رسمی صدای آمریکا"),
    LiveChannel("ایران اینترنشنال", "https://www.iranintl.com/fa/live", Color(0xFFFF9F43), "پخش زنده رسمی ایران اینترنشنال")
)
private val radioChannels = listOf(
    LiveChannel("BBC World Service", "https://www.bbc.com/audio/live/bbc_world_service", Color(0xFFE84A58), "رادیوی زنده رسمی بی‌بی‌سی به زبان انگلیسی"),
    LiveChannel("رادیو صدای آمریکا", "https://ir.voanews.com/live/audio/55", Color(0xFF4D9BFF), "پخش صوتی زنده رسمی VOA فارسی"),
    LiveChannel("رادیو ایران اینترنشنال", "https://www.iranintl.com/fa/radio", Color(0xFFFF9F43), "صفحه رسمی پخش زنده رادیو ایران اینترنشنال")
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(10, 15, 30)
        window.navigationBarColor = android.graphics.Color.rgb(10, 15, 30)
        setContent { NexusNewsApp() }
    }
}

@Composable
private fun NexusNewsApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var news by remember { mutableStateOf<List<NewsItem>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var tab by remember { mutableIntStateOf(0) }
    var filter by remember { mutableStateOf("همه") }
    var ageFilter by remember { mutableStateOf("همه") }
    var query by remember { mutableStateOf("") }
    var selectedArticle by remember { mutableStateOf<NewsItem?>(null) }
    var selectedLive by remember { mutableStateOf<LiveChannel?>(null) }
    var savedLinks by remember { mutableStateOf(loadSavedLinks(context)) }

    suspend fun refresh() {
        loading = true
        error = null
        try {
            news = loadAllFeeds()
            if (news.isEmpty()) error = "در حال حاضر خبری از فیدها دریافت نشد. اتصال اینترنت را بررسی کنید."
        } catch (_: Exception) {
            error = "دریافت خبرها ناموفق بود. برای تلاش دوباره صفحه را تازه‌سازی کنید."
        } finally { loading = false }
    }

    LaunchedEffect(Unit) {
        refresh()
        while (true) {
            delay(5 * 60 * 1000L)
            refresh()
        }
    }

    fun toggleSaved(item: NewsItem) {
        val next = savedLinks.toMutableSet()
        if (next.contains(item.link)) next.remove(item.link) else next.add(item.link)
        savedLinks = next
        context.getSharedPreferences("nexus_news", Context.MODE_PRIVATE)
            .edit().putStringSet("saved_links", next).apply()
    }

    BackHandler(enabled = selectedArticle != null || selectedLive != null) {
        if (selectedArticle != null) selectedArticle = null else selectedLive = null
    }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Color(0xFF91B7FF), secondary = Color(0xFF7DE2D1),
        background = Color(0xFF0A0F1E), surface = Color(0xFF151D31),
        onBackground = Color(0xFFF3F6FF), onSurface = Color(0xFFF3F6FF)
    )) {
        CompositionLocalProvider(
            LocalLayoutDirection provides LayoutDirection.Rtl,
            LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = FontFamily(Font(R.font.vazirmatn, FontWeight.Normal), Font(R.font.vazirmatn, FontWeight.Medium), Font(R.font.vazirmatn, FontWeight.Bold)))
        ) {
        Box(Modifier.fillMaxSize()) {
            AppBackdrop()
            when {
                selectedArticle != null -> ArticleScreen(
                    item = selectedArticle!!,
                    saved = savedLinks.contains(selectedArticle!!.link),
                    onBack = { selectedArticle = null },
                    onSave = { toggleSaved(selectedArticle!!) }
                )
                selectedLive != null -> LivePlayerScreen(
                    channel = selectedLive!!, onBack = { selectedLive = null }
                )
                else -> Scaffold(
                    containerColor = Color.Transparent,
                    bottomBar = {
                        NavigationBar(containerColor = Color(0xE610172A)) {
                            NavigationBarItem(tab == 0, { tab = 0 }, icon = { Icon(Icons.Outlined.Article, null) }, label = { Text("خبرها") })
                            NavigationBarItem(tab == 1, { tab = 1 }, icon = { Icon(Icons.Outlined.LiveTv, null) }, label = { Text("پخش زنده") })
                            NavigationBarItem(tab == 2, { tab = 2 }, icon = { Icon(Icons.Outlined.Radio, null) }, label = { Text("رادیو") })
                            NavigationBarItem(tab == 3, { tab = 3 }, icon = { Icon(Icons.Outlined.BookmarkBorder, null) }, label = { Text("ذخیره‌شده") })
                        }
                    }
                ) { padding ->
                    when (tab) {
                        0 -> NewsScreen(
                            Modifier.padding(padding), news, loading, error, filter, ageFilter, query, savedLinks,
                            { filter = it }, { ageFilter = it }, { query = it }, { scope.launch { refresh() } },
                            { selectedArticle = it }, { toggleSaved(it) }
                        )
                        1 -> LiveChannelsScreen(Modifier.padding(padding)) { selectedLive = it }
                        2 -> LiveChannelsScreen(Modifier.padding(padding), "رادیو زنده", "پخش صوتی رسمی شبکه‌ها", radioChannels) { selectedLive = it }
                        else -> NewsScreen(
                            Modifier.padding(padding), news.filter { savedLinks.contains(it.link) },
                            false, if (savedLinks.isEmpty()) "هنوز خبری ذخیره نکرده‌اید." else null,
                            "همه", "همه", query, savedLinks, {}, {}, { query = it },
                            { scope.launch { refresh() } }, { selectedArticle = it },
                            { toggleSaved(it) }, true
                        )
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun AppBackdrop() {
    Box(Modifier.fillMaxSize().background(Brush.linearGradient(
        listOf(Color(0xFF090E1B), Color(0xFF101A31), Color(0xFF11152A))
    ))) {
        Box(Modifier.align(Alignment.TopEnd).padding(top = 80.dp).offset(x = 90.dp)
            .size(260.dp).background(Color(0x223D77C9), CircleShape))
        Box(Modifier.align(Alignment.BottomStart).padding(bottom = 100.dp).offset(x = (-110).dp)
            .size(280.dp).background(Color(0x2225A995), CircleShape))
    }
}

@Composable
private fun GlassCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(24.dp))
            .background(Brush.verticalGradient(listOf(Color(0xCC202B43), Color(0xAA151E32))))
            .border(BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)), RoundedCornerShape(24.dp))
            .padding(14.dp),
        content = content
    )
}

@Composable
private fun NewsScreen(
    modifier: Modifier, news: List<NewsItem>, loading: Boolean, error: String?,
    filter: String, ageFilter: String, query: String, savedLinks: Set<String>,
    onFilter: (String) -> Unit, onAgeFilter: (String) -> Unit, onQuery: (String) -> Unit, onRefresh: () -> Unit,
    onOpen: (NewsItem) -> Unit, onSave: (NewsItem) -> Unit, savedMode: Boolean = false
) {
    val filters = listOf("همه") + sources.map { it.name }
    val visible = news.filter { item ->
        (filter == "همه" || item.source == filter) &&
            (ageFilter == "همه" || (parseDate(item.published) > 0L && System.currentTimeMillis() - parseDate(item.published) <= ageMillis(ageFilter))) &&
            (query.isBlank() || item.title.contains(query, true) || item.description.contains(query, true))
    }
    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 18.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("NEXUS", color = Color(0xFF9FC4FF), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                Text(if (savedMode) "خبرهای ذخیره‌شده" else "خبرها در یک نگاه", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold)
                Text("سه منبع خبری • یک جریان", color = Color(0xFF9EABC4), fontSize = 12.sp)
            }
            IconButton(onClick = onRefresh, enabled = !loading) {
                if (loading) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = Color(0xFF9FC4FF))
                else Icon(Icons.Outlined.Refresh, "تازه‌سازی", tint = Color(0xFFB9D2FF))
            }
        }
        OutlinedTextField(
            value = query, onValueChange = onQuery, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            placeholder = { Text("جست‌وجو در تیتر و متن خبر...", color = Color(0xFF8290AA)) },
            leadingIcon = { Icon(Icons.Outlined.Search, null, tint = Color(0xFF9FC4FF)) },
            singleLine = true, shape = RoundedCornerShape(18.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Color(0x55212D45), unfocusedContainerColor = Color(0x44212D45),
                focusedBorderColor = Color(0x779FC4FF), unfocusedBorderColor = Color(0x337F91B3),
                focusedTextColor = Color.White, unfocusedTextColor = Color.White
            )
        )
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            filters.forEach { label ->
                FilterChip(
                    selected = filter == label, onClick = { onFilter(label) }, label = { Text(label) },
                    leadingIcon = if (filter == label) ({ Icon(Icons.Outlined.Tune, null, Modifier.size(16.dp)) }) else null
                )
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            listOf("یک ساعت", "۲۴ ساعت", "یک هفته", "یک ماه", "سه ماه", "شش ماه", "یک سال", "همه").forEach { label ->
                FilterChip(selected = ageFilter == label, onClick = { onAgeFilter(label) }, label = { Text(label, fontSize = 11.sp) })
            }
        }
        if (loading && news.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = Color(0xFF9FC4FF))
                    Spacer(Modifier.height(12.dp))
                    Text("در حال دریافت تازه‌ترین خبرها...", color = Color(0xFFB6C2D8))
                }
            }
        } else if (error != null && visible.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f).padding(24.dp), contentAlignment = Alignment.Center) {
                GlassCard(Modifier.fillMaxWidth()) {
                    Text(error, color = Color(0xFFDCE6FA), fontSize = 14.sp)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = onRefresh) { Text("تلاش دوباره") }
                }
            }
        } else if (visible.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text("خبری مطابق جست‌وجوی شما پیدا نشد.", color = Color(0xFFB6C2D8))
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (savedMode) "نشان‌شده‌ها" else "آخرین به‌روزرسانی‌ها", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        Text("${visible.size} خبر", color = Color(0xFF9CAAC2), fontSize = 12.sp)
                    }
                }
                items(visible, key = { it.link }) { item ->
                    NewsCard(item, savedLinks.contains(item.link), { onOpen(item) }, { onSave(item) })
                }
            }
        }
    }
}

@Composable
private fun NewsCard(item: NewsItem, saved: Boolean, onOpen: () -> Unit, onSave: () -> Unit) {
    val scope = rememberCoroutineScope()
    var showSummary by remember { mutableStateOf(false) }
    var summarizing by remember { mutableStateOf(false) }
    var summaryText by remember { mutableStateOf("") }
    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(sourceColor(item.source)))
            Spacer(Modifier.width(7.dp))
            Text(item.source, color = sourceColor(item.source), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Text(item.published.ifBlank { "تازه" }, color = Color(0xFF8F9DB6), fontSize = 10.sp, maxLines = 1)
            IconButton(onClick = {
                scope.launch {
                    summarizing = true
                    val articleText = withContext(Dispatchers.IO) {
                        runCatching { fetchArticleBody(item.link, item.description, item.image).text }.getOrDefault(item.description)
                    }
                    summaryText = createSmartSummary(item.title, articleText)
                    summarizing = false
                    showSummary = true
                }
            }, modifier = Modifier.size(34.dp), enabled = !summarizing) {
                if (summarizing) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Color(0xFF9FC4FF))
                else Icon(Icons.Outlined.AutoAwesome, "خلاصه هوشمند", tint = Color(0xFF7DE2D1), modifier = Modifier.size(19.dp))
            }
            IconButton(onClick = onSave, modifier = Modifier.size(34.dp)) {
                Icon(if (saved) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder, null, tint = Color(0xFFB9D2FF), modifier = Modifier.size(19.dp))
            }
        }
        if (!item.image.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            AsyncImage(model = item.image, contentDescription = item.title, modifier = Modifier.fillMaxWidth().height(178.dp).clip(RoundedCornerShape(16.dp)))
        }
        Spacer(Modifier.height(10.dp))
        Column(Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
            Text(item.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, lineHeight = 25.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (item.description.isNotBlank()) {
                Spacer(Modifier.height(7.dp))
                Text(item.description, color = Color(0xFFB8C3D7), fontSize = 13.sp, lineHeight = 21.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onOpen) {
                Text("مطالعه خبر", color = Color(0xFF9FC4FF))
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Outlined.OpenInNew, null, tint = Color(0xFF9FC4FF), modifier = Modifier.size(15.dp))
            }
            Spacer(Modifier.weight(1f))
            Text("مشاهده در منبع اصلی", color = Color(0xFF7787A5), fontSize = 10.sp)
        }
    }
    if (showSummary) {
        AlertDialog(
            onDismissRequest = { showSummary = false },
            title = { Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.AutoAwesome, null, tint = Color(0xFF7DE2D1))
                Spacer(Modifier.width(8.dp))
                Text("خلاصه هوشمند خبر")
            } },
            text = { Text(summaryText, color = Color(0xFFE0E7F4), lineHeight = 25.sp) },
            confirmButton = { TextButton(onClick = { showSummary = false }) { Text("بستن") } },
            containerColor = Color(0xFF18233A),
            titleContentColor = Color.White
        )
    }
}

@Composable
private fun LiveChannelsScreen(
    modifier: Modifier, title: String = "پخش زنده شبکه‌ها",
    subtitle: String = "ورود مستقیم به پخش رسمی هر شبکه",
    channels: List<LiveChannel> = liveChannels,
    onSelect: (LiveChannel) -> Unit
) {
    Column(modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 22.dp)) {
            Text("NEXUS • LIVE", color = Color(0xFF9FC4FF), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            Text(title, color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold)
            Text(subtitle, color = Color(0xFF9EABC4), fontSize = 12.sp)
        }
        LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            items(channels) { channel ->
                GlassCard(Modifier.fillMaxWidth().clickable { onSelect(channel) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(54.dp).clip(RoundedCornerShape(17.dp)).background(channel.color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.LiveTv, null, tint = channel.color, modifier = Modifier.size(28.dp))
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(channel.name, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(4.dp))
                            Text(channel.detail, color = Color(0xFF9EABC4), fontSize = 11.sp)
                        }
                        Surface(color = Color(0x33FF4B62), shape = RoundedCornerShape(30.dp)) {
                            Text("LIVE", Modifier.padding(horizontal = 10.dp, vertical = 5.dp), color = Color(0xFFFF8796), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("برای تماشای پخش رسمی لمس کنید", color = Color(0xFF9FC4FF), fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun ArticleScreen(item: NewsItem, saved: Boolean, onBack: () -> Unit, onSave: () -> Unit) {
    val context = LocalContext.current
    var body by remember(item.link) { mutableStateOf<ArticleBody?>(null) }
    var loading by remember(item.link) { mutableStateOf(true) }
    var failure by remember(item.link) { mutableStateOf<String?>(null) }
    var ttsEngine by remember { mutableStateOf<TextToSpeech?>(null) }
    DisposableEffect(context) {
        val engine = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                engineLanguage@ run { ttsEngine?.language = Locale("fa", "IR") }
            }
        }
        ttsEngine = engine
        onDispose { engine.stop(); engine.shutdown(); ttsEngine = null }
    }
    LaunchedEffect(item.link) {
        loading = true
        failure = null
        try {
            body = withContext(Dispatchers.IO) { fetchArticleBody(item.link, item.description, item.image) }
            if (body?.text.isNullOrBlank()) failure = "متن قابل استخراج نبود؛ نسخه اصلی خبر را باز کنید."
        } catch (_: Exception) {
            failure = "دریافت متن کامل خبر ممکن نشد. نسخه اصلی خبر در دسترس است."
        } finally { loading = false }
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("بازگشت") }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = {
                val speech = body?.text?.takeIf { it.isNotBlank() } ?: item.description
                if (speech.isNotBlank()) ttsEngine?.speak(speech, TextToSpeech.QUEUE_FLUSH, null, "nexus-news")
            }) { Icon(Icons.Outlined.VolumeUp, "خواندن خبر", tint = Color(0xFF7DE2D1)) }
            IconButton(onClick = { ttsEngine?.stop() }) { Icon(Icons.Outlined.Stop, "توقف خواندن", tint = Color(0xFFFF9EAA)) }
            IconButton(onClick = onSave) { Icon(if (saved) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder, null, tint = Color(0xFFB9D2FF)) }
            IconButton(onClick = { openExternal(context, item.link) }) { Icon(Icons.Outlined.OpenInNew, null, tint = Color(0xFFB9D2FF)) }
        }
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(item.source, color = sourceColor(item.source), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(item.title, color = Color.White, fontSize = 22.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold)
                Text(item.published, color = Color(0xFF9EABC4), fontSize = 11.sp)
            }
            if (loading) {
                item { Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Color(0xFF9FC4FF)) } }
            } else {
                if (!body?.image.isNullOrBlank()) {
                    item { AsyncImage(model = body!!.image, contentDescription = item.title, modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp).clip(RoundedCornerShape(18.dp))) }
                }
                if (!failure.isNullOrBlank()) item { Text(failure!!, color = Color(0xFFFFC58C), fontSize = 13.sp) }
                if (!body?.text.isNullOrBlank()) {
                    item { Text(body!!.text, color = Color(0xFFE0E7F4), fontSize = 16.sp, lineHeight = 30.sp) }
                }
                item {
                    GlassCard(Modifier.fillMaxWidth()) {
                        Text("منبع اصلی خبر", color = Color.White, fontWeight = FontWeight.Bold)
                        Text(item.link, color = Color(0xFF9FC4FF), fontSize = 11.sp)
                        TextButton(onClick = { openExternal(context, item.link) }) { Text("بازکردن در وب‌سایت ناشر") }
                    }
                }
            }
        }
    }
}

@Composable
private fun LivePlayerScreen(channel: LiveChannel, onBack: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("بازگشت") }
            Spacer(Modifier.width(8.dp))
            Text(channel.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        }
        GlassCard(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFFF526B)))
                Spacer(Modifier.width(8.dp))
                Text("پخش رسمی شبکه", color = Color(0xFFFF9EAA), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(6.dp))
            Text("پخش از وب‌سایت رسمی شبکه بارگذاری می‌شود. در صورت محدودیت پخش، نسخه جایگزین رسمی را باز کنید.", color = Color(0xFF9EABC4), fontSize = 11.sp)
        }
        AndroidView(
            modifier = Modifier.fillMaxWidth().weight(1f).padding(12.dp).clip(RoundedCornerShape(18.dp)),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    settings.loadsImagesAutomatically = true
                    webViewClient = WebViewClient()
                    webChromeClient = WebChromeClient()
                    loadUrl(channel.url)
                }
            }
        )
        Button(onClick = { openExternal(context, channel.url) }, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp)) {
            Text("بازکردن وب‌سایت رسمی")
        }
        if (channel.fallbackUrl != null) {
            TextButton(onClick = { openExternal(context, channel.fallbackUrl) }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("نسخه جایگزین در یوتیوب رسمی", color = Color(0xFF9FC4FF))
            }
        }
    }
}

private fun fetchArticleBody(link: String, fallback: String, fallbackImage: String?): ArticleBody {
    val document = org.jsoup.Jsoup.connect(link)
        .userAgent("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/131 Mobile Safari/537.36")
        .timeout(18000)
        .get()
    val image = document.selectFirst("meta[property=og:image]")?.attr("content")
        ?.takeIf { it.startsWith("http") }
        ?: document.selectFirst("article img, [itemprop=articleBody] img, .article-body img, .story-body img")?.absUrl("src")
        ?: fallbackImage
    val candidates = listOf("article", "[itemprop=articleBody]", ".article-body", ".story-body", ".article-content", ".content__body", ".body-container")
    var extracted = ""
    for (selector in candidates) {
        val node = document.selectFirst(selector) ?: continue
        node.select("script,style,noscript,nav,aside,form,button,figure figcaption").remove()
        val paragraphs = node.select("p").map { it.text().trim() }.filter { it.length > 35 }
        val text = paragraphs.joinToString("\n\n")
        if (text.length > extracted.length) extracted = text
        if (extracted.length > 500) break
    }
    if (extracted.isBlank()) extracted = fallback
    return ArticleBody(extracted.take(40000), image)
}


private fun createSmartSummary(title: String, rawText: String): String {
    val clean = rawText.replace(Regex("\\s+"), " ").trim()
    if (clean.isBlank()) return "متن کافی برای خلاصه‌سازی در دسترس نیست. لطفاً خبر را از منبع اصلی باز کنید."
    val sentences = clean.split(Regex("(?<=[.!؟])\\s+")).map { it.trim() }
        .filter { it.length in 35..500 }.distinct()
    if (sentences.size <= 2) return clean.take(900)
    val terms = clean.lowercase().split(Regex("[^\\p{L}\\p{N}]+"))
        .filter { it.length > 3 }.groupingBy { it }.eachCount()
    val scored = sentences.mapIndexed { index, sentence ->
        val words = sentence.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length > 3 }
        val score = words.sumOf { (terms[it] ?: 0).coerceAtMost(5) } / (words.size + 1.0) +
            (if (index == 0) 1.2 else 0.0) + (if (sentence.length in 80..260) 0.7 else 0.0)
        sentence to score
    }
    val chosen = scored.sortedByDescending { it.second }.take(3).map { it.first }
    val ordered = sentences.filter { it in chosen }
    return (listOf(title) + ordered).joinToString("\\n\\n").take(1100)
}

private fun ageMillis(label: String): Long = when (label) {
    "یک ساعت" -> 60L * 60 * 1000
    "۲۴ ساعت" -> 24L * 60 * 60 * 1000
    "یک هفته" -> 7L * 24 * 60 * 60 * 1000
    "یک ماه" -> 30L * 24 * 60 * 60 * 1000
    "سه ماه" -> 90L * 24 * 60 * 60 * 1000
    "شش ماه" -> 180L * 24 * 60 * 60 * 1000
    "یک سال" -> 365L * 24 * 60 * 60 * 1000
    else -> Long.MAX_VALUE
}

private fun sourceColor(source: String): Color = sources.firstOrNull { it.name == source }?.color ?: Color(0xFF9FC4FF)
private fun openExternal(context: Context, link: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))) }
}
private fun loadSavedLinks(context: Context): Set<String> =
    context.getSharedPreferences("nexus_news", Context.MODE_PRIVATE).getStringSet("saved_links", emptySet())?.toSet() ?: emptySet()

private suspend fun loadAllFeeds(): List<NewsItem> = withContext(Dispatchers.IO) {
    val batches = sources.map { source -> async { runCatching { fetchFeed(source) }.getOrDefault(emptyList()) } }.awaitAll()
    batches.flatten().distinctBy { it.link }.sortedByDescending { parseDate(it.published) }
}

private fun fetchFeed(source: FeedSource): List<NewsItem> {
    val connection = URL(source.url).openConnection() as HttpURLConnection
    connection.connectTimeout = 15000
    connection.readTimeout = 15000
    connection.setRequestProperty("User-Agent", "NexusNews/1.0 (Android RSS reader)")
    connection.setRequestProperty("Accept", "application/rss+xml, application/atom+xml, application/xml, text/xml, */*")
    try {
        connection.inputStream.use { stream ->
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(stream, "UTF-8")
            val result = mutableListOf<NewsItem>()
            var insideItem = false
            var title = ""; var link = ""; var description = ""; var published = ""; var image: String? = null
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        val tag = parser.name.substringAfter(':')
                        if (tag == "item" || tag == "entry") {
                            insideItem = true
                            title = ""; link = ""; description = ""; published = ""; image = null
                        } else if (insideItem) {
                            when (tag.lowercase(Locale.ROOT)) {
                                "thumbnail", "content", "enclosure" -> if (image.isNullOrBlank()) image = parser.getAttributeValue(null, "url")
                                "link" -> {
                                    val href = parser.getAttributeValue(null, "href")
                                    if (!href.isNullOrBlank()) link = href
                                    else if (parser.next() == XmlPullParser.TEXT) link = parser.text.trim()
                                }
                                "title" -> title = runCatching { parser.nextText().trim() }.getOrDefault("")
                                "description", "summary", "encoded" -> {
                                    val raw = runCatching { parser.nextText() }.getOrDefault("")
                                    if (description.isBlank()) description = raw
                                    if (image.isNullOrBlank()) image = Regex("<img[^>]+src=[\"']([^\"']+)", RegexOption.IGNORE_CASE).find(raw)?.groupValues?.getOrNull(1)
                                }
                                "pubdate", "published", "updated" -> published = runCatching { parser.nextText().trim() }.getOrDefault("")
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        val tag = parser.name.substringAfter(':')
                        if ((tag == "item" || tag == "entry") && insideItem) {
                            val cleanDescription = Html.fromHtml(description, Html.FROM_HTML_MODE_COMPACT).toString().replace(Regex("\\s+"), " ").trim()
                            if (title.isNotBlank() && link.startsWith("http")) {
                                result.add(NewsItem(
                                    Html.fromHtml(title, Html.FROM_HTML_MODE_COMPACT).toString().trim(),
                                    link, cleanDescription.take(700), published, image, source.name
                                ))
                            }
                            insideItem = false
                        }
                    }
                }
                event = parser.next()
            }
            return result
        }
    } finally { connection.disconnect() }
}

private fun parseDate(value: String): Long {
    if (value.isBlank()) return 0L
    val formats = listOf("EEE, dd MMM yyyy HH:mm:ss z", "EEE, dd MMM yyyy HH:mm:ss Z", "yyyy-MM-dd'T'HH:mm:ssXXX", "yyyy-MM-dd'T'HH:mm:ss'Z'")
    for (pattern in formats) {
        try {
            val format = SimpleDateFormat(pattern, Locale.US)
            format.timeZone = TimeZone.getTimeZone("UTC")
            return format.parse(value)?.time ?: 0L
        } catch (_: Exception) { }
    }
    return 0L
}
