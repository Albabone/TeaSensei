package com.teasensei.app

import android.animation.ValueAnimator
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.*

/** Only the home screen. Recipe/clock state and routes are owned by TeaApp as before. */
@Composable
internal fun LivingEditorialHome(
    teas:List<Tea>, last:Recipe?, day:Tea, active:Boolean,
    open:(String)->Unit, choose:(Tea)->Unit,
    resume:()->Unit, newSession:()->Unit, repeatLast:()->Unit
){
    val palette=MaterialTheme.colorScheme
    val isIvory=palette.background==Ivory
    val ink=if(isIvory)Color(0xFF3F2B20) else palette.onBackground
    val muted=if(isIvory)Color(0xFF716254) else palette.onSurfaceVariant
    val context=LocalContext.current
    val view=LocalView.current
    val activity=LocalActivity.current as? ComponentActivity
    val prefs=context.getSharedPreferences("settings",0)
    fun allowed()=ValueAnimator.areAnimatorsEnabled()&&prefs.getBoolean("effects",true)&&!prefs.getBoolean("reducedMotion",false)
    var motion by remember{mutableStateOf(allowed())}
    DisposableEffect(activity){
        val observer=LifecycleEventObserver{_,event->if(event==Lifecycle.Event.ON_RESUME)motion=allowed()}
        activity?.lifecycle?.addObserver(observer)
        onDispose{activity?.lifecycle?.removeObserver(observer)}
    }
    fun tactile(action:()->Unit){
        if(prefs.getBoolean("vibrate",true))view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        action()
    }
    val photoIn=remember{Animatable(if(motion).22f else 1f)}
    val titleIn=remember{Animatable(if(motion).45f else 1f)}
    val buttonIn=remember{Animatable(if(motion).65f else 1f)}
    LaunchedEffect(motion){
        if(!motion){photoIn.snapTo(1f);titleIn.snapTo(1f);buttonIn.snapTo(1f)}
        else {
            launch{photoIn.animateTo(1f,tween(350,easing=FastOutSlowInEasing))}
            launch{delay(65);titleIn.animateTo(1f,tween(320,easing=FastOutSlowInEasing))}
            launch{delay(140);buttonIn.animateTo(1f,tween(270,easing=FastOutSlowInEasing))}
        }
    }

    BoxWithConstraints(Modifier.widthIn(max=620.dp).fillMaxSize()) {
        val scroll=rememberScrollState()
        val density=LocalDensity.current
        val availableHeight=maxHeight
        val narrow=maxWidth<350.dp
        // The layout uses actual window constraints, not a particular phone resolution.
        val compact=availableHeight<630.dp||narrow
        val headingSize=if(compact) 61f else 79f
        val titleSize=min(headingSize,(maxWidth.value-54f)/2.75f/density.fontScale).coerceAtLeast(38f)
        val photoHeight=minOf(maxWidth/1.33f,(availableHeight*(if(compact).34f else .39f)).coerceIn(160.dp,330.dp))
        val photoWidth=minOf(maxWidth,photoHeight*1.33f)
        var heroTop by remember{mutableFloatStateOf(0f)}
        var heroBottom by remember{mutableFloatStateOf(0f)}
        val viewportPx=with(density){availableHeight.toPx()}
        val visible by remember(scroll,viewportPx){derivedStateOf{heroBottom<=0f||(scroll.value<heroBottom&&scroll.value+viewportPx>heroTop)}}
        Column(
            Modifier.fillMaxSize().verticalScroll(scroll).padding(top=6.dp,bottom=20.dp),
            horizontalAlignment=Alignment.CenterHorizontally
        ){
            Row(
                Modifier.fillMaxWidth().padding(horizontal=25.dp).heightIn(min=48.dp),
                verticalAlignment=Alignment.CenterVertically
            ){
                Text("TeaSensei",Modifier.weight(1f),fontFamily=ZenSans,fontWeight=FontWeight.Medium,fontSize=18.sp,color=ink)
                IconButton(onClick={open("Настройки")},modifier=Modifier.size(48.dp)){
                    Icon(Icons.Filled.Settings,"Настройки",tint=ink,modifier=Modifier.size(22.dp))
                }
            }
            Spacer(Modifier.height(if(compact)5.dp else 12.dp))
            Text(
                "Tea\ntime",Modifier.align(Alignment.Start).padding(horizontal=26.dp)
                    .semantics{heading()}.graphicsLayer{alpha=titleIn.value;translationY=(1f-titleIn.value)*8.dp.toPx()},
                style=TextStyle(fontFamily=ZenSerif,fontWeight=FontWeight.Normal,fontSize=titleSize.sp,
                    lineHeight=(titleSize*.92f).sp,letterSpacing=(-2.2).sp,color=ink)
            )
            // Full-bleed artwork; no rounded rectangular photo card.
            Box(
                Modifier.width(photoWidth).height(photoHeight).onGloballyPositioned{
                    heroTop=it.positionInParent().y;heroBottom=heroTop+it.size.height
                }.graphicsLayer{alpha=photoIn.value},
                contentAlignment=Alignment.Center
            ){
                Image(
                    painterResource(R.drawable.living_editorial_hero),"Пиала янтарного чая на льняной ткани",
                    Modifier.fillMaxSize(),contentScale=ContentScale.FillBounds
                )
                LivingTeaSteam(motion&&visible,Modifier.fillMaxSize())
                // Edges dissolve into the page color; the bowl and leaves stay untouched.
                Canvas(Modifier.fillMaxSize()){
                    val base=palette.background
                    val w=size.width;val h=size.height
                    drawRect(Brush.verticalGradient(0f to base,.12f to base.copy(alpha=0f),.84f to base.copy(alpha=0f),1f to base),size=size)
                    drawRect(Brush.horizontalGradient(0f to base,.075f to base.copy(alpha=0f),.925f to base.copy(alpha=0f),1f to base),size=Size(w,h))
                }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal=25.dp),horizontalAlignment=Alignment.CenterHorizontally){
                Spacer(Modifier.height(if(compact)5.dp else 10.dp))
                Button(
                    onClick={tactile(if(active)resume else newSession)},
                    modifier=Modifier.fillMaxWidth().heightIn(min=56.dp).graphicsLayer{alpha=buttonIn.value},
                    shape=RoundedCornerShape(50),
                    colors=ButtonDefaults.buttonColors(containerColor=if(isIvory)Color(0xFF604432) else palette.primary,contentColor=if(isIvory)Color(0xFFFFF8EE) else palette.onPrimary),
                    contentPadding=PaddingValues(vertical=15.dp,horizontal=16.dp)
                ){
                    Text(if(active)"Продолжить церемонию" else "Начать чаепитие",fontFamily=ZenSans,fontSize=15.sp,fontWeight=FontWeight.SemiBold,textAlign=TextAlign.Center)
                }
                TextButton(onClick={tactile(newSession)},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){
                    Text("Новое чаепитие",fontFamily=ZenSans,color=muted,fontSize=14.sp)
                }
                HorizontalDivider(color=palette.outlineVariant.copy(alpha=.65f),thickness=.75.dp)
                val tea=last?.let{teas.getOrNull(it.teaId)}
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .clickable(role=Role.Button,enabled=last!=null&&tea!=null,onClick=repeatLast)
                        .padding(vertical=13.dp,horizontal=2.dp).heightIn(min=48.dp),
                    verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)
                ){
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
                        Text("Последний рецепт",fontFamily=ZenSans,fontSize=12.sp,color=muted)
                        Text(
                            if(last!=null&&tea!=null)"${tea.name} · ${last.grams} г / ${last.water} мл" else "Твой первый рецепт появится здесь",
                            style=MaterialTheme.typography.titleMedium.copy(color=ink,fontWeight=FontWeight.Normal,fontSize=15.sp)
                        )
                    }
                    if(last!=null&&tea!=null)Icon(Icons.Filled.KeyboardArrowRight,null,tint=muted,modifier=Modifier.size(22.dp))
                }
                // Existing home shortcuts remain available below the main editorial composition.
                Spacer(Modifier.height(20.dp))
                HorizontalDivider(color=palette.outlineVariant.copy(alpha=.6f),thickness=.75.dp)
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(role=Role.Button){choose(day)}.padding(vertical=12.dp)){
                        Text("Чай дня",style=MaterialTheme.typography.labelMedium,color=muted)
                        Text(day.name,style=MaterialTheme.typography.headlineSmall,color=ink)
                    }
                    IconButton(onClick={open("Музыка")},modifier=Modifier.size(48.dp)){
                        Icon(Icons.Filled.PlayArrow,"Музыкальная комната",tint=ink)
                    }
                }
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    TextButton(onClick={open("Коллекция")},modifier=Modifier.weight(1f).heightIn(min=48.dp)){Text("Коллекция",color=ink)}
                    TextButton(onClick={open("Подбор")},modifier=Modifier.weight(1f).heightIn(min=48.dp)){Text("Подобрать чай",color=ink)}
                }
                TextButton(onClick={open("Дневник")},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Text("История чаепитий",color=ink)}
            }
        }
    }
}

