package com.schoolhelper.app

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.*
import org.json.JSONArray
import org.json.JSONObject
import java.time.*
import java.time.format.DateTimeFormatter
import kotlin.math.abs

private val ink = Color(0xFF050505)
private val pane = Color(0xFF171717)
private val line = Color(0xFF373737)
private val soft = Color(0xFFAAAAAA)

data class Lesson(var subject:String="Математика", var start:String="08:30", var end:String="09:15")
data class Homework(var subject:String, var task:String, var due:String="", var done:Boolean=false)
private val weekdays = listOf("Пн","Вт","Ср","Чт","Пт","Сб","Вс")

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); setContent { SchoolApp(this) } }
}

@Composable private fun SchoolApp(context:Context) {
    val prefs = remember { context.getSharedPreferences("school_helper", Context.MODE_PRIVATE) }
    var name by remember { mutableStateOf(prefs.getString("name", "Ученик") ?: "Ученик") }
    val schedule = remember { mutableStateListOf<MutableList<Lesson>>().apply { addAll(loadSchedule(prefs)) } }
    val homework = remember { mutableStateListOf<Homework>().apply { addAll(loadHomework(prefs)) } }
    val notes = remember { mutableStateListOf<String>().apply { addAll(loadNotes(prefs)) } }
    var page by remember { mutableStateOf("Главная") }; var day by remember { mutableIntStateOf((LocalDate.now().dayOfWeek.value-1).coerceIn(0,6)) }
    var duration by remember { mutableIntStateOf(prefs.getInt("duration",45)) }; var breakMin by remember { mutableIntStateOf(prefs.getInt("break",10)) }; var startAt by remember { mutableStateOf(prefs.getString("start","08:30") ?: "08:30") }
    var calc by remember { mutableStateOf("") }; var calcResult by remember { mutableStateOf("") }; var fracMode by remember { mutableStateOf(false) }; var translation by remember { mutableStateOf("") }; var transResult by remember { mutableStateOf("") }; var noteInput by remember { mutableStateOf("") }; var hwSubject by remember { mutableStateOf("") }; var hwTask by remember { mutableStateOf("") }
    var month by remember { mutableStateOf(YearMonth.now()) }
    fun save() { prefs.edit().putString("name",name).putInt("duration",duration).putInt("break",breakMin).putString("start",startAt).putString("schedule",scheduleJson(schedule)).putString("homework",homeworkJson(homework)).putString("notes",JSONArray(notes).toString()).apply(); SchoolWidgetReceiver.refresh(context) }
    MaterialTheme(colorScheme = darkColorScheme(background=ink, surface=pane, primary=Color.White, onBackground=Color.White, onSurface=Color.White)) {
        Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF151515),ink,Color(0xFF080808))))) {
            Row(Modifier.fillMaxWidth().padding(horizontal=20.dp, vertical=10.dp), horizontalArrangement=Arrangement.SpaceBetween, verticalAlignment=Alignment.CenterVertically) {
                Column { Text("SCHOOL HELPER",color=soft,fontSize=11.sp,fontWeight=FontWeight.Bold,letterSpacing=2.sp); Text(page,fontSize=25.sp,fontWeight=FontWeight.Bold) }
                if(page!="Главная") IconButton(onClick={page="Главная"}) { Icon(Icons.Default.Home,"Главная",tint=Color.White) }
            }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=16.dp)) {
                when(page) {
                    "Главная" -> HomePage(name,schedule,homework,onOpen={page=it},onWidget={SchoolWidgetReceiver.refresh(context);page="Виджеты"})
                    "Расписание" -> SchedulePage(schedule,day,{day=it},duration,breakMin,startAt,{duration=it;save()},{breakMin=it;save()},{startAt=it;save()},::save)
                    "Домашка" -> HomeworkPage(homework,hwSubject,{hwSubject=it},hwTask,{hwTask=it},{ homework.add(Homework(hwSubject.ifBlank { "Предмет" },hwTask));hwSubject="";hwTask="";save() },::save)
                    "Калькулятор" -> CalculatorPage(calc,{calc=it},calcResult,{calcResult=it},fracMode,{fracMode=it})
                    "Переводчик" -> TranslatorPage(translation,{translation=it},transResult,{transResult=it})
                    "Заметки" -> NotesPage(notes,noteInput,{noteInput=it},{if(noteInput.isNotBlank()){notes.add(0,noteInput);noteInput="";save()}},{i->notes.removeAt(i);save()},{i,v->notes[i]=v;save()})
                    "Календарь" -> CalendarPage(month,{month=it})
                    "Профиль" -> ProfilePage(name,{name=it;save()},::save)
                    "Виджеты" -> WidgetPage()
                }
                Spacer(Modifier.height(18.dp))
            }
            NavigationBar(containerColor=Color(0xF20B0B0B),contentColor=Color.White) {
                listOf("Главная" to Icons.Default.Home,"Расписание" to Icons.Default.Schedule,"Домашка" to Icons.Default.MenuBook,"Профиль" to Icons.Default.Person).forEach { (label,icon) -> NavigationBarItem(selected=page==label,onClick={page=label},icon={Icon(icon,label)},label={Text(label,fontSize=10.sp)},colors=NavigationBarItemDefaults.colors(indicatorColor=Color(0xFF333333),selectedIconColor=Color.White,selectedTextColor=Color.White,unselectedIconColor=soft,unselectedTextColor=soft)) }
            }
        }
    }
}

