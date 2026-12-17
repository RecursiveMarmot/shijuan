package com.recursivemarmot.shijuan

import androidx.activity.compose.BackHandler
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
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
import androidx.compose.ui.input.pointer.*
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
    val reading = isPdf && options[intPreferencesKey("reflow:"+book.id)] == 1
    val original = isPdf && !reading
    var converting by rememberSaveable(book.id) { mutableStateOf(vm.convertOnOpen == book.id) }
    LaunchedEffect(book.id) { vm.convertOnOpen = null }
    var progress by remember(book.id) { mutableStateOf("") }
    LaunchedEffect(converting,book.id) {
        if (converting) {
            var missing = 0
            for (i in 0 until book.total) {
                ensureActive()
                progress = "识别中  ${i+1} / ${book.total}"
                try { if (!usable(PdfReading.page(file,i))) missing++ }
                catch (e: CancellationException) { throw e }
                catch (_: Exception) { missing++ }
            }
            progress = "已处理 ${book.total} 页 · 未识别 $missing 页"
            converting = false
            vm.messages.tryEmit(progress)
        }
    }
    var assistant by remember { mutableStateOf(false) }
    var select by remember { mutableStateOf(false) }
    var selection by remember { mutableStateOf<List<Glyph>>(emptyList()) }
    var rich by rememberSaveable { mutableStateOf(false) }
    val formatted = book.type in listOf("EPUB","DOCX")
    var pages by remember { mutableStateOf<List<String>?>(null) }
    var error by remember { mutableStateOf(false) }
    var page by rememberSaveable { mutableIntStateOf(book.page) }
    var editor by remember { mutableStateOf<Note?>(null) }
    var selectedPage by remember { mutableIntStateOf(book.page) }
    var selected by remember { mutableStateOf("") }
    var settings by rememberSaveable { mutableStateOf(false) }
    var zoom by remember { mutableStateOf(false) }
    var show by rememberSaveable { mutableStateOf(!isPdf || converting) }
    val tapMode = options[intPreferencesKey("tapMode")] ?: 0
    var resetSelection by remember { mutableIntStateOf(0) }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    fun clearSelection() {
        selection = emptyList()
        selected = ""
        select = false
        resetSelection++
        focus.clearFocus()
    }
    if (original && !show) {
        val window = (LocalContext.current as android.app.Activity).window
        DisposableEffect(window) {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            val previous = controller.systemBarsBehavior
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
            onDispose {
                controller.show(WindowInsetsCompat.Type.systemBars())
                controller.systemBarsBehavior = previous
            }
        }
    }
    val trim = options[intPreferencesKey("trimPdf")] != 0
    val modeKey = if (original) "pdfScroll" else if (reading) "readingScroll" else "scroll"
    val scroll = continuousReading(options[intPreferencesKey(modeKey)])
    val size = options[intPreferencesKey("size")] ?: 19
    val paper = options[intPreferencesKey("paper")] ?: 0
    val darken = options[intPreferencesKey("dim")] == 1
    val bg = if(night) Color(0xff191918) else paperColor(paper)
    val fontIndex = options[intPreferencesKey("readerFont")] ?: 0
    val spacing = options[intPreferencesKey("readerLeading")] ?: 1
    val leading = listOf(1.45,1.72,2.0).getOrElse(spacing){1.72}
    val margin = options[intPreferencesKey("readerMargin")] ?: 1
    val gutter = listOf(12,20,32).getOrElse(margin){20}.dp
    val ink = if (night) Color(0xffd1cdc4) else Color(0xff242321)
    val scope = rememberCoroutineScope()
    val mark = notes.firstOrNull { it.page == page && it.bookmark }
    fun switchMode(toReading: Boolean) {
        select = false
        selection = emptyList()
        selected = ""
        zoom = false
        show = true
        vm.set("reflow:"+book.id, if (toReading) 1 else 0)
    }
    fun leave() {
        vm.position(book.id,page)
        vm.current = null
    }
    BackHandler {
        when {
            select || selected.isNotEmpty() -> clearSelection()
            isPdf && show -> show = false
            else -> leave()
        }
    }
    LaunchedEffect(book.id) {
        if (!isPdf) try { pages = withContext(Dispatchers.IO) { readSections(file, book.type) } }
        catch (e: IOException) { error = true }
        catch (e: Exception) { if (isActive) error = true }
    }
    LaunchedEffect(page) {
        if(page!=selectedPage) selected = ""
        selection = emptyList()
        select = false
        zoom = false
        vm.position(book.id,page)
    }
    Column(Modifier.fillMaxSize().background(bg)) {
        @Composable fun header() {
            Row(Modifier.fillMaxWidth().background(colors.surface).padding(horizontal=6.dp,vertical=4.dp).pointerInput(Unit) {},
                verticalAlignment = Alignment.CenterVertically) {
                action(Icons.AutoMirrored.Outlined.ArrowBack,"返回",::leave)
                Text(book.title, Modifier.weight(1f),maxLines = 1,overflow = TextOverflow.Ellipsis)
                if (formatted) TextButton({ rich = !rich }) { Text(if (rich) "文字" else "图文") }
                if (isPdf) TextButton({
                    if (select || selected.isNotEmpty()) clearSelection() else { switchMode(!reading); show=false }
                }) {
                    Text(if (select || selected.isNotEmpty()) "完成" else if (reading) "普通模式" else "阅读模式")
                }
                action(if (night) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,"切换日夜") {
                    vm.set("theme", if (night) 1 else 2)
                }
                if (!rich) action(if (mark != null) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,"书签") {
                    if (mark == null) vm.save(Note(book = book.id,title = book.title,page = page,
                        quote = "",thought = "",bookmark = true)) else vm.delete(mark)
                }
                if (rich) action(Icons.Outlined.TextFields,"主题与排版") { settings = true }
            }
        }
        if (!isPdf && show) header()
        if (rich) RichView(file,book.type,night,size,paper,fontIndex,leading,gutter.value.toInt()) else key(scroll,reading) {
            val pagedText = reading && !scroll
            val savedPlace = options[longPreferencesKey("sheet:"+book.id)] ?: 0L
            var anchor by rememberSaveable { mutableIntStateOf(
                if (savedPlace.shr(32).toInt() == page) savedPlace.toInt() else 0) }
            var sheets by remember(page) { mutableStateOf(emptyList<Sheet>()) }
            val sheetIndex = sheets.indexOfLast { it.start <= anchor }.coerceAtLeast(0)
            val pager = rememberPagerState(initialPage = page) { book.total }
            val list = rememberLazyListState(initialFirstVisibleItemIndex = page)
            var navigating by remember { mutableStateOf(false) }
            var previousPage by rememberSaveable { mutableIntStateOf(-1) }
            var previousOffset by rememberSaveable { mutableIntStateOf(0) }
            fun jump(target: Int, offset: Int = 0) {
                scope.launch {
                    val dest = target.coerceIn(0,book.total - 1)
                    if (pagedText) {
                        anchor = offset
                        page = dest
                        selected = ""
                    } else if (scroll) list.scrollToItem(dest) else pager.scrollToPage(dest)
                }
            }
            fun seek(target: Int) {
                if (target != page) {
                    previousPage = page
                    previousOffset = if (pagedText) sheets.getOrNull(sheetIndex)?.start ?: 0 else 0
                }
                if (isPdf) show = false
                jump(target)
            }
            fun turn(delta: Int) {
                if (isPdf) show = false
                if (!pagedText) { jump(page+delta); return }
                val next = sheets.getOrNull(sheetIndex+delta)
                if (next != null) {
                    anchor = next.start
                } else if (page+delta in 0 until book.total) {
                    anchor = if (delta < 0) Int.MAX_VALUE else 0
                    page += delta
                } else return
                selected = ""
            }
            fun tap(direction: Int) {
                when {
                    select || selected.isNotEmpty() -> clearSelection()
                    direction == 0 || tapMode == 2 || scroll -> show = !show
                    else -> {
                        show = false
                        turn(if (tapMode == 1) -direction else direction)
                    }
                }
            }
            LaunchedEffect(scroll) {
                if (pagedText) return@LaunchedEffect
                snapshotFlow {
                    when {
                        !scroll -> pager.settledPage
                        !isPdf -> list.firstVisibleItemIndex
                        else -> {
                            val layout = list.layoutInfo
                            val visible = layout.visibleItemsInfo
                            when {
                                visible.isEmpty() -> page
                                !list.canScrollBackward -> 0
                                !list.canScrollForward -> visible.last().index
                                else -> visible.maxBy { item ->
                                    visibleHeight(item.offset, item.size,
                                        layout.viewportStartOffset, layout.viewportEndOffset)
                                }.index
                            }
                        }
                    }
                }
                    .collect { page = it }
            }
            @Composable fun content(i: Int) {
                if (original) PdfPage(file,i,night && darken, !scroll, trim, { direction ->
                    tap(direction)
                }, select && i == page,
                    notes.filter { it.page == i }, if (i == page) selection else emptyList(), { chosen ->
                        if (i == page) {
                            selection = chosen
                            select = chosen.isNotEmpty()
                            show = true
                        }
                    }) {
                    if (i == page) zoom = it
                } else {
                    val text = if (reading) {
                        val converted by produceState<String?>(null,file,i) {
                            value = try { reflow(PdfReading.page(file,i)) }
                            catch (e: CancellationException) { throw e }
                            catch (_: Exception) { "" }
                        }
                        if (converted.isNullOrBlank()) {
                            Column(Modifier.fillMaxWidth().heightIn(min = if (scroll && converted == null) 480.dp else 0.dp).padding(24.dp),horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(if (converted == null) "正在本地识别第 ${i+1} 页…" else "本页未识别到文字",color=ink)
                                TextButton({ switchMode(false) }) { Text("查看原页") }
                            }
                            return
                        }
                        converted.orEmpty()
                    } else pages?.getOrNull(i) ?: return
                    val annotated = remember(text,notes,i,reading,size) {
                        buildAnnotatedString {
                            append(if (reading) styledReading(text,size) else AnnotatedString(text))
                            notes.filter { it.page == i && it.quote.isNotBlank() }.forEach { n ->
                                val start = text.indexOf(n.quote)
                                if (start >= 0) addStyle(SpanStyle(background = Color(0x55d49a24)), start, start+n.quote.length)
                            }
                        }
                    }
                    val style = TextStyle(color = ink, fontSize = size.sp,
                        lineHeight = (size*leading).sp, fontFamily = readingFont(fontIndex))
                    @Composable fun readable(value: AnnotatedString, modifier: Modifier) {
                        var field by remember(value.text,resetSelection) { mutableStateOf(TextFieldValue(value.text)) }
                        BasicTextField(
                            value = field.copy(annotatedString = value),
                            onValueChange = {
                                field = it
                                if (!it.selection.collapsed) {
                                    selected = it.text.substring(it.selection.min, it.selection.max)
                                    show = true
                                    selectedPage=i
                                    if (i != page) jump(i)
                                } else if (page == i) selected = ""
                            }, readOnly = true, textStyle = style, modifier = modifier)
                    }
                    if (!pagedText) readable(annotated,Modifier.fillMaxWidth().padding(horizontal = gutter, vertical = 10.dp))
                    else {
                        val measurer = rememberTextMeasurer()
                        val turnNow by rememberUpdatedState<(Int) -> Unit> { turn(it) }
                        BoxWithConstraints(Modifier.fillMaxSize().pointerInput(Unit) {
                            var distance = 0f
                            detectHorizontalDragGestures(
                                onDragStart = { distance = 0f },
                                onDragEnd = {
                                    if (kotlin.math.abs(distance) > 36.dp.toPx()) turnNow(if (distance < 0) 1 else -1)
                                }
                            ) { change, dx -> change.consume(); distance += dx }
                        }.padding(horizontal=gutter,vertical=10.dp)) {
                            val w = constraints.maxWidth
                            val h = constraints.maxHeight
                            val parts = remember(measurer,annotated,style,w,h) {
                                measureSheets(measurer,annotated,style,w,h-4)
                            }
                            val part = parts.lastOrNull { it.start <= anchor } ?: parts.first()
                            LaunchedEffect(parts,part,i) {
                                sheets = parts
                                if (anchor == Int.MAX_VALUE) anchor = part.start
                                vm.saveSheet(book.id,i,part.start)
                            }
                            key(i,part.start) {
                                readable(annotated.subSequence(part.start,part.end),Modifier.fillMaxWidth())
                            }
                        }
                    }
                }
            }
            val onTextTap by rememberUpdatedState<(Int) -> Unit> { tap(it) }
            @Composable fun body() {
                Box(Modifier.fillMaxSize().then(if (reading) Modifier.pointerInput(scroll) {
                    observeReadingTaps { onTextTap(it) }
                } else Modifier)) {
                    when {
                        error -> Text("读取失败，请重新导入文档",Modifier.align(Alignment.Center))
                        !isPdf && pages == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                        pagedText -> key(page) { content(page) }
                        scroll -> LazyColumn(Modifier.fillMaxSize(),state = list, userScrollEnabled = !zoom,
                            verticalArrangement = Arrangement.spacedBy(if (isPdf) 4.dp else 0.dp)) {
                            items(book.total) { content(it) }
                        }
                        else -> HorizontalPager(pager,Modifier.fillMaxSize(), userScrollEnabled = !zoom,
                            verticalAlignment = Alignment.Top) { index ->
                            if (original) content(index)
                            else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                                content(index)
                            }
                        }
                    }
                }
            }
            if (assistant) Assistant(vm,book,page,if(original) selection.joinToString("") { it.text } else selected,
                selection.filter { it.w>0 }.joinToString(";") { it.box() },
                navigate={ ref -> assistant=false; seek(ref.page) },close={ assistant=false })
            if (navigating) PageNavigator(page,book.total,notes,previousPage,{ navigating=false; editor=it },{
                navigating=false
                if (isPdf) show=false
                jump(previousPage,previousOffset)
                previousPage = -1
            },{ navigating=false }) {
                navigating=false
                clearSelection()
                seek(it)
            }
            @Composable fun controls() {
                Column(Modifier.fillMaxWidth().background(colors.surface,androidx.compose.foundation.shape.RoundedCornerShape(topStart=22.dp,topEnd=22.dp)).pointerInput(Unit) {}) {
                    if (show) {
                        if (converting) Row(Modifier.fillMaxWidth().padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically) {
                            Text(progress,Modifier.weight(1f),fontSize=13.sp)
                            TextButton({ converting = false; progress = "已停止 · 已识别内容保留" }) { Text("停止转换") }
                        }
                        val quote = if (original) selection.joinToString("") { it.text } else selected
                        if (quote.isNotEmpty()) {
                            val clip = androidx.compose.ui.platform.LocalClipboardManager.current
                            val note = Note(book=book.id,title=book.title,page=page,quote=quote,thought="",bookmark=false,
                                regions=selection.filter { it.w > 0 }.joinToString(";") { it.box() })
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                verticalAlignment = Alignment.CenterVertically) {
                                TextButton({ clip.setText(AnnotatedString(quote)); clearSelection() }) { Text("复制") }
                                TextButton({ vm.save(note); clearSelection() }) { Text("高亮") }
                                TextButton({ editor=note; clearSelection() }) { Text("批注") }
                                TextButton({ assistant=true }) { Text("AI 助手") }
                                TextButton({ clearSelection() }) { Text("取消") }
                            }
                        } else {
                            var drag by remember { mutableFloatStateOf(-1f) }
                            Row(Modifier.fillMaxWidth().padding(horizontal=8.dp),verticalAlignment=Alignment.CenterVertically) {
                                action(Icons.Outlined.ChevronLeft,"上一页") { turn(-1) }
                                if (book.total>1) Slider(value=if(drag>=0) drag else page.toFloat(),
                                    onValueChange={ drag=it },valueRange=0f..(book.total-1).toFloat(),
                                    onValueChangeFinished={ if(drag>=0) seek(drag.toInt()); drag=-1f },
                                    modifier=Modifier.weight(1f),
                                    colors=SliderDefaults.colors(inactiveTrackColor=colors.surfaceVariant))
                                else Spacer(Modifier.weight(1f))
                                Column(Modifier.clickable { navigating=true }.padding(horizontal=8.dp),
                                    horizontalAlignment=Alignment.CenterHorizontally) {
                                    Text(""+(if(drag<0) page+1 else drag.toInt()+1)+" / "+book.total,fontSize=13.sp)
                                    if (pagedText && sheets.size>1 && drag<0)
                                        Text("第 "+(sheetIndex+1)+"/"+sheets.size+" 屏",fontSize=11.sp,color=colors.onSurfaceVariant)
                                }
                                action(Icons.Outlined.ChevronRight,"下一页") { turn(1) }
                            }
                            HorizontalDivider(Modifier.padding(horizontal=18.dp),color=colors.outlineVariant)
                            Row(Modifier.fillMaxWidth().padding(vertical=3.dp),horizontalArrangement=Arrangement.SpaceEvenly) {
                                Tool(Icons.Outlined.List,"跳页") { navigating=true }
                                Tool(Icons.Outlined.TextFields,"主题") { settings=true }
                                Tool(Icons.Outlined.Edit,"笔记") {
                                    editor=Note(book=book.id,title=book.title,page=page,quote="",thought="",bookmark=false)
                                }
                                Tool(Icons.Outlined.AutoAwesome,"助手") { assistant=true }
                                if (!isPdf) Tool(Icons.Outlined.Fullscreen,"隐藏") { show=false }
                            }
                        }
                    } else if (!isPdf) Text("位置 " + (page + 1) + " / " + book.total + "     展开工具栏",
                        Modifier.fillMaxWidth().clickable { show = true }.padding(14.dp),
                        fontSize = 12.sp,color = colors.onSurfaceVariant)
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                body()
                if (isPdf && show) {
                    header()
                    Box(Modifier.align(Alignment.BottomCenter)) { controls() }
                }
            }
            if (!isPdf) controls()
        }
    }
    editor?.let { n -> NoteDialog(vm,n,notes.any { it.id==n.id }) { editor = null } }
    if (settings) {
        var more by remember { mutableStateOf(false) }
        Panel(if(more) "翻页与文档" else "主题与排版",{
            settings=false
            if(isPdf && !converting) show=false
        }) {
            key(more) {
            if (more) {
                BackHandler { more=false }
                TextButton({ more=false }) { Text("‹  返回主题与排版") }
                if (!rich) {
                    Text("翻页方式")
                    Segment(listOf(if(original) "单页全屏" else "左右分页","上下滚动"),if(scroll) 1 else 0) {
                        vm.set(modeKey,it)
                    }
                }
                if(isPdf && !scroll) {
                    Text("点按翻页")
                    Segment(listOf("右侧下一页","左侧下一页","仅滑动"),tapMode) { vm.set("tapMode",it) }
                }
                if(isPdf) {
                    Group {
                        Entry(Icons.Outlined.DocumentScanner,if(converting) "停止转换" else "转换全书为阅读文本",
                            progress.ifEmpty { "本机识别，保留原件。退出本书后停止处理。" }) {
                            if(!converting) switchMode(true) else progress="已停止 · 已识别内容保留"
                            converting=!converting
                            settings=false
                        }
                    }
                }
            } else {
                if(isPdf) Segment(listOf("普通模式","阅读模式"),if(reading) 1 else 0) {
                    if((it==1)!=reading) switchMode(it==1)
                }
                if(!rich) Group {
                    Entry(Icons.Outlined.Swipe,if(isPdf) "翻页与文档" else "翻页方式",
                        if(scroll) "上下滚动" else "左右翻页") { more=true }
                }
                if(original) {
                    Group {
                        ToggleRow("夜间模式",night) { vm.set("theme",if(it) 2 else 1) }
                        ToggleRow("夜间压暗原页",darken) { vm.set("dim",if(it) 1 else 0) }
                        if(!scroll) ToggleRow("自动收窄白边",trim) { vm.set("trimPdf",if(it) 1 else 0) }
                    }
                    Entry(Icons.Outlined.TextFields,"调整字号与纸色","切换至阅读模式，按屏幕宽度重新排版") { switchMode(true) }
                } else {
                    Column(Modifier.fillMaxWidth().background(bg,androidx.compose.foundation.shape.RoundedCornerShape(18.dp)).padding(16.dp)) {
                        Text("阅读让我们看见更大的世界。",fontSize=size.sp,lineHeight=(size*leading).sp,
                            fontFamily=readingFont(fontIndex),color=ink,maxLines=2,overflow=TextOverflow.Ellipsis)
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            IconButton({vm.set("size",size-1)},enabled=size>14) { Text("A",fontSize=15.sp,color=ink) }
                            Slider(size.toFloat(),{vm.set("size",it.toInt())},Modifier.weight(1f),valueRange=14f..32f)
                            IconButton({vm.set("size",size+1)},enabled=size<32) { Text("A",fontSize=23.sp,color=ink) }
                            Text(size.toString(),color=ink,fontSize=14.sp)
                        }
                    }
                    Segment(listOf("跟随系统","日间","夜间"),options[intPreferencesKey("theme")] ?: 0) { vm.set("theme",it) }
                    PaperChooser(paper,night) {
                        vm.set("paper",it)
                        if(night) vm.set("theme",1)
                    }
                    Text("字体")
                    Segment(listOf("衬线","无衬线","等宽"),fontIndex) { vm.set("readerFont",it) }
                    Text("行距")
                    Segment(listOf("紧凑","标准","宽松"),spacing) { vm.set("readerLeading",it) }
                    Text("页边距")
                    Segment(listOf("窄","标准","宽"),margin) { vm.set("readerMargin",it) }
                }
                if (!original) TextButton({
                    vm.set("size",19); vm.set("readerFont",0); vm.set("readerLeading",1)
                    vm.set("readerMargin",1); vm.set("paper",0)
                }) { Text("恢复默认排版") }
            }
            }
        }
    }
}

