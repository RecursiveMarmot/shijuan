package com.recursivemarmot.shijuan

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.core.view.WindowCompat
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withPermit
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(applicationContext)
        enableEdgeToEdge()
        setContent { Home(viewModel()) }
    }
}

val colors @Composable get() = MaterialTheme.colorScheme

@Composable
fun action(icon: ImageVector, label: String, click: () -> Unit) {
    IconButton(onClick = click) { Icon(icon, label) }
}

@Composable
fun heading(title: String, tools: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, top = 8.dp, end = 8.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), fontSize = 29.sp, fontWeight = FontWeight.Bold)
        tools()
    }
}

@Composable
fun field(value: String, hint: String, change: (String) -> Unit, submit: (() -> Unit)? = null) {
    TextField(value, change, Modifier.fillMaxWidth().padding(horizontal = 18.dp),
        singleLine = true, placeholder = { Text(hint) },
        leadingIcon = { Icon(Icons.Outlined.Search, null) },
        trailingIcon = { if (value.isNotEmpty()) action(Icons.Outlined.Close,"清空") { change("") } },
        shape = RoundedCornerShape(14.dp),
        colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent, focusedContainerColor = colors.surfaceVariant,
            unfocusedContainerColor = colors.surfaceVariant),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { submit?.invoke() }))
}

@Composable
fun choices(labels: List<String>, value: Int, choose: (Int) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp)) {
        labels.forEachIndexed { i, text ->
            Column(Modifier.clickable { choose(i) }.padding(horizontal = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text, Modifier.padding(vertical = 14.dp),
                    color = if (value == i) colors.primary else colors.onSurfaceVariant)
                if (value == i) Spacer(Modifier.size(28.dp, 3.dp).background(colors.primary))
            }
        }
    }
    HorizontalDivider(color = colors.outlineVariant)
}

