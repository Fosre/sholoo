package com.schoolhelper.app

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.ComponentName
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.background
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.layout.*
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

class SchoolWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val prefs=context.getSharedPreferences("school_helper",Context.MODE_PRIVATE)
            val now=java.time.LocalTime.now(); val day=java.time.LocalDate.now().dayOfWeek.value-1
            val all=runCatching{org.json.JSONArray(prefs.getString("schedule","[]"))}.getOrNull()
            val lessons=all?.optJSONArray(day); var remaining="—";var caption="Нет ближайшего урока"
            if(lessons!=null) for(i in 0 until lessons.length()){val l=lessons.optJSONObject(i)?:continue;val start=l.optString("a").split(":").mapNotNull{it.toIntOrNull()};val end=l.optString("e").split(":").mapNotNull{it.toIntOrNull()};if(start.size<2||end.size<2)continue;val n=now.hour*60+now.minute;val s=start[0]*60+start[1];val e=end[0]*60+end[1];if(n<e){val target=if(n<s)s else e;remaining="%02d:%02d".format((target-n).coerceAtLeast(0),(60-now.second)%60);caption=(if(n<s)"До урока: " else "До конца: ")+l.optString("s");break}}
            androidx.glance.layout.Column(GlanceModifier.fillMaxSize().background(androidx.glance.unit.ColorProvider(android.graphics.Color.rgb(20,20,20))).padding(16.dp),verticalAlignment=Alignment.CenterVertically) {
                Text("SCHOOL HELPER",style=TextStyle(color=ColorProvider(android.graphics.Color.LTGRAY)))
                Text(remaining,style=TextStyle(color=ColorProvider(android.graphics.Color.WHITE),fontSize=26.sp))
                Text(caption,style=TextStyle(color=ColorProvider(android.graphics.Color.LTGRAY)))
            }
        }
    }
}
class SchoolWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SchoolWidget()
    companion object { fun refresh(context:Context){MainScope().launch{SchoolWidget().updateAll(context)}} }
}