@Composable private fun Glass(modifier:Modifier=Modifier,content:@Composable ColumnScope.()->Unit) { Column(modifier.fillMaxWidth().padding(vertical=5.dp).background(Color(0xB8171717),RoundedCornerShape(22.dp)).border(1.dp,line,RoundedCornerShape(22.dp)).padding(16.dp),content=content) }
@Composable private fun HomePage(name:String,schedule:List<List<Lesson>>,homework:List<Homework>,onOpen:(String)->Unit,onWidget:()->Unit) {
    val now by produceState(LocalTime.now()) { while(true){value=LocalTime.now(); kotlinx.coroutines.delay(1000)} }
    val today=LocalDate.now().dayOfWeek.value-1; val lessons=schedule.getOrNull(today).orEmpty().filter{it.start.matches(Regex("\\d\\d:\\d\\d"))&&it.end.matches(Regex("\\d\\d:\\d\\d"))}.sortedBy{it.start}
    val current=lessons.firstOrNull { val n=now.hour*60+now.minute; n>=mins(it.start)&&n<mins(it.end) }; val next=lessons.firstOrNull{mins(it.start)>now.hour*60+now.minute}; val last=lessons.lastOrNull()
    val lessonLeft=current?.let{countdown(mins(it.end)-now.hour*60-now.minute,60-now.second)} ?: "—"; val breakLeft=if(current==null&&next!=null) countdown(mins(next.start)-now.hour*60-now.minute,60-now.second) else "—"; val schoolLeft=last?.let{if(now.hour*60+now.minute<mins(it.end)) countdown(mins(it.end)-now.hour*60-now.minute,60-now.second) else "—"}?:"—"
    Text("${greeting()},",color=soft); Text(name,fontSize=30.sp,fontWeight=FontWeight.Bold); Text(LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM",java.util.Locale("ru"))).replaceFirstChar{it.uppercase()},color=soft)
    Glass { Text("${current?.subject ?: if(next!=null) "Следующий урок: ${next.subject}" else "Сейчас нет урока"}",color=soft); Row(verticalAlignment=Alignment.Bottom){Text(lessonLeft,fontSize=38.sp,fontWeight=FontWeight.Bold); Spacer(Modifier.width(10.dp));Text("до конца урока",color=soft,modifier=Modifier.padding(bottom=7.dp))}; LinearProgressIndicator(progress={current?.let{((now.hour*60+now.minute-mins(it.start)).toFloat()/(mins(it.end)-mins(it.start))).coerceIn(0f,1f)}?:0f},modifier=Modifier.fillMaxWidth(),color=Color.White,trackColor=line)
        Row(Modifier.fillMaxWidth().padding(top=14.dp),horizontalArrangement=Arrangement.SpaceBetween){Text("Перемена",color=soft);Text(breakLeft,fontWeight=FontWeight.Bold)}; Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text("До конца школы",color=soft);Text(schoolLeft,fontWeight=FontWeight.Bold)} }
    Text("Быстрый доступ",fontSize=19.sp,fontWeight=FontWeight.Bold,modifier=Modifier.padding(top=10.dp,bottom=4.dp))
    val cards=listOf(Triple("Домашка","${homework.count{!it.done}} не выполнено","Задания и сроки"),Triple("Расписание","${lessons.size} уроков сегодня","Неделя и время уроков"),Triple("Калькулятор","Дроби и обычные действия","Решение по шагам"),Triple("Переводчик","Русский ↔ English","Офлайн-словарь"),Triple("Заметки","Личные записи","${homework.size} дел"),Triple("Календарь","Планирование","Месяц"),Triple("Виджеты","На главный экран","Таймер урока"))
    cards.forEach { item -> val title=item.first; val subtitle=item.second; val detail=item.third; Glass(Modifier.clickable { if(title=="Виджеты")onWidget() else onOpen(title) }) { Row(verticalAlignment=Alignment.CenterVertically){ Icon(when(title){"Домашка"->Icons.Default.MenuBook;"Расписание"->Icons.Default.Schedule;"Калькулятор"->Icons.Default.Calculate;"Переводчик"->Icons.Default.Translate;"Заметки"->Icons.Default.EditNote;"Календарь"->Icons.Default.CalendarMonth;else->Icons.Default.Widgets},null,tint=Color.White); Spacer(Modifier.width(12.dp)); Column { Text(title,fontWeight=FontWeight.Bold); Text(subtitle,color=soft,fontSize=13.sp) }; Spacer(Modifier.weight(1f));Text(detail,color=soft,fontSize=11.sp) } } }
}
private fun greeting()=when(LocalTime.now().hour){in 5..11->"Доброе утро";in 12..17->"Добрый день";in 18..22->"Добрый вечер";else->"Доброй ночи"}
private fun mins(s:String)=runCatching{val p=s.split(":");p[0].toInt()*60+p[1].toInt()}.getOrDefault(0)
private fun countdown(m:Int,s:Int)="%02d:%02d".format((m-1).coerceAtLeast(0),(60-s)%60)

