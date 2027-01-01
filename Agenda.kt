package dev.nextclass.app.domain
import java.time.*
import java.time.temporal.ChronoUnit
import java.util.UUID
import kotlin.math.*

enum class Freq { ONCE, DAILY, WEEKLY, MONTHLY }
data class Rule(val freq:Freq=Freq.ONCE,val interval:Int=1,val weekdays:Set<Int> = emptySet(),val until:LocalDate?=null)
val lastDay=LocalDate.of(9999,12,31)
fun uuid()=UUID.randomUUID().toString()
data class Event(val title:String,val date:LocalDate,val start:LocalTime,val end:LocalTime,val id:String=uuid(),
 val category:String="生活",val color:Int?=null,val location:String="",val notes:String="",val alerts:List<Int>?=null,
 val allDay:Boolean=false,val course:Boolean=false,val parent:String?=null,val rule:Rule=Rule(),val skip:Set<LocalDate> = emptySet(),
 val task:Boolean=false,val actual:Int?=null){
 val displayTitle get()=when{actual!=null->"已完成 · $title";task->"待办 · $title";else->title}
 val overnight get()=allDay || start>end
 val recurring get()=rule.freq!=Freq.ONCE
 fun dates(from:LocalDate,to:LocalDate=lastDay):Sequence<LocalDate> = sequence {
    val first=maxOf(date,from)
    val last=minOf(rule.until?:to,to)
    if(last<first)return@sequence
    val step=rule.interval.toLong()
    when(rule.freq){
      Freq.ONCE->if(first==date && date !in skip)yield(date)
      Freq.DAILY->{
        var d=date.plusDays((ChronoUnit.DAYS.between(date,first)+step-1)/step*step)
        while(d<=last){if(d !in skip)yield(d);d=d.plusDays(step)}
      }
      Freq.WEEKLY->{
        val base=date.minusDays(date.dayOfWeek.value-1L)
        var m=base.plusWeeks(ChronoUnit.WEEKS.between(base,first)/step*step)
        val days=rule.weekdays.ifEmpty{setOf(date.dayOfWeek.value)}.sorted()
        while(m<=last){
          for(i in days){val d=m.plusDays(i-1L);if(d in first..last && d !in skip)yield(d)}
          m=m.plusWeeks(step)
        }
      }
      Freq.MONTHLY->{
        val base=YearMonth.from(date)
        var m=base.plusMonths(ChronoUnit.MONTHS.between(base,YearMonth.from(first))/step*step)
        while(m<=YearMonth.from(last)){
           if(m.isValidDay(date.dayOfMonth)){
             val d=m.atDay(date.dayOfMonth)
             if(d in first..last && d !in skip)yield(d)
           }
           m=m.plusMonths(step)
        }
      }
    }
 }
 fun at(d:LocalDate,zone:ZoneId=ZoneId.systemDefault(),c:Course?=null):Slot?{
    val a=d.atTime(start).atZone(zone)
    val b=d.plusDays(if(overnight)1 else 0).atTime(end).atZone(zone)
    return if(a<b)Slot(this,a,b,c) else null
 }
}
data class Slot(val e:Event,val a:ZonedDateTime,val b:ZonedDateTime,val c:Course?=null){
 val day get()=a.toLocalDate()
 val key get()=(if(c!=null)"c" else "e")+e.id+"@"+day
 fun live(t:ZonedDateTime)=a<=t && t<b
 fun overlaps(s:Slot)=a<s.b && b>s.a
 fun single()=e.copy(date=day,id=uuid(),rule=Rule(),skip=emptySet())
}
data class Pref(val home:Int=0,val theme:Int=0,val h12:Boolean=false,val sunday:Boolean=false,val scale:Int=108,
 val courses:Boolean=true,val personal:Boolean=true,val ca:List<Int> = emptyList(),val pa:List<Int> = emptyList(),
 val cats:Map<String,Int> = linkedMapOf("课程" to 0,"生活" to 1,"学习" to 2,"休息" to 3,"运动" to 4))
