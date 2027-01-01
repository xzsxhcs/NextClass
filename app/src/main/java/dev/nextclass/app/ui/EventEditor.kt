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

data class Editing(val value:Event,val old:Slot?=null,val span:Span=Span.ONE)
@Composable fun SelectScope(s:Slot,close:()->Unit,edit:(Editing)->Unit,course:(Course)->Unit,cancel:()->Unit){
 AlertDialog(onDismissRequest=close,title={Text(s.e.title,fontSize=19.sp)},text={
   Column(Modifier.verticalScroll(rememberScrollState())){
      Text("${s.day}  ${s.range(LocalP.current)}",color=muted,fontSize=13.sp)
      if(s.e.location.isNotBlank())Text(s.e.location,fontSize=14.sp)
      if(s.c!=null){
         Item("仅修改此次"){edit(Editing(s.single(),s))}
         Item("修改整组课程"){course(s.c)}
         Item("另加一次补课"){edit(Editing(s.single()))}
         Item("本次停课",action=cancel)
      }else{
         Item("仅此次"){edit(Editing(s.single(),s))}
         Item("此次及之后"){edit(Editing(s.e.copy(date=s.day),s,Span.FUTURE))}
         Item("全部重复日程"){edit(Editing(s.e,s,Span.ALL))}
      }
      Item("复制为个人日程"){edit(Editing(s.single().copy(course=false,parent=null)))}
   }
 },confirmButton={TextButton(close){Text("关闭")}})
}
@Composable fun EventEditor(edit:Editing,b:Book,busy:Boolean,close:()->Unit,copy:(Editing)->Unit,draft:Boolean=false,save:suspend (Event?)->Boolean){
 var v by remember{mutableStateOf(edit.value)}
 var start by rememberSaveable{mutableStateOf(if(v.allDay)"09:00" else v.start.toString())}
 var end by rememberSaveable{mutableStateOf(if(v.allDay)"10:00" else v.end.toString())}
 var actual by remember{mutableStateOf(v.actual?.toString().orEmpty())}
 var quickEntry by rememberSaveable{mutableStateOf("")}
 var quickError by remember{mutableStateOf<String?>(null)}
 var step by rememberSaveable{mutableStateOf(v.rule.interval.toString())}
 var error by remember{mutableStateOf<String?>(null)}
 var del by remember{mutableStateOf(false)}
 var overlap by remember{mutableStateOf<Pair<Event,Slot>?>(null)}
 var checking by remember{mutableStateOf(false)}
 val scope=rememberCoroutineScope()
 val ctx=LocalContext.current
 val s=parseTime(start);val t=parseTime(end)
 val allowRepeat=edit.old?.c==null&&!(edit.old?.e?.recurring==true&&edit.span==Span.ONE)&&v.parent==null
 val label=when{edit.old==null->if(v.course)"新增补课" else "新建日程";edit.span==Span.FUTURE->"此次及之后";edit.span==Span.ALL->"全部重复日程";edit.old.c!=null||edit.old.e.recurring->"仅此次";else->"编辑日程"}
 fun candidate():Event{
   val a=if(v.allDay)LocalTime.MIN else requireNotNull(s){"请使用 09:45 或 0945"}
   val z=if(v.allDay)LocalTime.MIN else requireNotNull(t){"请使用 11:15 或 1115"}
   val recorded=if(v.task&&!v.recurring&&actual.isNotEmpty())requireNotNull(actual.toIntOrNull()?.takeIf{it in 0..1440}){"实际用时须为 0 到 1440 分钟"}else null
   return v.copy(actual=recorded,title=v.title.trim(),start=a,end=z,rule=if(!v.recurring)Rule()else v.rule.copy(interval=step.toIntOrNull()?:0)).also{
      validate(it);require(it.dates(it.date).firstOrNull()!=null){"所选范围没有安排"}
   }
 }
 fun submit(e:Event?){
    scope.launch{if(checking||busy)return@launch;checking=true;try{if(save(e))close()}finally{checking=false}}
 }
 fun check(){
    if(checking||busy)return
    error=null
    val e=runCatching{candidate()}.getOrElse{error=it.message;return}
    scope.launch{
       checking=true
       val hit=withContext(Dispatchers.Default){b.conflict(e,edit.old,edit.span)}
       checking=false
       if(draft||hit==null)submit(e)else overlap=e to hit
    }
 }
 BackHandler { if(!busy&&!checking)close() }
 Box(Modifier.fillMaxSize()) {
    Surface(Modifier.fillMaxSize(),color=cs.background){
       Column(Modifier.fillMaxSize().appSafe()){
          Row(Modifier.fillMaxWidth().padding(horizontal=6.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically){
             Tool(R.drawable.ic_close,"关闭",close)
             Line(label,Modifier.weight(1f),17,bold=true)
             if(!draft&&edit.old!=null)Tool(R.drawable.ic_copy,"复制"){
                runCatching{candidate()}.onSuccess{copy(Editing(it.copy(id=uuid(),actual=null,rule=Rule(),skip=emptySet(),parent=null)))}.onFailure{error=it.message}
             }
             Button({check()},enabled=!busy&&!checking,shape=RoundedCornerShape(10.dp)){Text(if(draft)"更新草案" else "保存")}
          }
          error?.let{Text(it,Modifier.padding(horizontal=17.dp),color=cs.error)}
          Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start=16.dp,end=16.dp,top=8.dp,bottom=44.dp),verticalArrangement=Arrangement.spacedBy(11.dp)){
             Field("标题",v.title){v=v.copy(title=it.take(200))}
             if (edit.old == null && !v.course) {
                OutlinedTextField(
                    quickEntry,
                    { quickEntry = it.take(240); quickError = null },
                    Modifier.fillMaxWidth(),
                    label = { Text("中文快速输入") },
                    placeholder = { Text("例如：明天 20:00 复习高数 2小时") },
                    singleLine = true,
                    trailingIcon = {
                        TextButton(onClick = {
                            val parsed = QuickEntryParser.parse(quickEntry, v.date)
                            if (parsed != null) {
                                v = v.copy(title = parsed.title, date = parsed.date, category = parsed.category, task = parsed.task)
                                parsed.start?.let { start = it.toString() }
                                parsed.end?.let { end = it.toString() }
                                quickEntry = ""
                                quickError = null
                            } else quickError = "无法识别日程，请检查日期、时间和时长。"
                        }, enabled = quickEntry.isNotBlank()) { Text("套用") }
                    },
                    shape = RoundedCornerShape(10.dp),
                )
                quickError?.let { Text(it, color = cs.error, fontSize = 12.sp) }
             }
             Row(verticalAlignment=Alignment.CenterVertically){
               OutlinedButton({choose(ctx,v.date){v=v.copy(date=it)}},shape=RoundedCornerShape(10.dp),contentPadding=PaddingValues(12.dp,7.dp)){
                  Line("${v.date}  "+weekdayLabel(v.date.dayOfWeek),c=cs.primary)
               }
               Spacer(Modifier.weight(1f))
               if(!v.course){Line("全天");Spacer(Modifier.width(8.dp));Switch(v.allDay,{v=v.copy(allDay=it)})}
             }
             if(!v.allDay){
               Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
                 Field("开始",start,Modifier.weight(1f),true){start=it.take(5)}
                 Field(if(s!=null&&t!=null&&t<s)"结束 · 次日" else "结束",end,Modifier.weight(1f),true){end=it.take(5)}
               }
               Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(7.dp)){
                  for(n in listOf(-15L,-5L,5L,15L))SuggestionChip({
                     if(s!=null&&t!=null){
                        val d=v.date.atTime(s).plusMinutes(n)
                        start=d.toLocalTime().toString();end=t.plusMinutes(n).toString();v=v.copy(date=d.toLocalDate())
                     }
                  },{Text((if(n>0)"+" else "")+"$n 分")})
               }
             }
             Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                (b.p.cats.keys+v.category).forEach{cat->FilterChip(v.category==cat,{v=v.copy(category=cat,color=null)},{Text(cat)})}
             }
             Swatches(v.color?:b.p.cats[v.category]?:1){v=v.copy(color=if(v.color==it)null else it)}
             if(!v.course){
                Row(verticalAlignment=Alignment.CenterVertically){
                   Text("待办 · 结束时截止",Modifier.weight(1f),fontSize=14.sp)
                   Switch(v.task,{v=v.copy(task=it);if(!it)actual=""})
                }
                if(v.task&&!draft){
                    if(v.recurring)Text("完成时请选择「仅此次」记录实际用时",fontSize=13.sp,color=muted)
                    else Field("已完成填实际分钟，留空为待办",actual,num=true){actual=it.filter(Char::isDigit).take(4)}
                }
             }
             Field("地点",v.location){v=v.copy(location=it.take(300))}
             OutlinedTextField(v.notes,{v=v.copy(notes=it.take(8000))},Modifier.fillMaxWidth().keepVisible(),label={Text("备注")},shape=RoundedCornerShape(10.dp),maxLines=5)
             if(allowRepeat){
               HorizontalDivider()
               Line("重复",bold=true)
               val work=setOf(1,2,3,4,5)
               Options(listOf("单次","每天","每周","工作日","每月"),when(v.rule.freq){Freq.ONCE->0;Freq.DAILY->1;Freq.WEEKLY->if(v.rule.weekdays==work)3 else 2;Freq.MONTHLY->4}){
                 v=v.copy(rule=Rule(listOf(Freq.ONCE,Freq.DAILY,Freq.WEEKLY,Freq.WEEKLY,Freq.MONTHLY)[it],weekdays=if(it==3)work else emptySet(),until=if(it==0)null else v.rule.until),skip=if(it==0)emptySet()else v.skip)
                 step="1"
               }
               if(v.recurring){
                 if(v.rule.freq==Freq.WEEKLY){
                    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(4.dp)){
                       val days=v.rule.weekdays.ifEmpty{setOf(v.date.dayOfWeek.value)}
                       for(i in 1..7)FilterChip(i in days,{
                          v=v.copy(rule=v.rule.copy(weekdays=if(i in days)days-i else days+i))
                       },{Text("一二三四五六日"[i-1].toString())})
                    }
                 }
                 Row(verticalAlignment=Alignment.CenterVertically){
                    Field("间隔"+when(v.rule.freq){Freq.MONTHLY->"月";Freq.WEEKLY->"周";else->"天"},step,Modifier.width(94.dp),true){step=it.filter(Char::isDigit).take(3)}
                    TextButton({choose(ctx,v.rule.until?:v.date){v=v.copy(rule=v.rule.copy(until=it))}}){Text(v.rule.until?.let{"至 $it"}?:"添加截止日期")}
                    if(v.rule.until!=null)Tool(R.drawable.ic_close,"不限日期"){v=v.copy(rule=v.rule.copy(until=null))}
                 }
               }
             }
             HorizontalDivider()
             Line("提醒",bold=true)
             Alerts(v.alerts,true){v=v.copy(alerts=it)}
             if(!Reminders.enabled(ctx))Text("通知未开启，可在设置中授权",color=muted,fontSize=13.sp)
             if(!draft&&edit.old!=null)TextButton({del=true},Modifier.fillMaxWidth()){Text(if(edit.old.c!=null)"本次停课" else "删除日程",color=cs.error)}
             Spacer(Modifier.height(12.dp))
          }
       }
    }
    if(del)Confirm("确认删除？","$label · ${edit.value.title}","删除",{del=false}){del=false;submit(null)}
    overlap?.let{(e,hit)->Confirm("时间重叠","${hit.day}  ${hit.range(b.p)}\n${hit.e.title}","仍然保存",{overlap=null}){overlap=null;submit(e)}}
 }
}
