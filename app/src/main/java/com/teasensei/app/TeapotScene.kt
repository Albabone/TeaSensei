package com.teasensei.app

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlin.math.*

/** Original procedurally drawn ceramic vessel. No remote assets. */
@Composable
fun TeapotScene(tea: Tea, phase: CeremonyPhase, finishedAt: Long, now: Long, motion: Boolean, modifier: Modifier=Modifier) {
    val progress = if(phase==CeremonyPhase.POURING && motion) ((now-finishedAt)/2200f).coerceIn(0f,1f) else if(phase==CeremonyPhase.COMPLETED||phase==CeremonyPhase.POURING) 1f else 0f
    val isPouring=phase==CeremonyPhase.POURING && motion
    val lift = if(isPouring) (sin(PI*progress).toFloat()) else 0f
    val tilt = if(isPouring) (sin(PI*progress).pow(0.65).toFloat()) else 0f
    val angle=tilt*24f
    val liquid = when(tea.category) {
        "Пуэр" -> if(tea.name.contains("Шу",true)||tea.name.contains("Гун Тин",true)||tea.name.contains("выдержанный шу",true)) Color(0xFF74381C) else Color(0xFFCCA04D)
        "Улун" -> if(tea.roast.contains("сильн",true)||tea.name.contains("Да Хун Пао")) Color(0xFFB36B28) else Color(0xFFC9A659)
        "Красный" -> Color(0xFFB95C2C)
        "Зелёный","Жёлтый" -> Color(0xFFC9BC70)
        "Тёмный","Концентрат" -> Color(0xFF783F24)
        else -> Color(0xFFD8AE63)
    }
    Canvas(modifier.semantics{contentDescription=if(phase==CeremonyPhase.COMPLETED||phase==CeremonyPhase.POURING)"Глиняный чайник и пиала с настоем" else "Коричневый глиняный чайник и пиала"}) {
        val scale=min(size.width/360f,size.height/190f)
        withTransform({translate((size.width-360f*scale)/2,(size.height-190f*scale)/2);scale(scale,scale,pivot=Offset.Zero)}){
            val clay=Color(0xFF8B5A3C);val gold=Color(0xFFDEAD7D);val shadow=Color(0xFF482820)
            val center=Offset(141f,109f)
            drawOval(Brush.radialGradient(listOf(Color.Black.copy(alpha=.35f),Color.Transparent),Offset(171f,163f),143f),Offset(26f,150f),Size(290f,25f))
            // The handle, wheel-shaped body, spout and lid move as one rigid object.
            withTransform({translate(20f*lift,-12f*lift);rotate(angle,center)}){
                val handle=Path().apply{moveTo(91f,86f);cubicTo(32f,48f,20f,112f,70f,131f);lineTo(92f,125f)}
                drawPath(handle,shadow,style=Stroke(16f,cap=StrokeCap.Round))
                drawPath(handle,Brush.linearGradient(listOf(gold,clay,shadow),Offset(35f,65f),Offset(80f,132f)),style=Stroke(11f,cap=StrokeCap.Round))
                val spout=Path().apply{moveTo(188f,94f);cubicTo(218f,89f,226f,66f,241f,64f);lineTo(253f,67f);lineTo(248f,79f);cubicTo(228f,82f,231f,123f,199f,124f);close()}
                drawPath(spout,Brush.linearGradient(listOf(gold,clay,shadow),Offset(218f,66f),Offset(218f,125f)))
                drawOval(shadow,Offset(242f,65f),Size(12f,7f))
                val pot=Path().apply{moveTo(91f,70f);cubicTo(70f,81f,66f,114f,82f,137f);cubicTo(104f,163f,178f,165f,199f,136f);cubicTo(217f,112f,206f,79f,182f,70f);cubicTo(156f,60f,116f,60f,91f,70f);close()}
                drawPath(pot,Brush.radialGradient(listOf(Color(0xFFBF8961),clay,shadow),Offset(120f,85f),108f))
                drawPath(pot,shadow.copy(alpha=.6f),style=Stroke(1.2f))
                // Low-opacity deterministic clay speckling; clipped to the silhouette.
                clipPath(pot){for(i in 0..280){val x=72f+(i*53%138);val y=62f+(i*79%100);drawCircle(if(i%2==0)Color(0xFFEDD3AF).copy(alpha=.10f)else shadow.copy(alpha=.15f),.45f+(i%3)*.22f,Offset(x,y))}}
                drawOval(Brush.linearGradient(listOf(shadow,clay,shadow),Offset(0f,146f),Offset(0f,161f)),Offset(108f,149f),Size(70f,9f))
                val lid=Path().apply{moveTo(92f,72f);cubicTo(104f,46f,167f,43f,188f,72f);quadraticTo(140f,84f,92f,72f);close()}
                drawPath(lid,Brush.linearGradient(listOf(gold,clay,shadow),Offset(110f,46f),Offset(165f,78f)))
                drawOval(shadow,Offset(91f,69f),Size(97f,8f))
                drawOval(Brush.radialGradient(listOf(gold,clay,shadow),Offset(137f,44f),15f),Offset(130f,37f),Size(22f,18f))
                if(motion && phase==CeremonyPhase.BREWING){
                    val f=(now%4000L)/4000f
                    for(i in 0..2){val q=(f+i*.32f)%1f;val x=137f+i*8f;val y=36f-q*43f;val steam=Path().apply{moveTo(x,y);cubicTo(x-12,y-8,x+13,y-17,x,y-25)}
                        drawPath(steam,Color(0xFFDED8BE).copy(alpha=.3f*sin(PI*q).toFloat()),style=Stroke(2.4f,cap=StrokeCap.Round))}
                }
            }
            // Bowl is static; visible interior fills only when liquid reaches it.
            val bowl=Path().apply{moveTo(258f,125f);cubicTo(263f,150f,275f,163f,298f,163f);cubicTo(321f,163f,333f,150f,338f,125f);close()}
            drawPath(bowl,Brush.linearGradient(listOf(Color(0xFFE9D9B6),Color(0xFFB99E7D),Color(0xFF765F4E)),Offset(271f,122f),Offset(321f,167f)))
            drawOval(Color(0xFFBAA082),Offset(258f,115f),Size(80f,21f))
            drawOval(Color(0xFF635643),Offset(263f,119f),Size(70f,13f))
            val fill=((progress-.25f)/.54f).coerceIn(0f,1f)
            if(fill>0)drawOval(Brush.linearGradient(listOf(liquid,liquid.copy(alpha=.85f)),Offset(294f,119f),Offset(315f,134f)),Offset(298f-34f*fill,125f-6f*fill),Size(68f*fill,12f*fill))
            drawOval(Color(0xFFF0E1C6).copy(alpha=.9f),Offset(258f,115f),Size(80f,21f),style=Stroke(2f))
            if(isPouring&&progress in .23f.. .81f){
                val rad=angle*PI/180
                val dx=249f-center.x;val dy=72f-center.y
                val x=center.x+(dx*cos(rad)-dy*sin(rad)).toFloat()+20f*lift
                val y=center.y+(dx*sin(rad)+dy*cos(rad)).toFloat()-12f*lift
                val stream=Path().apply{moveTo(x,y);quadraticTo(x+12f,y+14f,298f,125f)}
                val width=(min((progress-.23f)/.09f,(.81f-progress)/.09f).coerceIn(0f,1f))*4.8f
                drawPath(stream,liquid,style=Stroke(width,cap=StrokeCap.Round))
                drawPath(stream,Color(0xFFF3C47C).copy(alpha=.45f),style=Stroke(width*.34f,cap=StrokeCap.Round))
            }
        }
    }
}
