package com.recursivemarmot.shijuan

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.datastore.preferences.core.*
import kotlinx.coroutines.*
import java.io.*

@Composable
fun Reader(vm: LibraryModel, book: Book, notes: List<Note>, night: Boolean, options: Preferences) {
    val file = remember(book.id) { vm.file(book.id) }
    val isPdf = book.type == "PDF"
    var select by remember { mutableStateOf(false) }
    var selection by remember { mutableStateOf<List<Glyph>>(emptyList()) }
    var rich by rememberSaveable { mutableStateOf(false) }
    val formatted = book.type in listOf("EPUB","DOCX")
    var pages by remember { mutableStateOf<List<String>?>(null) }
    var error by remember { mutableStateOf(false) }
    var page by rememberSaveable { mutableIntStateOf(book.page) }
    var editor by remember { mutableStateOf<Note?>(null) }
    var selected by remember { mutableStateOf("") }
    var settings by rememberSaveable { mutableStateOf(false) }
    var zoom by remember { mutableStateOf(false) }
    var show by rememberSaveable { mutableStateOf(true) }
    val scroll = options[intPreferencesKey("scroll")] == 1
    val size = options[intPreferencesKey("size")] ?: 19
    val paper = options[intPreferencesKey("paper")] ?: 0
    val darken = options[intPreferencesKey("dim")] == 1
    val bg = when {
        night -> Color(0xff191918)
        paper == 1 -> Color.White
        paper == 2 -> Color(0xffdcebd7)
        else -> Color(0xfffcf9f2)
    }
    val ink = if (night) Color(0xffd1cdc4) else Color(0xff242321)
    val scope = rememberCoroutineScope()
    val mark = notes.firstOrNull { it.page == page && it.bookmark }
    fun leave() {
        vm.position(book.id,page)
        vm.current = null
    }
    BackHandler { if (!show) show = true else leave() }
    LaunchedEffect(book.id) {
        if (!isPdf) try { pages = withContext(Dispatchers.IO) { readSections(file, book.type) } }
        catch (e: IOException) { error = true }
        catch (e: Exception) { if (isActive) error = true }
    }
    LaunchedEffect(page) {
        selected = ""
        selection = emptyList()
        zoom = false
        vm.position(book.id,page)
    }
    Column(Modifier.fillMaxSize().background(bg)) {
        if (show) Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
            action(Icons.AutoMirrored.Outlined.ArrowBack,"返回",::leave)
            Text(book.title, Modifier.weight(1f),maxLines = 1,overflow = TextOverflow.Ellipsis)
            if (formatted) TextButton({ rich = !rich }) { Text(if (rich) "文字" else "图文") }
            if (isPdf) TextButton({ select = !select; selection = emptyList(); zoom = false }) {
                Text(if (select) "完成" else "选字")
            }
            action(if (night) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,"切换日夜") {
                vm.set("theme", if (night) 1 else 2)
            }
            if (!rich) action(if (mark != null) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,"书签") {
                if (mark == null) vm.save(Note(book = book.id,title = book.title,page = page,
                    quote = "",thought = "",bookmark = true)) else vm.delete(mark)
            }
            action(Icons.Outlined.Tune,"阅读设置") { settings = true }
        }
        if (rich) RichView(file,book.type,night,size) else key(scroll) {
            val pager = rememberPagerState(initialPage = page) { book.total }
            val list = rememberLazyListState(initialFirstVisibleItemIndex = page)
            fun jump(target: Int) {
                scope.launch {
                    val dest = target.coerceIn(0,book.total - 1)
                    if (scroll) list.scrollToItem(dest) else pager.scrollToPage(dest)
                }
            }
            LaunchedEffect(scroll) {
                snapshotFlow { if (scroll) list.firstVisibleItemIndex else pager.settledPage }
                    .collect { page = it }
            }
            @Composable fun content(i: Int) {
                if (isPdf) PdfPage(file,i,night && darken, { show = !show }, select && i == page,
                    notes.filter { it.page == i }, if (i == page) selection else emptyList(), { selection = it }) {
                    if (i == page) zoom = it
                } else pages?.getOrNull(i)?.let { text ->
                    var field by remember(text) { mutableStateOf(TextFieldValue(text)) }
                    val annotated = remember(text,notes,i) {
                        buildAnnotatedString {
                            append(text)
                            notes.filter { it.page == i && it.quote.isNotBlank() }.forEach { n ->
                                val start = text.indexOf(n.quote)
                                if (start >= 0) addStyle(SpanStyle(background = Color(0x55d49a24)), start, start+n.quote.length)
                            }
                        }
                    }
                    BasicTextField(
                        value = field.copy(annotatedString = annotated),
                        onValueChange = {
                            field = it
                            if (!it.selection.collapsed) {
                                selected = it.text.substring(it.selection.min, it.selection.max)
                                show = true
                                if (i != page) jump(i)
                            } else if (page == i) selected = ""
                        }, readOnly = true, textStyle = TextStyle(color = ink, fontSize = size.sp,
                            lineHeight = (size*1.72).sp, fontFamily = FontFamily.Serif),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp))
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    error -> Text("读取失败，请重新导入文档",Modifier.align(Alignment.Center))
                    !isPdf && pages == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                    scroll -> LazyColumn(Modifier.fillMaxSize(),state = list, userScrollEnabled = !zoom) {
                        items(book.total) { content(it) }
                    }
                    else -> HorizontalPager(pager,Modifier.fillMaxSize(), userScrollEnabled = !zoom,
                        verticalAlignment = Alignment.Top) { index ->
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState(),enabled = !zoom)) {
                            content(index)
                        }
                    }
                }
            }
            if (show) {
                if (select && selection.isNotEmpty()) {
                    val quote = selection.joinToString("") { it.text }
                    val clip = androidx.compose.ui.platform.LocalClipboardManager.current
                    val note = Note(book=book.id,title=book.title,page=page,quote=quote,thought="",bookmark=false,
                        regions=selection.filter { it.w > 0 }.joinToString(";") { it.box() })
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(quote, Modifier.weight(1f).padding(start=12.dp), maxLines=1)
                        TextButton({ clip.setText(AnnotatedString(quote)) }) { Text("复制") }
                        TextButton({ vm.save(note); selection=emptyList(); select=false }) { Text("高亮") }
                        TextButton({ editor=note; selection=emptyList(); select=false }) { Text("批注") }
                    }
                }
                var drag by remember { mutableFloatStateOf(-1f) }
                if (book.total > 1) Slider(value = if (drag >= 0f) drag else page.toFloat(),
                    onValueChange = { drag = it },valueRange = 0f..(book.total-1).toFloat(),
                    onValueChangeFinished = { if (drag >= 0) jump(drag.toInt()); drag = -1f },
                    modifier = Modifier.padding(horizontal = 20.dp).height(28.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly) {
                    action(Icons.Outlined.ChevronLeft,"上一页") { jump(page - 1) }
                    Text("" + (if (drag < 0) page+1 else drag.toInt()+1) + " / " + book.total, fontSize = 13.sp)
                    action(Icons.Outlined.ChevronRight,"下一页") { jump(page + 1) }
                    TextButton({
                        editor = Note(book = book.id,title = book.title,page = page,quote = selected,
                            thought = "",bookmark = false)
                    }) { Text(if (selected.isEmpty()) "笔记" else "摘录") }
                    action(Icons.Outlined.Fullscreen,"隐藏工具栏") { show = false }
                }
            } else Text("位置 " + (page + 1) + " / " + book.total + "     展开工具栏",
                Modifier.fillMaxWidth().clickable { show = true }.padding(14.dp),
                fontSize = 12.sp,color = colors.onSurfaceVariant)
        }
    }
    editor?.let { n -> NoteDialog(vm,n,false) { editor = null } }
    if (settings) AlertDialog(onDismissRequest = { settings = false }, title = { Text("阅读设置") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                choices(listOf("左右分页","上下滚动"),if (scroll) 1 else 0) { vm.set("scroll", it) }
                if (!isPdf) {
                    Text("字号  $size",Modifier.padding(top = 18.dp))
                    Slider(size.toFloat(), { vm.set("size",it.toInt()) },valueRange = 14f..32f,steps = 17)
                    Text("日间纸色")
                    choices(listOf("米黄","白纸","淡绿"),paper) { vm.set("paper", it) }
                } else {
                    Text("夜间压暗 PDF",Modifier.padding(top = 18.dp))
                    Switch(darken, { vm.set("dim", if (it) 1 else 0) })
                    Text("双指缩放，双击恢复适宽",fontSize = 13.sp)
                }
            }
        }, confirmButton = { TextButton({ settings = false }) { Text("完成") } })
}

