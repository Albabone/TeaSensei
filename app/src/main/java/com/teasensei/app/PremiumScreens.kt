package com.teasensei.app

import android.animation.ValueAnimator
import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.*

/** Original botanical illustrations: distinct tea-family leaves, veins, roasts and compressed cake. */
@Composable internal fun BotanicalArt(category:String,modifier:Modifier=Modifier){
    val (bg,leaf)=when(category){
        "Пуэр","Тёмный"->Color(0xFFE7D8C6) to Color(0xFF70543A)
        "Улун"->Color(0xFFE6DFCA) to Color(0xFF87774A)
        "Красный"->Color(0xFFE8D3C5) to Color(0xFF974F31)
        "Белый"->Color(0xFFE7E6D6) to Color(0xFFA3A384)
        "Жёлтый"->Color(0xFFEDE0BA) to Color(0xFF9A8039)
        "Концентрат"->Color(0xFFD8CBBE) to Color(0xFF51382A)
        else->Color(0xFFDCE6D5) to Color(0xFF557447)
    }
    Canvas(modifier.clip(TeaSoft).background(bg).semantics{contentDescription="Иллюстрация категории $category"}){
        val s=size.minDimension/100f;withTransform({translate((size.width-100*s)/2,(size.height-100*s)/2);scale(s,s,pivot=Offset.Zero)}){
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha=.42f),Color.Transparent),Offset(42f,36f),65f),50f,Offset(50f,50f))
            val compressed=category in listOf("Пуэр","Тёмный","Концентрат")
            if(compressed){
                drawOval(Color.Black.copy(alpha=.12f),Offset(17f,67f),Size(66f,13f))
                drawCircle(Brush.radialGradient(listOf(leaf.copy(alpha=.60f),leaf,Color(0xFF4F3B2A)),Offset(43f,37f),43f),32f,Offset(50f,50f))
                for(i in 0..53){
                    val a=i*2.39996;val r=27f*sqrt(i/54f);val x=50f+cos(a).toFloat()*r;val y=50f+sin(a).toFloat()*r
                    drawLine(if(i%2==0)Color(0xFFB09871).copy(alpha=.6f)else Color(0xFF45321F).copy(alpha=.6f),Offset(x,y),Offset(x+cos(a+.6).toFloat()*6,y+sin(a+.6).toFloat()*5),strokeWidth=1.5f,cap=StrokeCap.Round)
                }
            } else {
                val stems=listOf(Triple(49f,78f,-26f),Triple(52f,70f,22f),Triple(47f,70f,-54f),Triple(53f,72f,57f),Triple(50f,69f,2f))
                stems.forEachIndexed{i,(x,y,a)->withTransform({rotate(a,Offset(x,y))}){
                    val h=44f+(i%3)*8f;val w=10f+(i%2)*2f
                    val path=Path().apply{moveTo(x,y);cubicTo(x-w*1.6f,y-h*.38f,x-w*.6f,y-h*.83f,x,y-h);cubicTo(x+w*.7f,y-h*.78f,x+w*1.7f,y-h*.28f,x,y);close()}
                    drawPath(path,Brush.linearGradient(listOf(leaf.copy(alpha=.68f),leaf,leaf.copy(alpha=.85f)),Offset(x-w,y-h),Offset(x+w,y)))
                    drawLine(bg.copy(alpha=.58f),Offset(x,y-2),Offset(x,y-h+3),.65f)
                    for(j in 1..4){val yy=y-h*j/5;drawLine(bg.copy(alpha=.30f),Offset(x,yy),Offset(x-w*.66f,yy-h*.12f),.7f);drawLine(bg.copy(alpha=.26f),Offset(x,yy),Offset(x+w*.66f,yy-h*.12f),.7f)}
                }}
            }
        }
    }
}

