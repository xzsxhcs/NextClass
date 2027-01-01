package dev.nextclass.app.data
import java.time.*
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import dev.nextclass.app.domain.*

enum class Mode{ MERGE,DATES,RESTORE }
data class Preview(val book:Book,val added:Int,val duplicates:Int,val conflicts:Int,val removed:Int=0)
fun preview(base:Book,input:Incoming,mode:Mode,selected:Set<LocalDate> = emptySet()):Preview{
 val src=input.book
 var b=base
 var dup=0;var overlap=0;var removed=0;var added=0
 if(mode==Mode.RESTORE){
    require(input.kind!=Kind.EVENTS)
    val next=if(input.kind==Kind.LEGACY)Book(src.table,base.events.filter{it.parent==null},base.p)else src
    return Preview(next,src.events.size+src.table.courses.size,0,0,base.table.courses.size+base.events.size-(next.events.size-src.events.size))
 }
 if(mode==Mode.DATES){
    require(input.kind==Kind.EVENTS&&selected.isNotEmpty()&&src.events.none{it.recurring}){"请勾选日期，只支持非重复日程"}
    b=b.copy(events=b.events.mapNotNull{e->
       if(e.course)e else if(!e.recurring){if(e.date in selected){removed++;null}else e}
       else{val x=selected.filter{e.dates(it,it).any()};removed+=x.size;e.copy(skip=e.skip+x)}
    })
 }
 if(src.table.courses.isNotEmpty()){
   require(b.table.courses.isEmpty()||b.table.semester==src.table.semester){"学期不同，请备份后选择恢复替换"}
   if(b.table.courses.isEmpty())b=b.copy(table=b.table.copy(semester=src.table.semester))
   for(c in src.table.courses){
      val same=b.table.courses.find{it.id==c.id||it.copy(id=c.id)==c}
      if(same!=null){require(same.copy(id=c.id)==c){"课程 ID 相同但内容不同，请检查"};dup++;continue}
      if(src.dates(c).any{b.conflict(src.event(c,it))!=null})overlap++
      added++
      b=b.copy(table=b.table.copy(courses=b.table.courses+c),cancelled=b.cancelled+src.cancelled.filterKeys{it==c.id},
        weeks=b.weeks+src.weeks.filterKeys{it==c.id},alarms=b.alarms+src.alarms.filterKeys{it==c.id})
   }
 }
 val known=b.events.mapTo(hashSetOf()){it.copy(id="_")}
 val ids=b.events.mapTo(hashSetOf()){it.id}
 for(e in src.events){
    if(mode==Mode.DATES&&e.date !in selected)continue
    if(!known.add(e.copy(id="_"))|| !e.recurring&&b.slots(e.date).any{s->
       val x=s.e
       s.day==e.date&&x.start==e.start&&x.end==e.end&&(x.course||x.recurring)&&
       (x.title==e.title || x.course&&e.course&&(x.title.startsWith(e.title)||e.title.startsWith(x.title)))
    }){dup++;continue}
    if(b.conflict(e)!=null)overlap++
    val v=if(ids.add(e.id))e else e.copy(id=uuid())
    b=b.copy(events=b.events+v);added++
 }
 AgendaJson.check(b)
 return Preview(b,added,dup,overlap,removed)
}

