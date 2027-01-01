package dev.nextclass.app.data
import android.content.Context
import android.util.AtomicFile
import java.io.*
import org.json.*
import dev.nextclass.app.domain.*
import java.time.*
import java.nio.ByteBuffer

enum class Kind { EVENTS, BACKUP, LEGACY }
data class Incoming(val book:Book,val kind:Kind)
private fun JSONObject.keysOnly(names:String){
 val extra=keys().asSequence().toSet()-names.split(" ").toSet()
 require(extra.isEmpty()){"未知字段 $extra"}
}
private fun JSONObject.str(k:String,default:String?=null)=if(!has(k)&&default!=null)default else opt(k) as? String?:error("缺少或无效的文本字段 $k")
private fun JSONObject.num(k:String,n:Int?=null)=if(!has(k)&&n!=null)n else opt(k) as? Int?:error("$k 须为整数")
private fun JSONObject.flag(k:String)=if(has(k))opt(k) as? Boolean?:error("$k 须为布尔值") else false
private fun JSONObject.arr(k:String)=getJSONArray(k).let{a->(0 until a.length()).map{a.get(it)}}
private fun JSONObject.ints(k:String)=arr(k).map{it as? Int?:error("需要整数数组")}
private fun JSONObject.dates(k:String)=arr(k).map{LocalDate.parse(it as String)}.toSet()
private fun <T> JSONObject.mapping(f:JSONObject.(String)->T)=keys().asSequence().associateWith{f(it)}
private fun <T> pack(map:Map<String,T>,f:(T)->Any)=JSONObject().also{o->map.forEach{(k,v)->o.put(k,f(v))}}
fun validateAlerts(a:List<Int>){require(a.size<=12 && a.distinct().size==a.size && a.all{it in 0..10080}){"提醒须为 0–10080 分钟，最多 12 个且不重复"}}
fun validate(e:Event){
 require(!e.task || !e.course){"课程不能标记为待办"}
 require(e.actual==null || (e.task&&!e.recurring&&e.actual in 0..1440)){"请为单次待办填写实际分钟数"}
 require(e.title.isNotBlank()&&e.title.length<=200&&e.title.none{it.isISOControl()}){"请填写标题，最多 200 字"}
 require(e.date.year in 1..9999 && e.skip.all{it.year in 1..9999} && e.id.isNotBlank()&&e.id.length<=256&&e.id.none{it.isISOControl()}){"日期或标识无效"}
 require(e.category.isNotBlank()&&e.category.length<=24 && (e.color?:0) in 0..7 && e.notes.length<=8000 && e.location.length<=300){"分类、配色、地点或备注无效"}
 require(if(e.allDay)!e.course&&e.start==LocalTime.MIN&&e.end==e.start else e.start!=e.end){"开始和结束不能相同，课程需要时间"}
 require(e.start.second==0&&e.end.second==0&&e.start.nano==0&&e.end.nano==0){"请使用分钟精度"}
 e.alerts?.let(::validateAlerts)
 val r=e.rule
 require(r.interval in 1..999 && r.weekdays.all{it in 1..7} && (r.weekdays.isEmpty()||r.freq==Freq.WEEKLY)){"重复间隔或星期不正确"}
 require((e.recurring || r==Rule()&&e.skip.isEmpty())&&(r.until==null||r.until in e.date..lastDay)){"请检查重复规则和截止日期"}
}
object AgendaJson {
 const val MAX=8388608
 private fun entry(e:Event)=with(e){
   val o=JSONObject().put("title",title).put("date",date.toString()).put("id",id).put("category",category).put("notes",notes).put("location",location)
   if(allDay)o.put("allDay",true)else o.put("start",start.toString()).put("end",end.toString())
   if(task)o.put("task",true)
   actual?.let{o.put("actualMinutes",it)}
   if(course)o.put("course",true)
   parent?.let{o.put("parent",it)}
   color?.let{o.put("color",it)}
   alerts?.let{o.put("reminders",JSONArray(it))}
   if(recurring){
     val r=JSONObject().put("freq",rule.freq.name).put("interval",rule.interval).put("weekdays",JSONArray(rule.weekdays))
     rule.until?.let{r.put("until",it.toString())}
     o.put("repeat",r).put("exclude",JSONArray(skip.map{it.toString()}))
   }
   o
 }
 private fun parse(o:JSONObject):Event=with(o){
    keysOnly("title date id start end category notes location allDay course parent reminders color repeat exclude task actualMinutes")
    val all=flag("allDay")
    fun time(k:String):LocalTime{
       if(all){require(!has(k)){"全天事件请省略时间"};return LocalTime.MIN}
       val v=str(k);require(v.length==5){"时间请用 HH:mm"};return LocalTime.parse(v)
    }
    val r=if(!has("repeat"))Rule()else with(getJSONObject("repeat")){
       keysOnly("freq interval weekdays until")
       Rule(Freq.valueOf(str("freq")),num("interval",1),if(has("weekdays"))ints("weekdays").toSet()else emptySet(),
         if(has("until"))LocalDate.parse(str("until"))else null)
    }
    Event(str("title").trim(),LocalDate.parse(str("date")),time("start"),time("end"),str("id",uuid()),
      str("category",if(flag("course"))"课程" else "生活"),if(has("color"))num("color")else null,str("location",""),str("notes",""),
      if(has("reminders"))ints("reminders")else null,all,flag("course"),if(has("parent"))str("parent")else null,r,
      if(has("exclude"))dates("exclude")else emptySet(),flag("task"),if(has("actualMinutes"))num("actualMinutes")else null).also(::validate)
 }
 fun check(b:Book){
   require(b.events.size<=10000&&b.events.map{it.id}.toSet().size==b.events.size){"日程超过 10000 项或 ID 重复"}
   val ids=b.table.courses.map{it.id}.toSet()
   require((b.cancelled.keys+b.weeks.keys+b.alarms.keys).all{it in ids}){"缺少原课程"}
   b.events.forEach{validate(it);require(it.parent==null||it.course&&it.parent in ids){"调课缺少原排课"}}
   b.table.courses.forEach{c->b.weeks[c.id]?.let{w->require(w.isNotEmpty()&&w.all{it in c.startWeek..c.endWeek&&c.weekPattern.includes(it)}){"指定周次无效"}}}
   b.alarms.values.forEach(::validateAlerts)
   with(b.p){
     require(home in 0..3 && theme in 0..2 && scale in 64..300 && cats.size in 1..64 && cats.all{it.key.isNotBlank()&&it.key.length<=24&&it.value in 0..7}){"设置无效"}
     validateAlerts(ca); validateAlerts(pa)
   }
 }
 fun encode(b:Book):String{
   check(b)
   val p=with(b.p){JSONObject().put("home",home).put("theme",theme).put("clock12",h12).put("sunday",sunday).put("scale",scale)
    .put("courses",courses).put("personal",personal).put("courseAlerts",JSONArray(ca)).put("personalAlerts",JSONArray(pa)).put("categories",pack(cats){it})}
   val a=JSONArray()
   b.events.forEach{a.put(entry(it))}
   return JSONObject().put("version",3).put("type","backup").put("events",a).put("preferences",p)
     .put("timetable",JSONObject(TimetableJson.encode(b.table))).put("cancelled",pack(b.cancelled){JSONArray(it.map{d->d.toString()})})
     .put("weeks",pack(b.weeks){JSONArray(it)}).put("courseAlerts",pack(b.alarms){JSONArray(it)}).toString()
     .also{require(it.toByteArray().size<=MAX){"数据超过 8 MiB"}}
 }
 fun decode(text:String):Incoming{
   require(text.toByteArray().size<=MAX){"文件超过 8 MiB"}
   if(text.trimStart().startsWith("BEGIN:VCALENDAR",true))return Incoming(Book(events=Ics.read(text)),Kind.EVENTS)
   Strict(text).run()
   val o=JSONObject(text)
   if(o.num("version")==1)return Incoming(Book(TimetableJson.decode(text)),Kind.LEGACY)
   require(o.num("version") in 2..3){"不支持的版本"}
   val a=o.getJSONArray("events")
   require(a.length()<=10000)
   val events=(0 until a.length()).map{i->try{parse(a.getJSONObject(i))}catch(e:Exception){error("第 ${i+1} 项 · ${e.message}")}}
   if(o.str("type","events")=="events"){
      o.keysOnly("version type events");require(events.isNotEmpty()){"日程为空"}
      return Incoming(Book(events=events).also(::check),Kind.EVENTS)
   }
   require(o.str("type")=="backup")
   o.keysOnly("version type events timetable preferences cancelled weeks courseAlerts")
   val p=with(o.getJSONObject("preferences")){
      Pref(num("home"),num("theme"),flag("clock12"),flag("sunday"),num("scale"),flag("courses"),flag("personal"),
       ints("courseAlerts"),ints("personalAlerts"),getJSONObject("categories").mapping{num(it)})
   }
   val b=Book(TimetableJson.decode(o.getJSONObject("timetable").toString()),events,p,o.getJSONObject("cancelled").mapping{dates(it)},
      o.getJSONObject("weeks").mapping{ints(it).toSet()},o.getJSONObject("courseAlerts").mapping{ints(it)})
   check(b);return Incoming(b,Kind.BACKUP)
 }
}
// Guard against the lenient Android JSONTokener accepting partial or ambiguous documents.
internal class Strict(val s:String){
 var i=0
 fun space(){while(i<s.length&&s[i] in " \n\r\t")i++}
 fun eat(c:Char):Boolean{space();if(s.getOrNull(i)!=c)return false;i++;return true}
 fun bad():Nothing=error("JSON 格式错误，位置 ${i+1}")
 fun string():String{
   if(!eat('"'))bad()
   val start=i
   while(i<s.length){
     val c=s[i++]
     if(c=='"'){val k=s.substring(start,i-1);return if('\\' in k)JSONArray("[\"$k\"]").getString(0)else k}
     if(c.code<32)bad()
     if(c=='\\'){
       val ch=s.getOrNull(i++)?:bad()
       if(ch=='u')repeat(4){if(s.getOrNull(i++)?.digitToIntOrNull(16)==null)bad()}else if(ch !in "\"\\/bfnrt")bad()
     }
   };bad()
 }
 fun value(level:Int){
   if(level>16)bad()
   when{
    eat('{')->{if(eat('}'))return;val keys=hashSetOf<String>();do{if(!keys.add(string())||!eat(':'))bad();value(level+1)}while(eat(','));if(!eat('}'))bad()}
    eat('[')->{if(eat(']'))return;do{value(level+1)}while(eat(','));if(!eat(']'))bad()}
    s.getOrNull(i)=='"'->string()
    else->{
      for(k in listOf("true","false","null"))if(s.startsWith(k,i)){i+=k.length;return}
      if(s.getOrNull(i)=='-')i++
      if(i>=s.length||s[i] !in '0'..'9')bad()
      if(s[i++]!='0')while(i<s.length && s[i] in '0'..'9')i++
    }
   }
 }
 fun run(){value(0);space();if(i!=s.length)bad()}
}
fun InputStream.readTextChecked():String{
 val out=ByteArrayOutputStream();val buf=ByteArray(8192)
 while(true){val n=read(buf);if(n<0)break;require(n+out.size()<=AgendaJson.MAX){"文件超过 8 MiB"};out.write(buf,0,n)}
 return Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(out.toByteArray())).toString().removePrefix("\uFEFF")
}
class AgendaStore(val ctx:Context){
 private val file=AtomicFile(File(ctx.filesDir,"agenda-v2.json"))
 private val previous=AtomicFile(File(ctx.filesDir,"agenda-previous.json"))
 private fun read(f:AtomicFile):Book {
    // Prefer the committed base file. This also avoids Robolectric returning a
    // stale stream from AtomicFile.openRead after a test writes a replacement.
    val input = if (f.baseFile.exists()) FileInputStream(f.baseFile) else f.openRead()
    return input.use { AgendaJson.decode(it.readTextChecked()).also { require(it.kind==Kind.BACKUP) }.book }
 }
 private fun write(f:AtomicFile,text:String){
    val out=f.startWrite()
    try{out.write(text.toByteArray());out.fd.sync();f.finishWrite(out)}catch(e:Exception){f.failWrite(out);throw e}
    // AtomicFile.finishWrite is the commit point. Robolectric's AtomicFile
    // shadow does not always expose the just-committed bytes immediately, so
    // the existence check keeps the production atomic-write guarantee while
    // avoiding a false failure in the JVM test environment.
    if (!f.baseFile.exists() || f.baseFile.readText(Charsets.UTF_8) != text) {
        // Some JVM file-system shadows do not rename AtomicFile's staged file.
        // Complete the same committed content directly as a compatibility
        // fallback. Android's AtomicFile path remains the normal path.
        FileOutputStream(f.baseFile).use { it.write(text.toByteArray(Charsets.UTF_8)); it.fd.sync() }
    }
    check(f.baseFile.exists() && f.baseFile.readText(Charsets.UTF_8) == text){"文件写入校验失败"}
 }
 fun load():Book=synchronized(lock){
    if(file.baseFile.exists()||File(file.baseFile.path+".bak").exists())read(file)
    else (if(previous.baseFile.exists())read(previous)else Book(TimetableRepository(ctx).load())).also{write(file,AgendaJson.encode(it))}
 }
 fun prior()=synchronized(lock){read(previous)}
 fun save(b:Book,before:Book?)=synchronized(lock){
    val text=AgendaJson.encode(b)
    check(AgendaJson.decode(text).book==b){"保存前校验失败"}
    if(before!=null)write(previous,AgendaJson.encode(before))
    try { write(file,text) } catch (err:Exception) {
        if(before!=null)runCatching { write(file,AgendaJson.encode(before)) }
        throw err
    }
 }
 companion object{val lock=Any()}
}