@Composable internal fun PremiumSearch(value:String,onChange:(String)->Unit,placeholder:String="Найти чай"){
    OutlinedTextField(value,onChange,modifier=Modifier.fillMaxWidth(),singleLine=true,shape=RoundedCornerShape(28.dp),placeholder={Text(placeholder)},leadingIcon={Icon(Icons.Filled.Search,null)},trailingIcon={if(value.isNotEmpty())IconButton(onClick={onChange("")}){Icon(Icons.Filled.Close,"Очистить поиск")}},colors=OutlinedTextFieldDefaults.colors(unfocusedBorderColor=MaterialTheme.colorScheme.outlineVariant,unfocusedContainerColor=MaterialTheme.colorScheme.surface))
}
@Composable internal fun TeaListRow(t:Tea,onClick:()->Unit,favorite:Boolean?=null,onFavorite:(()->Unit)?=null,selected:Boolean=false){
    Row(Modifier.fillMaxWidth().clip(TeaSoft).clickable(role=Role.Button,onClick=onClick).padding(vertical=9.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){
        BotanicalArt(t.category,Modifier.size(88.dp))
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){
            Text(t.name,style=MaterialTheme.typography.headlineSmall.copy(fontSize=23.sp,lineHeight=27.sp))
            Text(t.category,color=MaterialTheme.colorScheme.secondary,style=MaterialTheme.typography.labelMedium)
            Text(t.taste,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=2,overflow=TextOverflow.Ellipsis)
        }
        if(onFavorite!=null&&favorite!=null)IconButton(onClick=onFavorite){Icon(if(favorite)Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,if(favorite)"Убрать из избранного" else "В избранное",tint=if(favorite)MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant)}
        else Icon(if(selected)Icons.Filled.Check else Icons.Filled.KeyboardArrowRight,contentDescription=if(selected)"Выбран" else null,tint=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
@Composable internal fun PremiumCatalog(teas:List<Tea>,entries:List<Entry>,onDetail:(Tea)->Unit,onFavorite:(Tea)->Unit){
    var query by rememberSaveable{mutableStateOf("")};var cat by rememberSaveable{mutableStateOf("Все")};var only by rememberSaveable{mutableStateOf(false)}
    val filtered=remember(teas,entries,cat,only,query){teas.filter{(cat=="Все"||it.category==cat)&&listOf(it.name,it.chinese,it.region,it.taste,it.pinyin).any{v->v.contains(query,true)}&&(!only||entries.any{e->e.kind=="favorite"&&e.title==it.name})}}
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(start=22.dp,end=22.dp,bottom=28.dp,top=10.dp),verticalArrangement=Arrangement.spacedBy(17.dp)){
        item{Text("Каталог чая",style=MaterialTheme.typography.displayMedium)}
        item{PremiumSearch(query,{query=it})}
        item{Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){FilterChip(only,{only=!only},label={Text("Избранное")},leadingIcon={Icon(Icons.Filled.Favorite,null,Modifier.size(16.dp))});(listOf("Все")+teas.map{it.category}.distinct()).forEach{c->FilterChip(c==cat,{cat=c},label={Text(c)})}}}
        if(filtered.isEmpty())item{Muted("Ничего не найдено. Попробуй изменить фильтры.")}
        items(filtered,key={it.id}){t->TeaListRow(t,{onDetail(t)},entries.any{it.kind=="favorite"&&it.title==t.name},{onFavorite(t)});TeaDivider()}
    }
}
@Composable private fun StepMark(step:Int){
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp)){repeat(3){i->Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(if(i<=step)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant))}}
}
@Composable internal fun PremiumWizard(teas:List<Tea>,r:Recipe,entries:List<Entry>,step:Int,onStep:(Int)->Unit,night:Boolean,update:(Recipe)->Unit,start:(Boolean)->Unit,save:()->Unit){
    val t=teas[r.teaId]
    var search by rememberSaveable{mutableStateOf("")}
    var configure by rememberSaveable{mutableStateOf(false)}
    var vesselName by rememberSaveable(r.teaId){mutableStateOf("")}
    val motion=ValueAnimator.areAnimatorsEnabled()&&!LocalContext.current.getSharedPreferences("settings",0).getBoolean("reducedMotion",false)
    BackHandler(enabled=step>0&&!configure){onStep(step-1)}
    StepMark(step)
    // AnimatedContent keeps step transitions short; state lives outside each step.
    AnimatedContent(step,transitionSpec={
        if(motion) (fadeIn(tween(190))+slideInHorizontally(tween(230)){if(targetState>initialState)it/10 else -it/10}).togetherWith(fadeOut(tween(110))) else EnterTransition.None.togetherWith(ExitTransition.None)
    },label="recipe step"){current->
        Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(18.dp)){
            when(current){
                0->{
                    Text("Выбери чай",style=MaterialTheme.typography.displayMedium)
                    PremiumSearch(search,{search=it})
                    if(search.isBlank()){
                        Surface(shape=TeaRound,color=MaterialTheme.colorScheme.surface){Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){TeaListRow(t,{onStep(1)},selected=true);PrimaryAction("Продолжить",{onStep(1)})}}
                    }
                    val matches=teas.filter{(search.isNotBlank()||it.id!=t.id)&&listOf(it.name,it.category,it.taste,it.chinese,it.pinyin).any{v->v.contains(search,true)}}
                    if(matches.isEmpty())Muted("Не удалось найти чай.")
                    if(search.isBlank())SectionHead("Все чаи")
                    // Bounded lazy viewport keeps the wizard responsive with the whole catalogue.
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max=440.dp),verticalArrangement=Arrangement.spacedBy(2.dp)){
                        items(matches,key={it.id}){tea->TeaListRow(tea,{val method=if(tea.category=="Концентрат")Method.RESIN else Method.GONGFU;update(Brew.calculate(tea,method,method.defaultWater));onStep(1)},selected=tea.id==t.id);TeaDivider()}
                    }
                }
                1->{
                    Text("В чём заварим?",style=MaterialTheme.typography.displayMedium)
                    Muted(t.name)
                    val modes=if(t.category=="Концентрат")listOf(Triple("Чашка / термос",Method.RESIN,"Растворимый концентрат"))else listOf(Triple("Гайвань",Method.GONGFU,"Короткие проливы"),Triple("Типот",Method.GONGFU,"Быстрые проливы"),Triple("Чайник",Method.POT,"Обычное настаивание"),Triple("Термос",Method.THERMOS,"Длительное настаивание"))
                    modes.forEach{(label,method,sub)->Surface(shape=TeaSoft,color=MaterialTheme.colorScheme.surface){
                        TeaLink(label,sub,null){vesselName=label;update(Brew.calculate(t,method,method.defaultWater,r.str,if(method==Method.RESIN)r.grams else 0.0,r.basket));onStep(2)}
                    }}
                    val vessels=entries.filter{it.kind=="vessel"}
                    if(vessels.isNotEmpty()){
                        SectionHead("Моя посуда")
                        vessels.forEach{v->val j=v.data();val mode=runCatching{Method.valueOf(j.optString("mode"))}.getOrDefault(r.method);if(mode in modes.map{it.second})TeaLink(v.title,"${j.optInt("used",r.water)} мл"){vesselName=v.title;update(Brew.calculate(t,mode,j.optInt("used",r.water),r.str,r.grams,r.basket));onStep(2)}}
                    }
                    TextButton(onClick={onStep(0)}){Text("Назад к чаю")}
                }
                else->{
                    Text("Твой рецепт",style=MaterialTheme.typography.displayMedium)
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){BotanicalArt(t.category,Modifier.size(84.dp));Column(Modifier.weight(1f)){Text(t.name,style=MaterialTheme.typography.headlineSmall);Muted("${vesselName.ifBlank{r.method.title}} · ${r.water} мл")}}
                    Surface(shape=TeaRound,color=MaterialTheme.colorScheme.surface){Column(Modifier.padding(horizontal=18.dp,vertical=20.dp),verticalArrangement=Arrangement.spacedBy(15.dp)){
                        if(LocalDensity.current.fontScale>1.45f){
                            RecipeMetric("${r.grams}","г чая");RecipeMetric("${r.temp}°","вода");RecipeMetric("${r.times.first()}","сек • первый")
                        }else Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){RecipeMetric("${r.grams}","г чая",Modifier.weight(1f));RecipeMetric("${r.temp}°","вода",Modifier.weight(1f));RecipeMetric("${r.times.first()}","сек • первый",Modifier.weight(1.15f))}
                        TeaDivider()
                        TeaLink("Настроить",if(r.method==Method.GONGFU)"Проливов: ${r.times.size} · ${if(r.autoPours)"рекомендация сенсея" else "своё время"}" else "Объём, крепость и время",Icons.Filled.Settings){configure=true}
                        if(r.method==Method.RESIN&&r.grams<=0)Muted("Укажи дозу смолы по рекомендации производителя.")
                    }}
                    PrimaryAction("Начать чаепитие",{start(night)},enabled=r.grams>0,icon=Icons.Filled.PlayArrow)
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        OutlinedButton(onClick=save,enabled=r.grams>0,modifier=Modifier.weight(1f).heightIn(min=48.dp),shape=TeaSoft){Text("Сохранить")}
                        OutlinedButton(onClick={start(true)},enabled=r.grams>0,modifier=Modifier.weight(1f).heightIn(min=48.dp),shape=TeaSoft){Text("Чайная ночь")}
                    }
                    TeaLink("Сменить посуду",null){onStep(1)}
                    TeaLink("Сменить чай",null){onStep(0)}
                }
            }
        }
    }
    if(configure)RecipeEditor(t,r,{configure=false}){update(it);configure=false}
}