@Composable private fun SchedulePage(schedule:MutableList<MutableList<Lesson>>,day:Int,setDay:(Int)->Unit,duration:Int,breakMin:Int,start:String,setDuration:(Int)->Unit,setBreak:(Int)->Unit,setStart:(String)->Unit,save:()->Unit) {
    Text("Выберите день",color=soft); Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){weekdays.forEachIndexed{i,d->FilterChip(selected=i==day,onClick={setDay(i)},label={Text(d)},colors=FilterChipDefaults.filterChipColors(selectedContainerColor=Color.White,selectedLabelColor=Color.Black))} }
    Glass { Text("Параметры уроков",fontWeight=FontWeight.Bold); Text("При изменении пересчитается вся неделя",color=soft,fontSize=12.sp); Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){NumberEntry("Урок, мин",duration.toString()){setDuration(it.coerceAtLeast(5));rebuild(schedule,start,duration.coerceAtLeast(5),breakMin);save()}; NumberEntry("Перемена, мин",breakMin.toString()){setBreak(it.coerceAtLeast(0));rebuild(schedule,start,duration, it.coerceAtLeast(0));save()} }; OutlinedTextField(start,setStart,label={Text("Начало первого урока")},modifier=Modifier.fillMaxWidth(),singleLine=true); Button(onClick={rebuild(schedule,start,duration,breakMin);save()},colors=ButtonDefaults.buttonColors(containerColor=Color.White,contentColor=Color.Black)){Text("Применить ко всем дням")} }
    val lessons=schedule.getOrNull(day).orEmpty(); if(lessons.isEmpty())Text("Выходной. Добавьте урок, чтобы заполнить день.",color=soft,modifier=Modifier.padding(12.dp))
    lessons.forEachIndexed{i,l->Glass { Row(verticalAlignment=Alignment.CenterVertically){OutlinedTextField(l.subject,{l.subject=it;save()},label={Text("Предмет")},modifier=Modifier.weight(1f),singleLine=true);IconButton(onClick={schedule[day].removeAt(i);save()}){Icon(Icons.Default.Close,"Удалить")}};Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){OutlinedTextField(l.start,{l.start=it;save()},label={Text("Начало")},modifier=Modifier.weight(1f),singleLine=true);OutlinedTextField(l.end,{l.end=it;save()},label={Text("Конец")},modifier=Modifier.weight(1f),singleLine=true)} } }
    Button(onClick={val from=lessons.lastOrNull()?.end?.let{mins(it)+breakMin}?:mins(start);schedule[day].add(Lesson("Новый урок", "%02d:%02d".format(from/60%24,from%60),"%02d:%02d".format((from+duration)/60%24,(from+duration)%60)));save()},modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=Color.White,contentColor=Color.Black)){Icon(Icons.Default.Add,null);Text("Добавить урок")}
}
private fun rebuild(schedule:MutableList<MutableList<Lesson>>,start:String,dur:Int,brk:Int){schedule.forEach{list->var t=mins(start);list.forEach{l->l.start="%02d:%02d".format(t/60%24,t%60);t+=dur;l.end="%02d:%02d".format(t/60%24,t%60);t+=brk}}}