// Serialize rasterization and limit pixel dimensions independently of source page size.
internal val rendering = kotlinx.coroutines.sync.Semaphore(1)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PdfPage(file: File, index: Int, dim: Boolean, toggle: () -> Unit, select:Boolean, notes:List<Note>, selection:List<Glyph>,
            change:(List<Glyph>)->Unit, onZoom: (Boolean) -> Unit) {
    var image by remember(file,index) { mutableStateOf<ImageBitmap?>(null) }
    var failed by remember(file,index) { mutableStateOf(false) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val zoomChanged by rememberUpdatedState(onZoom)
    LaunchedEffect(file,index) {
        rendering.acquire()
        try { image = withContext(Dispatchers.IO) { render(file,index,1080).asImageBitmap() } }
        catch (e: Exception) { if (isActive) failed = true }
        finally { rendering.release() }
    }
    val bitmap = image
    if (bitmap == null) {
        Box(Modifier.fillMaxWidth().aspectRatio(.71f),contentAlignment = Alignment.Center) {
            if (failed) Text("无法显示本页") else CircularProgressIndicator()
        }
        return
    }
    val saved = remember(notes) { notes.flatMap { boxes(it.regions) } }
    var chars by remember(file,index) { mutableStateOf<List<Glyph>?>(null) }
    var unavailable by remember { mutableStateOf(false) }
    LaunchedEffect(select) {
        if (select && chars == null) {
            chars = withContext(Dispatchers.IO) {
                runCatching { extract(file,index) }.getOrElse { unavailable = true; emptyList() }
            }
        }
    }
    val state = rememberTransformableState { factor, delta, _ ->
        scale = (scale * factor).coerceIn(1f,4f)
        offset = if (scale == 1f) Offset.Zero else offset + delta
        zoomChanged(scale > 1f)
    }
    Box(Modifier.fillMaxWidth().aspectRatio(bitmap.width.toFloat()/bitmap.height).clipToBounds()
        .transformable(state = state, canPan = { scale > 1f }, enabled = !select)
        .pointerInput(toggle) {
            if (!select) detectTapGestures(onTap = { toggle() },onDoubleTap = {
                scale = 1f; offset = Offset.Zero; zoomChanged(false)
            })
        }) {
        Box(Modifier.fillMaxSize().graphicsLayer {
            scaleX = scale
            scaleY = scale
            val x = size.width*(scale-1)/2
            val y = size.height*(scale-1)/2
            translationX = offset.x.coerceIn(-x,x)
            translationY = offset.y.coerceIn(-y,y)
            }) {
            Image(bitmap, "第 " + (index+1) + " 页",Modifier.fillMaxSize().alpha(if(dim) .52f else 1f))
            Canvas(Modifier.fillMaxSize().pointerInput(select,chars) {
                val glyphs = chars ?: return@pointerInput
                if (select && glyphs.any { it.w > 0 }) awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed=false)
                    down.consume()
                    fun hit(p:Offset) = nearest(glyphs,p.x/size.width,p.y/size.height)
                    val first = hit(down.position)
                    change(listOf(glyphs[first]))
                    drag(down.id) { event ->
                        event.consume()
                        val end = hit(event.position)
                        change(glyphs.subList(minOf(first,end),maxOf(first,end)+1))
                    }
                }
            }) {
                fun paint(g:Glyph,c:Color) {
                    if (g.w > 0) drawRect(c,Offset(g.x*size.width,g.y*size.height),
                        androidx.compose.ui.geometry.Size(g.w*size.width,g.h*size.height))
                }
                saved.forEach { paint(it,Color(0x80ffca28)) }
                selection.forEach { paint(it,Color(0x662486ff)) }
            }
        }
        if (select && selection.isEmpty()) Text(when {
            chars == null -> "正在提取文字…"
            unavailable -> "文字解析失败"
            chars!!.none { it.w > 0 } -> "本页没有可选文字，扫描件需要 OCR"
            else -> "拖动选择文字"
        }, Modifier.align(Alignment.BottomCenter).background(colors.surface).padding(5.dp),fontSize=12.sp)
    }
}