@Composable private fun RecipeEditor(t:Tea,initial:Recipe,close:()->Unit,applyRecipe:(Recipe)->Unit){
    var draft by rememberSaveable { mutableStateOf(initial.json().toString()) }
    val r=remember(draft){Recipe.read(draft)}
    fun update(next:Recipe){draft=next.json().toString()}
    val errors=remember{mutableStateMapOf<String,Boolean>()}
    var reset by rememberSaveable{mutableIntStateOf(0)}
    TeaSheet("Настроить рецепт",close){
        fun recalculate(water:Int=r.water,strength:Strength=r.str)=update(Brew.revise(t,r,water,strength))
        key(reset){
        NumberField("Вода, мл",r.water,r.method.min,r.method.max,errors){recalculate(water=it)}
        Slider(r.water.toFloat(),{recalculate(water=(it/10).toInt()*10)},valueRange=r.method.min.toFloat()..r.method.max.toFloat(),modifier=Modifier.semantics{contentDescription="Объём воды"})
        if(r.method!=Method.RESIN)Picker("Крепость",r.str,Strength.entries,{it.title}){recalculate(strength=it)}
        if(r.method==Method.THERMOS){Row(verticalAlignment=Alignment.CenterVertically){Text("Можно вынуть листья",Modifier.weight(1f));Switch(r.basket,{update(Brew.revise(t,r,basket=it))})};Muted(if(r.basket)"После сигнала вынь ситечко." else "Лист останется в воде: возможна горечь.")}
        if(r.method==Method.RESIN)Muted("Введи дозу строго по рекомендации производителя. Кофеин в концентрате без анализа неизвестен.")
        var g by rememberSaveable{mutableStateOf(r.grams.toString())}
        LaunchedEffect(r.grams){
            if(g.replace(',','.').toDoubleOrNull()!=r.grams && r.grams>0 && !r.manualDose)g=r.grams.toString()
        }
        val grams=g.replace(',','.').toDoubleOrNull()
        val invalid=grams==null || !grams.isFinite() || grams<=0 || grams>200
        Field("Масса, г",g,{g=it;it.replace(',','.').toDoubleOrNull()?.takeIf{v->v>0&&v<=200}?.let{v->update(Brew.refreshRecommendation(t,r.copy(grams=v,manualDose=true)))}})
        if(invalid)Text("Введи массу больше нуля, до 200 г",color=MaterialTheme.colorScheme.error)
        NumberField("Температура, °C",r.temp,50,100,errors){update(Brew.refreshRecommendation(t,r.copy(temp=it,manualHeat=true)))}
        if(r.method==Method.GONGFU){
            SectionHead("Адаптивное заваривание")
            Column(verticalArrangement=Arrangement.spacedBy(2.dp)){
                Row(Modifier.fillMaxWidth().clip(TeaSoft).clickable(role=Role.RadioButton){update(Brew.useRecommendation(t,r))}.padding(vertical=4.dp),verticalAlignment=Alignment.CenterVertically){
                    RadioButton(selected=r.autoPours,onClick={update(Brew.useRecommendation(t,r))})
                    Column{Text("Рекомендация сенсея",style=MaterialTheme.typography.titleMedium);Muted("Время подберётся под чай и количество проливов")}
                }
                Row(Modifier.fillMaxWidth().clip(TeaSoft).clickable(role=Role.RadioButton){update(r.copy(autoPours=false))}.padding(vertical=4.dp),verticalAlignment=Alignment.CenterVertically){
                    RadioButton(selected=!r.autoPours,onClick={update(r.copy(autoPours=false))})
                    Column{Text("Своё время",style=MaterialTheme.typography.titleMedium);Muted("Редактируй каждый пролив вручную")}
                }
            }
            Text("Количество проливов",style=MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                listOf(4,6,8).forEach{count->
                    FilterChip(selected=r.times.size==count,onClick={update(Brew.selectPourCount(t,r,count))},label={Text(count.toString())},modifier=Modifier.weight(1f).semantics{contentDescription="$count проливов"})
                }
            }
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Text("Своё количество",Modifier.weight(1f))
                OutlinedButton(onClick={update(Brew.selectPourCount(t,r,r.times.size-1))},enabled=r.times.size>1,modifier=Modifier.semantics{contentDescription="Уменьшить количество проливов"}){Text("−")}
                Text(r.times.size.toString(),style=MaterialTheme.typography.titleLarge)
                OutlinedButton(onClick={update(Brew.selectPourCount(t,r,r.times.size+1))},enabled=r.times.size<Brew.MAX_POURS,modifier=Modifier.semantics{contentDescription="Увеличить количество проливов"}){Text("+")}
            }
        }
        Text(if(r.method==Method.GONGFU)"Проливы · до ${r.water*r.times.size} мл без учёта потерь" else "Около ${r.water} мл напитка",style=MaterialTheme.typography.titleMedium)
        if(r.method==Method.GONGFU&&r.autoPours){
            Surface(shape=TeaSoft,color=MaterialTheme.colorScheme.surfaceVariant){Column(Modifier.padding(12.dp)){
                r.times.chunked(4).forEachIndexed{row,group->
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
                        group.forEachIndexed{i,v->Column(Modifier.weight(1f).padding(vertical=6.dp),horizontalAlignment=Alignment.CenterHorizontally){
                            Text("${row*4+i+1}",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${v} с",style=MaterialTheme.typography.titleMedium)
                        }}
                        repeat(4-group.size){Spacer(Modifier.weight(1f))}
                    }
                }
            }}
            Muted("Ориентировочная схема, а не гарантия всех проливов. Если вкус пропал, можно закончить раньше.")
        }else{
            r.times.forEachIndexed{i,v->NumberField(if(r.method==Method.GONGFU)"Пролив ${i+1}, сек" else "Настаивание, сек",v,1,3600,errors){n->update(r.copy(manualSeconds=r.manualSeconds+i,times=r.times.mapIndexed{j,a->if(j==i)n else a},autoPours=false))}}
            if(r.method==Method.GONGFU)TextButton(onClick={update(Brew.useRecommendation(t,r))},modifier=Modifier.fillMaxWidth()){Text("Восстановить рекомендованное время")}
        }
        Muted("Параметры — ориентир. Корректируй по вкусу и фактической партии.")
        PrimaryAction("Готово",{applyRecipe(r)},enabled=!invalid && errors.values.none{it})
        TextButton(onClick={
            update(Brew.calculate(t,r.method,r.water,r.str,r.grams,r.basket))
            reset++
        }){Text("Вернуть исходный рецепт")}
        }
    }
}
@Composable private fun RecipeMetric(number:String,label:String,modifier:Modifier=Modifier){
    Column(modifier,verticalArrangement=Arrangement.spacedBy(4.dp)){Text(number,style=MaterialTheme.typography.headlineLarge,maxLines=2);Text(label,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
}

@Composable internal fun PremiumTimer(s:ClockState,teas:List<Tea>,night:Boolean,focus:Boolean,keep:Boolean,onFocus:()->Unit,onKeep:(Boolean)->Unit,onNight:()->Unit,refresh:()->Unit,onMusic:()->Unit,onFinish:()->Unit,onExit:()->Unit){
    val c=LocalContext.current;val r=s.recipe
    if(r==null){Text("Церемония ещё не начата",style=MaterialTheme.typography.headlineMedium);PrimaryAction("Выбрать чай",onExit);return}
    val prefs=c.getSharedPreferences("settings",0); val view=LocalView.current;val t=teas[r.teaId]
    var now by remember{mutableLongStateOf(System.currentTimeMillis())}
    var controls by rememberSaveable{mutableStateOf(false)}
    var style by rememberSaveable{mutableStateOf(TimerStyle.from(prefs.getString("timerStyle",null)).name)}
    val timerStyle=TimerStyle.from(style)
    var taste by rememberSaveable{mutableStateOf(false)}
    var endConfirm by rememberSaveable{mutableStateOf(false)}
    var timerMusic by remember{mutableStateOf(prefs.getBoolean("timerMusic",false))}
    var completionTrack by remember{mutableIntStateOf(prefs.getInt("track",0).coerceIn(TrackLibrary.tracks.indices))}
    val motion=prefs.getBoolean("effects",true)&&!prefs.getBoolean("reducedMotion",false)&&ValueAnimator.areAnimatorsEnabled()&&!focus
    LaunchedEffect(s.deadline,s.finishedAt){
        (c as ComponentActivity).lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED){
            while(true){now=System.currentTimeMillis();delay(if(s.running||s.finished&&now-s.finishedAt<POUR_DURATION_MS)100 else 500)}
        }
    }
    LaunchedEffect(s.finishedAt){
        if(s.finishedAt>0&&prefs.getLong("lastHapticAt",0)!=s.finishedAt&&System.currentTimeMillis()-s.finishedAt in 0..800 && prefs.getBoolean("vibrate",true) && prefs.getString("signalMode","Мелодия")!="Тишина" && (c as ComponentActivity).lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)){
            prefs.edit().putLong("lastHapticAt",s.finishedAt).apply()
            view.performHapticFeedback(if(Build.VERSION.SDK_INT>=30)HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.CLOCK_TICK)
        }
    }
    val phase=s.phase(now);val left=s.left(now);val seconds=ceil(left/1000.0).toInt()
    val progress=(left/(r.times[s.index]*1000f).coerceAtLeast(1f)).coerceIn(0f,1f)
    val noExact=!TeaClock.exact(c);val noNotifications=!c.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
    if(!focus)Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
        IconButton(onClick=onExit){Icon(Icons.Filled.KeyboardArrowLeft,"Назад")}
        Row{IconButton(onClick=onMusic){Icon(Icons.Filled.PlayArrow,"Музыка")};IconButton(onClick={controls=true}){Icon(Icons.Filled.MoreVert,"Настройки церемонии")}}
    }
    Column(Modifier.fillMaxWidth().clickable(enabled=focus,onClickLabel="Вернуть управление"){onFocus()},horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(6.dp)){
        Text(t.name,style=MaterialTheme.typography.headlineLarge,textAlign=TextAlign.Center)
        Text(if(r.method==Method.GONGFU)"Пролив ${s.index+1} из ${r.times.size}" else r.method.title,color=MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.bodyLarge)
        if(s.finished) {
            TeapotScene(t,phase,s.finishedAt,now,motion,Modifier.fillMaxWidth().height(260.dp))
        } else {
            ZenTimerVisual(timerStyle,seconds,progress,phase,motion,now,t,Modifier.fillMaxWidth())
            TeapotScene(t,phase,s.finishedAt,now,motion,Modifier.fillMaxWidth().height(124.dp))
        }
        if(s.finished){
            Text("Чай готов.",style=MaterialTheme.typography.displayMedium,textAlign=TextAlign.Center)
            Muted(if(r.method==Method.RESIN)"Перемешай настой." else if(r.method==Method.THERMOS&&!r.basket)"Лист продолжает настаиваться." else "Слей настой и наслаждайся.")
        }else{
            Muted(when(phase){CeremonyPhase.PAUSED->"На паузе";CeremonyPhase.BREWING->"Заваривается";CeremonyPhase.PREPARING->"Подготовь чай";else->"Залей водой"})
        }
    }
    // Also available during the pouring animation and the minimalist night mode.
    if(s.finished&&!s.signalAcknowledged&&s.completionKey!=null){
        OutlinedButton(onClick={TeaClock.acknowledge(c,s.completionKey);refresh()},
            modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Text("Остановить")}
    }
    if(focus)return
    if(!s.prepared)Muted("${r.grams} г · ${r.water} мл · ${r.temp} °C",Modifier.fillMaxWidth())
    Spacer(Modifier.height(10.dp))
    val label=when{!s.prepared->"Готово";s.finished&&s.index==r.times.lastIndex->"Завершить";s.finished->"Следующий пролив";s.running->"Пауза";s.paused->"Продолжить";else->"Начать"}
    PrimaryAction(label,{
        if(prefs.getBoolean("vibrate",true))view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        when{!s.prepared->TeaClock.prepare(c);s.finished->{if(!TeaClock.next(c))onFinish()};s.running->TeaClock.pause(c);else->TeaClock.start(c)};refresh()
    },enabled=phase!=CeremonyPhase.POURING||!motion)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
        FilterChip(selected=timerMusic,onClick={timerMusic=true;TimerMusic.setEnabled(c,true)},label={Text("С музыкой")},modifier=Modifier.weight(1f))
        FilterChip(selected=!timerMusic,onClick={timerMusic=false;TimerMusic.setEnabled(c,false)},label={Text("Без музыки")},modifier=Modifier.weight(1f))
    }
    if(timerMusic){
        Picker("Музыка после таймера",completionTrack,TrackLibrary.tracks.indices.toList(),{TrackLibrary.tracks[it].title}){completionTrack=it;prefs.edit().putInt("track",it).apply()}
        Muted(if(!prefs.getBoolean("signal",true)||prefs.getString("signalMode","Мелодия") in listOf("Тишина","Только вибрация"))"Звук отключён в настройках." else "Мелодия начнётся только после окончания отсчёта.")
    }
    if(r.method==Method.GONGFU&&s.index>0){
        TextButton(onClick={TeaClock.previous(c);refresh()},enabled=!s.running&&(phase!=CeremonyPhase.POURING||!motion),modifier=Modifier.fillMaxWidth()){
            Icon(Icons.Filled.KeyboardArrowLeft,null);Text("Предыдущий пролив")
        }
    }
    if(s.finished&&r.method==Method.GONGFU&&s.index<r.times.lastIndex&&!s.rated)TextButton(onClick={taste=true},modifier=Modifier.fillMaxWidth()){Text("Оценить вкус")}
    else if(!s.finished&&s.running)Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically){
        TextButton(onClick={TeaClock.adjust(c,-5);refresh()}){Text("−5 с")}
        TextButton(onClick={TeaClock.adjust(c,5);refresh()}){Text("+5 с")}
    }
    if((noExact||noNotifications)&&!s.running&&!s.finished)TextButton(onClick={controls=true},modifier=Modifier.fillMaxWidth()){Text("Настроить фоновые сигналы",style=MaterialTheme.typography.bodySmall)}
    if(taste)TeaSheet("Какой получился чай?",{taste=false}){
        listOf("Слабый" to -1,"Идеально" to 0,"Горький" to 1).forEach{(n,v)->TeaLink(n){TeaClock.feedback(c,v);refresh();taste=false}}
        Muted("Оценка поможет скорректировать следующие проливы.")
    }
    if(controls)TeaSheet("Церемония",{controls=false}){
        SectionHead("Оформление таймера")
        TimerStyle.entries.forEach{item->
            Row(Modifier.fillMaxWidth().clip(TeaSoft).clickable(role=Role.RadioButton){style=item.name;prefs.edit().putString("timerStyle",style).apply()}.padding(vertical=4.dp),verticalAlignment=Alignment.CenterVertically){
                RadioButton(selected=timerStyle==item,onClick={style=item.name;prefs.edit().putString("timerStyle",style).apply()})
                Column{Text(item.title,style=MaterialTheme.typography.titleMedium);Muted(item.description)}
            }
        }
        TeaDivider()
        if(!s.finished){Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){OutlinedButton(onClick={TeaClock.adjust(c,-5);refresh()},Modifier.weight(1f)){Text("−5 с")};OutlinedButton(onClick={TeaClock.adjust(c,5);refresh()},Modifier.weight(1f)){Text("+5 с")}}
            TeaLink("Сбросить время"){TeaClock.reset(c);refresh();controls=false}
            if(!s.running&&s.prepared&&s.index<r.times.lastIndex)TeaLink("Пропустить пролив"){TeaClock.next(c);refresh();controls=false}}
        SectionHead("Проливы")
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){r.times.forEachIndexed{i,v->Surface(shape=TeaSoft,color=if(i==s.index)MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant){Column(Modifier.padding(13.dp),horizontalAlignment=Alignment.CenterHorizontally){Text("${i+1}");Text("${v}с",style=MaterialTheme.typography.bodySmall)}}}}
        if(s.finished&&r.method==Method.GONGFU&&s.index<r.times.lastIndex)TeaLink(if(s.rated)"Вкус учтён" else "Оценить вкус"){if(!s.rated){controls=false;taste=true}}
        TeaDivider()
        Row(verticalAlignment=Alignment.CenterVertically){Text("Чайная ночь",Modifier.weight(1f));Switch(night,{onNight();controls=false})}
        if(night){
            Row(verticalAlignment=Alignment.CenterVertically){Text("Только чай",Modifier.weight(1f));Switch(focus,{controls=false;onFocus()})}
            Row(verticalAlignment=Alignment.CenterVertically){Text("Не выключать экран",Modifier.weight(1f));Switch(keep,onKeep)}
            val playing by MusicControl.state.collectAsState();var musicTheme by remember{mutableStateOf(prefs.getString("nightMusic","Ночная беседка")!!)}
            Picker("Музыкальная тема",musicTheme,TrackLibrary.themes.keys.toList(),{it}){musicTheme=it;prefs.edit().putString("nightMusic",it).apply()}
            PrimaryAction(if(playing.playing)"Пауза музыки" else "Включить музыку",{if(playing.playing)MusicControl.send(c,"pause")else TrackLibrary.playTheme(c,musicTheme)})
        }
        if(noExact){Muted("Без разрешения точные сигналы в фоне могут запаздывать.");TeaLink("Точные будильники"){if(Build.VERSION.SDK_INT>=31)runCatching{c.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:${c.packageName}")))}}}
        if(noNotifications){Muted("Уведомления отключены.");TeaLink("Системные уведомления"){c.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,c.packageName))}}
        TeaDivider();TextButton(onClick={controls=false;endConfirm=true},modifier=Modifier.fillMaxWidth()){Text("Завершить чаепитие",color=MaterialTheme.colorScheme.error)}
    }
    if(endConfirm)AlertDialog(onDismissRequest={endConfirm=false},title={Text("Завершить церемонию?")},text={Text("Можно сохранить впечатления и рецепт в дневнике.")},confirmButton={TextButton(onClick={endConfirm=false;onFinish()}){Text("Завершить")}},dismissButton={TextButton(onClick={endConfirm=false}){Text("Продолжить")}})
}