// Serialize rasterization and limit pixel dimensions independently of source page size.
internal val rendering = kotlinx.coroutines.sync.Semaphore(1)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PdfPage(file: File, index: Int, dim: Boolean, single: Boolean, trim: Boolean, tap: (Int) -> Unit, select:Boolean, notes:List<Note>, selection:List<Glyph>,
            change:(List<Glyph>)->Unit, onZoom: (Boolean) -> Unit) {
    var image by remember(file,index) { mutableStateOf<ImageBitmap?>(null) }
    var inset by remember(file,index) { mutableIntStateOf(0) }
    var failed by remember(file,index) { mutableStateOf(false) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val zoomChanged by rememberUpdatedState(onZoom)
    LaunchedEffect(file,index) {
        rendering.acquire()
        try {
            val result = withContext(Dispatchers.IO) {
                val page = render(file,index,if (single) 1440 else 1080)
                val margin = if (single) whiteMargin(page.width, page.height) { y, row ->
                    page.getPixels(row,0,page.width,0,y,page.width,1)
                } else 0
                page.asImageBitmap() to margin
            }
            inset = result.second
            image = result.first
        }
        catch (e: Exception) { if (isActive) failed = true }
        finally { rendering.release() }
    }
    val bitmap = image
    if (bitmap == null) {
        Box((if (single) Modifier.fillMaxSize() else Modifier.fillMaxWidth().aspectRatio(.71f)).clickable { tap(0) },contentAlignment = Alignment.Center) {
            if (failed) Text("无法显示本页") else CircularProgressIndicator()
        }
        return
    }
    val saved = remember(notes) { notes.flatMap { boxes(it.regions) } }
    var chars by remember(file,index) { mutableStateOf<List<Glyph>?>(null) }
    var unavailable by remember { mutableStateOf(false) }
    var anchor by remember { mutableStateOf<Offset?>(null) }
    var endPoint by remember { mutableStateOf(Offset.Zero) }
    var pressing by remember { mutableStateOf(false) }
    val changeNow by rememberUpdatedState(change)
    LaunchedEffect(anchor != null) {
        if (anchor != null && chars == null) {
            unavailable = false
            chars = try { PdfReading.page(file,index) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { unavailable = true; emptyList() }
        }
    }
    val preview = remember(chars,anchor,endPoint) {
        val start = anchor
        val glyphs = chars
        if (start == null || glyphs == null || glyphs.none { it.w > 0 }) emptyList()
        else wordAt(glyphs,nearest(glyphs,start.x,start.y),nearest(glyphs,endPoint.x,endPoint.y))
    }
    LaunchedEffect(pressing,anchor,chars) {
        if (!pressing && anchor != null && chars != null) {
            if (preview.isNotEmpty()) changeNow(preview)
            else { delay(1800); chars = null }
            anchor = null
        }
    }
    val state = rememberTransformableState { factor, delta, _ ->
        scale = (scale * factor).coerceIn(1f,4f)
        offset = if (scale == 1f) Offset.Zero else offset + delta
        zoomChanged(scale > 1f)
    }
    val frame = if (single) Modifier.fillMaxSize().background(if (dim) Color(0xff919190) else Color.White)
        else Modifier.fillMaxWidth().aspectRatio(bitmap.width.toFloat()/bitmap.height)
    val onTap by rememberUpdatedState(tap)
    Box(frame.clipToBounds()
        .transformable(state = state, canPan = { scale > 1f }, enabled = !select)
        .pointerInput(select, single) {
            if (select) detectTapGestures { onTap(0) } else detectTapGestures(onTap = {
                onTap(when {
                    !single || scale > 1f -> 0
                    else -> tapZone(it.x, size.width)
                })
            },onDoubleTap = {
                scale = 1f; offset = Offset.Zero; zoomChanged(false)
            })
        }) {
        Box(Modifier.layout { measurable, constraints ->
            val w = constraints.maxWidth
            val h = constraints.maxHeight
            val (pw, ph) = if (single) pageSize(bitmap.width, bitmap.height, w, h, if (trim) inset else 0)
                else w to h
            val child = measurable.measure(Constraints.fixed(pw, ph))
            layout(w,h) { child.place((w-pw)/2, (h-ph)/2) }
        }.graphicsLayer {
            scaleX = scale
            scaleY = scale
            val x = size.width*(scale-1)/2
            val y = size.height*(scale-1)/2
            translationX = offset.x.coerceIn(-x,x)
            translationY = offset.y.coerceIn(-y,y)
            }) {
            Image(bitmap, "第 " + (index+1) + " 页",Modifier.fillMaxSize().alpha(if(dim) .52f else 1f))
            Canvas(Modifier.fillMaxSize().pointerInput(file,index) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val held = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                    fun normalized(p: Offset) = Offset(p.x/size.width,p.y/size.height)
                    pressing = true
                    anchor = normalized(held.position)
                    endPoint = normalized(held.position)
                    val complete = drag(held.id) { event ->
                        event.consume()
                        endPoint = normalized(event.position)
                    }
                    if (complete) currentEvent.changes.forEach { it.consume() }
                    else anchor = null
                    pressing = false
                }
            }) {
                fun paint(g:Glyph,c:Color) {
                    if (g.w > 0) drawRect(c,Offset(g.x*size.width,g.y*size.height),
                        androidx.compose.ui.geometry.Size(g.w*size.width,g.h*size.height))
                }
                saved.forEach { paint(it,Color(0x80ffca28)) }
                (preview.ifEmpty { selection }).forEach { paint(it,Color(0x662486ff)) }
            }
        }
        if (anchor != null && preview.isEmpty()) Text(when {
            chars == null -> "正在提取文字…"
            unavailable -> "文字解析失败"
            chars!!.none { it.w > 0 } -> "未识别到可选文字"
            else -> "拖动选择文字"
        }, Modifier.align(Alignment.BottomCenter).background(colors.surface).padding(5.dp),fontSize=12.sp)
    }
}

