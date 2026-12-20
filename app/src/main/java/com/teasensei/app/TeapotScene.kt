package com.teasensei.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlin.math.*

/** Three original PBR ceramic renders; only the moving layers, fluid and soft contact shadows are drawn each frame.
 *  Coordinates come from the authoring camera (tools/render_ceramics.py). */
@Composable
fun TeapotScene(tea:Tea,phase:CeremonyPhase,finishedAt:Long,now:Long,motion:Boolean,modifier:Modifier=Modifier) {
    val context=LocalContext.current
    val body=ImageBitmap.imageResource(R.drawable.clay_body)
    val lid=ImageBitmap.imageResource(R.drawable.clay_lid)
    val cup=ImageBitmap.imageResource(R.drawable.ivory_cup)
    val frame=remember{mutableLongStateOf(now)}
    // Frame state is read inside Canvas, not by the surrounding screen. No frame work outside STARTED.
    LaunchedEffect(phase,finishedAt,motion) {
        frame.longValue=System.currentTimeMillis()
        if(!motion||phase==CeremonyPhase.PAUSED||phase==CeremonyPhase.PREPARING)return@LaunchedEffect
        val activity=context as? ComponentActivity ?: return@LaunchedEffect
        activity.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED){
            while(true){
                withFrameNanos{frame.longValue=System.currentTimeMillis()}
                // Idle/completed steam is deliberately low frequency.
                if(phase!=CeremonyPhase.POURING)delay(if(phase==CeremonyPhase.BREWING)18 else 50)
            }
        }
    }
    val liquid=when(tea.category){
        "Пуэр"->if(tea.name.contains("Шу",true)||tea.name.contains("Гун Тин",true))Color(0xFF723512)else Color(0xFFC68931)
        "Улун"->if(tea.roast.contains("сильн",true)||tea.name.contains("Да Хун Пао"))Color(0xFFB05D1E)else Color(0xFFCA9B37)
        "Красный"->Color(0xFFB35A27)
        "Зелёный","Жёлтый"->Color(0xFFB7A44D)
        "Тёмный","Концентрат"->Color(0xFF77371C)
        else->Color(0xFFD4A65B)
    }
    val filled=phase==CeremonyPhase.COMPLETED||phase==CeremonyPhase.POURING
    Canvas(modifier.semantics{contentDescription=if(filled)"Глиняный чайник и пиала с настоем" else "Глиняный чайник и пиала"}){
        val timestamp=if(motion)frame.longValue else now
        val p=if(filled)if(phase==CeremonyPhase.POURING&&motion)((timestamp-finishedAt)/POUR_DURATION_MS.toFloat()).coerceIn(0f,1f)else 1f else 0f
        val pose=pourPose(p)
        val lift=pose.lift;val angle=pose.tilt*24f
        val dx=20f*lift;val dy=-19f*lift
        val pivot=Offset(122.55f,119.27f)
        val scale=min(size.width/360f,size.height/175f)
        withTransform({translate((size.width-360f*scale)/2,(size.height-175f*scale)/2-24f*scale);scale(scale,scale,pivot=Offset.Zero)}){
            // Soft contact shadows follow lift, not the artwork.
            drawOval(Brush.radialGradient(listOf(Color.Black.copy(alpha=.28f*(1-lift*.45f)),Color.Transparent),Offset(122f+dx*.6f,163f),82f),Offset(30f+dx*.6f,151f),Size(184f,22f+lift*6f))
            drawOval(Brush.radialGradient(listOf(Color.Black.copy(alpha=.22f),Color.Transparent),Offset(284f,162f),39f),Offset(242f,154f),Size(84f,16f))
            fun DrawScope.layer(bitmap:ImageBitmap){drawImage(bitmap,dstOffset=IntOffset.Zero,dstSize=IntSize(360,220),filterQuality=FilterQuality.High)}
            withTransform({translate(dx,dy);rotate(angle,pivot)}){
                layer(body)
                withTransform({translate(.6f*lift,-1.1f*lift);rotate(1.35f*lift,Offset(122.55f,67.24f))}){layer(lid)}
                if(motion && phase in listOf(CeremonyPhase.IDLE,CeremonyPhase.BREWING,CeremonyPhase.COMPLETED)){
                    val strength=if(phase==CeremonyPhase.BREWING).24f else .10f
                    val progress=(timestamp%5400L)/5400f
                    for(i in 0..2){
                        val f=(progress+i*.32f)%1f;val x=122f+i*8f+sin((f+i)*6.28f)*3;val y=62f-f*36f
                        val path=Path().apply{moveTo(x,y);cubicTo(x-9,y-7,x+12,y-17,x+sin(f*5)*7,y-28)}
                        val a=strength*sin(PI*f).toFloat().coerceAtLeast(0f)
                        drawPath(path,Color(0xFFC8C2AD).copy(alpha=a*.35f),style=Stroke(5f,cap=StrokeCap.Round))
                        drawPath(path,Color(0xFFDFD9CB).copy(alpha=a),style=Stroke(1.7f,cap=StrokeCap.Round))
                    }
                }
            }
            layer(cup)
            // Surface rises inside cup, accounting for the flared walls and shallow camera angle.
            val fill=pose.fill
            if(fill>0f){
                val rx=18f+11f*fill;val ry=6f+3.1f*fill
                val center=Offset(284.17f,146f-16.5f*fill)
                val top=Offset(center.x-rx,center.y-ry);val sz=Size(rx*2,ry*2)
                val opening=Path().apply{addOval(androidx.compose.ui.geometry.Rect(Offset(252f,115.5f),Size(64f,23.5f)))}
                clipPath(opening){drawOval(Brush.verticalGradient(listOf(liquid.copy(alpha=.92f),liquid,Color(0xFF6D3E22).copy(alpha=.85f)),top.y,top.y+sz.height),top,sz)
                val gleam=Path().apply{moveTo(center.x-rx*.71f,center.y-ry*.37f);quadraticTo(center.x,center.y-ry*.92f,center.x+rx*.51f,center.y-ry*.44f)}
                drawPath(gleam,Color(0xFFFFDF9C).copy(alpha=.45f),style=Stroke(.8f,cap=StrokeCap.Round))
                val clip=Path().apply{addOval(androidx.compose.ui.geometry.Rect(top,sz))}
                if(motion && phase==CeremonyPhase.POURING)clipPath(clip){
                    for(i in 0..2){
                        val wave=(p*7f+i*.32f)%1f;val strength=pose.flow*(1-wave)
                        if(strength>.01f)drawOval(Color(0xFFFFE6B1).copy(alpha=.4f*strength),Offset(center.x-rx*wave,center.y-ry*wave),Size(rx*2*wave,ry*2*wave),style=Stroke(.6f))
                    }
                }
                }
                if(motion&&phase==CeremonyPhase.COMPLETED){
                    val f=(timestamp%4800L)/4800f;val x=284f+8*sin(f*6.28f);val y=center.y-12f-f*24f
                    val steam=Path().apply{moveTo(x,y);cubicTo(x-7,y-8,x+9,y-17,x+1,y-22)}
                    drawPath(steam,Color(0xFFDDD7CB).copy(alpha=.13f*sin(PI*f).toFloat()),style=Stroke(2.2f,cap=StrokeCap.Round))
                }
            }
            if(motion&&phase==CeremonyPhase.POURING){
                val rad=angle*PI/180
                val x0=238.98f-pivot.x;val y0=78.64f-pivot.y
                val x=pivot.x+(x0*cos(rad)-y0*sin(rad)).toFloat()+dx
                val y=pivot.y+(x0*sin(rad)+y0*cos(rad)).toFloat()+dy
                val end=Offset(284.17f,min(137.8f,146f-16.5f*fill))
                if(pose.flow>.005f){
                    // Tapered projectile path: a small horizontal impulse, then gravity.
                    val path=Path().apply{moveTo(x,y);quadraticTo((2*x+end.x)/3+3f,y-1f,end.x,end.y)}
                    val width=2.8f*pose.flow
                    drawPath(path,Color(0xFF5C311A).copy(alpha=.38f*pose.flow),style=Stroke(width+0.9f,cap=StrokeCap.Round))
                    drawPath(path,liquid.copy(alpha=.93f),style=Stroke(width,cap=StrokeCap.Round))
                    drawPath(path,Color(0xFFF7D89B).copy(alpha=.66f*pose.flow),style=Stroke(width*.25f,cap=StrokeCap.Round))
                    // Quiet point ripple at the landing point, fading at the rim.
                    val wave=((p*9f)%1f)
                    drawOval(Color(0xFFFFE6B1).copy(alpha=.38f*pose.flow*(1-wave)),Offset(end.x-10*wave,end.y-3*wave),Size(20*wave,6*wave),style=Stroke(.55f))
                }
                if(pose.tear>=0f){
                    val f=pose.tear
                    val detached=pourPose(.80f);val a=detached.tilt*24*PI/180
                    val sx=pivot.x+(x0*cos(a)-y0*sin(a)).toFloat()+20*detached.lift
                    val sy=pivot.y+(x0*sin(a)+y0*cos(a)).toFloat()-19*detached.lift
                    val drop=Offset(sx+(end.x-sx)*f,sy+(end.y-sy)*f*f)
                    drawOval(liquid.copy(alpha=(1-f*.2f)),Offset(drop.x-.95f,drop.y-1.7f),Size(1.9f,3.4f))
                    drawOval(Color(0xFFFFD79D).copy(alpha=.6f),Offset(drop.x-.6f,drop.y-1.25f),Size(.55f,1.3f))
                }
            }
        }
    }
}
