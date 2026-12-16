package com.recursivemarmot.shijuan

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.*
import androidx.datastore.preferences.core.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.*

class LibraryModel(private val app: Application) : AndroidViewModel(app) {
    private val dao = Room.databaseBuilder(app, Library::class.java, "library.db").build().catalog()
    val books = dao.shelf().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val notes = dao.notes().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val options = app.settings.data.stateIn(viewModelScope, SharingStarted.Eagerly, emptyPreferences())
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 20)
    fun set(key: String, value: Int) {
        viewModelScope.launch { app.settings.edit { it[intPreferencesKey(key)] = value } }
    }

    private val gate = Mutex()
    fun file(id: String) = File(app.filesDir, id)
    var current by mutableStateOf<Book?>(null)
    var status by mutableStateOf("")
    var searching by mutableStateOf(false)
    var results by mutableStateOf<List<Hit>>(emptyList())
    var searchInfo by mutableStateOf("")
    private var searchJob: Job? = null

    fun search(raw: String, category: Int) {
        searchJob?.cancel()
        results = emptyList()
        searchInfo = ""
        val query = raw.trim()
        searching = false
        if (query.isBlank()) return
        if (query.startsWith("https://")) {
            val name = Uri.parse(query).lastPathSegment ?: "网络文档"
            results = listOf(Hit(name, "文件直链", query, "下载"))
            return
        }
        searchJob = viewModelScope.launch {
            searching = true
            val sources = providerIds(category)
            val parts = mutableMapOf<Int,List<Hit>>()
            val failed = mutableListOf<String>()
            try {
                coroutineScope {
                    sources.forEach { id ->
                        launch {
                            try {
                                parts[id] = withContext(Dispatchers.IO) { searchProvider(query.removeSurrounding("《","》"),id) }
                            } catch (e: CancellationException) { throw e }
                            catch (e: Exception) {
                                ensureActive()
                                failed += providers[id]
                            }
                            results = aggregate(parts)
                            searchInfo = "已完成 " + (parts.size + failed.size) + "/" + sources.size +
                                if (failed.isEmpty()) "" else " · 暂不可用 " + failed.joinToString("、")
                        }
                    }
                }
            } finally { if (isActive) searching = false }
        }
    }

    fun open(book: Book, index: Int = book.page) {
        current = book.copy(page = index.coerceIn(0, book.total - 1))
        position(book.id, current!!.page)
    }
    fun position(id: String, page: Int) {
        viewModelScope.launch { dao.position(id, page, System.currentTimeMillis()) }
    }
    fun save(note: Note) { viewModelScope.launch { dao.save(note) } }
    fun delete(note: Note) { viewModelScope.launch { dao.remove(note) } }
    fun star(book: Book) { viewModelScope.launch { dao.star(book.id) } }
    fun remove(book: Book) {
        viewModelScope.launch(Dispatchers.IO) {
            gate.withLock {
                dao.remove(book)
                if (!file(book.id).delete()) messages.tryEmit("未能清除文件副本")
            }
        }
    }

    private suspend fun importOne(name: String, stream: InputStream): Pair<Book, Boolean> = gate.withLock {
        val temp = File.createTempFile("incoming", ".part", app.cacheDir)
        try {
            val job = currentCoroutineContext()
            val id = stream.copyChecked(temp) { job.ensureActive() }
            val known = dao.find(id)
            if (known != null && file(id).exists()) return@withLock known to false
            val type = detect(temp, name)
            val count = if (type == "PDF") pdf(temp).use { it.pageCount } else readSections(temp, type).size
            require(count > 0) { "文档没有可读页面" }
            val title = name.substringBeforeLast('.').ifBlank { "未命名文档" }
            val book = known ?: Book(id, title, type, name, total = count)
            check(temp.renameTo(file(id))) { "写入失败，请检查剩余空间" }
            try { dao.add(book) } catch (e: Exception) { file(id).delete(); throw e }
            book to true
        } finally { temp.delete() }
    }

    private fun transfer(items: List<suspend () -> Pair<Book, Boolean>>) {
        if (status.isNotEmpty() || items.isEmpty()) return
        viewModelScope.launch {
            var added = 0
            var duplicates = 0
            var failed = 0
            var reason = ""
            try {
                items.forEachIndexed { i, task ->
                    status = "正在获取并导入  " + (i + 1) + " / " + items.size
                    try {
                        val (book, fresh) = withContext(Dispatchers.IO) { task() }
                        if (fresh) added++ else duplicates++
                        if (items.size == 1 && current == null) open(book)
                    } catch (e: CancellationException) { throw e }
                    catch (e: Exception) {
                        failed++
                        reason = when (e) {
                            is SecurityException -> "加密或无权读取"
                            is IllegalArgumentException, is IllegalStateException -> e.message ?: "无法识别格式"
                            else -> "文件损坏、空间不足或网络不可用"
                        }
                    }
                }
                messages.emit("新增 $added · 重复 $duplicates · 失败 $failed  $reason")
            } finally { status = "" }
        }
    }
    fun importFiles(uris: List<Uri>) = transfer(uris.map { uri ->
        suspend {
            val resolver = app.contentResolver
            val column = OpenableColumns.DISPLAY_NAME
            val name = resolver.query(uri, arrayOf(column), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            } ?: uri.lastPathSegment ?: "文档"
            resolver.openInputStream(uri)!!.use { importOne(name, it) }
        }
    })
    fun download(hit: Hit) = transfer(listOf(suspend {
        fetch(hit.url).use {
            val name = when (hit.format) {
                "PDF" -> hit.title + ".pdf"
                "EPUB" -> hit.title + ".epub"
                else -> hit.title
            }
            importOne(name, it.body!!.byteStream())
        }
    }))

    fun export(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                app.contentResolver.openOutputStream(uri, "wt")!!.bufferedWriter().use { writer ->
                    notes.value.forEach {
                        writer.appendLine("## " + it.title + " · " + (it.page + 1))
                        writer.appendLine(if (it.bookmark) "书签" else "> " + it.quote.replace("\n", "\n> "))
                        writer.appendLine("\n" + it.thought + "\n")
                    }
                }
            }.onSuccess { messages.tryEmit("笔记已导出") }.onFailure { messages.tryEmit("导出失败") }
        }
    }
}