object Ics{
 private val fmt=DateTimeFormatter.ofPattern("uuuuMMdd'T'HHmmss",java.util.Locale.ROOT).withResolverStyle(ResolverStyle.STRICT)
 private val iso=DateTimeFormatter.BASIC_ISO_DATE
 private val week=listOf("MO","TU","WE","TH","FR","SA","SU")
 private fun quote(s:String)=s.replace("\\","\\\\").replace("\r","").replace("\n","\\n").replace(",","\\,").replace(";","\\;")
 private fun unquote(s:String)=Regex("""\\(.)""").replace(s){if(it.groupValues[1].lowercase()=="n")"\n" else it.groupValues[1]}
 fun write(b:Book)=buildString {
    fun line(s:String){
       var n=0
       for(c in s){
          val add=when{c.code<128->1;c.code<2048->2;c.isHighSurrogate()->4;c.isLowSurrogate()->0;else->3}
          if(n+add>75){append("\r\n ");n=1}
          append(c);n+=add
       };append("\r\n")
    }
    line("BEGIN:VCALENDAR");line("VERSION:2.0");line("PRODID:-//NextClass//Agenda 2//ZH")
    val now=LocalDateTime.now(ZoneOffset.UTC).format(fmt)
    fun emit(e:Event){
       val d=e.copy(skip=emptySet()).dates(e.date).firstOrNull()?:return
       fun stamp(day:LocalDate,time:LocalTime)=if(e.allDay)";VALUE=DATE:"+day.format(iso)else ":"+day.atTime(time).format(fmt)
       line("BEGIN:VEVENT");line("UID:"+quote(e.id));line("DTSTAMP:${now}Z")
       line("DTSTART"+stamp(d,e.start));line("DTEND"+stamp(if(e.overnight)d.plusDays(1)else d,e.end))
       line("SUMMARY:"+quote(e.title));line("CATEGORIES:"+quote(e.category))
       if(e.course)line("X-NEXTCLASS-COURSE:TRUE")
       if(e.location.isNotEmpty())line("LOCATION:"+quote(e.location))
       if(e.notes.isNotEmpty())line("DESCRIPTION:"+quote(e.notes))
       e.color?.let{line("X-NEXTCLASS-COLOR:$it")}
       if(e.recurring){
          val r=e.rule
          var rule="RRULE:FREQ=${r.freq};INTERVAL=${r.interval}"
          if(r.weekdays.isNotEmpty())rule+=";BYDAY="+r.weekdays.sorted().joinToString(","){week[it-1]}
          r.until?.let{rule+=";UNTIL="+if(e.allDay)it.format(iso)else it.atTime(23,59,59).format(fmt)}
          line(rule);e.skip.forEach{line("EXDATE"+stamp(it,e.start))}
       }
       if(e.alerts?.isEmpty()==true)line("X-NEXTCLASS-ALERTS:NONE")
       b.alerts(e).forEach{line("BEGIN:VALARM");line("ACTION:DISPLAY");line("TRIGGER:-PT${it}M");line("DESCRIPTION:"+quote(e.title));line("END:VALARM")}
       line("END:VEVENT");require(length<AgendaJson.MAX){"日历过大，请改用 JSON"}
    }
    b.events.forEach(::emit)
    for(c in b.table.courses)for(d in b.dates(c))emit(b.event(c,d).copy(id="class-${c.id}-$d@nextclass.local"))
    line("END:VCALENDAR");require(toString().toByteArray().size<=AgendaJson.MAX)
 }
 private fun parse(raw:String,params:String=""):LocalDateTime{
    if(raw.length==8)return LocalDate.parse(raw,iso).atStartOfDay()
    val x=raw.removeSuffix("Z")
    val t=LocalDateTime.parse(if(x.length==13)x+"00" else x,fmt)
    val zone=if(raw.endsWith("Z"))ZoneOffset.UTC else Regex("TZID=([^;]+)").find(params)?.let{ZoneId.of(it.groupValues[1].trim('"'))}?:return t
    return t.atZone(zone).withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime()
 }
 fun read(text:String):List<Event>{
    val lines=text.trim().replace(Regex("""\r?\n[ \t]"""),"").lines()
    require(lines.first().uppercase()=="BEGIN:VCALENDAR"&&lines.last().uppercase()=="END:VCALENDAR"){"ICS 文件不完整"}
    val result=mutableListOf<Event>()
    val map=mutableMapOf<String,String>()
    val alerts=mutableListOf<Int>();val skip=mutableSetOf<LocalDate>()
    var inside=false;var alarm=false;var startHeader="";var endHeader=""
    fun event():Event{
       val v=map.getValue("DTSTART");val all=v.length==8
       val a=parse(v,startHeader)
       val z=map["DTEND"]?.let{parse(it,endHeader)}?:map["DURATION"]?.let{a.plus(Duration.parse(it))}?:if(all)a.plusDays(1)else error("缺少 DTEND")
       require(a<z&&a.second==0&&z.second==0&&if(all)z==a.plusDays(1)else z<a.plusDays(1)){"仅支持单日全天或不足 24 小时的分钟日程"}
       val args=map["RRULE"]?.split(";")?.associate{it.substringBefore("=") to it.substringAfter("=")}.orEmpty()
       require(args.keys.all{it in setOf("FREQ","INTERVAL","BYDAY","UNTIL","COUNT","WKST")} && args["WKST"] in listOf(null,"MO")){"不支持此重复规则"}
       val rule=if(args.isEmpty())Rule()else Rule(Freq.valueOf(args.getValue("FREQ")),args["INTERVAL"]?.toInt()?:1,
         args["BYDAY"]?.split(",")?.map{week.indexOf(it)+1}?.toSet().orEmpty(),args["UNTIL"]?.let{val t=parse(it,startHeader);if(it.length>8&&t.toLocalTime()<a.toLocalTime())t.toLocalDate().minusDays(1)else t.toLocalDate()})
       val course=map["X-NEXTCLASS-COURSE"]=="TRUE"
       var e=Event(map.getValue("SUMMARY"),a.toLocalDate(),a.toLocalTime(),z.toLocalTime(),map["UID"]?:uuid(),
         map["CATEGORIES"]?:if(course)"课程" else "生活",map["X-NEXTCLASS-COLOR"]?.toInt(),map["LOCATION"].orEmpty(),map["DESCRIPTION"].orEmpty(),
         if(alerts.isNotEmpty()||map["X-NEXTCLASS-ALERTS"]=="NONE")alerts.distinct()else null,all,course,rule=rule,skip=skip.toSet())
       validate(e)
       args["COUNT"]?.let{val count=it.toInt();require(count in 1..10000&&rule.until==null);e=e.copy(rule=rule.copy(until=e.copy(skip=emptySet()).dates(e.date).elementAt(count-1)))}
       return e
    }
    for(l in lines){
      val h=l.substringBefore(':');val k=h.substringBefore(';').uppercase();val v=l.substringAfter(':')
      when{
        l.equals("BEGIN:VEVENT",true)->{require(!inside);inside=true;map.clear();alerts.clear();skip.clear()}
        l.equals("END:VEVENT",true)->{
           require(inside&&!alarm);inside=false
           if(map["STATUS"]!="CANCELLED")try{result+=event()}catch(e:Exception){error("第 ${result.size+1} 项 · ${e.message}")}
        }
        !inside->continue
        l.equals("BEGIN:VALARM",true)->alarm=true
        l.equals("END:VALARM",true)->alarm=false
        alarm&&k=="TRIGGER"->{val n=Duration.parse(v).negated().seconds;require(n in 0..604800&&n%60==0L&&"RELATED=END" !in h);alerts+=(n/60).toInt()}
        alarm->continue
        k=="EXDATE"->v.split(",").forEach{skip+=parse(it,h).toLocalDate()}
        k in setOf("EXRULE","RDATE","RECURRENCE-ID")->error("不支持 $k，请使用 JSON")
        else->{if(k=="DTSTART")startHeader=h;if(k=="DTEND")endHeader=h;map[k]=unquote(v)}
      }
    }
    require(!inside&&!alarm&&result.isNotEmpty()){"事件为空或未闭合"}
    AgendaJson.check(Book(events=result));return result
 }
}
