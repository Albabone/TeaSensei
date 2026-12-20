package com.teasensei.app

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.*

internal enum class TimerStyle(val title:String,val description:String){
    GRADIENT("Zen Gradient","Синевато-фиолетовый фон и золотое кольцо"),
    IMMERSION("Tea Immersion","Пиала с настоем, лёгкие волны и пар");
    companion object{fun from(value:String?)=entries.firstOrNull{it.name==value}?:GRADIENT}
}
internal fun timerText(seconds:Int):String{
    val n=seconds.coerceAtLeast(0)
    return String.format(Locale.ROOT,"%02d:%02d",n/60,n%60)
}

/** A display-only surface. Every visual parameter comes from the persisted ceremony clock. */
@Composable internal fun ZenTimerVisual(style:TimerStyle,seconds:Int,progress:Float,phase:CeremonyPhase,motion:Boolean,now:Long,tea:Tea,modifier:Modifier=Modifier){
    val gold=Color(0xFFF0CD88)
    val color=MaterialTheme.colorScheme.onSurface
    val animatedProgress by animateFloatAsState(targetValue=progress,animationSpec=tween(if(motion&&phase==CeremonyPhase.BREWING)135 else 0),label="timer ring")
    val tint=when(tea.category){"Зелёный","Жёлтый"->Color(0xFFB4B76A);"Пуэр","Тёмный","Концентрат"->Color(0xFF5C291A);"Красный"->Color(0xFFB65A3E);"Белый"->Color(0xFFD8B16E);else->Color.Transparent}
    BoxWithConstraints(modifier,contentAlignment=Alignment.Center){
        val max= minOf(maxWidth,350.dp)
        val digit=min(80f,max.value/3.05f/LocalDensity.current.fontScale)
        Box(Modifier.size(max).clip(CircleShape),contentAlignment=Alignment.Center){
            if(style==TimerStyle.IMMERSION){
                Image(painterResource(R.drawable.zen_immersion),null,modifier=Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
            }
            Canvas(Modifier.fillMaxSize()){
                val radius=size.minDimension*.445f
                val wave=(now%5400L)/5400f
                if(style==TimerStyle.IMMERSION){
                    // Tinted light is an illustration of the infusion family, not a guarantee of its color.
                    if(tint!=Color.Transparent)drawCircle(Brush.radialGradient(listOf(tint.copy(alpha=.21f),tint.copy(alpha=.14f),Color.Transparent),center,radius*.92f),radius*.92f)
                    // Scrim is strongest exactly behind the timer, leaving the porcelain rim visible.
                    drawCircle(Brush.radialGradient(listOf(Color.Black.copy(alpha=.67f),Color.Black.copy(alpha=.40f),Color.Transparent),center,radius*.92f),radius*.92f)
                    if(motion&&phase==CeremonyPhase.BREWING){
                        for(i in 0..2){
                            val w=(wave+i/3f)%1f
                            drawCircle(Color(0xFFFFE6B9).copy(alpha=.10f*sin(PI*w).toFloat()),radius*(.12f+.78f*w),center,style=Stroke(1.1.dp.toPx()))
                        }
                        for(i in 0..2){
                            val f=(wave+i*.27f)%1f;val x=center.x+radius*(i-1)*.30f+sin(f*6.28f)*8;val y=center.y-radius*(.10f+f*.42f)
                            val p=Path().apply{moveTo(x,y);cubicTo(x-15,y-20,x+14,y-34,x+4,y-56)}
                            val a=.14f*sin(PI*f).toFloat()
                            drawPath(p,Color.White.copy(alpha=a*.35f),style=Stroke(7.dp.toPx(),cap=StrokeCap.Round))
                            drawPath(p,Color.White.copy(alpha=a),style=Stroke(2.dp.toPx(),cap=StrokeCap.Round))
                        }
                    }
                }else if(motion){
                    drawCircle(Brush.radialGradient(listOf(Color(0xFF9A82D4).copy(alpha=.15f+.04f*sin(wave*6.28f)),Color.Transparent),center,radius*1.1f),radius*1.1f)
                }
                val track=if(style==TimerStyle.IMMERSION)radius*.83f else radius
                val top=Offset(center.x-track,center.y-track)
                val diameter=Size(track*2,track*2)
                val stroke=2.dp.toPx()
                drawCircle(color.copy(alpha=.22f),track,center,style=Stroke(stroke))
                val sweep=360f*animatedProgress.coerceIn(0f,1f)
                if(sweep>0f){
                    drawArc(gold,-90f,sweep,false,top,diameter,style=Stroke(stroke*1.6f,cap=StrokeCap.Round))
                    val a=(sweep-90f)*PI/180
                    drawCircle(gold,4.dp.toPx(),Offset(center.x+track*cos(a).toFloat(),center.y+track*sin(a).toFloat()))
                }
            }
            Column(horizontalAlignment=Alignment.CenterHorizontally){
                Text(timerText(seconds),style=MaterialTheme.typography.displayLarge.copy(fontFamily=if(style==TimerStyle.IMMERSION)ZenSerif else ZenSans,fontSize=digit.sp,lineHeight=(digit*1.16f).sp,letterSpacing=(-2).sp,fontFeatureSettings="tnum"),color=Color(0xFFFFF7E8),textAlign=TextAlign.Center,modifier=Modifier.semantics{contentDescription="Осталось $seconds секунд"})
                Text("осталось",color=Color(0xFFE9DDC7),style=MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