/** A separate low-frequency transparent Steam/Reflection layer. Draw invalidation only;
 *  no photo movement, no recomposition each frame, coroutine stops when offscreen/backgrounded. */
@Composable private fun LivingTeaSteam(run:Boolean,modifier:Modifier=Modifier){
    val activity=LocalActivity.current as? ComponentActivity
    val phase=remember{mutableFloatStateOf(0f)}
    LaunchedEffect(run,activity){
        if(!run||activity==null){phase.floatValue=0f;return@LaunchedEffect}
        activity.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED){
            var origin=0L
            var previous=0L
            while(true){
                withFrameNanos{now->
                    if(origin==0L)origin=now
                    if(now-previous>=32_000_000L){
                        phase.floatValue=((now-origin)%14_000_000_000L)/14_000_000_000f
                        previous=now
                    }
                }
            }
        }
    }
    Canvas(modifier){
        val w=size.width;val h=size.height;val p=phase.floatValue
        // The source is shot overhead, centred at (0.56,0.48); wisps start in the tea, not outside the rim.
        val cx=w*.56f;val cy=h*.48f
        if(run){
            repeat(3){i->
                val t=(p+i/3f)%1f
                val fade=sin(PI*t).toFloat().pow(2)*.24f
                val x=cx+(i-1)*w*.058f+sin(t*2*PI+i).toFloat()*w*.018f
                val y=cy-h*(.10f+t*.32f)
                val path=Path().apply{
                    moveTo(x,y+h*.13f)
                    cubicTo(x-w*.045f,y+h*.05f,x+w*.055f,y-h*.015f,x+w*.018f,y-h*.10f)
                    cubicTo(x-w*.035f,y-h*.17f,x+w*.025f,y-h*.21f,x-w*.012f,y-h*.25f)
                }
                // Wide diffuse plume + a very fine translucent core.
                drawPath(path,Color(0xFFFFF8EA).copy(alpha=fade*.14f),style=Stroke(w*.026f,cap=StrokeCap.Round))
                drawPath(path,Color(0xFFFFF8EA).copy(alpha=fade*.25f),style=Stroke(w*.013f,cap=StrokeCap.Round))
                drawPath(path,Color(0xFFFFF8EA).copy(alpha=fade*.50f),style=Stroke(w*.004f,cap=StrokeCap.Round))
            }
            val shine=.045f+.035f*sin(2*PI*p).toFloat()
            val at=Offset(cx-w*.055f,cy-h*.065f)
            drawOval(Brush.radialGradient(listOf(Color(0xFFFBE4B5).copy(alpha=shine),Color.Transparent),at,w*.11f),topLeft=Offset(at.x-w*.095f,at.y-h*.035f),size=Size(w*.19f,h*.07f))
        }
    }
}