internal fun continuousReading(mode: Int?) = mode == 1

internal fun visibleHeight(offset: Int, height: Int, start: Int, end: Int) =
    (minOf(offset + height, end) - maxOf(offset, start)).coerceAtLeast(0)

// Only remove symmetric blank margins. Keep the full page height and a small gutter.
internal fun whiteMargin(width: Int, height: Int, read: (Int, IntArray) -> Unit): Int {
    val row = IntArray(width)
    var margin = width / 6
    var ink = false
    for (y in 0 until height) {
        read(y,row)
        for (x in row.indices) {
            val pixel = row[x]
            if ((pixel and 255) < 248 || ((pixel shr 8) and 255) < 248 || ((pixel shr 16) and 255) < 248) {
                ink = true
                margin = minOf(margin, x, width-1-x)
                if (margin == 0) return 0
            }
        }
    }
    return if (ink) (margin - width/50).coerceAtLeast(0) else 0
}

internal fun pageSize(width: Int, height: Int, screenW: Int, screenH: Int, margin: Int): Pair<Int,Int> {
    val ratio = minOf(screenW.toDouble() / (width - 2*margin), screenH.toDouble() / height)
    return (width*ratio).toInt().coerceAtLeast(1) to (height*ratio).toInt().coerceAtLeast(1)
}