@Composable private fun NumberEntry(label:String,value:String,onChange:(Int)->Unit){Column(Modifier.width(130.dp)){Text(label,color=soft,fontSize=12.sp);OutlinedTextField(value,{onChange(it.toIntOrNull()?:0)},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),singleLine=true)} }
@Composable private fun HomeworkPage(items:MutableList<Homework>,subject:String,setSubject:(String)->Unit,task:String,setTask:(String)->Unit,add:()->Unit,save:()->Unit){
    Glass { Text("Новое задание",fontWeight=FontWeight.Bold);OutlinedTextField(subject,setSubject,label={Text("Предмет")},modifier=Modifier.fillMaxWidth());OutlinedTextField(task,setTask,label={Text("Что сделать")},modifier=Modifier.fillMaxWidth(),minLines=2);var due by remember{mutableStateOf("")};OutlinedTextField(due,{due=it},label={Text("Срок: ГГГГ-ММ-ДД")},modifier=Modifier.fillMaxWidth());Button(onClick={if(subject.isNotBlank()||task.isNotBlank()){items.add(Homework(subject.ifBlank{"Предмет"},task,due));setSubject("");setTask("");save()}},modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=Color.White,contentColor=Color.Black)){Text("Добавить")};Text("Совет: добавьте задание вручную. Фото можно выбрать в стандартной галерее и переписать текст сюда.",color=soft,fontSize=12.sp) }
    val sorted=items.withIndex().sortedWith(compareBy({it.value.done},{it.value.due.ifBlank{"9999"}}))
    if(items.isEmpty())Text("Заданий пока нет",color=soft,modifier=Modifier.padding(12.dp))
    sorted.forEach{(idx,h)->Glass { Row(verticalAlignment=Alignment.CenterVertically){Checkbox(h.done,{items[idx]=h.copy(done=it);save()},colors=CheckboxDefaults.colors(checkedColor=Color.White,checkmarkColor=Color.Black));Column(Modifier.weight(1f)){Text(h.subject,fontWeight=FontWeight.Bold);Text(h.task);if(h.due.isNotBlank())Text("До ${h.due}",color=soft,fontSize=12.sp)};IconButton(onClick={items.removeAt(idx);save()}){Icon(Icons.Default.Delete,"Удалить",tint=soft)} } } }
}