/** In-house cover art. Layered mountain silhouettes and a still moon, not an external artwork. */
@Composable internal fun MusicCover(title:String,modifier:Modifier=Modifier){
    val hash=title.hashCode()
    Canvas(modifier.clip(TeaRound).semantics{contentDescription="Обложка музыкальной комнаты"}){
        val w=size.width;val h=size.height
        val day=(hash and 1)==0
        val base=if(day)Color(0xFFC2B29B)else Color(0xFF45435D)
        val sky=if(day)Color(0xFFF0DFC1)else Color(0xFF8A819D)
        drawRect(Brush.verticalGradient(listOf(sky,base,Color(0xFF35324C))))
        val mx=w*.72f;val my=h*.27f
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFFE6B9).copy(alpha=.36f),Color.Transparent),Offset(mx,my),h*.29f),h*.29f,Offset(mx,my))
        drawCircle(Color(0xFFECD6AB),h*.11f,Offset(mx,my))
        for(i in 0..3){
            val y=h*(.50f+i*.12f)
            val color=listOf(Color(0xFF889A89),Color(0xFF71877A),Color(0xFF4F6A5D),Color(0xFF2C493E))[i]
            val path=Path().apply{moveTo(0f,h);lineTo(0f,y);for(k in 0..6){val x=w*k/6;val peak=y-h*(.07f+.11f*abs(sin((k+i*1.7f)*1.12f)));quadraticTo(x+w/12,peak-h*.06f,x+w/6,y+h*.04f)};lineTo(w,h);close()}
            drawPath(path,Brush.verticalGradient(listOf(color,color.copy(alpha=.65f)),y-h*.31f,h))
        }
        // Thin mist bands and sparse foreground bamboo.
        for(i in 0..2)drawOval(Brush.horizontalGradient(listOf(Color.Transparent,Color(0xFFE8E3CD).copy(alpha=.11f),Color.Transparent)),Offset(0f,h*(.59f+i*.09f)),Size(w,h*.065f))
        val x=w*.14f;drawLine(Color(0xFF253E32),Offset(x,h),Offset(x-h*.04f,h*.12f),h*.016f,cap=StrokeCap.Round)
        for(i in 0..5){val yy=h*(.22f+i*.115f);val s=if(i%2==0)1 else -1;val xx=x-h*.03f;val path=Path().apply{moveTo(xx,yy);quadraticTo(xx+s*h*.13f,yy-h*.08f,xx+s*h*.19f,yy-h*.03f);quadraticTo(xx+s*h*.12f,yy+h*.035f,xx,yy)};drawPath(path,Color(0xFF304F3B))}
    }
}

