package com.recursivemarmot.shijuan

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.*

internal fun tapZone(x: Float,width: Int) = when {
    x < width*.30f -> -1
    x > width*.70f -> 1
    else -> 0
}

// Observe short taps without consuming the drag or long press used by text selection.
internal suspend fun PointerInputScope.observeReadingTaps(tap:(Int)->Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(false,PointerEventPass.Initial)
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.singleOrNull() ?: break
            if (change.id != down.id || change.uptimeMillis-down.uptimeMillis >= viewConfiguration.longPressTimeoutMillis ||
                (change.position-down.position).getDistance() > viewConfiguration.touchSlop) break
            if (!change.pressed) {
                if (!change.isConsumed) tap(tapZone(down.position.x,size.width))
                break
            }
        }
    }
}

internal fun destination(value:String,total:Int) = value.toIntOrNull()?.takeIf { it in 1..total }?.minus(1)

@Composable
internal fun PageNavigator(page:Int,total:Int,notes:List<Note>,previous:Int,chapters:List<Chapter>,busy:Boolean,ready:Boolean,build:()->Unit,edit:(Note)->Unit,restore:()->Unit,close:()->Unit,go:(Int)->Unit) {
    var input by remember { mutableStateOf("") }
    val target = destination(input,total)
    val marks = remember(notes,total) {
        notes.filter { it.page in 0 until total }.sortedBy { it.page }
    }
    Panel("目录与标注",close) {
        Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(input,{ input=it.filter(Char::isDigit).take(9) },Modifier.weight(1f),
                label={ Text("第 "+(page+1)+" 页，共 $total 页") },placeholder={ Text("输入页码") },
                singleLine=true,isError=input.isNotEmpty() && target==null,
                keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))
            Button({target?.let(go)},enabled=target!=null) { Text("跳转") }
        }
        if(previous in 0 until total && previous!=page)
            TextButton(restore) { Text("回到跳转前 · 第 "+(previous+1)+" 页") }
        var kind by remember { mutableIntStateOf(0) }
        Segment(listOf("章节","书签","批注"),kind) { kind=it }
        if(kind==0) {
            if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if(chapters.isEmpty() && !busy)
                Text(if(ready) "未发现章节标题，可直接输入页码" else "正在准备目录",color=colors.onSurfaceVariant)
            if(!busy && !ready) TextButton(build) { Text("生成目录") }
            Group {
                LazyColumn(Modifier.heightIn(max=360.dp)) {
                    items(chapters) { chapter ->
                        Row(Modifier.fillMaxWidth().clickable { go(chapter.page) }.padding(16.dp)) {
                            Text(chapter.title,Modifier.weight(1f),color=if(chapter==chapters.lastOrNull { it.page<=page })
                                colors.primary else colors.onSurface)
                            Text((chapter.page+1).toString(),color=colors.onSurfaceVariant)
                        }
                    }
                }
            }
            return@Panel
        }
        val filtered=marks.filter { kind==0 || it.bookmark==(kind==1) }
        if(filtered.isEmpty()) Text("这里还没有记录",color=colors.onSurfaceVariant)
        Group {
            LazyColumn(Modifier.heightIn(max=340.dp)) {
                items(filtered,key={it.id}) { mark ->
                    Row(Modifier.fillMaxWidth().clickable {go(mark.page)}.padding(start=16.dp,end=4.dp),
                        verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(vertical=12.dp)) {
                            Text("第 "+(mark.page+1)+" 页",color=colors.primary,fontSize=13.sp)
                            Text(mark.thought.ifBlank {mark.quote}.ifBlank {if(mark.bookmark) "书签" else "笔记"},
                                maxLines=2,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        }
                        action(Icons.Outlined.Edit,"编辑记录") { edit(mark) }
                    }
                }
            }
        }
    }
}