@Composable private fun CalculatorPage(input:String,setInput:(String)->Unit,result:String,setResult:(String)->Unit,fractions:Boolean,setFractions:(Boolean)->Unit){
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){FilterChip(!fractions,{setFractions(false)},label={Text("Обычный")});FilterChip(fractions,{setFractions(true)},label={Text("Дроби · по шагам")})}
    if(!fractions){Glass { Text(input.ifBlank{"0"},fontSize=28.sp,fontWeight=FontWeight.Bold,modifier=Modifier.fillMaxWidth(),color=soft);Text(result.ifBlank{"Результат"},fontSize=32.sp,fontWeight=FontWeight.Bold) };val keys=listOf("C","⌫","(",")","7","8","9","÷","4","5","6","×","1","2","3","−","0",".","%","+")
        keys.chunked(4).forEach{row->Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){row.forEach{k->OutlinedButton(onClick={when(k){"C"->{setInput("");setResult("")};"⌫"->setInput(input.dropLast(1));else->setInput(input+k)}},modifier=Modifier.weight(1f)){Text(k,fontSize=19.sp)}}} }
        Button(onClick={setResult(evaluate(input))},modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=Color.White,contentColor=Color.Black)){Text("=")}
    }else FractionCalc()
}
private fun evaluate(s:String):String {
    return try {
        val clean=s.replace("÷","/").replace("×","*").replace("−","-")
        val tokens=Regex("\\d+(?:\\.\\d+)?|[()+\\-*/]").findAll(clean).map{it.value}.toList()
        if(tokens.joinToString("")!=clean.filterNot{it.isWhitespace()}) error("invalid")
        val v=ExpressionParser(tokens).parse()
        if(!v.isFinite())"Проверьте выражение" else "%.8f".format(java.util.Locale.US,v).trimEnd('0').trimEnd('.')
    } catch(_:Throwable) { "Проверьте выражение" }
}

private class ExpressionParser(private val tokens:List<String>) {
    private var pos=0
    fun parse():Double { val value=expr(); if(pos!=tokens.size) error("invalid"); return value }
    private fun expr():Double { var v=term(); while(pos<tokens.size&&tokens[pos] in listOf("+","-")){val op=tokens[pos++];val b=term();v=if(op=="+")v+b else v-b};return v }
    private fun term():Double { var v=factor(); while(pos<tokens.size&&tokens[pos] in listOf("*","/")){val op=tokens[pos++];val b=factor();if(op=="/"&&b==0.0)error("zero");v=if(op=="*")v*b else v/b};return v }
    private fun factor():Double { if(pos>=tokens.size)error("empty");val x=tokens[pos++];return if(x=="("){val v=expr();if(tokens.getOrNull(pos++)!=")")error("paren");v}else if(x=="-")-factor()else x.toDouble() }
}

@Composable private fun FractionCalc(){var a by remember{mutableStateOf("")};var b by remember{mutableStateOf("")};var op by remember{mutableStateOf("+")};var result by remember{mutableStateOf("Введите числители и знаменатели")};Glass { Text("Простые дроби",fontWeight=FontWeight.Bold);Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){OutlinedTextField(a,{a=it},label={Text("a/b")},modifier=Modifier.weight(1f),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number));OutlinedTextField(b,{b=it},label={Text("c/d")},modifier=Modifier.weight(1f),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))};Row(horizontalArrangement=Arrangement.spacedBy(5.dp)){listOf("+","−","×","÷").forEach{x->FilterChip(op==x,{op=x},label={Text(x)})}};Button(onClick={result=fractionSteps(a,b,op)},modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=Color.White,contentColor=Color.Black)){Text("Решить по шагам")}};Glass { Text(result) } }
private fun fractionSteps(a:String,b:String,op:String):String=try{val p=a.split("/");val q=b.split("/");val an=p[0].toInt();val ad=p[1].toInt();val bn=q[0].toInt();val bd=q[1].toInt();if(ad==0||bd==0)error("zero");val (n,d)=when(op){"+"->(an*bd+bn*ad) to (ad*bd);"−"->(an*bd-bn*ad) to (ad*bd);"×"->(an*bn) to (ad*bd);else->{if(bn==0)error("zero");(an*bd) to (ad*bn)}};val g=gcdInt(n,d);"1) $an/$ad $op $bn/$bd\n2) ${if(op=="+"||op=="−")"Приводим к общему знаменателю" else "Выполняем действие"}\n3) $n/$d\n4) Сокращаем на $g\nОтвет: ${n/g}/${d/g}"}catch(_:Throwable){"Введите дроби в формате числитель/знаменатель. Знаменатель не должен быть нулём."}
private fun gcdInt(a:Int,b:Int):Int=if(b==0)abs(a).coerceAtLeast(1)else gcdInt(b,a%b)

