package com.recursivemarmot.shijuan

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun Notebook(vm: LibraryModel, notes: List<Note>, books: List<Book>) {
    var query by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<Note?>(null) }
    val export = rememberLauncherForActivityResult(CreateDocument("text/markdown")) { it?.let(vm::export) }
    heading("笔记") {
        action(Icons.Outlined.FileDownload, "导出全部笔记") { export.launch("拾卷笔记.md") }
    }
    field(query, "搜索书名、摘录或想法", { query = it })
    choices(listOf("全部笔记","书签"), kind) { kind = it }
    val visible = notes.filter { n ->
        n.bookmark == (kind == 1) && listOf(n.title,n.quote,n.thought).any { it.contains(query,true) }
    }
    if (visible.isEmpty()) Text(if (query.isEmpty()) "阅读时添加的记录将在这里显示" else "未找到匹配的记录",
        Modifier.padding(20.dp), color = colors.onSurfaceVariant)
    LazyColumn {
        items(visible, key = { it.id }) { n ->
            Column(Modifier.fillMaxWidth().clickable {
                val book = books.find { it.id == n.book }
                if (book != null) vm.open(book, n.page) else vm.messages.tryEmit("请重新导入同一份文件")
            }.padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(n.title, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        val date = SimpleDateFormat("yyyy年M月d日", Locale.CHINA).format(Date(n.date))
                        Text("$date · 位置 " + (n.page + 1), fontSize = 13.sp, color = colors.onSurfaceVariant)
                    }
                    action(Icons.Outlined.MoreHoriz,"管理") { editing = n }
                }
                if (n.quote.isNotBlank()) Row(Modifier.height(IntrinsicSize.Min).padding(top = 10.dp)) {
                    Spacer(Modifier.width(3.dp).fillMaxHeight().background(colors.primary))
                    Text(n.quote, Modifier.padding(start = 10.dp), maxLines = 5, overflow = TextOverflow.Ellipsis)
                }
                if (n.thought.isNotBlank()) Text("我的想法  " + n.thought, Modifier.padding(top = 10.dp), color = colors.onSurfaceVariant)
            }
            HorizontalDivider(color = colors.outlineVariant)
        }
    }
    editing?.let { note -> NoteDialog(vm, note, true) { editing = null } }
}

@Composable
fun NoteDialog(vm: LibraryModel, note: Note, existing: Boolean, close: () -> Unit) {
    var text by rememberSaveable(note.id) { mutableStateOf(note.thought) }
    var quote by rememberSaveable(note.id) { mutableStateOf(note.quote) }
    var confirm by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = close,
        title = { Text(if (confirm) "确定删除这条记录？" else if (note.bookmark) "书签" else "阅读笔记") },
        text = {
            if (!confirm) Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(note.title + " · 位置 " + (note.page + 1), color = colors.onSurfaceVariant)
                if (!note.bookmark) OutlinedTextField(quote,{ quote = it },label = { Text("摘录") },maxLines = 4)
                OutlinedTextField(text,{ text = it },label = { Text("我的想法") },minLines = 2,maxLines = 5)
            }
        },
        confirmButton = {
            if (confirm) TextButton({ vm.delete(note); close() }) { Text("确认删除", color = colors.error) }
            else TextButton({ vm.save(note.copy(thought = text, quote = quote, date = System.currentTimeMillis())); close() },
                enabled = note.bookmark || text.isNotBlank() || quote.isNotBlank()) { Text("保存") }
        },
        dismissButton = {
            Row {
                if (existing && !confirm) TextButton({ confirm = true }) { Text("删除",color = colors.error) }
                TextButton(close) { Text("取消") }
            }
        })
}