enum class Span{ ONE,FUTURE,ALL }
data class Book(val table:Timetable=Timetable(),val events:List<Event> = emptyList(),val p:Pref=Pref(),
 val cancelled:Map<String,Set<LocalDate>> = emptyMap(),val weeks:Map<String,Set<Int>> = emptyMap(),val alarms:Map<String,List<Int>> = emptyMap()){
 fun week(day:LocalDate):Int? {
    val n=ChronoUnit.DAYS.between(table.semester.startDate?:return null,day)
    return if(n in 0 until table.semester.totalWeeks*7L) n.toInt()/7+1 else null
 }
 fun alerts(e:Event)=if(e.actual!=null)emptyList()else e.alerts?:if(e.course)p.ca else p.pa
 fun dates(c:Course):Sequence<LocalDate> = sequence {
    val base=table.semester.startDate?:return@sequence
    for(w in c.startWeek..c.endWeek){
      if(!c.weekPattern.includes(w)||weeks[c.id]?.contains(w)==false)continue
      val d=base.plusWeeks(w-1L).plusDays(c.dayOfWeek.value-1L)
      if(cancelled[c.id]?.contains(d)!=true)yield(d)
    }
 }
 fun event(c:Course,d:LocalDate)=Event(c.name,d,c.startTime,c.endTime,c.id,"课程",location=c.room,alerts=alarms[c.id],course=true,parent=c.id)
 fun slots(from:LocalDate,to:LocalDate=from,filter:Boolean=false,limit:Int=Int.MAX_VALUE,zone:ZoneId=ZoneId.systemDefault(),accept:(Event)->Boolean={true}):List<Slot>{
    val results=mutableListOf<Slot>()
    val earliest=from.minusDays(1)
    val min=from.atStartOfDay(zone)
    fun add(e:Event,days:Sequence<LocalDate>,c:Course?=null){
      if((filter && !(if(e.course)p.courses else p.personal))|| !accept(e))return
      var n=0
      for(d in days){
        if(d<earliest)continue
        if(d>to)break
        val s=(if(c==null)e else e.copy(date=d)).at(d,zone,c)?:continue
        if(s.b<=min)continue
        results+=s
        if(++n>=limit)break
      }
    }
    for(c in table.courses)add(event(c,from),dates(c),c)
    for(e in events)if(e.date<=to && (e.recurring||e.date>=earliest))add(e,e.dates(if(e.overnight)earliest else from,to))
    return results.sortedWith(compareBy({it.a.toInstant()},{it.b.toInstant()},{it.key}))
 }
 fun upcoming(t:ZonedDateTime,onlyCourse:Boolean=false)=slots(t.toLocalDate(),lastDay,!onlyCourse,7,t.zone){!it.allDay&&(!onlyCourse||it.course)}.filter{it.b>t}
 fun without(id:String)=copy(table=table.copy(courses=table.courses.filterNot{it.id==id}),events=events.filterNot{it.parent==id},weeks=weeks-id,alarms=alarms-id,cancelled=cancelled-id)
 fun edit(old:Slot?,e:Event?,span:Span=Span.ONE):Book {
    val extra=listOfNotNull(e)
    if(old==null)return copy(events=events+extra)
    val src=old.e
    val id=src.id
    val rest=events.filterNot{it.id==id}
    return when {
      old.c!=null->copy(cancelled=cancelled+(id to (cancelled[id].orEmpty()+old.day)),events=events+extra)
      !src.recurring||span==Span.ALL->copy(events=rest+listOfNotNull(e?.copy(id=id)))
      span==Span.ONE->copy(events=rest+src.copy(skip=src.skip+old.day)+extra)
      else->{
        val past=src.copy(rule=src.rule.copy(until=old.day.minusDays(1)),skip=src.skip.filter{it<old.day}.toSet())
        copy(events=rest+listOfNotNull(past.takeIf{src.date<old.day},e?.copy(id=if(e.id==id)uuid()else e.id,skip=src.skip.filter{it>old.day}.toSet())))
      }
    }
 }
 fun conflict(e:Event,old:Slot?=null,span:Span=Span.ONE):Slot? {
    if(e.allDay)return null
    for(d in e.dates(e.date,e.date.plusDays(366)).take(32)){
      val x=e.at(d)?:continue
      slots(d,x.b.toLocalDate()).firstOrNull{s->
        val same=old!=null && (old.key==s.key || (old.c==null&&s.c==null&&old.e.id==s.e.id&&(span==Span.ALL||span==Span.FUTURE&&s.day>=old.day)))
        !same&&!s.e.allDay&&s.overlaps(x)
      }?.let{return it}
    }
    return null
 }
}
fun minutes(now:ZonedDateTime,end:ZonedDateTime)=((Duration.between(now,end).toMillis()+59999)/60000).coerceAtLeast(0)
fun duration(m:Long)=when{ m<60->"$m 分钟"; m<1440->"${m/60} 小时"+if(m%60==0L)"" else " ${m%60} 分";else->"${m/1440} 天 ${m%1440/60} 小时" }

data class Tile(val s:Slot,val top:Float,val bottom:Float,val lane:Int,val y:Float,val h:Float)
// Each left-hand rail is immutable. Pack the smallest readable label centres
// first. Only then grow the surrounding panels into spare space. Otherwise a
// single short entry would push every tall panel on a busy day off its time.
fun layout(day:LocalDate,slots:List<Slot>,hour:Float,minHeight:Float):List<Tile>{
    data class Block(val at:Int,var offset:Double,var size:Int=1){val mean get()=offset/size}
    val out=mutableListOf<Tile>()
    val ends=mutableListOf<Float>()
    val stack=mutableListOf<Block>()
    val gap=4f
    val pitch=minHeight+gap
    for(s in slots){
        if(s.e.allDay)continue
        val a=16+(if(s.day<day)0 else s.a.toLocalTime().toSecondOfDay())*hour/3600
        val b=16+(if(s.b.toLocalDate()>day)86400 else s.b.toLocalTime().toSecondOfDay())*hour/3600
        if(b<=a)continue
        var lane=ends.indexOfFirst{it<=a}
        if(lane<0){lane=ends.size;ends+=b}else ends[lane]=b
        val center=(a+b)/2
        val prefix=out.size*pitch
        stack+=Block(out.size,(center-minHeight/2-prefix).toDouble())
        while(stack.size>=2 && stack[stack.size-2].mean>stack.last().mean){
           val q=stack.removeAt(stack.lastIndex)
           stack.last().offset+=q.offset
           stack.last().size+=q.size
        }
        out+=Tile(s,a,b,lane,prefix,minHeight)
    }
    val end=24*hour+32
    for(g in stack){
        val shift=g.mean.toFloat().coerceIn(0f,max(0f,end-out.size*pitch))
        for(i in g.at until g.at+g.size)out[i]=out[i].copy(y=out[i].y+shift)
    }
    // For a pair of labels, split the unallocated space at the actual
    // boundary when possible. The bars keep their original coordinates.
    val starts=FloatArray(out.size){out[it].y}
    for(i in out.indices){
        val t=out[i]
        val high=if(i==0)0f else out[i-1].let{it.y+it.h+gap}
        val low=if(i==out.lastIndex)max(end,t.y+minHeight) else starts[i+1]-gap
        val a=max(high,min(t.y,t.top+2))
        val b=min(low,max(t.y+minHeight,t.bottom-2))
        out[i]=t.copy(y=a,h=max(minHeight,b-a))
    }
    return out
}