private val dictionary=mapOf("привет" to "hello","пока" to "goodbye","спасибо" to "thank you","школа" to "school","урок" to "lesson","учитель" to "teacher","ученик" to "student","книга" to "book","ручка" to "pen","тетрадь" to "notebook","домашнее задание" to "homework","перемена" to "break","расписание" to "schedule","математика" to "math","история" to "history","английский" to "English","русский" to "Russian","друг" to "friend","мама" to "mother","папа" to "father","дом" to "house","вода" to "water","да" to "yes","нет" to "no","хорошо" to "good","день" to "day","я" to "I","ты" to "you","мы" to "we","люблю" to "love","читать" to "read","писать" to "write","кот" to "cat","собака" to "dog","и" to "and","в" to "in","на" to "on")
@Composable private fun TranslatorPage(input:String,setInput:(String)->Unit,result:String,setResult:(String)->Unit){var direction by remember{mutableStateOf("Авто")};Row(horizontalArrangement=Arrangement.spacedBy(5.dp)){listOf("Авто","RU → EN","EN → RU").forEach{FilterChip(direction==it,{direction=it},label={Text(it)})}};Glass { OutlinedTextField(input,setInput,label={Text("Введите текст")},modifier=Modifier.fillMaxWidth(),minLines=4);Button(onClick={val ru=direction=="RU → EN"||(direction=="Авто"&&input.any{it in 'а'..'я'||it in 'А'..'Я'});val dict=if(ru)dictionary else dictionary.entries.associate{it.value.lowercase() to it.key};setResult(input.lowercase().split(Regex("(?<=\\s)|(?=\\s)|(?<=[,.!?])|(?=[,.!?])")).joinToString(""){token->dict[token.trim()]?.let{it+if(token.endsWith(" "))" " else ""}?:token})},modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=Color.White,contentColor=Color.Black)){Text("Перевести")}};Glass { Text(result.ifBlank{"Офлайн-перевод по словарю. Неизвестные слова остаются без изменений."},fontSize=19.sp) };Text("Работает без интернета. Переводчик предназначен для базовых слов и фраз.",color=soft,fontSize=12.sp) }

@Composable private fun NotesPage(notes:MutableList<String>,input:String,setInput:(String)->Unit,add:()->Unit,remove:(Int)->Unit,edit:(Int,String)->Unit){Glass { OutlinedTextField(input,setInput,label={Text("Новая заметка")},modifier=Modifier.fillMaxWidth(),minLines=3);Button(onClick=add,modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=Color.White,contentColor=Color.Black)){Text("Сохранить заметку")} };if(notes.isEmpty())Text("Заметок пока нет",color=soft);notes.forEachIndexed{i,n->var value by remember(n){mutableStateOf(n)};Glass { OutlinedTextField(value,{value=it;edit(i,it)},modifier=Modifier.fillMaxWidth(),minLines=2);TextButton(onClick={remove(i)}){Text("Удалить",color=soft)} } } }

@Composable private fun CalendarPage(month:YearMonth,setMonth:(YearMonth)->Unit){Glass { Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){IconButton(onClick={setMonth(month.minusMonths(1))}){Icon(Icons.Default.ChevronLeft,"Предыдущий")};Text(month.atDay(1).format(DateTimeFormatter.ofPattern("LLLL yyyy",java.util.Locale("ru"))).replaceFirstChar{it.uppercase()},fontWeight=FontWeight.Bold);IconButton(onClick={setMonth(month.plusMonths(1))}){Icon(Icons.Default.ChevronRight,"Следующий")} };Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly){weekdays.forEach{Text(it,color=soft,modifier=Modifier.weight(1f),fontSize=12.sp)}};val offset=(month.atDay(1).dayOfWeek.value-1);val total=month.lengthOfMonth();Column { for(week in 0..5){Row(Modifier.fillMaxWidth()){for(col in 0..6){val d=week*7+col-offset+1;Box(Modifier.weight(1f).aspectRatio(1f).padding(2.dp).background(if(d==LocalDate.now().dayOfMonth&&month==YearMonth.now())Color.White else Color.Transparent,CircleShape),contentAlignment=Alignment.Center){if(d in 1..total)Text("$d",color=if(d==LocalDate.now().dayOfMonth&&month==YearMonth.now())Color.Black else Color.White)} } } } } };Text("Календарь помогает посмотреть даты и спланировать учебную неделю.",color=soft,fontSize=12.sp) }

