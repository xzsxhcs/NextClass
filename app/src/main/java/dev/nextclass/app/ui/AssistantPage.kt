package dev.nextclass.app.ui
import androidx.activity.compose.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import dev.nextclass.app.*
import dev.nextclass.app.R
import dev.nextclass.app.domain.*
import dev.nextclass.app.data.*
import java.time.*
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import dev.nextclass.app.ai.*
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged

private val frame=RoundedCornerShape(12.dp)

@Composable internal fun AssistantPage(ai:Assistant,book:Book,now:ZonedDateTime,settings:(Int)->Unit,
        calendar:(LocalDate)->Unit,edit:(Proposal,Int)->Unit,open:(Slot)->Unit){
    val today=now.toLocalDate()
    val day=ai.anchor?:today
    val ctx=LocalContext.current
    val selected by produceState<List<Slot>>(emptyList(),book,day,now.zone){
        value=withContext(Dispatchers.Default){book.slots(day,zone=now.zone)}
    }
    val tasks by produceState<List<Slot>>(emptyList(),book,today,now.zone){
        value=withContext(Dispatchers.Default){book.slots(today.minusDays(7),today.plusDays(30),zone=now.zone){it.task&&it.actual==null}.sortedBy{it.b}.take(60)}
    }
    var menu by remember{mutableStateOf(0)}
    var focus by remember{mutableStateOf(false)}
    val keyboard=LocalFocusManager.current
    val field=remember{FocusRequester()}
    val scroll=rememberLazyListState()
    val proposal=ai.pending
    val chat=ai.current
    var switchTo by remember{mutableStateOf<Conversation?>(null)}
    fun change(to:Conversation){
        menu=0
        if(proposal!=null)switchTo=to else ai.switch(to)
    }
    fun send(t:String){keyboard.clearFocus();if(ai.ready)ai.send(t)else{ai.input=t;settings(1)}}
    LaunchedEffect(chat,proposal?.token,ai.error){
        delay(80)
        val index=when{
            ai.error.isNotEmpty()->scroll.layoutInfo.totalItemsCount-1
            chat.lines.isNotEmpty()->chat.lines.size
            else->0
        }
        if(index>=0)scroll.scrollToItem(index)
    }
    BoxWithConstraints(Modifier.fillMaxSize()){
        val short=maxHeight<210.dp
        val compact=maxHeight<340.dp
        Column(Modifier.fillMaxSize()){
            if(!compact||(!focus&&!short))Row(Modifier.fillMaxWidth().padding(start=17.dp,end=6.dp,top=4.dp),verticalAlignment=Alignment.CenterVertically){
                Line("AI 助手",Modifier.weight(1f),20,bold=true)
                Tool(R.drawable.ic_history,"对话记录"){if(!ai.busy)menu=1}
                Tool(R.drawable.ic_prefs,"助手设置"){settings(1)}
                Tool(R.drawable.ic_add,"新建对话"){if(!ai.busy)change(Conversation())}
            }
            if(!compact)Row(Modifier.fillMaxWidth().padding(start=17.dp,end=9.dp,bottom=5.dp),verticalAlignment=Alignment.CenterVertically){
                Line((if(day==today)"今天 · " else if(day.year!=today.year)"${day.year}年" else "")+day.md()+" "+weekdayLabel(day.dayOfWeek),
                    Modifier.clickable{choose(ctx,day){ai.select(it)}}.padding(vertical=8.dp),13,cs.primary,true)
                Box(Modifier.clickable{choose(ctx,day){ai.select(it)}}.padding(vertical=8.dp)){Glyph(R.drawable.ic_down,"选择日期",cs.primary,16)}
                Spacer(Modifier.weight(1f))
                Line("${selected.count{it.e.course}} 节课 · ${selected.count{!it.e.course}} 项安排",
                    Modifier.clickable{calendar(day)}.padding(6.dp),13,muted)
            }
            HorizontalDivider(thickness=.5.dp)
            LazyColumn(Modifier.fillMaxWidth().weight(1f),state=scroll,
                contentPadding=PaddingValues(horizontal=16.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
                item{
                    if(chat.lines.isEmpty()){
                        if(!ai.ready)Surface(shape=frame,color=cs.surfaceVariant){
                            Column(Modifier.fillMaxWidth().padding(14.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                                Text("连接 AI 服务",fontSize=17.sp,fontWeight=FontWeight.SemiBold)
                                Text("使用自己的 API Key 查询和规划日程。每次修改都需要你确认。",fontSize=14.sp,color=muted)
                                TextButton({settings(1)},contentPadding=PaddingValues(horizontal=1.dp)){
                                    Text("前往设置");Glyph(R.drawable.ic_next,null,cs.primary,16)
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Line("${day.md()} · 日历",n=13,c=muted,bold=true)
                        if(selected.isEmpty())Line("这一天还没有安排",Modifier.padding(vertical=12.dp),14,muted)
                        val items=selected.filter{day!=today||it.b>now}.take(3)
                        if(items.isEmpty()&&selected.isNotEmpty())Line("今天的安排已结束",Modifier.padding(vertical=12.dp),14,muted)
                        for(s in items)Row(Modifier.fillMaxWidth().clickable{open(s)}.padding(vertical=9.dp),verticalAlignment=Alignment.CenterVertically){
                            Line(s.range(book.p),n=13,c=muted);Spacer(Modifier.width(13.dp))
                            Line(s.e.displayTitle,Modifier.weight(1f),14)
                        }
                        HorizontalDivider(thickness=.5.dp)
                        Item("近期待办","${tasks.size} 项"){menu=2}
                        Item("规划偏好","作息与限制"){settings(2)}
                    }else if(!ai.ready)Item("助手已关闭","前往设置"){settings(1)}
                }
                items(chat.lines){line->
                    val mine=line.role=="user"
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=if(mine)Arrangement.End else Arrangement.Start){
                        if(mine)Spacer(Modifier.width(25.dp))
                        Text(line.content,if(mine)Modifier.background(cs.primaryContainer,frame).padding(12.dp)
                            else Modifier.padding(vertical=3.dp),fontSize=if(line.role=="local")14.sp else 15.sp,
                            color=if(mine||line.role=="local")cs.primary else cs.onSurface,lineHeight=22.sp)
                    }
                }
                if(ai.partial.isNotBlank())item{Text(ai.partial,fontSize=15.sp,lineHeight=22.sp)}
                if(ai.pending==null&&chat.lines.lastOrNull()?.role=="assistant"&&!ai.busy){
                    item{Line("文字回复 · 未更改日历",n=12,c=muted)}
                }
                if(ai.proof.isNotBlank())item{
                    Surface(shape=frame,color=cs.surfaceVariant){
                        Column(Modifier.fillMaxWidth().padding(12.dp)){
                            Line("本机核算",c=cs.primary,n=12,bold=true)
                            Text(ai.proof,fontSize=13.sp,lineHeight=20.sp)
                        }
                    }
                }
                if(proposal!=null){
                    item{Line("待确认 · ${proposal.changes.size} 项    ${proposal.issues.size} 项冲突",bold=true)}
                    items(proposal.changes.size){i->
                        PlanCard(proposal,i,!ai.busy,{edit(proposal,i)},{ai.revise(proposal,i,null)})
                    }
                    item{
                        val stale=book!=proposal.base||proposal.habits!=ai.options.habits
                        if(stale)Text("日历或作息已变，请取消后重新生成。",color=cs.error)
                        if(proposal.recurring)Text("重复项仅预检起点后 366 天，整组修改会影响历史。",fontSize=13.sp,color=muted)
                        Button({if(proposal.broadDelete)ai.confirm=proposal.token else ai.commit(proposal.token)},
                            Modifier.fillMaxWidth(),enabled=!ai.busy&&!stale&&proposal.issues.isEmpty(),shape=frame){
                            Text(if(proposal.issues.isEmpty())"确认执行" else "请先解决冲突")
                        }
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                            TextButton({field.requestFocus()},enabled=!ai.busy){Text("继续调整")}
                            TextButton(ai::discard,enabled=!ai.busy){Text("取消方案")}
                        }
                    }
                }
                ai.receipt?.let{r->item{
                    Surface(shape=frame,color=cs.surfaceVariant){Column(Modifier.fillMaxWidth().padding(10.dp)){
                        Line("已保存 ${r.count} 项变更",bold=true)
                        Row(Modifier.horizontalScroll(rememberScrollState())){
                            TextButton({calendar(r.day)}){Text("查看日历")}
                            TextButton(ai::undo,enabled=!ai.busy&&r.after==book){
                                Glyph(R.drawable.ic_undo,null,cs.primary,16);Text(" 撤销刚才的操作")
                            }
                        }
                        if(r.after!=book)Text("日历已再次更新，撤销已锁定。",fontSize=12.sp,color=muted)
                    }}
                }}
                if(ai.error.isNotEmpty())item{Text(ai.error,color=cs.error,fontSize=14.sp)}
            }
            if(ai.busy&&!compact)Row(Modifier.padding(horizontal=16.dp,vertical=5.dp),verticalAlignment=Alignment.CenterVertically){
                CircularProgressIndicator(Modifier.size(15.dp),strokeWidth=1.5.dp)
                Line(ai.status,Modifier.padding(start=9.dp),13,muted)
            }
            if(!focus&&!compact&&!ai.busy&&proposal==null)Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal=14.dp),horizontalArrangement=Arrangement.spacedBy(7.dp)){
                val cmds=listOf("规划这天" to "请规划 $day 的学习和休息，先查课表，如缺少目标请问我。",
                    "查找空闲" to "$day 有哪些空闲时段？","规划明天" to "请参考课表帮我规划明天的学习。",
                    "今天剩余时间" to "帮我安排今天剩余时间。","近期任务" to "近期有哪些未完成的待办快到期了？",
                    "总结本周" to "总结本周安排，区分计划和实际记录。",
                    "学习复盘" to "请做本周学习复盘，统计学习计划、实际记录、未完成任务和下周建议。")
                cmds.forEach{(title,q)->SuggestionChip({send(q)},{Text(title,fontSize=13.sp)})}
            }
            if(!compact&&(focus||ai.days>1)){
                val hint=remember(ai.input,ai.days,day,proposal?.token){runCatching{ai.window(ai.input,today).toString()}.getOrDefault("请检查日期")}
                Line("查询 · $hint   修改范围",Modifier.clickable{menu=3}.padding(horizontal=16.dp,vertical=5.dp),12,muted)
            }
            Row(Modifier.fillMaxWidth().padding(start=14.dp,end=9.dp,bottom=9.dp,top=2.dp),verticalAlignment=Alignment.CenterVertically){
                OutlinedTextField(ai.input,{ai.input=it.take(1800)},Modifier.weight(1f).focusRequester(field)
                    .onFocusChanged{focus=it.isFocused},placeholder={Line(if(proposal==null)"询问日程，或描述计划" else "继续调整这份方案",c=muted)},
                    shape=frame,maxLines=if(compact)1 else 4,enabled=!ai.busy,textStyle=LocalTextStyle.current.copy(fontSize=15.sp))
                Spacer(Modifier.width(7.dp))
                FilledIconButton({if(ai.canStop)ai.stop() else send(ai.input)},enabled=ai.canStop||!ai.busy&&ai.input.isNotBlank(),shape=frame){
                    Glyph(if(ai.canStop)R.drawable.ic_stop else R.drawable.ic_send,if(ai.canStop)"停止生成" else "发送",LocalContentColor.current)
                }
            }
        }
    }
    if(menu!=0)AlertDialog({menu=0},title={Text(listOf("","对话记录","近期待办","查询范围")[menu],fontSize=18.sp)},text={
        Column(Modifier.verticalScroll(rememberScrollState())){
            when(menu){
                1->{
                    if(ai.history.isEmpty())Text("本机还没有保存过对话")
                    for(c in ai.history)Item(c.lines.firstOrNull()?.content.orEmpty().take(38),"${c.lines.size} 条"){change(c)}
                }
                2->{
                    Text("近 7 天至未来 30 天 · 最多 60 项",fontSize=12.sp,color=muted)
                    if(tasks.isEmpty())Text("没有未完成的待办")
                    tasks.forEach{s->Item(s.e.title,(if(s.b<now)"逾期 " else "")+s.b.toLocalDate().md()+" "+s.b.toLocalTime().show(book.p)){menu=0;open(s)}}
                }
                3->{
                    Text("自动识别消息中的日期。扩展时从选中日算起，共不超过 31 天。",fontSize=13.sp)
                    Item("跟随今天"){ai.select(null);menu=0}
                    listOf(1,7,14,31).forEach{n->Item(if(n==1)"按消息自动识别" else "选中日起 $n 天",if(n==ai.days)"已选" else ""){ai.days=n;menu=0}}
                }
            }
        }
    },confirmButton={TextButton({menu=0}){Text("关闭")}})
    switchTo?.let{dest->Confirm("放弃当前草案？","切换对话后仅保留文字记录。","继续",{switchTo=null}){ai.switch(dest);switchTo=null}}
    ai.confirm?.let{token->if(proposal!=null&&proposal.token==token){
        val count=proposal.changes.count{it.value==null}
        Confirm(if(proposal.broadDelete)"确认批量删除？" else "确认提交当前方案？",
            "共 ${proposal.changes.size} 项操作，其中 $count 项删除。整组操作会影响多天，请仔细核对范围。","确认执行",{ai.confirm=null}){ai.commit(token)}
    }}
}

@Composable internal fun PlanCard(p:Proposal,i:Int,enabled:Boolean,edit:()->Unit,remove:()->Unit){
    val c=p.changes[i]
    val old=c.old
    val e=c.value
    val color=when{old==null->if(dark)Color(0xff81d6a5)else Color(0xff217147)
        e==null->cs.error;else->if(dark)Color(0xff94bffb)else Color(0xff295f9b)}
    val icon=when{old==null->R.drawable.ic_add;e==null->R.drawable.ic_remove;else->R.drawable.ic_edit}
    Surface(shape=frame,color=color.copy(alpha=if(dark).12f else .065f)){
        Column(Modifier.fillMaxWidth().padding(horizontal=13.dp,vertical=9.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){
                Glyph(icon,c.kind,color,18)
                Line("  ${c.kind}"+(if(old?.e?.recurring==true)" · ${c.scope}" else ""),Modifier.weight(1f),14,color,true)
                if(enabled)Tool(R.drawable.ic_close,"从方案移除",remove)
            }
            @Composable fun details(prefix:String,event:Event,d:LocalDate){
                Text(prefix+event.displayTitle,fontSize=16.sp,fontWeight=FontWeight.SemiBold)
                val slot=event.at(d,p.created.zone)
                Text("$d  "+(slot?.range(LocalP.current)?:"时刻无效")+(slot?.let{"  ·  ${duration(minutes(it.a,it.b))}"}?:""),fontSize=14.sp)
                Text(event.cycle()+" · "+event.category+" · "+alertText(event.alerts),fontSize=13.sp,color=muted)
                if(event.location.isNotBlank())Text(event.location,fontSize=13.sp)
                if(event.notes.isNotBlank())Text(event.notes,fontSize=13.sp)
            }
            if(old!=null)details(if(e==null)"" else "原 · ",old.e,if(c.span==Span.ALL)old.e.date else old.day)
            if(e!=null){
                if(old!=null)HorizontalDivider(Modifier.padding(vertical=5.dp))
                details(if(old!=null)"改为 · " else "",e,e.dates(e.date).firstOrNull()?:e.date)
            }
            p.issues[i]?.let{
                val warning=if(dark)Color(0xffffbe84)else Color(0xff974d0b)
                Row{Glyph(R.drawable.ic_alert,"冲突",warning,18);Text(" 冲突 · $it",color=warning,fontSize=14.sp)}
            }
            if(e!=null)TextButton(edit,enabled=enabled,contentPadding=PaddingValues(horizontal=2.dp)){Text("单独编辑")}
        }
    }
}
