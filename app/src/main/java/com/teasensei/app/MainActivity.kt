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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import kotlinx.coroutines.CancellationException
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

private val shape=TeaRound
class MainActivity:ComponentActivity(){
    private val vm:TeaModel by viewModels()
    private var openTimer by mutableStateOf(false)
    override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);openTimer=intent.getBooleanExtra("timer",false);setContent{TeaApp(vm,openTimer){openTimer=false}}}
    override fun onNewIntent(intent:Intent){super.onNewIntent(intent);openTimer=intent.getBooleanExtra("timer",false)}
}
@Composable private fun TeaApp(vm:TeaModel,openTimer:Boolean,consumed:()->Unit){
    val ready by vm.storageReady.collectAsState()
    val recoveryError by vm.storageError.collectAsState()
    if(!ready){
        MaterialTheme{
            Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){
                if(recoveryError)Column(Modifier.padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally){
                    Text("Не удалось восстановить данные. Проверь свободное место и повтори.")
                    TextButton(onClick={vm.restoreStorage()}){Text("Повторить")}
                }else CircularProgressIndicator()
            }
        }
        return
    }
    val c=LocalContext.current;val activity=c as ComponentActivity
    val p=vm.prefs
    val entries by vm.entries.collectAsState()
    var page by rememberSaveable{mutableStateOf(if(TeaClock.read(c).recipe!=null)"Таймер" else "Главная")}
    var backPage by rememberSaveable{mutableStateOf("Главная")}
    var selected by rememberSaveable{mutableIntStateOf(8)}
    var step by rememberSaveable{mutableIntStateOf(0)}
    var recipeText by rememberSaveable{mutableStateOf(Brew.calculate(vm.teas[8],Method.GONGFU,120).json().toString())}
    val recipe=remember(recipeText){Recipe.read(recipeText)}
    fun update(r:Recipe){recipeText=r.json().toString();selected=r.teaId}
    var theme by remember{mutableStateOf(p.getString("theme","Светлая")!!)}
    var font by remember{mutableStateOf(p.getString("font","Обычный")!!)}
    var night by rememberSaveable{mutableStateOf(p.getBoolean("activeNight",false))}
    var focus by rememberSaveable{mutableStateOf(p.getBoolean("activeFocus",false))}
    var keep by remember{mutableStateOf(p.getBoolean("nightKeep",false))}
    var clock by remember{mutableStateOf(TeaClock.read(c))}
    var pendingStart by rememberSaveable{mutableStateOf<Boolean?>(null)}
    fun refresh(){clock=TeaClock.read(c)}
    fun navigate(dest:String){
        if(dest=="Ночная церемония"){step=0;backPage=page;page="Заваривание";night=true;return}
        if(dest==page)return
        backPage=page;page=dest
        if(dest=="Заваривание"){step=0;night=false}
        if(dest!="Таймер")focus=false
    }
    fun goBack(){if(page=="Таймер"&&focus){focus=false;return};if(page=="Заваривание"&&step>0){step--;return};val target=when{page=="О чае"->"Каталог";page=="Таймер"->"Главная";page=="Завершение"->"Таймер";backPage==page->"Главная";else->backPage};page=target;backPage="Главная";if(page!="Таймер")focus=false}
    fun choose(t:Tea){val m=if(t.category=="Концентрат")Method.RESIN else Method.GONGFU;update(Brew.calculate(t,m,m.defaultWater));backPage=page;step=1;page="Заваривание";night=false}
    LaunchedEffect(Unit){activity.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED){TeaClock.restore(c);while(true){TeaClock.finishIfDue(c);refresh();delay(if(clock.running)150 else 600)}}}
    LaunchedEffect(openTimer){if(openTimer){page="Таймер";consumed()}}
    LaunchedEffect(night,focus){p.edit().putBoolean("activeNight",night).putBoolean("activeFocus",focus).apply()}
    val inNight=night&&page=="Таймер"
    DisposableEffect(night,keep,page){
        if(inNight&&keep)activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val controller=WindowCompat.getInsetsController(activity.window,activity.window.decorView)
        val immersive=inNight&&p.getBoolean("fullNight",true)
        if(immersive){controller.systemBarsBehavior=WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE;controller.hide(WindowInsetsCompat.Type.systemBars())}
        val oldBrightness=activity.window.attributes.screenBrightness
        if(inNight&&p.getBoolean("dimNight",false)){activity.window.attributes=activity.window.attributes.apply{screenBrightness=.18f}}
        onDispose{activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);if(immersive)controller.show(WindowInsetsCompat.Type.systemBars());activity.window.attributes=activity.window.attributes.apply{screenBrightness=oldBrightness}}
    }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){}
    fun begin(n:Boolean){TeaClock.begin(c,recipe);p.edit().putString("last",recipe.json().toString()).apply();refresh();night=n;focus=false;page="Таймер";if(Build.VERSION.SDK_INT>=33&&c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)permission.launch(Manifest.permission.POST_NOTIFICATIONS)}
    val light=(theme=="Светлая"||theme=="Системная"&&!isSystemInDarkTheme())&&page!="Таймер"
    val scheme=teaColors(light,theme=="AMOLED"||inNight)
    SideEffect{val bars=WindowCompat.getInsetsController(activity.window,activity.window.decorView);bars.isAppearanceLightStatusBars=light;bars.isAppearanceLightNavigationBars=light}
    val d=LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(d.density,d.fontScale*(when(font){"Крупный"->1.15f;"Мелкий"->.9f;else->1f}))){
    MaterialTheme(colorScheme=scheme,typography=TeaTypography,shapes=Shapes(small=RoundedCornerShape(14.dp),medium=TeaSoft,large=TeaRound,extraLarge=TeaRound)){
      BackHandler(page!="Главная"){goBack()}
      Scaffold(containerColor=scheme.background,bottomBar={
        if(page in listOf("Главная","Каталог","Профиль")||page=="Заваривание"&&step==0)PremiumNav(page){dest->navigate(dest)}
      }){inner->
        Box(Modifier.fillMaxSize().then(if(page=="Таймер"&&theme!="AMOLED"&&!inNight)Modifier.background(Brush.verticalGradient(listOf(Color(0xFF131C35),Color(0xFF302C53),Color(0xFF473951)))) else Modifier).padding(inner),contentAlignment=Alignment.TopCenter){
            if(page=="Главная"){
                val list=vm.teas.filter{it.category!="Концентрат"}
                val day=list[Math.floorMod(LocalDate.now().toEpochDay().toInt(),list.size)]
                val last=runCatching{Recipe.read(p.getString("last","")!!)}.getOrNull()
                LivingEditorialHome(vm.teas,last,day,clock.recipe!=null,::navigate,::choose,{page="Таймер"},{step=0;night=false;navigate("Заваривание")},{if(last!=null){update(last);step=2;backPage="Главная";page="Заваривание";night=false}})
            }else if(page=="Каталог"){
                Box(Modifier.widthIn(max=620.dp).fillMaxHeight()){
                    PremiumCatalog(vm.teas,entries,onDetail={selected=it.id;backPage="Каталог";page="О чае"},onFavorite={t->val e=entries.firstOrNull{it.kind=="favorite"&&it.title==t.name};if(e==null)vm.save("favorite",t.name,JSONObject().put("tea",t.id))else vm.delete(e)})
                }
            }else{
                val scroll=key(page){rememberScrollState()}
                LaunchedEffect(page,step){scroll.scrollTo(0)}
                Column(Modifier.widthIn(max=620.dp).fillMaxSize().verticalScroll(scroll).padding(horizontal=24.dp,vertical=if(page=="Таймер")8.dp else 12.dp),verticalArrangement=Arrangement.spacedBy(if(page=="Таймер")12.dp else 19.dp)){
                    if(page !in listOf("Главная","Таймер","Профиль"))Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){IconButton(onClick=::goBack){Icon(Icons.Filled.KeyboardArrowLeft,"Назад")};if(page!="Заваривание"&&page!="О чае")Text(page,style=MaterialTheme.typography.headlineMedium,modifier=Modifier.weight(1f))}
                    when(page){
                        "О чае"->{
                            val t=vm.teas[selected]
                            Text(t.name,style=MaterialTheme.typography.displayMedium)
                            BotanicalArt(t.category,Modifier.fillMaxWidth().height(170.dp))
                            Text(t.chinese+" · "+t.pinyin,style=MaterialTheme.typography.titleLarge,color=scheme.secondary)
                            Muted(t.category+" · "+t.region)
                            Text(t.taste,style=MaterialTheme.typography.headlineSmall)
                            PrimaryAction("Заварить чай",{choose(t)},icon=Icons.Filled.PlayArrow)
                            TeaDivider();SectionHead("Характер")
                            Text("Терпкость ${t.astringency}/5 · Плотность ${t.body}/5");Text("Обжарка: ${t.roast}");Text(t.fact)
                            TeaDivider();SectionHead("Хранение и заваривание")
                            Text(t.storage);Text(t.caffeine)
                            if(t.category!="Концентрат"){Muted("Стартовая точка: ${t.temp} °C, ${t.grams} г / 100 мл");Text("Проливы: "+t.pours.joinToString(" · "){"${it} с"});Muted("Ориентиры, не гарантия числа проливов.")}
                        }
                        "Заваривание"->PremiumWizard(vm.teas,recipe,entries,step,{step=it},night,::update,{n->if(clock.recipe!=null)pendingStart=n else begin(n)},{vm.save("recipe",vm.teas[recipe.teaId].name,recipe.json());android.widget.Toast.makeText(c,"Рецепт сохранён",android.widget.Toast.LENGTH_SHORT).show()})
                        "Таймер"->PremiumTimer(clock,vm.teas,night,focus,keep,onFocus={focus=!focus},onKeep={keep=it;p.edit().putBoolean("nightKeep",it).apply()},onNight={night=!night;focus=false},refresh=::refresh,onMusic={backPage="Таймер";page="Музыка"},onFinish={TeaClock.end(c);MusicControl.send(c,"stop");refresh();page="Завершение"},onExit={page="Главная";focus=false})
                        "Завершение"->{val r=clock.recipe;if(r==null)Text("Нет активного чаепития.") else FinishScreen(vm,entries,clock,r){TeaClock.stop(c);MusicControl.send(c,"stop");refresh();night=false;focus=false;page="Дневник"}}
                        "Подбор"->PreferencesScreen(vm,entries,::choose)
                        "Музыка"->MusicScreen(vm,entries)
                        "Коллекция","Посуда","Дневник","Рецепты"->RecordsScreen(page,vm,entries,onRecipe={update(it);step=2;backPage=page;page="Заваривание";night=false})
                        "Настройки"->SettingsScreen(vm,theme,font,{theme=it;p.edit().putString("theme",it).apply()},{font=it;p.edit().putString("font",it).apply()})
                        "Профиль"->{Text("Твоя чайная",style=MaterialTheme.typography.displayMedium);Muted("${entries.count{it.kind=="journal"}} чаепитий · ${entries.count{it.kind=="collection"}} чаёв в коллекции");listOf("Коллекция","Дневник","Рецепты","Посуда","Подбор","Музыка","Ночная церемония","Настройки").forEach{n->TeaLink(n){navigate(n)};TeaDivider()}}
                    }
                    Spacer(Modifier.height(18.dp))
                }
            }
        }
      }
      pendingStart?.let{n->AlertDialog(onDismissRequest={pendingStart=null},title={Text("Начать новое чаепитие?")},text={Text("Текущая церемония будет заменена. Сохранённые рецепты и история останутся.")},confirmButton={TextButton(onClick={pendingStart=null;begin(n)}){Text("Начать новое")}},dismissButton={TextButton(onClick={pendingStart=null}){Text("Отмена")}})}
    }}
}
@Composable private fun Panel(content:@Composable ColumnScope.()->Unit){Surface(shape=shape,color=MaterialTheme.colorScheme.surface,modifier=Modifier.fillMaxWidth()){Column(Modifier.padding(20.dp),verticalArrangement=Arrangement.spacedBy(14.dp),content=content)}}
@Composable internal fun <T> Picker(label:String,value:T,items:List<T>,name:(T)->String,onSelect:(T)->Unit){
    var expanded by remember{mutableStateOf(false)}
    Column(verticalArrangement=Arrangement.spacedBy(5.dp)){Text(label,style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant);Box{OutlinedButton(onClick={expanded=true},modifier=Modifier.fillMaxWidth().heightIn(min=49.dp),shape=TeaSoft){Text(name(value),modifier=Modifier.weight(1f));Icon(Icons.Filled.KeyboardArrowDown,null)};DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}){items.forEach{v->DropdownMenuItem(text={Text(name(v))},onClick={expanded=false;onSelect(v)})}}}}
}
@Composable internal fun Field(label:String,value:String,onChange:(String)->Unit,modifier:Modifier=Modifier){OutlinedTextField(value,onChange,label={Text(label)},modifier=modifier.fillMaxWidth(),singleLine=true,shape=TeaSoft,colors=OutlinedTextFieldDefaults.colors(unfocusedBorderColor=MaterialTheme.colorScheme.outlineVariant))}
@Composable internal fun NumberField(label:String,value:Int,min:Int,max:Int,errors:MutableMap<String,Boolean>,onValue:(Int)->Unit){
    var text by rememberSaveable(value){mutableStateOf(value.toString())}
    val invalid=text.toIntOrNull() !in min..max
    DisposableEffect(label){onDispose{errors.remove(label)}}
    SideEffect{errors[label]=invalid}
    OutlinedTextField(text,{s->text=s;if(s.toIntOrNull() in min..max)s.toIntOrNull()?.let(onValue)},isError=invalid,label={Text("$label ($min–$max)")},singleLine=true,modifier=Modifier.fillMaxWidth(),shape=TeaSoft,keyboardOptions=androidx.compose.foundation.text.KeyboardOptions(keyboardType=androidx.compose.ui.text.input.KeyboardType.Number))
}
@Composable private fun FinishScreen(vm:TeaModel,entries:List<Entry>,s:ClockState,r:Recipe,done:()->Unit){
    val c=LocalContext.current;var score by rememberSaveable{mutableIntStateOf(8)};var note by rememberSaveable{mutableStateOf("")};var stock by rememberSaveable{mutableStateOf("Не вычитать")};var favorite by rememberSaveable{mutableStateOf(false)}
    val tea=vm.teas[r.teaId]
    Panel{Text(tea.name,style=MaterialTheme.typography.headlineSmall);Text("Проливов: ${s.completed}");Text("Длительность: ${((System.currentTimeMillis()-s.started)/60000).coerceAtLeast(0)} мин");Text("Оценка вкуса: $score/10");Slider(score.toFloat(),{score=it.toInt()},valueRange=1f..10f,steps=8);OutlinedTextField(note,{note=it},label={Text("Вкусовые впечатления и заметки")},modifier=Modifier.fillMaxWidth());Row(verticalAlignment=Alignment.CenterVertically){Checkbox(favorite,{favorite=it});Text("Сохранить любимый рецепт")}}
    val stocks=entries.filter{it.kind=="collection"&&it.title==tea.name&&it.data().optDouble("remaining",0.0)>=r.grams}
    Picker("Списать чай из коллекции?",stock,listOf("Не вычитать")+stocks.map{it.id},{id->if(id=="Не вычитать")id else stocks.firstOrNull{it.id==id}?.let{"${it.data().optString("maker")} · ${it.data().optDouble("remaining")} г"}?:id},{stock=it})
    val scope=rememberCoroutineScope()
    var saving by remember{mutableStateOf(false)}
    var saveError by rememberSaveable{mutableStateOf("")}
    BackHandler(enabled=saving){}
    Button(onClick={
        if(!saving){
            saving=true;saveError=""
            scope.launch{
                try{
                    vm.saveCeremony(s,score,note,favorite,stock.takeUnless{it=="Не вычитать"})
                    done()
                }catch(e:CancellationException){throw e}
                catch(_:Exception){saveError="Не удалось сохранить. Проверь остаток чая и свободное место, затем повтори. Церемония не закрыта."}
                finally{saving=false}
            }
        }
    },enabled=!saving,modifier=Modifier.fillMaxWidth()){Text(if(saving)"Сохранение…" else "Сохранить в дневник")}
    if(saveError.isNotBlank())Text(saveError,color=MaterialTheme.colorScheme.error)
    TextButton(onClick=done,enabled=!saving,modifier=Modifier.fillMaxWidth()){Text("Закончить без записи")}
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
    var options by rememberSaveable{mutableStateOf(false)}
    val imports=entries.filter{it.kind=="audio"}
    val import=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->if(uri!=null){try{c.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);val name=c.contentResolver.query(uri,null,null,null,null)?.use{cur->if(cur.moveToFirst()){val i=cur.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);if(i>=0)cur.getString(i) else "Аудио"}else "Аудио"}?:"Аудио";vm.save("audio",name,JSONObject().put("uri",uri.toString()));message="Файл добавлен"}catch(e:Exception){message="Не удалось открыть файл"}}}
    fun play(i:Int){val t=TrackLibrary.tracks[i];MusicControl.send(c,"play",t.title,"android.resource://${c.packageName}/${t.raw}",repeat=repeat,queue=(listOf(i)+TrackLibrary.tracks.indices.filter{it!=i}).toIntArray())}
    val filtered=TrackLibrary.tracks.indices.filter{i->filter=="Все"||filter==TrackLibrary.tracks[i].style||TrackLibrary.themes[filter]?.contains(i)==true||filter=="Избранное"&&entries.any{it.kind=="playlist"&&it.title==TrackLibrary.tracks[i].title}}
    fun playList(){val order=if(random)filtered.shuffled()else filtered;if(order.isEmpty()){message="В этой подборке нет мелодий";return};val t=TrackLibrary.tracks[order.first()];MusicControl.send(c,"play",t.title,"android.resource://${c.packageName}/${t.raw}",repeat=repeat,queue=order.toIntArray())}
    fun time(ms:Long)=String.format(Locale.ROOT,"%d:%02d",(ms/1000)/60,(ms/1000)%60)
    MusicCover(state.title.ifBlank{"Лунный чай"},Modifier.fillMaxWidth().height(220.dp))
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text(state.title.ifBlank{"Тихий сад"},style=MaterialTheme.typography.headlineLarge);Muted(if(state.playing)"Сейчас играет" else if(state.title.isNotBlank())"На паузе" else "Музыкальная комната")};IconButton(onClick={options=true}){Icon(Icons.Filled.MoreVert,"Настройки плеера")}}
    LinearProgressIndicator(progress={if(state.duration>0)(state.position.toFloat()/state.duration).coerceIn(0f,1f)else 0f},modifier=Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(6.dp)),color=MaterialTheme.colorScheme.primary,trackColor=MaterialTheme.colorScheme.outlineVariant)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Muted(time(state.position));Muted(time(state.duration))}
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.Center){
        OutlinedButton(onClick={MusicControl.send(c,"stop")},enabled=state.title.isNotBlank(),modifier=Modifier.heightIn(min=48.dp)){Text("Стоп")}
        Spacer(Modifier.width(20.dp))
        Button(onClick={if(state.title.isBlank())play(if(random)TrackLibrary.tracks.indices.random() else signal)else MusicControl.send(c,if(state.playing)"pause" else "resume")},shape=androidx.compose.foundation.shape.CircleShape,modifier=Modifier.size(76.dp),contentPadding=PaddingValues(0.dp)){if(state.playing)Text("Ⅱ",fontSize=28.sp,modifier=Modifier.semantics{contentDescription="Пауза"})else Icon(Icons.Filled.PlayArrow,"Воспроизвести",Modifier.size(34.dp))}
        Spacer(Modifier.width(20.dp));OutlinedButton(onClick={MusicControl.send(c,"next")},enabled=state.title.isNotBlank(),modifier=Modifier.heightIn(min=48.dp)){Text("Далее")}
    }
    if(message.isNotEmpty())Muted(message);if(state.error.isNotBlank())Muted(state.error)
    TeaDivider()
    Row(verticalAlignment=Alignment.CenterVertically){Text("Подборки",style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f));TextButton(onClick={import.launch(arrayOf("audio/*"))}){Text("Импорт")}}
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
        (listOf("Все","Избранное","Мои файлы")+TrackLibrary.themes.keys+TrackLibrary.tracks.map{it.style}.distinct()).forEach{f->FilterChip(filter==f,{filter=f;p.edit().putString("themeMusic",f).apply()},label={Text(f)})}
    }
    if(filter!="Мои файлы"&&filtered.isNotEmpty())OutlinedButton(onClick=::playList,modifier=Modifier.fillMaxWidth(),shape=TeaSoft){Text("Воспроизвести подборку")}
    filtered.forEach{i->val t=TrackLibrary.tracks[i];val fav=entries.firstOrNull{it.kind=="playlist"&&it.title==t.title}
        Row(Modifier.fillMaxWidth().clip(TeaSoft).clickable{play(i)}.padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
            MusicCover(t.title,Modifier.size(54.dp));Column(Modifier.weight(1f)){Text(t.title,style=MaterialTheme.typography.titleMedium);Muted(t.style)}
            IconButton(onClick={if(fav==null)vm.save("playlist",t.title,JSONObject().put("index",i))else vm.delete(fav)}){Icon(if(fav==null)Icons.Filled.FavoriteBorder else Icons.Filled.Favorite,if(fav==null)"В избранное" else "Убрать из избранного")}
        };TeaDivider()
    }
    if(filter=="Все"||filter=="Мои файлы")imports.forEach{e->Row(verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text(e.title,style=MaterialTheme.typography.titleMedium);Muted("Локальный файл")};IconButton(onClick={MusicControl.send(c,"play",e.title,e.data().optString("uri"),repeat=repeat)}){Icon(Icons.Filled.PlayArrow,"Играть")};IconButton(onClick={vm.delete(e)}){Icon(Icons.Filled.Delete,"Удалить")}};TeaDivider()}
    if(filter=="Мои файлы"&&imports.isEmpty())Muted("Импортируй локальную музыку.")
    if(filter=="Избранное"&&filtered.isEmpty())Muted("Отметь любимые мелодии сердечком.")
    Muted("20 оригинальных композиций · CC0 1.0. Синтез, не записи акустических инструментов.")
    if(options)TeaSheet("Настройки плеера",{options=false}){
        Text("Громкость");Slider(state.volume,{MusicControl.send(c,"volume",value=it)},enabled=state.title.isNotBlank())
        Row(verticalAlignment=Alignment.CenterVertically){Text("Повтор",Modifier.weight(1f));Switch(repeat,{repeat=it;p.edit().putBoolean("repeat",it).apply();MusicControl.send(c,"repeat",repeat=it)})}
        Row(verticalAlignment=Alignment.CenterVertically){Text("Случайный порядок",Modifier.weight(1f));Switch(random,{random=it;p.edit().putBoolean("random",it).apply()})}
        Picker("Сигнал таймера",signal,TrackLibrary.tracks.indices.toList(),{TrackLibrary.tracks[it].title}){signal=it;p.edit().putInt("track",it).apply()}
        if(state.title.isNotBlank()){
            if(state.sleepUntil>0)Muted("Выключение в "+SimpleDateFormat("HH:mm",Locale.getDefault()).format(Date(state.sleepUntil)))
            Picker("Таймер выключения",0,listOf(0,15,30,60,120),{if(it==0)"Настроить / отключить" else "$it мин"}){MusicControl.send(c,"sleep",value=it.toFloat())}
        }
        TeaLink("Импорт аудиофайла",null,Icons.Filled.Add){options=false;import.launch(arrayOf("audio/*"))}
    }
}
@Composable private fun RecordsScreen(page:String,vm:TeaModel,entries:List<Entry>,onRecipe:(Recipe)->Unit){
    val kind=when(page){"Коллекция"->"collection";"Посуда"->"vessel";"Дневник"->"journal";else->"recipe"}
    var query by rememberSaveable{mutableStateOf("")};var edit by remember{mutableStateOf<Entry?>(null)};var adding by remember{mutableStateOf(false)};var delete by remember{mutableStateOf<Entry?>(null)}
    val rows=entries.filter{it.kind==kind};PremiumSearch(query,{query=it},"Поиск");var openId by rememberSaveable{mutableStateOf<String?>(null)};var filters by rememberSaveable{mutableStateOf(false)};var stats by rememberSaveable{mutableStateOf(false)}
    var category by rememberSaveable{mutableStateOf("Все")};var sort by rememberSaveable{mutableStateOf("Новые")};var onlyFavorites by rememberSaveable{mutableStateOf(false)}
    if(kind=="collection"){Row(verticalAlignment=Alignment.CenterVertically){Muted("${rows.size} чаёв",Modifier.weight(1f));OutlinedButton(onClick={filters=true},shape=TeaSoft){Text("Фильтры")}}};if(filters)TeaSheet("Фильтры",{filters=false}){Picker("Категория",category,listOf("Все")+vm.teas.map{it.category}.distinct(),{it},{category=it});Picker("Сортировка",sort,listOf("Новые","Название","Остаток","Оценка"),{it},{sort=it});Row(verticalAlignment=Alignment.CenterVertically){Text("Только избранные",Modifier.weight(1f));Switch(onlyFavorites,{onlyFavorites=it})};PrimaryAction("Готово",{filters=false})}
    val filtered=rows.filter{e->e.title.contains(query,true)&&(kind!="collection"||(category=="Все"||vm.teas.firstOrNull{it.name==e.title}?.category==category)&&(!onlyFavorites||e.data().optBoolean("favorite")))}
    val displayed=when(sort){"Название"->filtered.sortedBy{it.title};"Остаток"->filtered.sortedByDescending{it.data().optDouble("remaining",0.0)};"Оценка"->filtered.sortedByDescending{it.data().optDouble("rating",0.0)};else->filtered}
    if(kind=="journal"){TeaLink("${rows.size} чаепитий","История и статистика",Icons.Filled.DateRange){stats=true}};if(stats)TeaSheet("Статистика",{stats=false}){val best=rows.groupingBy{it.title}.eachCount().maxByOrNull{it.value};Panel{Text("Чаепитий: ${rows.size}",style=MaterialTheme.typography.headlineSmall);Text("Разновидностей: ${rows.map{it.title}.distinct().size}");Text("Чаще всего: ${best?.key?:"—"}");if(rows.isNotEmpty()){Text("Средняя оценка: "+String.format(Locale.ROOT,"%.1f",rows.map{it.data().optInt("rating")}.average()));Text("Способы: "+rows.mapNotNull{runCatching{Recipe.read(it.payload).method.title}.getOrNull()}.groupingBy{it}.eachCount().entries.joinToString(" · "){"${it.key}: ${it.value}"})};Text("Любимые: "+rows.filter{it.data().optInt("rating")>=8}.map{it.title}.distinct().take(5).joinToString().ifBlank{"—"})}}
    if(kind=="collection"||kind=="vessel")PrimaryAction(if(kind=="vessel")"Добавить посуду" else "Добавить чай",{adding=true;edit=null},icon=Icons.Filled.Add)
    if(rows.isEmpty())Panel{Text(if(kind=="journal")"Пока нет записей. Сохрани впечатления после чаепития." else if(kind=="recipe")"Сохрани рецепт из калькулятора." else "Здесь появятся твои записи.")}
    displayed.forEach{e->val j=e.data();val tea=vm.teas.firstOrNull{it.name==e.title};val sub=when(kind){"collection"->"${j.optString("remaining")} г в запасе";"vessel"->"${j.optInt("used")} мл · ${runCatching{Method.valueOf(j.optString("mode")).title}.getOrDefault("")}";"journal"->SimpleDateFormat("dd.MM.yyyy",Locale.getDefault()).format(Date(e.date))+" · "+j.optInt("rating")+"/10";else->runCatching{Recipe.read(e.payload)}.getOrNull()?.let{"${it.grams} г · ${it.temp}°C"}?:"Рецепт"}
        Row(Modifier.fillMaxWidth().clip(TeaSoft).clickable{openId=if(openId==e.id)null else e.id}.padding(vertical=9.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){
            if(tea!=null)BotanicalArt(tea.category,Modifier.size(62.dp))
            Column(Modifier.weight(1f)){Text(e.title,style=MaterialTheme.typography.titleMedium);Muted(sub)}
            Icon(if(openId==e.id)Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,null)
        }
        if(openId==e.id)Panel{
        when(kind){
           "vessel"->Text("Номинал: ${j.optInt("nominal")} мл · Рабочий: ${j.optInt("used")} мл · ${runCatching{Method.valueOf(j.optString("mode")).title}.getOrDefault("")}")
           "collection"->{Text("${j.optString("maker")} · ${j.optString("year")}");Text("Остаток: ${j.optString("remaining")} / ${j.optString("weight")} г");Text("Цена: ${j.optString("price")} ₽ · ${j.optString("purchase")}");Text("Оценка: ${j.optString("rating")} · ${j.optString("grams")} г · ${j.optString("temp")} °C");Text(j.optString("note"));val photo=j.optString("photo");if(photo.isNotBlank()){val ctx=LocalContext.current;TextButton(onClick={runCatching{ctx.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(photo)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))}}){Text("Открыть фото упаковки")}}}
           else->{val r=runCatching{Recipe.read(e.payload)}.getOrNull();if(r!=null){Text("${r.method.title} · ${r.grams} г · ${r.water} мл · ${r.temp} °C");Text(r.times.joinToString(" · "){"${it} с"});Button(onClick={onRecipe(r)}){Text("Повторить рецепт")}};if(kind=="journal"){Text("Оценка: ${j.optInt("rating")}/10 · Проливов: ${j.optInt("completed")}");Text(j.optString("note"));Text(SimpleDateFormat("dd.MM.yyyy HH:mm",Locale.getDefault()).format(Date(e.date)))}}
        }
        if(kind=="collection"){Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){TextButton(onClick={vm.save(kind,e.title,j.put("favorite",!j.optBoolean("favorite")),e.id)}){Text(if(j.optBoolean("favorite"))"♥ Избранное" else "♡ В избранное")};vm.teas.firstOrNull{it.name==e.title}?.let{tea->TextButton(onClick={val base=Brew.calculate(tea,if(tea.category=="Концентрат")Method.RESIN else Method.GONGFU,120);onRecipe(Brew.refreshRecommendation(tea,base.copy(grams=j.optDouble("grams",base.grams).takeIf{it.isFinite()&&it>0&&it<=200}?:base.grams,temp=j.optInt("temp",base.temp).coerceIn(50,100))))}){Text("Заварить")}}}}
        if(kind=="vessel"&&j.optString("photo").isNotBlank()){val ctx=LocalContext.current;TextButton(onClick={runCatching{ctx.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(j.optString("photo"))).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))}}){Text("Открыть фото посуды")}}
        Row{if(kind=="collection"||kind=="vessel")TextButton(onClick={edit=e;adding=true}){Text("Изменить")};TextButton(onClick={delete=e}){Text("Удалить")}}
    };TeaDivider()}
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
    var replace by rememberSaveable{mutableStateOf(false)}
    var importDialog by rememberSaveable{mutableStateOf(false)}
    val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")){uri->if(uri!=null)scope.launch{msg=runCatching{val data=vm.export();withContext(Dispatchers.IO){c.contentResolver.openOutputStream(uri)?.use{it.write(data.toByteArray())}?:error("Файл недоступен")};"Резервная копия сохранена"}.getOrElse{if(it is BackupLimit)"Копия слишком большая для восстановления. Экспорт отменён." else "Ошибка экспорта. Проверь данные и свободное место."}}}
    val import=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->if(uri!=null)scope.launch{msg=runCatching{val text=withContext(Dispatchers.IO){c.contentResolver.openInputStream(uri)?.bufferedReader()?.use{reader->val b=CharArray(8192);val s=StringBuilder();while(true){val n=reader.read(b);if(n<0)break;s.append(b,0,n);require(s.length<=8_000_000)};s.toString()}?:error("Файл недоступен")}; if(vm.import(text,replace)) (if(replace)"Копия применена. Перезапусти приложение." else "Добавлены только новые записи и настройки. Существующие сохранены.") else "Данные сохранены. Повтори восстановление настроек."}.getOrElse{"Некорректная копия или ошибка чтения"}}}
    if(importDialog)AlertDialog(
        onDismissRequest={importDialog=false},
        title={Text("Как объединить данные?")},
        text={Text("Рекомендуем оставить свои записи. При замене совпадающие записи и настройки примут значения из копии, включая старые остатки чая. Сначала сделай экспорт.")},
        confirmButton={TextButton(onClick={replace=false;importDialog=false;import.launch(arrayOf("application/json","text/plain"))}){Text("Оставить свои")}},
        dismissButton={TextButton(onClick={replace=true;importDialog=false;import.launch(arrayOf("application/json","text/plain"))}){Text("Заменить из копии")}}
    )
    var subsection by rememberSaveable{mutableStateOf("Оформление")}
    val sections=listOf("Оформление","Звуки и уведомления","Чайная ночь","Резервная копия","Обновления","О приложении")
    sections.forEach{section->
        TeaLink(section){subsection=if(subsection==section)"" else section}
        if(subsection==section)Panel{
            when(section){
                "Оформление"->{Picker("Тема",theme,listOf("Тёмная","Светлая","AMOLED","Системная"),{it},onTheme);Picker("Размер текста",font,listOf("Мелкий","Обычный","Крупный"),{it},onFont);var style by remember{mutableStateOf(TimerStyle.from(p.getString("timerStyle",null)))};Picker("Оформление таймера",style,TimerStyle.entries,{it.title}){style=it;p.edit().putString("timerStyle",it.name).apply()}}
                "Звуки и уведомления"->{Row(verticalAlignment=Alignment.CenterVertically){Text("Звуковой сигнал",Modifier.weight(1f));Switch(sound,{sound=it;p.edit().putBoolean("signal",it).apply()})};Row(verticalAlignment=Alignment.CenterVertically){Text("Вибрация",Modifier.weight(1f));Switch(vib,{vib=it;p.edit().putBoolean("vibrate",it).apply()})};Picker("Тип сигнала",signalMode,listOf("Мелодия","Короткий","Колокольчик","Случайный","Только вибрация","Тишина"),{it}){signalMode=it;p.edit().putString("signalMode",it).apply()};TeaLink("Системные уведомления"){c.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,c.packageName))};if(Build.VERSION.SDK_INT>=31)TeaLink("Точные будильники"){runCatching{c.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:${c.packageName}")))}};Muted("Громкость уведомлений регулируется Android. Режим «Не беспокоить» соблюдается.")}
                "Чайная ночь"->{listOf(Triple("effects","Анимация чайника",true),Triple("reducedMotion","Минимум движения",false),Triple("fullNight","Полноэкранный режим",true),Triple("dimNight","Приглушённая яркость",false)).forEach{(key,label,default)->var enabled by remember{mutableStateOf(p.getBoolean(key,default))};Row(verticalAlignment=Alignment.CenterVertically){Text(label,Modifier.weight(1f));Switch(enabled,{enabled=it;p.edit().putBoolean(key,it).apply()})}};Muted("Системное уменьшение анимаций учитывается автоматически.")}
                "Резервная копия"->{PrimaryAction("Экспорт JSON",{export.launch("TeaSensei-backup.json")});OutlinedButton(onClick={importDialog=true},modifier=Modifier.fillMaxWidth()){Text("Импорт JSON (объединить)")};Muted("Фото и аудио не копируются внутрь JSON; их потребуется выбрать снова на другом устройстве.");if(msg.isNotBlank())Text(msg)}
                "Обновления"->{
                    val update by vm.updater.state.collectAsState()
                    val busy=update.phase in listOf(UpdatePhase.CHECKING,UpdatePhase.DOWNLOADING)
                    Text("Обновление TeaSensei · ${BuildConfig.VERSION_NAME}",style=MaterialTheme.typography.headlineSmall)
                    Muted("Проверка запускается только по твоему нажатию. Остальное приложение работает офлайн.")
                    PrimaryAction(if(update.phase==UpdatePhase.CHECKING)"Проверяем…" else "Проверить обновления",{vm.updater.check()},enabled=!busy)
                    update.offer?.let{offer->Text("Доступна версия ${offer.versionName}")}
                    if(update.phase==UpdatePhase.AVAILABLE||update.phase==UpdatePhase.ERROR&&update.offer!=null)PrimaryAction("Загрузить обновление",{vm.updater.download()})
                    if(update.phase==UpdatePhase.DOWNLOADING){LinearProgressIndicator(progress={update.percent/100f},modifier=Modifier.fillMaxWidth());Muted("Загрузка: ${update.percent}%")}
                    if(update.phase==UpdatePhase.READY){PrimaryAction("Установить обновление",{vm.updater.install(c)});Muted("Android попросит подтвердить установку. Если откроется разрешение установки, вернись сюда и нажми кнопку ещё раз.")}
                    if(update.message.isNotBlank())Text(update.message)
                }
                else->{Text("TeaSensei ${BuildConfig.VERSION_NAME} · Living Editorial",style=MaterialTheme.typography.headlineSmall);Muted("Офлайн · без рекламы");Text("Вкусы и параметры заваривания — ориентиры. Чай содержит кофеин, его содержание зависит от партии и способа приготовления.");Muted("20 оригинальных композиций · CC0 1.0. Шрифты Noto Serif Display и Noto Sans · SIL OFL 1.1. Чайник — оригинальный 3D-рендер. Пиалы — оригинальные фотореалистичные ИИ-иллюстрации.")}
            }
        }
        TeaDivider()
    }
}