@Composable private fun ProfilePage(name:String,setName:(String)->Unit,save:()->Unit){Glass { Box(Modifier.size(86.dp).background(Color(0xFF333333),CircleShape),contentAlignment=Alignment.Center){Text(name.take(1).uppercase(),fontSize=38.sp,fontWeight=FontWeight.Bold)};Spacer(Modifier.height(12.dp));OutlinedTextField(name,{setName(it);save()},label={Text("Имя пользователя")},modifier=Modifier.fillMaxWidth());Text("Чёрно-белый стеклянный стиль",color=soft) };Glass { Text("Данные хранятся на этом устройстве и доступны без интернета.",color=soft);var confirm by remember{mutableStateOf(false)};Button(onClick={confirm=!confirm;if(confirm){}},modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=Color(0xFF292929))){Text(if(confirm)"Подтвердите сброс: нажмите ещё раз" else "Сбросить данные")};if(confirm)Text("Для безопасности выйдите из профиля и используйте очистку данных приложения в настройках Android.",color=soft,fontSize=12.sp) } }
@Composable private fun WidgetPage(){Glass { Icon(Icons.Default.Widgets,null,tint=Color.White,modifier=Modifier.size(38.dp));Text("Виджет таймера",fontSize=20.sp,fontWeight=FontWeight.Bold);Text("Зажмите пустое место на главном экране Android → Виджеты → School Helper. Виджет показывает время до конца ближайшего урока.",color=soft) };Glass { Text("Совет",fontWeight=FontWeight.Bold);Text("После добавления уроков виджет обновит расписание автоматически.",color=soft) } }

private fun defaultSchedule():MutableList<MutableList<Lesson>> = MutableList(7){d->if(d<5) MutableList(6){i->val start=8*60+30+i*55;Lesson(listOf("Математика","Русский язык","Английский","История","Физика","Литература")[i],"%02d:%02d".format(start/60,start%60),"%02d:%02d".format((start+45)/60,(start+45)%60))} else mutableListOf()}
private fun loadSchedule(prefs:android.content.SharedPreferences):List<MutableList<Lesson>>{val text=prefs.getString("schedule",null)?:return defaultSchedule();return try{val a=JSONArray(text);MutableList(7){i->val d=a.optJSONArray(i)?:JSONArray();MutableList(d.length()){j->val x=d.getJSONObject(j);Lesson(x.optString("s"),x.optString("a"),x.optString("e"))}}}catch(_:Throwable){defaultSchedule()}}
private fun scheduleJson(list:List<List<Lesson>>)=JSONArray().apply{list.forEach{day->put(JSONArray().apply{day.forEach{put(JSONObject().put("s",it.subject).put("a",it.start).put("e",it.end))}})}}.toString()
private fun loadHomework(prefs:android.content.SharedPreferences):List<Homework> = try{val a=JSONArray(prefs.getString("homework","[]"));List(a.length()){i->a.getJSONObject(i).let{Homework(it.optString("s"),it.optString("t"),it.optString("d"),it.optBoolean("done"))}}}catch(_:Throwable){emptyList()}
private fun homeworkJson(list:List<Homework>)=JSONArray().apply{list.forEach{put(JSONObject().put("s",it.subject).put("t",it.task).put("d",it.due).put("done",it.done))}}.toString()
private fun loadNotes(prefs:android.content.SharedPreferences):List<String> = try{val a=JSONArray(prefs.getString("notes","[]"));List(a.length()){a.getString(it)}}catch(_:Throwable){emptyList()}
