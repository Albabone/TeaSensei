package com.teasensei.app
import android.Manifest
import android.animation.ValueAnimator
import android.view.HapticFeedbackConstants
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.ui.platform.LocalView
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.time.LocalDate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil

private val Gold=Color(0xFFD2AC6C)
private val Green=Color(0xFF88AE8B)
private val Dark=Color(0xFF121A16)
private val SurfaceGreen=Color(0xFF1D2922)
private val Cream=Color(0xFFF2F1E9)
private val shape=RoundedCornerShape(22.dp)
class MainActivity:ComponentActivity(){
    private val vm:TeaModel by viewModels()
    private var openTimer by mutableStateOf(false)
    override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);openTimer=intent.getBooleanExtra("timer",false);setContent{TeaApp(vm,openTimer){openTimer=false}}}
    override fun onNewIntent(intent:Intent){super.onNewIntent(intent);openTimer=intent.getBooleanExtra("timer",false)}
}
@Composable private fun TeaApp(vm:TeaModel,openTimer:Boolean,consumed:()->Unit){
    val c=LocalContext.current;val activity=c as ComponentActivity
    val p=vm.prefs
    val entries by vm.entries.collectAsState()
    var page by rememberSaveable{mutableStateOf(if(TeaClock.read(c).recipe!=null)"Таймер" else "Главная")}
    var selected by rememberSaveable{mutableIntStateOf(8)}
    var recipeText by rememberSaveable{mutableStateOf(Brew.calculate(vm.teas[8],Method.GONGFU,120).json().toString())}
    var recipe by remember(recipeText){mutableStateOf(Recipe.read(recipeText))}
    fun update(r:Recipe){recipe=r;recipeText=r.json().toString();selected=r.teaId}
    fun choose(t:Tea){val m=if(t.category=="Концентрат")Method.RESIN else Method.GONGFU;update(Brew.calculate(t,m,m.defaultWater));page="Заваривание"}
    var theme by remember{mutableStateOf(p.getString("theme","Тёмная")!!)}
    var font by remember{mutableStateOf(p.getString("font","Обычный")!!)}
    var night by rememberSaveable{mutableStateOf(p.getBoolean("activeNight",false))}
    var focus by rememberSaveable{mutableStateOf(p.getBoolean("activeFocus",false))}
    var keep by remember{mutableStateOf(p.getBoolean("nightKeep",false))}
    var clock by remember{mutableStateOf(TeaClock.read(c))}
    fun refresh(){clock=TeaClock.read(c)}
    LaunchedEffect(Unit){activity.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED){TeaClock.restore(c);while(true){TeaClock.finishIfDue(c);refresh();delay(if(clock.running)200 else 700)}}}
    LaunchedEffect(openTimer){if(openTimer){page="Таймер";consumed()}}
    LaunchedEffect(night,focus){p.edit().putBoolean("activeNight",night).putBoolean("activeFocus",focus).apply()}
    DisposableEffect(night,keep,page){
        if(night&&keep&&page=="Таймер")activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val controller=WindowCompat.getInsetsController(activity.window,activity.window.decorView)
        val immersive=night&&page=="Таймер"&&p.getBoolean("fullNight",true)
        if(immersive){controller.systemBarsBehavior=WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE;controller.hide(WindowInsetsCompat.Type.systemBars())}
        val oldBrightness=activity.window.attributes.screenBrightness
        if(night&&page=="Таймер"&&p.getBoolean("dimNight",false)){activity.window.attributes=activity.window.attributes.apply{screenBrightness=.18f}}
        onDispose{activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);if(immersive)controller.show(WindowInsetsCompat.Type.systemBars());activity.window.attributes=activity.window.attributes.apply{screenBrightness=oldBrightness}}
    }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){}
    fun begin(n:Boolean){TeaClock.begin(c,recipe);p.edit().putString("last",recipe.json().toString()).apply();refresh();night=n;focus=false;page="Таймер";if(Build.VERSION.SDK_INT>=33&&c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)permission.launch(Manifest.permission.POST_NOTIFICATIONS)}
    val light=(theme=="Светлая"||theme=="Системная"&&!isSystemInDarkTheme())&&!night
    val scheme=if(light) lightColorScheme(primary=Color(0xFF355C3F),secondary=Color(0xFF785724),background=Color(0xFFF6F4EA),surface=Color(0xFFE7EDE3),onSurface=Color(0xFF18231A),onBackground=Color(0xFF18231A))
        else darkColorScheme(primary=Green,secondary=Gold,background=if(theme=="AMOLED"||night)Color.Black else Dark,surface=if(night)Color(0xFF121A16) else SurfaceGreen,onSurface=Cream,onBackground=Cream)
    val d=LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(d.density,d.fontScale*(when(font){"Крупный"->1.15f;"Мелкий"->.9f;else->1f}))){
    MaterialTheme(colorScheme=scheme){
      BackHandler(page!="Главная"){if(focus)focus=false else {page=if(page=="Таймер")"Заваривание" else "Главная";night=false}}
      Scaffold(containerColor=scheme.background,bottomBar={
        if(page!="Таймер")NavigationBar(containerColor=scheme.surface){
          listOf("Главная" to Icons.Filled.Home,"Каталог" to Icons.Filled.List,"Заваривание" to Icons.Filled.PlayArrow,"Коллекция" to Icons.Filled.Favorite,"Профиль" to Icons.Filled.Person).forEach{(n,i)->
              NavigationBarItem(selected=page==n,onClick={page=n;night=false},icon={Icon(i,contentDescription=null)},label={Text(n,fontSize=10.sp,maxLines=1)})
          }
        }
      }){inner->
        Column(Modifier.fillMaxSize().padding(inner).verticalScroll(remember(page){ScrollState(0)}).padding(horizontal=20.dp,vertical=16.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
           if(!(page=="Таймер"&&night&&focus)) Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text(if(page=="Главная")"TeaSensei" else page,style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Bold);if(page=="Главная")Text("Привет, любитель чая · 茶",color=scheme.secondary)};if(page!="Главная")TextButton(onClick={page="Главная";night=false}){Text("Домой") }else TextButton(onClick={page="Настройки"}){Text("⚙")}}
           when(page){
             "Главная"->{
                val day=vm.teas.filter{it.category!="Концентрат"}[Math.floorMod(LocalDate.now().toEpochDay().toInt(),vm.teas.size-1)]
                TeaHero(day,"Чай дня"){choose(day)}
                val recommendation=recommend(vm.teas,p.getString("taste","древесный")!!,p.getString("body","Любой")!!,p.getString("roast","Любая")!!,entries,p.getString("liked","")!!,p.getString("bitterness","Любая")!!,p.getString("method","Проливы")!!).first()
                Panel{Text("Для тебя",color=scheme.secondary);Text(recommendation.name,style=MaterialTheme.typography.titleLarge);Text(recommendation.taste);Button(onClick={choose(recommendation)}){Text("Заварить")}}
                Button(onClick={runCatching{p.getString("last",null)?.let{update(Recipe.read(it))}};page="Заваривание"},modifier=Modifier.fillMaxWidth()){Text("Начать чаепитие · последний рецепт")}
                if(clock.recipe!=null)OutlinedButton(onClick={page="Таймер"},modifier=Modifier.fillMaxWidth()){Text("Вернуться к церемонии")}
                Panel{Text("Чайная ночь",style=MaterialTheme.typography.headlineSmall,color=scheme.secondary);Text("Тихий свет, музыка и неспешные проливы.");Button(onClick={page="Заваривание";night=true}){Text("Настроить церемонию")}}
                Panel{Text("В коллекции: "+entries.count{it.kind=="collection"}+" чаёв");Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){OutlinedButton(onClick={page="Коллекция"}){Text("Мои чаи")};OutlinedButton(onClick={val t=TrackLibrary.tracks[p.getInt("track",0).coerceIn(TrackLibrary.tracks.indices)];MusicControl.send(c,"play",t.title,"android.resource://${c.packageName}/${t.raw}");page="Музыка"}){Text("Музыка")}}}
                listOf("Каталог" to "52 разновидности","Подбор" to "Личные рекомендации","Коллекция" to "Твои запасы","Музыка" to "Чайная комната","Дневник" to "История чаепитий","Посуда" to "Любимые объёмы").chunked(2).forEach{ pair->Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){pair.forEach{(title,subtitle)->Card(Modifier.weight(1f).clickable{page=title},shape=shape){Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){Text(title,fontWeight=FontWeight.SemiBold);Text(subtitle,style=MaterialTheme.typography.bodySmall)}}}}}
             }
             "Каталог"->Catalog(vm.teas,entries,onChoose=::choose,onDetail={selected=it.id;page="О чае"},onFav={t->val e=entries.firstOrNull{it.kind=="favorite"&&it.title==t.name};if(e==null)vm.save("favorite",t.name,JSONObject().put("tea",t.id))else vm.delete(e)})
             "О чае"->{val t=vm.teas[selected];TeaHero(t,t.category){choose(t)};Panel{Text("${t.chinese} · ${t.pinyin}");Text(t.region);Text("Возможные вкусы: ${t.taste}");Text("Терпкость ${t.astringency}/5 · Плотность ${t.body}/5");Text("Обжарка: ${t.roast}");Text(t.fact);Text(t.caffeine);Text(t.storage);if(t.category!="Концентрат"){Text("Стартовая точка: ${t.temp} °C, ${t.grams} г / 100 мл");Text("Проливы: "+t.pours.joinToString(" · "){"${it} с"});Text("Это ориентиры, не гарантия числа проливов.")}}}
             "Заваривание"->BrewScreen(vm.teas,recipe,entries,night,::update,{page="Каталог"},{begin(it)},{vm.save("recipe",vm.teas[recipe.teaId].name,recipe.json());android.widget.Toast.makeText(c,"Рецепт сохранён",android.widget.Toast.LENGTH_SHORT).show()})
             "Таймер"-> TimerScreen(clock,vm.teas,night,focus,keep,onFocus={focus=!focus},onKeep={keep=it;p.edit().putBoolean("nightKeep",it).apply()},onNight={night=!night;focus=false},refresh=::refresh,onMusic={page="Музыка"},onFinish={TeaClock.end(c);MusicControl.send(c,"stop");refresh();page="Завершение"})
             "Завершение"->{
                val r=clock.recipe
                if(r==null)Text("Нет активного чаепития.") else FinishScreen(vm,entries,clock,r){TeaClock.stop(c);MusicControl.send(c,"stop");refresh();night=false;page="Дневник"}
             }
             "Подбор"->PreferencesScreen(vm,entries,::choose)
             "Музыка"->MusicScreen(vm,entries)
             "Коллекция","Посуда","Дневник","Рецепты"->RecordsScreen(page,vm,entries,onRecipe={update(it);page="Заваривание"})
             "Настройки"->SettingsScreen(vm,theme,font,{theme=it;p.edit().putString("theme",it).apply()},{font=it;p.edit().putString("font",it).apply()})
             "Профиль"->{listOf("Подбор","Музыка","Дневник","Рецепты","Посуда","Настройки").forEach{n->Panel{TextButton(onClick={page=n},modifier=Modifier.fillMaxWidth()){Text(n)}}}}
           }
           Spacer(Modifier.height(20.dp))
        }
      }
    }}
}
@Composable private fun Panel(content:@Composable ColumnScope.()->Unit){Card(shape=shape,colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surface),modifier=Modifier.fillMaxWidth()){Column(Modifier.padding(18.dp),verticalArrangement=Arrangement.spacedBy(10.dp),content=content)}}
@Composable private fun TeaArt(category:String,modifier:Modifier=Modifier){
    val color=when(category){"Пуэр","Тёмный"->Color(0xFFB88C59);"Улун"->Gold;"Красный"->Color(0xFFC17A5F);"Белый"->Color(0xFFD5D4B5);"Жёлтый"->Color(0xFFE6C77A);else->Green}
    Canvas(modifier){val w=size.width;val h=size.height;drawCircle(color.copy(alpha=.12f),minOf(w,h)*.47f,Offset(w*.5f,h*.5f));for(i in 0..5){val path=Path();val x=w*(.28f+i*.085f);val y=h*(.68f-(i%3)*.10f);path.moveTo(x,y);path.quadraticBezierTo(x-w*.13f,y-h*.28f,x+w*.13f,y-h*.32f);path.quadraticBezierTo(x+w*.24f,y-h*.06f,x,y);drawPath(path,color.copy(alpha=.65f));drawLine(color.copy(alpha=.85f),Offset(x,y),Offset(x+w*.13f,y-h*.32f),strokeWidth=1.5.dp.toPx())}}
}
@Composable private fun TeaHero(t:Tea,label:String,onClick:()->Unit){Panel{Row(verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(8.dp)){Text(label,color=MaterialTheme.colorScheme.secondary);Text(t.name,style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold);Text(t.chinese);Text(t.taste)};TeaArt(t.category,Modifier.size(112.dp))};Button(onClick=onClick,modifier=Modifier.fillMaxWidth()){Text("Заварить чай")}}}
@Composable private fun <T> Picker(label:String,value:T,items:List<T>,name:(T)->String,onSelect:(T)->Unit){
    var expanded by remember{mutableStateOf(false)}
    Column{Text(label,style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.secondary);Box{OutlinedButton(onClick={expanded=true},modifier=Modifier.fillMaxWidth()){Text(name(value),modifier=Modifier.weight(1f));Text("⌄")};DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}){items.forEach{v->DropdownMenuItem(text={Text(name(v))},onClick={expanded=false;onSelect(v)})}}}}
}
@Composable private fun Field(label:String,value:String,onChange:(String)->Unit,modifier:Modifier=Modifier){OutlinedTextField(value,onChange,label={Text(label)},modifier=modifier.fillMaxWidth(),singleLine=true)}
@Composable private fun NumberField(label:String,value:Int,min:Int,max:Int,onValue:(Int)->Unit){
    var text by remember(value){mutableStateOf(value.toString())}
    OutlinedTextField(text,{s->text=s;if(s.toIntOrNull() in min..max)s.toIntOrNull()?.let(onValue)},label={Text("$label ($min–$max)")},singleLine=true,modifier=Modifier.fillMaxWidth(),keyboardOptions=androidx.compose.foundation.text.KeyboardOptions(keyboardType=androidx.compose.ui.text.input.KeyboardType.Number))
}
@Composable private fun Catalog(teas:List<Tea>,entries:List<Entry>,onChoose:(Tea)->Unit,onDetail:(Tea)->Unit,onFav:(Tea)->Unit){
    var q by rememberSaveable{mutableStateOf("")};var cat by rememberSaveable{mutableStateOf("Все")};var only by rememberSaveable{mutableStateOf(false)}
    Field("Поиск по названию, вкусу, региону",q,{q=it})
    Picker("Категория",cat,listOf("Все")+teas.map{it.category}.distinct(),{it},{cat=it})
    Row(verticalAlignment=Alignment.CenterVertically){Checkbox(only,{only=it});Text("Только избранные")}
    val filtered=teas.filter{(cat=="Все"||it.category==cat)&&listOf(it.name,it.chinese,it.region,it.taste,it.pinyin).any{v->v.contains(q,true)}&&(!only||entries.any{e->e.kind=="favorite"&&e.title==it.name})}
    Text("${filtered.size} чаёв",style=MaterialTheme.typography.labelMedium)
    filtered.forEach{t->Panel{Row(verticalAlignment=Alignment.CenterVertically){TeaArt(t.category,Modifier.size(66.dp));Column(Modifier.weight(1f)){Text(t.name,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold);Text("${t.category} · ${t.region}",style=MaterialTheme.typography.bodySmall);Text(t.taste,style=MaterialTheme.typography.bodySmall)};TextButton(onClick={onFav(t)}){Text(if(entries.any{it.kind=="favorite"&&it.title==t.name})"♥" else "♡",fontSize=24.sp)}};Row{TextButton(onClick={onDetail(t)},modifier=Modifier.weight(1f)){Text("Подробнее")};Button(onClick={onChoose(t)},modifier=Modifier.weight(1f)){Text("Заварить")}}}}
}
@Composable private fun BrewScreen(teas:List<Tea>,r:Recipe,entries:List<Entry>,night:Boolean,update:(Recipe)->Unit,catalog:()->Unit,start:(Boolean)->Unit,save:()->Unit){
    val t=teas[r.teaId]; val c=LocalContext.current
    Panel{Row(verticalAlignment=Alignment.CenterVertically){TeaArt(t.category,Modifier.size(68.dp));Column(Modifier.weight(1f)){Text(t.name,style=MaterialTheme.typography.titleLarge);Text(t.chinese)};TextButton(onClick=catalog){Text("Сменить")}}
    val modes=if(t.category=="Концентрат")listOf(Method.RESIN)else listOf(Method.GONGFU,Method.POT,Method.THERMOS)
    Picker("Способ",r.method,modes,{it.title}){update(Brew.calculate(t,it,it.defaultWater,r.str))}
    val vessels=entries.filter{it.kind=="vessel"}
    if(vessels.isNotEmpty()){var vessel by remember{mutableStateOf("Не выбрана")};Picker("Моя посуда",vessel,listOf("Не выбрана")+vessels.map{it.title},{it}){v->vessel=v;vessels.firstOrNull{it.title==v}?.data()?.let{j->val mode=runCatching{Method.valueOf(j.optString("mode"))}.getOrDefault(r.method);if(mode in modes)update(Brew.calculate(t,mode,j.optInt("used",r.water),r.str,r.grams,r.basket))}}}
    NumberField("Вода, мл",r.water,r.method.min,r.method.max){update(Brew.calculate(t,r.method,it,r.str,r.grams,r.basket))}
    Slider(value=r.water.toFloat(),onValueChange={update(Brew.calculate(t,r.method,(it/10).toInt()*10,r.str,r.grams,r.basket))},valueRange=r.method.min.toFloat()..r.method.max.toFloat(),modifier=Modifier.semantics{contentDescription="Объём воды"})
    if(r.method!=Method.RESIN)Picker("Крепость",r.str,Strength.entries,{it.title}){update(Brew.calculate(t,r.method,r.water,it,r.grams,r.basket))}
    if(r.method==Method.THERMOS){Row(verticalAlignment=Alignment.CenterVertically){Switch(r.basket,{update(Brew.calculate(t,r.method,r.water,r.str,r.grams,it))});Text("Можно вынуть листья",Modifier.padding(start=10.dp))};Text(if(r.basket)"После сигнала выньте ситечко." else "Лист останется в воде: возможна горечь. Начальная концентрация снижена.")}
    }
    Panel{Text("Твой рецепт",style=MaterialTheme.typography.titleLarge);Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){Column(Modifier.weight(1f)){Text("${r.grams} г",style=MaterialTheme.typography.headlineMedium,color=MaterialTheme.colorScheme.secondary);Text("Чай")};Column(Modifier.weight(1f)){Text("${r.temp}°C",style=MaterialTheme.typography.headlineMedium,color=MaterialTheme.colorScheme.secondary);Text("Вода")}}
        if(r.method==Method.RESIN)Text("Введи дозу строго по рекомендации производителя. Кофеин в концентрате непредсказуем без анализа.")
        var g by remember(r.grams){mutableStateOf(r.grams.toString())};Field("Масса, г (ручная)",g,{g=it;it.replace(',','.').toDoubleOrNull()?.takeIf{v->v.isFinite()&&v in 0.0..200.0}?.let{v->update(r.copy(grams=v))}})
        NumberField("Температура, °C",r.temp,50,100){update(r.copy(temp=it))}
        Text(if(r.method==Method.GONGFU)"Ориентировочно ${r.times.size} проливов · до ${r.water*r.times.size} мл (без учёта потерь)" else "Около ${r.water} мл напитка")
        r.times.forEachIndexed{i,v->NumberField(if(r.method==Method.GONGFU)"Пролив ${i+1}, сек" else "Настаивание, сек",v,1,3600){n->update(r.copy(times=r.times.mapIndexed{j,a->if(j==i)n else a}))}}
        Text("Начальные параметры — ориентир. Корректируй по вкусу и фактической партии.",style=MaterialTheme.typography.bodySmall)
    }
    Button(onClick={start(night)},enabled=r.grams>0,modifier=Modifier.fillMaxWidth()){Text("Начать чаепитие")}
    OutlinedButton(onClick={start(true)},enabled=r.grams>0,modifier=Modifier.fillMaxWidth()){Text("Чайная ночь")}
    OutlinedButton(onClick=save,enabled=r.grams>0,modifier=Modifier.fillMaxWidth()){Text("Сохранить рецепт")}
}
@Composable private fun TimerScreen(s:ClockState,teas:List<Tea>,night:Boolean,focus:Boolean,keep:Boolean,onFocus:()->Unit,onKeep:(Boolean)->Unit,onNight:()->Unit,refresh:()->Unit,onMusic:()->Unit,onFinish:()->Unit){
    val c=LocalContext.current;val r=s.recipe
    if(r==null){Text("Выбери чай и начни церемонию.");return}
    val prefs=c.getSharedPreferences("settings",0); val view=LocalView.current
    val t=teas[r.teaId];var now by remember{mutableLongStateOf(System.currentTimeMillis())}
    val motion=prefs.getBoolean("effects",true)&&!prefs.getBoolean("reducedMotion",false)&&ValueAnimator.areAnimatorsEnabled()&&!focus
    LaunchedEffect(s.deadline,s.finishedAt,motion){
      (c as ComponentActivity).lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED){
        while(true){now=System.currentTimeMillis();delay(if(motion && s.phase(now) in listOf(CeremonyPhase.POURING,CeremonyPhase.BREWING)) 33 else 200)}
      }
    }
    val left=s.left(now); val seconds=ceil(left/1000.0).toInt()
    val progress=(left/(r.times[s.index]*1000f).coerceAtLeast(1f)).coerceIn(0f,1f)
    val color=MaterialTheme.colorScheme.secondary;val surface=MaterialTheme.colorScheme.surface
    val phase=s.phase(now)
    if(night&&!focus){Row(verticalAlignment=Alignment.CenterVertically){Text("Только чай",Modifier.weight(1f));Switch(focus,{onFocus()})};Row(verticalAlignment=Alignment.CenterVertically){Text("Не выключать экран",Modifier.weight(1f));Switch(keep,onKeep)}}
    Column(Modifier.fillMaxWidth().clickable(enabled=night&&focus,onClickLabel="Вернуть управление"){onFocus()},horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(6.dp)){
       Text(t.name,style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold,textAlign=TextAlign.Center)
       Text(if(r.method==Method.GONGFU)"Пролив ${s.index+1} из ${r.times.size}" else r.method.title,color=color)
       // Use a single state machine to drive both timer and scene.
       TeapotScene(t,phase,s.finishedAt,now,motion,Modifier.fillMaxWidth().height(170.dp))
       Box(Modifier.size(208.dp).semantics{contentDescription="Осталось $seconds секунд"},contentAlignment=Alignment.Center){
         Canvas(Modifier.fillMaxSize()){val width=6.dp.toPx();val radius=size.minDimension/2-width;drawCircle(surface,radius=radius,style=Stroke(width));drawArc(color,-90f,360f*progress,false,topLeft=Offset((size.width-2*radius)/2,(size.height-2*radius)/2),size=androidx.compose.ui.geometry.Size(radius*2,radius*2),style=Stroke(width,cap=StrokeCap.Round))}
         Column(horizontalAlignment=Alignment.CenterHorizontally){Text(String.format(Locale.ROOT,"%02d:%02d",seconds/60,seconds%60),fontSize=46.sp,fontWeight=FontWeight.Light);Text(when(phase){CeremonyPhase.COMPLETED,CeremonyPhase.POURING->"Чай готов!";CeremonyPhase.BREWING->"Заваривается";CeremonyPhase.PAUSED->"На паузе";CeremonyPhase.PREPARING->"Подготовка";else->"Залей воду"},color=color)}
       }
       if(!focus)Text("Выполнено: ${s.completed} · Впереди: ${(r.times.lastIndex-s.index).coerceAtLeast(0)}")
    }
    if(focus){return}
    if(!s.prepared){Panel{Text("Подготовка",style=MaterialTheme.typography.titleLarge);Text("Возьми ${r.grams} г ${t.name}, ${r.water} мл воды при ${r.temp} °C.");Button(onClick={TeaClock.prepare(c);refresh()},modifier=Modifier.fillMaxWidth()){Text("Готово")}}}
    else if(s.finished){Text(if(r.method==Method.RESIN)"Чай готов! Перемешай настой." else if(r.method==Method.THERMOS&&!r.basket)"Чай готов. Лист продолжает настаиваться." else "Чай готов! Пора сливать настой.",color=color,style=MaterialTheme.typography.titleMedium)}
    else if(!s.running&&!s.paused)Text("Залей чай водой, затем нажми «Старт». Следующий пролив не запустится сам.")
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
       OutlinedButton(onClick={TeaClock.adjust(c,-5);refresh()},Modifier.weight(1f),enabled=!s.finished){Text("−5 с")}
       Button(onClick={view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);if(s.running)TeaClock.pause(c) else TeaClock.start(c);refresh()},Modifier.weight(1.6f),enabled=s.prepared&&!s.finished){Text(if(s.running)"Пауза" else if(s.paused)"Продолжить" else "Старт")}
       OutlinedButton(onClick={TeaClock.adjust(c,5);refresh()},Modifier.weight(1f),enabled=!s.finished){Text("+5 с")}
    }
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){OutlinedButton(onClick={TeaClock.reset(c);refresh()},Modifier.weight(1f),enabled=!s.finished){Text("Сброс")};Button(onClick={if(!TeaClock.next(c))onFinish();refresh()},Modifier.weight(1.5f),enabled=s.finished){Text(if(s.index==r.times.lastIndex)"Завершить" else "Следующий")}}
    if(!s.running&&!s.finished&&s.prepared&&r.method==Method.GONGFU&&s.index<r.times.lastIndex)TextButton(onClick={TeaClock.next(c);refresh()},modifier=Modifier.fillMaxWidth()){Text("Пропустить пролив")}
    if(s.finished && r.method==Method.GONGFU && s.index<r.times.lastIndex){Panel{Text(if(s.rated)"Поправка применена" else "Как вкус?");Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){listOf("Слабый" to -1,"Идеально" to 0,"Горький" to 1).forEach{(n,v)->OutlinedButton(onClick={TeaClock.feedback(c,v);refresh()},Modifier.weight(1f),enabled=!s.rated){Text(n,fontSize=11.sp)}}};Text("Оценка корректирует следующие проливы.")}}
    Panel{Text("Шкала заваривания",color=color);Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){r.times.forEachIndexed{i,v->Surface(shape=RoundedCornerShape(12.dp),color=if(i==s.index)MaterialTheme.colorScheme.primaryContainer else surface,modifier=Modifier.width(58.dp)){Column(Modifier.padding(8.dp),horizontalAlignment=Alignment.CenterHorizontally){Text("${i+1}");Text("${v}с")}}}}}
    if(!TeaClock.exact(c)){Text("Точное срабатывание в фоне не разрешено. Системное уведомление может запаздывать.");OutlinedButton(onClick={if(Build.VERSION.SDK_INT>=31)runCatching{c.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:${c.packageName}")))}}){Text("Разрешить точные будильники")}}
    if(!c.getSystemService(NotificationManager::class.java).areNotificationsEnabled())Text("Уведомления отключены. Разреши их в настройках телефона для звукового сигнала в фоне.")
    if(night){val playing by MusicControl.state.collectAsState();var musicTheme by remember{mutableStateOf(prefs.getString("nightMusic","Ночная беседка")!!)};Panel{Picker("Музыкальная тема",musicTheme,TrackLibrary.themes.keys.toList(),{it}){musicTheme=it;prefs.edit().putString("nightMusic",it).apply()};Button(onClick={if(playing.playing)MusicControl.send(c,"pause")else TrackLibrary.playTheme(c,musicTheme)},modifier=Modifier.fillMaxWidth()){Text(if(playing.playing)"Пауза музыки" else "Включить музыку")}}}
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){OutlinedButton(onClick=onNight,Modifier.weight(1f)){Text(if(night)"Обычный режим" else "Чайная ночь")};OutlinedButton(onClick=onMusic,Modifier.weight(1f)){Text("Музыка")}}
    TextButton(onClick=onFinish,modifier=Modifier.fillMaxWidth()){Text("Завершить церемонию")}
}
@Composable private fun FinishScreen(vm:TeaModel,entries:List<Entry>,s:ClockState,r:Recipe,done:()->Unit){
    val c=LocalContext.current;var score by rememberSaveable{mutableIntStateOf(8)};var note by rememberSaveable{mutableStateOf("")};var stock by rememberSaveable{mutableStateOf("Не вычитать")};var favorite by rememberSaveable{mutableStateOf(false)}
    val tea=vm.teas[r.teaId]
    Panel{Text(tea.name,style=MaterialTheme.typography.headlineSmall);Text("Проливов: ${s.completed}");Text("Длительность: ${((System.currentTimeMillis()-s.started)/60000).coerceAtLeast(0)} мин");Text("Оценка вкуса: $score/10");Slider(score.toFloat(),{score=it.toInt()},valueRange=1f..10f,steps=8);OutlinedTextField(note,{note=it},label={Text("Вкусовые впечатления и заметки")},modifier=Modifier.fillMaxWidth());Row(verticalAlignment=Alignment.CenterVertically){Checkbox(favorite,{favorite=it});Text("Сохранить любимый рецепт")}}
    val stocks=entries.filter{it.kind=="collection"&&it.title==tea.name&&it.data().optDouble("remaining",0.0)>=r.grams}
    Picker("Списать чай из коллекции?",stock,listOf("Не вычитать")+stocks.map{it.id},{id->if(id=="Не вычитать")id else stocks.firstOrNull{it.id==id}?.let{"${it.data().optString("maker")} · ${it.data().optDouble("remaining")} г"}?:id},{stock=it})
    Button(onClick={vm.save("journal",tea.name,r.json().put("rating",score).put("note",note).put("completed",s.completed).put("duration",System.currentTimeMillis()-s.started));if(favorite)vm.save("recipe",tea.name,r.json());stocks.firstOrNull{it.id==stock}?.let{e->val j=e.data();j.put("remaining",(j.optDouble("remaining")-r.grams).coerceAtLeast(0.0));vm.save("collection",e.title,j,e.id)};done()},modifier=Modifier.fillMaxWidth()){Text("Сохранить в дневник")}
    TextButton(onClick=done,modifier=Modifier.fillMaxWidth()){Text("Закончить без записи")}
}
private fun recommend(teas:List<Tea>,taste:String,body:String,roast:String,entries:List<Entry>,liked:String="",bitterness:String="Любая",method:String="Проливы"):List<Tea> =teas.filter{it.category!="Концентрат"}.sortedByDescending{t->
    val tasteStem=taste.take(4)
    val favorite=teas.firstOrNull{liked.isNotBlank()&&it.name.contains(liked,true)}
    (if(t.taste.contains(tasteStem,true))5 else 0)+(if(body=="Насыщенный"&&t.body>=4||body=="Лёгкий"&&t.body<=2)3 else 0)+(if(roast=="Обжаренный"&&t.roast!="нет"||roast=="Свежий"&&t.roast=="нет")2 else 0)+(if(favorite!=null&&favorite.category==t.category)3 else 0)+(if(favorite!=null&&favorite.id==t.id)2 else 0)+(if(bitterness=="Не люблю") (3-t.astringency)*2 else 0)+(if(method=="Термос"&&t.astringency<=2)2 else 0)+entries.filter{it.kind=="journal"&&it.title==t.name}.take(4).sumOf{it.data().optInt("rating",5)-5}
}
@Composable private fun PreferencesScreen(vm:TeaModel,entries:List<Entry>,choose:(Tea)->Unit){
    val p=vm.prefs;var taste by remember{mutableStateOf(p.getString("taste","древесный")!!)};var body by remember{mutableStateOf(p.getString("body","Любой")!!)};var roast by remember{mutableStateOf(p.getString("roast","Любая")!!)};var bitterness by remember{mutableStateOf(p.getString("bitterness","Любая")!!)};var time by remember{mutableStateOf(p.getString("time","Любое")!!)};var liked by remember{mutableStateOf(p.getString("liked","")!!)};var vessel by remember{mutableStateOf(p.getString("vessel","Гайвань")!!)};var method by remember{mutableStateOf(p.getString("method","Проливы")!!)}
    Panel{Picker("Вкус",taste,listOf("древесный","шоколадный","цветочный","фруктовый","медовый","травянистый"),{it},{taste=it});Picker("Плотность",body,listOf("Любой","Насыщенный","Лёгкий"),{it},{body=it});Picker("Терпкость и горечь",bitterness,listOf("Любая","Не люблю"),{it},{bitterness=it});Picker("Обжарка",roast,listOf("Любая","Обжаренный","Свежий"),{it},{roast=it});Picker("Когда пьёшь чай",time,listOf("Любое","Утро","День","Вечер"),{it},{time=it});Field("Какой чай понравился",liked,{liked=it});Picker("Посуда",vessel,listOf("Гайвань","Чайник","Термос","Типот"),{it},{vessel=it});Picker("Способ",method,Method.entries.filter{it!=Method.RESIN}.map{it.title},{it},{method=it});Button(onClick={p.edit().putString("taste",taste).putString("body",body).putString("roast",roast).putString("bitterness",bitterness).putString("time",time).putString("liked",liked).putString("vessel",vessel).putString("method",method).apply()},modifier=Modifier.fillMaxWidth()){Text("Сохранить предпочтения")}}
    Text("Подходящие чаи",style=MaterialTheme.typography.titleLarge)
    recommend(vm.teas,taste,body,roast,entries,liked,bitterness,method).take(5).forEach{t->Panel{Text(t.name,fontWeight=FontWeight.Bold);Text("Вкус: ${t.taste} · плотность ${t.body}/5 · обжарка: ${t.roast}. "+if(t.taste.contains(taste.take(4),true))"Совпадает с твоим любимым вкусом." else "Альтернатива по характеристикам.");Text("Попробуй: $method. Кофеин варьируется.");Button(onClick={choose(t)}){Text("Заварить")}}}
}
@Composable private fun MusicScreen(vm:TeaModel,entries:List<Entry>){
    val c=LocalContext.current;val p=vm.prefs;val state by MusicControl.state.collectAsState()
    var repeat by remember{mutableStateOf(p.getBoolean("repeat",false))};var random by remember{mutableStateOf(p.getBoolean("random",false))};var signal by remember{mutableIntStateOf(p.getInt("track",0).coerceIn(TrackLibrary.tracks.indices))};var filter by rememberSaveable{mutableStateOf(p.getString("themeMusic","Все")!!)};var message by remember{mutableStateOf("")}
    val imports=entries.filter{it.kind=="audio"}
    val import=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->if(uri!=null){try{c.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);val name=c.contentResolver.query(uri,null,null,null,null)?.use{cur->if(cur.moveToFirst()){val i=cur.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);if(i>=0)cur.getString(i) else "Аудио"}else "Аудио"}?:"Аудио";vm.save("audio",name,JSONObject().put("uri",uri.toString()));message="Файл добавлен"}catch(e:Exception){message="Не удалось открыть файл"}}}
    fun play(i:Int){val t=TrackLibrary.tracks[i];MusicControl.send(c,"play",t.title,"android.resource://${c.packageName}/${t.raw}",repeat=repeat,queue=(listOf(i)+TrackLibrary.tracks.indices.filter{it!=i}).toIntArray())}
    fun playList(){val all=TrackLibrary.tracks.indices.filter{i->filter=="Все"||filter==TrackLibrary.tracks[i].style||TrackLibrary.themes[filter]?.contains(i)==true||filter=="Избранное"&&entries.any{it.kind=="playlist"&&it.title==TrackLibrary.tracks[i].title}};val order=if(random)all.shuffled()else all;if(order.isEmpty()){message="В этой подборке нет мелодий";return};val t=TrackLibrary.tracks[order.first()];MusicControl.send(c,"play",t.title,"android.resource://${c.packageName}/${t.raw}",repeat=repeat,queue=order.toIntArray())}
    Panel{Text(if(state.title.isBlank())"Чайная комната" else state.title,style=MaterialTheme.typography.headlineSmall,color=MaterialTheme.colorScheme.secondary);Text(if(state.playing)"Воспроизводится" else "Тишина");Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Button(onClick={if(state.title.isBlank())play(if(random)TrackLibrary.tracks.indices.random() else signal)else MusicControl.send(c,if(state.playing)"pause" else "resume")},modifier=Modifier.weight(1f)){Text(if(state.playing)"Пауза" else "Играть")};OutlinedButton(onClick={MusicControl.send(c,"stop")}){Text("Стоп")}}
      if(state.title.isNotBlank()){Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){OutlinedButton(onClick={MusicControl.send(c,"next")}){Text("Следующая")};if(state.sleepUntil>0)Text("Сон до "+SimpleDateFormat("HH:mm",Locale.getDefault()).format(Date(state.sleepUntil)))};Picker("Таймер выключения",0,listOf(0,15,30,60,120),{if(it==0)"Настроить / отключить" else "$it мин"}){MusicControl.send(c,"sleep",value=it.toFloat())}}
      Text("Громкость музыки");Slider(state.volume,{MusicControl.send(c,"volume",value=it)},enabled=state.title.isNotBlank())
      Row(verticalAlignment=Alignment.CenterVertically){Switch(repeat,{repeat=it;p.edit().putBoolean("repeat",it).apply();MusicControl.send(c,"repeat",repeat=it)});Text("Повтор",Modifier.padding(start=8.dp));Spacer(Modifier.weight(1f));Switch(random,{random=it;p.edit().putBoolean("random",it).apply()});Text("Случайно")}
      Picker("Сигнал таймера",signal,TrackLibrary.tracks.indices.toList(),{TrackLibrary.tracks[it].title}){signal=it;p.edit().putInt("track",it).apply()}
      Button(onClick={import.launch(arrayOf("audio/*"))},modifier=Modifier.fillMaxWidth()){Text("Импорт аудиофайла")};if(message.isNotEmpty())Text(message);if(state.error.isNotBlank())Text(state.error)
    }
    Picker("Музыкальная библиотека",filter,listOf("Все","Избранное","Мои файлы")+TrackLibrary.themes.keys+TrackLibrary.tracks.map{it.style}.distinct(),{it},{filter=it;p.edit().putString("themeMusic",it).apply()})
    if(filter!="Мои файлы")Button(onClick={playList()},modifier=Modifier.fillMaxWidth()){Text("Воспроизвести подборку")};TrackLibrary.tracks.forEachIndexed{i,t->val fav=entries.firstOrNull{it.kind=="playlist"&&it.title==t.title};if(filter=="Все"||filter==t.style||TrackLibrary.themes[filter]?.contains(i)==true||filter=="Избранное"&&fav!=null)Panel{Row(verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text(t.title,fontWeight=FontWeight.Bold);Text(t.style+" · оригинальный синтез",style=MaterialTheme.typography.bodySmall)};TextButton(onClick={if(fav==null)vm.save("playlist",t.title,JSONObject().put("index",i))else vm.delete(fav)}){Text(if(fav==null)"♡" else "♥",fontSize=22.sp)};TextButton(onClick={play(i)}){Text("▶",fontSize=22.sp)}}}}
    if(filter=="Все"||filter=="Мои файлы")imports.forEach{e->Panel{Text(e.title);Row{Button(onClick={MusicControl.send(c,"play",e.title,e.data().optString("uri"),repeat=repeat)}){Text("Играть")};TextButton(onClick={vm.delete(e)}){Text("Удалить")}}}}
    if(TeaClock.read(c).recipe!=null)Text("Вернуться к таймеру можно через главный экран.");Text("Встроенные мелодии: оригинальные алгоритмические композиции TeaSensei, CC0 1.0; не записи реальных инструментов. Импортированные файлы остаются у пользователя.",style=MaterialTheme.typography.bodySmall)
}
@Composable private fun RecordsScreen(page:String,vm:TeaModel,entries:List<Entry>,onRecipe:(Recipe)->Unit){
    val kind=when(page){"Коллекция"->"collection";"Посуда"->"vessel";"Дневник"->"journal";else->"recipe"}
    var query by rememberSaveable{mutableStateOf("")};var edit by remember{mutableStateOf<Entry?>(null)};var adding by remember{mutableStateOf(false)};var delete by remember{mutableStateOf<Entry?>(null)}
    val rows=entries.filter{it.kind==kind};Field("Поиск",query,{query=it})
    var category by rememberSaveable{mutableStateOf("Все")};var sort by rememberSaveable{mutableStateOf("Новые")};var onlyFavorites by rememberSaveable{mutableStateOf(false)}
    if(kind=="collection"){Picker("Категория",category,listOf("Все")+vm.teas.map{it.category}.distinct(),{it},{category=it});Picker("Сортировка",sort,listOf("Новые","Название","Остаток","Оценка"),{it},{sort=it});Row(verticalAlignment=Alignment.CenterVertically){Text("Только избранные",Modifier.weight(1f));Switch(onlyFavorites,{onlyFavorites=it})}}
    val filtered=rows.filter{e->e.title.contains(query,true)&&(kind!="collection"||(category=="Все"||vm.teas.firstOrNull{it.name==e.title}?.category==category)&&(!onlyFavorites||e.data().optBoolean("favorite")))}
    val displayed=when(sort){"Название"->filtered.sortedBy{it.title};"Остаток"->filtered.sortedByDescending{it.data().optDouble("remaining",0.0)};"Оценка"->filtered.sortedByDescending{it.data().optDouble("rating",0.0)};else->filtered}
    if(kind=="journal"){val best=rows.groupingBy{it.title}.eachCount().maxByOrNull{it.value};Panel{Text("Чаепитий: ${rows.size}",style=MaterialTheme.typography.headlineSmall);Text("Разновидностей: ${rows.map{it.title}.distinct().size}");Text("Чаще всего: ${best?.key?:"—"}");if(rows.isNotEmpty()){Text("Средняя оценка: "+String.format(Locale.ROOT,"%.1f",rows.map{it.data().optInt("rating")}.average()));Text("Способы: "+rows.mapNotNull{runCatching{Recipe.read(it.payload).method.title}.getOrNull()}.groupingBy{it}.eachCount().entries.joinToString(" · "){"${it.key}: ${it.value}"})};Text("Любимые: "+rows.filter{it.data().optInt("rating")>=8}.map{it.title}.distinct().take(5).joinToString().ifBlank{"—"})}}
    if(kind=="collection"||kind=="vessel")Button(onClick={adding=true;edit=null},modifier=Modifier.fillMaxWidth()){Text(if(kind=="vessel")"Добавить посуду" else "Добавить чай")}
    if(rows.isEmpty())Panel{Text(if(kind=="journal")"Пока нет записей. Сохрани впечатления после чаепития." else if(kind=="recipe")"Сохрани рецепт из калькулятора." else "Здесь появятся твои записи.")}
    displayed.forEach{e->val j=e.data();Panel{
        Text(e.title,style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
        when(kind){
           "vessel"->Text("Номинал: ${j.optInt("nominal")} мл · Рабочий: ${j.optInt("used")} мл · ${runCatching{Method.valueOf(j.optString("mode")).title}.getOrDefault("")}")
           "collection"->{Text("${j.optString("maker")} · ${j.optString("year")}");Text("Остаток: ${j.optString("remaining")} / ${j.optString("weight")} г");Text("Цена: ${j.optString("price")} ₽ · ${j.optString("purchase")}");Text("Оценка: ${j.optString("rating")} · ${j.optString("grams")} г · ${j.optString("temp")} °C");Text(j.optString("note"));val photo=j.optString("photo");if(photo.isNotBlank()){val ctx=LocalContext.current;TextButton(onClick={runCatching{ctx.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(photo)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))}}){Text("Открыть фото упаковки")}}}
           else->{val r=runCatching{Recipe.read(e.payload)}.getOrNull();if(r!=null){Text("${r.method.title} · ${r.grams} г · ${r.water} мл · ${r.temp} °C");Text(r.times.joinToString(" · "){"${it} с"});Button(onClick={onRecipe(r)}){Text("Повторить рецепт")}};if(kind=="journal"){Text("Оценка: ${j.optInt("rating")}/10 · Проливов: ${j.optInt("completed")}");Text(j.optString("note"));Text(SimpleDateFormat("dd.MM.yyyy HH:mm",Locale.getDefault()).format(Date(e.date)))}}
        }
        if(kind=="collection"){Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){TextButton(onClick={vm.save(kind,e.title,j.put("favorite",!j.optBoolean("favorite")),e.id)}){Text(if(j.optBoolean("favorite"))"♥ Избранное" else "♡ В избранное")};vm.teas.firstOrNull{it.name==e.title}?.let{tea->TextButton(onClick={val base=Brew.calculate(tea,if(tea.category=="Концентрат")Method.RESIN else Method.GONGFU,120);onRecipe(base.copy(grams=j.optDouble("grams",base.grams).takeIf{it.isFinite()&&it>0&&it<=200}?:base.grams,temp=j.optInt("temp",base.temp).coerceIn(50,100)))}){Text("Заварить")}}}}
        if(kind=="vessel"&&j.optString("photo").isNotBlank()){val ctx=LocalContext.current;TextButton(onClick={runCatching{ctx.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(j.optString("photo"))).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))}}){Text("Открыть фото посуды")}}
        Row{if(kind=="collection"||kind=="vessel")TextButton(onClick={edit=e;adding=true}){Text("Изменить")};TextButton(onClick={delete=e}){Text("Удалить")}}
    }}
    if(adding)RecordDialog(kind,edit,vm,{adding=false})
    delete?.let{e->AlertDialog(onDismissRequest={delete=null},title={Text("Удалить запись?")},text={Text(e.title)},confirmButton={TextButton(onClick={vm.delete(e);delete=null}){Text("Удалить")}},dismissButton={TextButton(onClick={delete=null}){Text("Отмена")}})}
}
@Composable private fun RecordDialog(kind:String,entry:Entry?,vm:TeaModel,close:()->Unit){
    val j=entry?.data()?:JSONObject();val c=LocalContext.current
    var title by remember{mutableStateOf(entry?.title?:"")};var maker by remember{mutableStateOf(j.optString("maker"))};var year by remember{mutableStateOf(j.optString("year"))};var weight by remember{mutableStateOf(j.optString("weight"))};var remaining by remember{mutableStateOf(j.optString("remaining"))};var price by remember{mutableStateOf(j.optString("price"))};var purchase by remember{mutableStateOf(j.optString("purchase",LocalDate.now().toString()))};var note by remember{mutableStateOf(j.optString("note"))};var rating by remember{mutableStateOf(j.optString("rating"))};var grams by remember{mutableStateOf(j.optString("grams"))};var temp by remember{mutableStateOf(j.optString("temp"))};var photo by remember{mutableStateOf(j.optString("photo"))};var nominal by remember{mutableStateOf(j.optString("nominal","120"))};var used by remember{mutableStateOf(j.optString("used","100"))};var mode by remember{mutableStateOf(runCatching{Method.valueOf(j.optString("mode"))}.getOrDefault(Method.GONGFU))}
    val photoPicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->if(uri!=null)runCatching{c.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);photo=uri.toString()}}
    val valid=title.isNotBlank()&&(if(kind=="vessel") nominal.toIntOrNull()?.let{n->used.toIntOrNull()?.let{u->u in mode.min..mode.max&&u<=n}}==true else weight.toDoubleOrNull()?.let{w->remaining.toDoubleOrNull()?.let{r->w>0&&r in 0.0..w}}==true)
    AlertDialog(onDismissRequest=close,title={Text(if(kind=="vessel")"Профиль посуды" else "Чай в коллекции")},text={Column(Modifier.heightIn(max=450.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
        Field("Название",title,{title=it})
        if(kind=="vessel"){Field("Номинальный объём, мл",nominal,{nominal=it});Field("Фактическая вода, мл",used,{used=it});Picker("Способ",mode,Method.entries,{it.title},{mode=it});OutlinedButton(onClick={photoPicker.launch(arrayOf("image/*"))}){Text(if(photo.isBlank())"Фото посуды" else "Заменить фото")}}
        else {Picker("Выбрать из каталога",vm.teas.firstOrNull{it.name==title}?:vm.teas.first(),vm.teas,{it.name},{title=it.name});Field("Производитель",maker,{maker=it});Field("Год",year,{year=it});Field("Вес упаковки, г",weight,{weight=it;if(remaining.isBlank())remaining=it});Field("Остаток, г",remaining,{remaining=it});Field("Цена, ₽",price,{price=it});Field("Дата покупки",purchase,{purchase=it});Field("Любимая масса, г",grams,{grams=it});Field("Любимая температура, °C",temp,{temp=it});Field("Оценка 1–10",rating,{rating=it});Field("Заметки",note,{note=it});OutlinedButton(onClick={photoPicker.launch(arrayOf("image/*"))}){Text(if(photo.isBlank())"Выбрать фото" else "Заменить фото")}}
    }},confirmButton={TextButton(enabled=valid,onClick={val data=if(kind=="vessel")JSONObject().put("nominal",nominal.toInt()).put("used",used.toInt()).put("mode",mode.name).put("photo",photo)else JSONObject().put("maker",maker).put("year",year).put("weight",weight.toDouble()).put("remaining",remaining.toDouble()).put("price",price).put("purchase",purchase).put("note",note).put("rating",rating).put("grams",grams).put("temp",temp).put("photo",photo).put("favorite",j.optBoolean("favorite"));vm.save(kind,title,data,entry?.id?:java.util.UUID.randomUUID().toString());close()}){Text("Сохранить")}},dismissButton={TextButton(onClick=close){Text("Отмена")}})
}
@Composable private fun SettingsScreen(vm:TeaModel,theme:String,font:String,onTheme:(String)->Unit,onFont:(String)->Unit){
    val c=LocalContext.current;val p=vm.prefs;val scope=rememberCoroutineScope();var signalMode by remember{mutableStateOf(p.getString("signalMode","Мелодия")!!)};var msg by remember{mutableStateOf("")};var sound by remember{mutableStateOf(p.getBoolean("signal",true))};var vib by remember{mutableStateOf(p.getBoolean("vibrate",true))}
    val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")){uri->if(uri!=null)scope.launch{msg=runCatching{val data=vm.export();withContext(Dispatchers.IO){c.contentResolver.openOutputStream(uri)?.use{it.write(data.toByteArray())}?:error("Файл недоступен")};"Резервная копия сохранена"}.getOrElse{"Ошибка экспорта"}}}
    val import=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->if(uri!=null)scope.launch{msg=runCatching{val text=withContext(Dispatchers.IO){c.contentResolver.openInputStream(uri)?.bufferedReader()?.use{reader->val b=CharArray(8192);val s=StringBuilder();while(true){val n=reader.read(b);if(n<0)break;s.append(b,0,n);require(s.length<=8_000_000)};s.toString()}?:error("Файл недоступен")}; vm.import(text);"Данные объединены. Перезапусти приложение для применения всех настроек."}.getOrElse{"Некорректная копия или ошибка чтения"}}}
    Panel{Picker("Тема",theme,listOf("Тёмная","Светлая","AMOLED","Системная"),{it},onTheme);Picker("Размер текста",font,listOf("Мелкий","Обычный","Крупный"),{it},onFont);Row(verticalAlignment=Alignment.CenterVertically){Text("Звуковой сигнал",Modifier.weight(1f));Switch(sound,{sound=it;p.edit().putBoolean("signal",it).apply()})};Row(verticalAlignment=Alignment.CenterVertically){Text("Вибрация",Modifier.weight(1f));Switch(vib,{vib=it;p.edit().putBoolean("vibrate",it).apply()})};OutlinedButton(onClick={c.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,c.packageName))}){Text("Системные уведомления")};if(Build.VERSION.SDK_INT>=31)OutlinedButton(onClick={runCatching{c.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:${c.packageName}")))}}){Text("Точные будильники")};Picker("Тип сигнала",signalMode,listOf("Мелодия","Короткий","Колокольчик","Случайный","Только вибрация","Тишина"),{it}){signalMode=it;p.edit().putString("signalMode",it).apply()};Text("Громкость уведомлений регулируется Android. Режим «Не беспокоить» соблюдается.")}
    Panel{Text("Чайная ночь и анимации",style=MaterialTheme.typography.titleLarge);listOf(Triple("effects","Анимация чайника",true),Triple("reducedMotion","Минимум движения",false),Triple("fullNight","Полноэкранный режим",true),Triple("dimNight","Приглушённая яркость",false)).forEach{(key,label,default)->var enabled by remember{mutableStateOf(p.getBoolean(key,default))};Row(verticalAlignment=Alignment.CenterVertically){Text(label,Modifier.weight(1f));Switch(enabled,{enabled=it;p.edit().putBoolean(key,it).apply()})}};Text("Системная настройка уменьшения анимаций учитывается автоматически.")}
    Panel{Text("Резервное копирование",style=MaterialTheme.typography.titleLarge);Button(onClick={export.launch("TeaSensei-backup.json")},modifier=Modifier.fillMaxWidth()){Text("Экспорт JSON")};OutlinedButton(onClick={import.launch(arrayOf("application/json","text/plain"))},modifier=Modifier.fillMaxWidth()){Text("Импорт JSON (объединить)")};Text("Фото и аудио не копируются внутрь JSON; их потребуется выбрать снова на другом устройстве.");if(msg.isNotBlank())Text(msg)}
    Panel{Text("О приложении",style=MaterialTheme.typography.titleLarge);Text("TeaSensei 1.1.0 Ultimate · офлайн · без рекламы");Text("Вкусы и параметры заваривания — ориентиры. Чай содержит кофеин, его содержание зависит от партии и способа приготовления.");Text("Музыка: 20 оригинальных синтезированных композиций, CC0 1.0.")}
}