@Composable
fun Home(vm: LibraryModel) {
    val options by vm.options.collectAsState()
    val mode = options[intPreferencesKey("theme")] ?: 0
    val night = if (mode == 0) isSystemInDarkTheme() else mode == 2
    val activity = LocalContext.current as ComponentActivity
    SideEffect {
        val window = activity.window
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !night
            isAppearanceLightNavigationBars = !night
        }
    }
    val bg = if (night) Color(0xff15171a) else Color.White
    val palette = if (night) darkColorScheme(background = bg, surface = bg, primary = Color(0xff78b7ff),
        onSurface = Color(0xffe9e7e3), onBackground = Color(0xffe9e7e3), surfaceVariant = Color(0xff262a30),
        onSurfaceVariant = Color(0xffabb1bb), outlineVariant = Color(0xff34383f))
    else lightColorScheme(background = bg, surface = bg, primary = Color(0xff0066cc),
        onSurface = Color(0xff181a1e), onBackground = Color(0xff181a1e), surfaceVariant = Color(0xfff3f4f6),
        onSurfaceVariant = Color(0xff606570), outlineVariant = Color(0xffe6e8eb))
    MaterialTheme(colorScheme = palette) {
        val bar = remember { SnackbarHostState() }
        LaunchedEffect(vm) { vm.messages.collect { bar.showSnackbar(it) } }
        var tab by rememberSaveable { mutableIntStateOf(0) }
        val tabs = listOf("书架","找书","笔记","设置")
        val icons = listOf(Icons.Outlined.MenuBook, Icons.Outlined.Search, Icons.Outlined.Edit, Icons.Outlined.Settings)
        val books by vm.books.collectAsState()
        val notes by vm.notes.collectAsState()
        val current = vm.current
        val picker = rememberLauncherForActivityResult(OpenMultipleDocuments()) { vm.importFiles(it) }
        BackHandler(current == null && tab != 0) { tab = 0 }
        val holder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
        Scaffold(snackbarHost = { SnackbarHost(bar) }, bottomBar = {
            Column {
                if (vm.status.isNotEmpty()) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(vm.status, Modifier.padding(12.dp))
                }
                if (current == null) {
                    HorizontalDivider(color = colors.outlineVariant)
                    Row(Modifier.fillMaxWidth().navigationBarsPadding()) {
                        tabs.forEachIndexed { i, name ->
                            val tint = if (tab == i) colors.primary else colors.onSurfaceVariant
                            Column(Modifier.weight(1f).clickable { tab = i }.padding(vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(icons[i], null, tint = tint)
                                Text(name, color = tint, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }) { pad ->
            Column(Modifier.fillMaxSize().padding(pad).imePadding()) {
                if (current != null) key(current.id) {
                    Reader(vm, current, notes.filter { it.book == current.id }, night, options)
                } else holder.SaveableStateProvider(tab) {
                    when (tab) {
                        0 -> Shelf(vm, books) { picker.launch(arrayOf("*/*")) }
                        1 -> Discover(vm)
                        2 -> Notebook(vm, notes, books)
                        else -> Settings(vm, mode)
                    }
                }
            }
        }
    }
}

@Composable
fun Cover(book: Book, file: File) {
    val thumbnail by produceState<ImageBitmap?>(null, book.id) {
        if (book.type == "PDF") {
            value = withContext(Dispatchers.IO) {
                rendering.withPermit {
                    runCatching { render(file, 0, 256).asImageBitmap() }.getOrNull()
                }
            }
        }
    }
    val cover = thumbnail
    if (cover != null) {
        Image(cover, null, Modifier.fillMaxWidth().aspectRatio(.69f).clip(RoundedCornerShape(4.dp))
            .border(1.dp, colors.outlineVariant), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        return
    }
    val shades = listOf(0xff812939,0xff1a395b,0xff266054,0xff6f5037,0xff445277)
    val shade = Color(shades[(book.id.first().code % shades.size)])
    Box(Modifier.fillMaxWidth().aspectRatio(.69f).clip(RoundedCornerShape(4.dp))
        .background(Brush.horizontalGradient(listOf(shade,Color.Black.copy(alpha = .2f),shade),
            endX = 24f)).background(shade).padding(7.dp).border(.5.dp,Color(0x60ffefd3)).padding(8.dp)) {
        Text(book.title, Modifier.padding(top = 10.dp), color = Color(0xfffff3df), fontFamily = FontFamily.Serif,
            fontSize = 16.sp, lineHeight = 22.sp, maxLines = 4, overflow = TextOverflow.Ellipsis)
        Text(book.type, Modifier.align(Alignment.BottomCenter), color = Color(0xffe5cba6), fontSize = 10.sp)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Shelf(vm: LibraryModel, books: List<Book>, pick: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(false) }
    var favorites by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Book?>(null) }
    var confirm by remember { mutableStateOf(false) }
    heading("书架") {
        action(if (favorites) Icons.Outlined.Star else Icons.Outlined.StarOutline,"收藏") { favorites = !favorites }
        action(Icons.Outlined.Search, "搜索书架") { filter = !filter; query = "" }
        action(Icons.Outlined.Add, "导入文件", pick)
    }
    if (filter) field(query, "搜索书名或文件名", { query = it })
    books.firstOrNull()?.takeIf { it.opened > 0 }?.let { last ->
        Row(Modifier.fillMaxWidth().clickable { vm.open(last) }.padding(horizontal = 20.dp, vertical = 15.dp)) {
            Text("最近阅读 · " + last.title + "  " + ((last.page + 1) * 100 / last.total) + "%",
                Modifier.weight(1f), color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("继续阅读", color = colors.primary)
        }
    }
    HorizontalDivider(color = colors.outlineVariant)
    if (books.isEmpty()) {
        Column(Modifier.fillMaxWidth().padding(top = 80.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Outlined.MenuBook, null, Modifier.size(54.dp), tint = colors.primary)
            Text("把第一本书放进拾卷", Modifier.padding(16.dp), fontSize = 20.sp)
            Text("支持 PDF、EPUB、DOCX 和 TXT", color = colors.onSurfaceVariant, fontSize = 14.sp)
            Button(pick, Modifier.padding(top = 26.dp)) { Text("导入文件") }
        }
    } else LazyVerticalGrid(GridCells.Adaptive(96.dp), contentPadding = PaddingValues(18.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        items(books.filter { (!favorites || it.favorite) && (it.title.contains(query,true) || it.fileName.contains(query,true)) },
            key = { it.id }) { book ->
            Column(Modifier.combinedClickable(onClick = { vm.open(book) }, onLongClick = { selected = book })) {
                Cover(book, vm.file(book.id))
                Text((if (book.favorite) "★ " else "") + book.title, Modifier.padding(top = 5.dp),
                    maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
            }
        }
        item { Box(Modifier.aspectRatio(.69f).border(1.dp,colors.outlineVariant).clickable(onClick = pick),
            contentAlignment = Alignment.Center) { Text("＋ 添加书籍", color = colors.onSurfaceVariant) } }
    }
    selected?.let { book ->
        val close = { selected = null; confirm = false }
        AlertDialog(onDismissRequest = close, title = { Text(book.title) },
            text = { if (confirm) Text("仅移除本机副本，保留笔记与外部原件。") else
                TextButton({ vm.star(book); close() }) { Text(if (book.favorite) "取消收藏" else "收藏") } },
            confirmButton = { TextButton({ if (confirm) { vm.remove(book); close() } else confirm = true }) {
                Text(if (confirm) "确认移除" else "移出书架", color = colors.error)
            } }, dismissButton = { TextButton(close) { Text("取消") } })
    }
}

@Composable
fun Discover(vm: LibraryModel) {
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableIntStateOf(0) }
    var download by remember { mutableStateOf<Hit?>(null) }
    fun submit() = vm.search(query, category)
    heading("找书") { TextButton(::submit) { Text("搜索") } }
    field(query, "输入书名、作者或 HTTPS 文件链接", {
        query = it
        vm.search("",category)
    }, ::submit)
    val order = listOf(0,7,6,8,9,1,2,3,4,5)
    choices(order.map { if(it==0) "综合" else providers[it-1] },order.indexOf(category)) { category = order[it]; submit() }
    val prefs by vm.options.collectAsState()
    val free = prefs[intPreferencesKey("freeOnly")] == 1
    val direct = query.trim().startsWith("https://")
    var language by rememberSaveable { mutableIntStateOf(0) }
    if(category==7 && !direct) choices(listOf("全部文学","中文","英文"),language) { language=it }
    val visible = when {
        category==7 && !direct -> filtered(if(query.isBlank()) literature("") else vm.results,free).filter { matchesLanguage(it,language) }
        category==6 && query.isBlank() -> filtered(chinese(""),free)
        else -> filtered(vm.results,free && !direct)
    }
    if (!direct) Row(Modifier.fillMaxWidth().padding(horizontal=18.dp),verticalAlignment=Alignment.CenterVertically) {
        Text("仅显示免费下载", Modifier.weight(1f))
        Switch(free,{ vm.set("freeOnly",if(it) 1 else 0) })
    }
    if (vm.searching) LinearProgressIndicator(Modifier.fillMaxWidth())
    if(category==7 && query.isBlank()) Text("文学精选 · "+visible.size+" 本 · 输入书名或作者联网检索",Modifier.padding(horizontal=18.dp),fontSize=13.sp)
    else if (!direct) Text(if(vm.searchInfo.isEmpty()) {
        if(category==0) "综合搜索会向七个在线来源发送关键词。" else if(category==6) "中文精选 + 维基共享资源和互联网档案馆" else "输入关键词后搜索"
    } else vm.searchInfo + " · 显示 " + visible.size + " 条",
        Modifier.padding(horizontal=18.dp,vertical=6.dp),fontSize=13.sp,color=colors.onSurfaceVariant)
    if (!vm.searching && visible.isEmpty() && vm.searchInfo.isNotEmpty())
        Text(if(free) "暂无免费文件，可关闭筛选查看书目或切换来源。" else "未找到资源，试试英文书名。",
            Modifier.padding(18.dp))
    LazyColumn {
        if (!direct && !free && query.isNotBlank() && category in listOf(0,6,7)) item {
            Text("站外搜书 · 阅读权限以平台为准",Modifier.padding(horizontal=18.dp),fontSize=13.sp)
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                domesticLinks(query.trim()).forEach { (name,link) ->
                    TextButton({
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))) }
                            .onFailure { vm.messages.tryEmit("没有可用的浏览器") }
                    }) { Text(name+" ↗") }
                }
            }
        }
        items(visible,key={ it.url }) { item ->
            Row(Modifier.padding(horizontal = 18.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(item.title, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Text(item.info, Modifier.padding(top = 8.dp), color = colors.onSurfaceVariant, fontSize = 13.sp)
                }
                TextButton({
                    if (item.format != null) download = item
                    else runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.url))) }
                        .onFailure { vm.messages.tryEmit("没有可用的浏览器") }
                }) { Text(if (item.format == null) "查看来源" else if (direct) "下载" else "免费 " + item.format) }
            }
            HorizontalDivider(color = colors.outlineVariant)
        }
    }
    download?.let { hit ->
        AlertDialog(onDismissRequest = { download = null }, title = { Text("下载并加入书架？") },
            text = { Text(hit.title + "\n" + Uri.parse(hit.url).host + "\n请确认有权下载，可能使用移动数据。") },
            confirmButton = { TextButton({ vm.download(hit); download = null }, enabled = vm.status.isEmpty()) { Text("下载") } },
            dismissButton = { TextButton({ download = null }) { Text("取消") } })
    }
}

@Composable
fun Settings(vm: LibraryModel, mode: Int) {
    heading("设置")
    Column(Modifier.verticalScroll(rememberScrollState())) {
        Text("外观", Modifier.padding(20.dp), fontWeight = FontWeight.Bold)
        choices(listOf("跟随系统","日间","夜间"), mode) { vm.set("theme", it) }
        Text("拾卷  0.6.0 · 本地测试版", Modifier.padding(20.dp), fontSize = 18.sp)
        Text("长按封面可以收藏或移除。文档副本、进度与笔记保存在本机，清除应用数据或卸载前请先导出笔记。\n\nDOCX 和 EPUB 可切换图文版，部分特殊排版可能缺失。文字 PDF 点选字后拖动添加高亮。请仅打开可信文件。\n\n在线查询会把搜索词发送至所选书目服务。下载期间请保持应用运行。", Modifier.padding(horizontal = 20.dp), color = colors.onSurfaceVariant)
    }
}
