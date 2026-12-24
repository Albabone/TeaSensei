package com.teasensei.app
import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.media.*
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.Uri
import android.os.IBinder
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow

data class Track(val title:String,val style:String,val raw:Int,val signal:Int)
object TrackLibrary {
 val themes=linkedMapOf(
  "Лунный чай" to listOf(1,6,11,16,19),
  "Тихий сад" to listOf(0,5,10,15),
  "Горный туман" to listOf(2,7,12,17),
  "Дождь над Уишань" to listOf(3,8,13,18),
  "Ночная беседка" to listOf(4,9,14,19),
  "Утренний пуэр" to listOf(15,10,6,12),
  "Дыхание природы" to listOf(18,3,7,13,17)
 )
 fun queue(theme:String):List<Int> = themes[theme]?:tracks.indices.filter{tracks[it].style==theme}.ifEmpty{tracks.indices.toList()}
 fun playTheme(c:Context,theme:String){val prefs=c.getSharedPreferences("settings",0);val all=queue(theme);val order=if(prefs.getBoolean("random",false))all.shuffled()else all;val t=tracks[order.first()];MusicControl.send(c,"play",t.title,"android.resource://${c.packageName}/${t.raw}",repeat=prefs.getBoolean("repeat",false),queue=order.toIntArray())}

 val tracks=listOf(
  Track("Тихий сад","Щипковые струны",R.raw.track00,R.raw.signal00),
  Track("Лунный чай","Мягкая цитра",R.raw.track01,R.raw.signal01),
  Track("Горный туман","Флейтовая атмосфера",R.raw.track02,R.raw.signal02),
  Track("Дождь над Уишань","Дождь и струны",R.raw.track03,R.raw.signal03),
  Track("Ночная беседка","Медитативные тона",R.raw.track04,R.raw.signal04),
  Track("Бамбуковая тропа","Щипковые струны",R.raw.track05,R.raw.signal05),
  Track("Золотой лист","Мягкая цитра",R.raw.track06,R.raw.signal06),
  Track("Речной фонарь","Флейтовая атмосфера",R.raw.track07,R.raw.signal07),
  Track("Туманная долина","Дождь и струны",R.raw.track08,R.raw.signal08),
  Track("Вечерний храм","Медитативные тона",R.raw.track09,R.raw.signal09),
  Track("Зимняя сосна","Щипковые струны",R.raw.track10,R.raw.signal10),
  Track("Путь облаков","Мягкая цитра",R.raw.track11,R.raw.signal11),
  Track("Нефритовый ручей","Флейтовая атмосфера",R.raw.track12,R.raw.signal12),
  Track("Тихая крыша","Дождь и струны",R.raw.track13,R.raw.signal13),
  Track("Дыхание гор","Медитативные тона",R.raw.track14,R.raw.signal14),
  Track("Утренний пуэр","Щипковые струны",R.raw.track15,R.raw.signal15),
  Track("Мягкий свет","Мягкая цитра",R.raw.track16,R.raw.signal16),
  Track("Облака над Юньнанем","Флейтовая атмосфера",R.raw.track17,R.raw.signal17),
  Track("Дыхание природы","Дождь и струны",R.raw.track18,R.raw.signal18),
  Track("Чай под луной","Медитативные тона",R.raw.track19,R.raw.signal19)
 )
}

data class Playing(val title:String="",val playing:Boolean=false,val volume:Float=.6f,val error:String="",val sleepUntil:Long=0,val position:Long=0,val duration:Long=0,val timerCompletion:Boolean=false,val completionKey:String="")
object MusicControl {
 val state=MutableStateFlow(Playing())
 var onTimerSignal:(()->Unit)?=null
 fun send(c:Context,action:String,title:String="",uri:String="",value:Float=.6f,repeat:Boolean=false,queue:IntArray=intArrayOf(),timerCompletion:Boolean=false,completionKey:String=""){
   val i=Intent(c,MusicService::class.java).setAction(action).putExtra("title",title).putExtra("uri",uri).putExtra("value",value).putExtra("repeat",repeat).putExtra("queue",queue).putExtra("timerCompletion",timerCompletion).putExtra("completionKey",completionKey)
   if(action=="play")c.startForegroundService(i) else if(state.value.title.isNotBlank())c.startService(i)
 }
}
internal object TimerMusic {
 fun setEnabled(c:Context,enabled:Boolean){
   c.getSharedPreferences("settings",0).edit().putBoolean("timerMusic",enabled).apply()
   if(!enabled)stopForCountdown(c)
 }
 private fun enabled(c:Context):Boolean {
   val prefs=c.getSharedPreferences("settings",0)
   return prefs.getBoolean("timerMusic",false)&&prefs.getBoolean("signal",true)&&prefs.getString("signalMode","Мелодия") !in listOf("Тишина","Только вибрация")
 }
 fun canPlay(c:Context,key:String)=enabled(c)&&TeaClock.isCompletionActive(c,key)
 fun playAfterTimer(c:Context):Boolean {
   val key=TeaClock.read(c).completionKey?:return false
   if(!canPlay(c,key))return false
   val prefs=c.getSharedPreferences("settings",0)
   val index=if(prefs.getBoolean("random",false))TrackLibrary.tracks.indices.random()else prefs.getInt("track",0).coerceIn(TrackLibrary.tracks.indices)
   val track=TrackLibrary.tracks[index]
   return try{
     MusicControl.send(c,"play",track.title,"android.resource://${c.packageName}/${track.raw}",timerCompletion=true,completionKey=key)
     true
   }catch(_:IllegalStateException){false}catch(_:SecurityException){false}
 }
 fun stopForCountdown(c:Context){
   val playing=MusicControl.state.value
   if(playing.timerCompletion)runCatching{MusicControl.send(c,"stopTimerMusic",completionKey=playing.completionKey)}
 }
}
class MusicService:Service(){
 private var player:MediaPlayer?=null
 private lateinit var session:MediaSession
 private val handler=android.os.Handler(android.os.Looper.getMainLooper())
 private lateinit var audio:AudioManager
 private lateinit var focus:AudioFocusRequest
 private var title=""
 private var volume=.6f
 private var gain=1f
 private var fade:android.animation.ValueAnimator?=null
 private var queue=intArrayOf()
 private var at=0
 private var looping=false
 private var resumeAfterFocus=false
 private var destroyed=false
 private var sleepUntil=0L
 private var timerCompletion=false
 private var completionKey=""
 private var wantsPlayback=true
 private val sleepAction=Runnable{sleepUntil=0;stopSmooth()}
 override fun onBind(i:Intent?):IBinder?=null
 override fun onCreate(){
  super.onCreate()
  audio=getSystemService(AudioManager::class.java)
  MusicControl.onTimerSignal={if(isPlaying()){fadeTo(.2f);handler.postDelayed({if(isPlaying())fadeTo(1f)},3500)}}
  focus=AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
    .setOnAudioFocusChangeListener{change->when(change){
      AudioManager.AUDIOFOCUS_LOSS->{resumeAfterFocus=false;pause()}
      AudioManager.AUDIOFOCUS_LOSS_TRANSIENT->{resumeAfterFocus=isPlaying();pause()}
      AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK->{gain=.25f;applyVolume()}
      AudioManager.AUDIOFOCUS_GAIN->{gain=1f;applyVolume();if(resumeAfterFocus){resumeAfterFocus=false;resume()}}
    }}.build()
  getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("music","Музыкальная комната",NotificationManager.IMPORTANCE_LOW))
  session=MediaSession(this,"TeaSensei").apply{
    setCallback(object:MediaSession.Callback(){
      override fun onPlay(){resume()}
      override fun onPause(){pause()}
      override fun onStop(){if(timerCompletion){TeaClock.acknowledge(this@MusicService,completionKey,stopPlayback=false);stopTimerPlayback()}else stopSmooth()}
      override fun onSkipToNext(){next()}
    });isActive=true
  }
  handler.post(progressTick)
 }
 private val progressTick=object:Runnable{override fun run(){
   if(destroyed)return
   if(timerCompletion&&!TimerMusic.canPlay(this@MusicService,completionKey)){stopTimerPlayback();return}
   if(isPlaying())MusicControl.state.value=stateSnapshot()
   handler.postDelayed(this,if(isPlaying())500 else 1200)
 }}
 private fun stateSnapshot():Playing=Playing(title,isPlaying(),volume,sleepUntil=sleepUntil,position=runCatching{player?.currentPosition?.toLong()?:0L}.getOrDefault(0L),duration=runCatching{player?.duration?.toLong()?:0L}.getOrDefault(0L).coerceAtLeast(0),timerCompletion=timerCompletion,completionKey=completionKey)
 private fun isPlaying()=runCatching{player?.isPlaying==true}.getOrDefault(false)
 private fun action(a:String)=PendingIntent.getService(this,a.hashCode(),Intent(this,MusicService::class.java).setAction(a),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
 private fun notification():Notification {
  val playing=isPlaying()
  val actions=PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP or (if(queue.size>1)PlaybackState.ACTION_SKIP_TO_NEXT else 0L)
  session.setPlaybackState(PlaybackState.Builder().setActions(actions).setState(if(playing)PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,runCatching{player?.currentPosition?.toLong()?:0L}.getOrDefault(0L),if(playing)1f else 0f).build())
  session.setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE,title).putString(MediaMetadata.METADATA_KEY_ARTIST,"TeaSensei").build())
  return Notification.Builder(this,"music").setSmallIcon(R.drawable.ic_tea).setContentTitle(title).setContentText("Чайная комната").setContentIntent(PendingIntent.getActivity(this,2,Intent(this,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
   .setStyle(Notification.MediaStyle().setMediaSession(session.sessionToken).setShowActionsInCompactView(0,1))
   .addAction(Notification.Action.Builder(R.drawable.ic_tea,if(playing)"Пауза" else "Продолжить",action(if(playing)"pause" else "resume")).build())
   .addAction(Notification.Action.Builder(R.drawable.ic_tea,if(queue.size>1)"Следующая" else "Стоп",action(if(queue.size>1)"next" else "stop")).build()).setOngoing(playing).build()
 }
 private fun publish(){if(destroyed)return;MusicControl.state.value=stateSnapshot();getSystemService(NotificationManager::class.java).notify(43,notification())}
 private fun applyVolume(){runCatching{player?.setVolume(volume*gain,volume*gain)}}
 private fun fadeTo(target:Float,end:(()->Unit)?=null){
   fade?.cancel();fade=android.animation.ValueAnimator.ofFloat(gain,target).apply{
    duration=850;addUpdateListener{gain=it.animatedValue as Float;applyVolume()}
    if(end!=null)addListener(object:android.animation.AnimatorListenerAdapter(){var cancelled=false;override fun onAnimationCancel(animation:android.animation.Animator){cancelled=true};override fun onAnimationEnd(animation:android.animation.Animator){if(!cancelled)end()}})
    start()
   }
 }
 private fun resume(){if(timerCompletion&&!TimerMusic.canPlay(this,completionKey)){stopTimerPlayback();return};wantsPlayback=true;runCatching{if(audio.requestAudioFocus(focus)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED){player?.start();gain=0f;fadeTo(1f);publish()}}}
 private fun pause(){wantsPlayback=false;fade?.cancel();runCatching{player?.pause();publish()}}
 private fun stopSmooth(){if(isPlaying())fadeTo(0f){stopSelf()}else stopSelf()}
 private fun stopTimerPlayback(){
   wantsPlayback=false
   fade?.cancel()
   runCatching{player?.pause()}
   MusicControl.state.value=Playing()
   stopSelf()
 }
 private fun next(){
   if(queue.isEmpty()){stopSmooth();return}
   if(at+1>=queue.size){if(looping)at=0 else {stopSmooth();return}}else at++
   val t=TrackLibrary.tracks[queue[at]];play(t.title,"android.resource://$packageName/${t.raw}")
 }
 private fun playbackFailed(message:String){
   MusicControl.state.value=Playing(error=message)
   if(timerCompletion)TeaClock.musicFailed(this,completionKey)
   stopSelf()
 }
 private fun startPrepared(m:MediaPlayer,attempt:Int=0){
   if(destroyed||player!==m||!wantsPlayback)return
   if(timerCompletion&&!TimerMusic.canPlay(this,completionKey)){stopTimerPlayback();return}
   if(runCatching{audio.requestAudioFocus(focus)}.getOrDefault(AudioManager.AUDIOFOCUS_REQUEST_FAILED)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED){
     gain=0f;applyVolume();m.start();fadeTo(1f);publish()
   }else if(Build.VERSION.SDK_INT>=35&&attempt<10){
     // Give Android time to publish the media FGS state to audio focus AppOps.
     // Every retry uses the normal permission-checked API; a continuing denial falls back.
     handler.postDelayed({startPrepared(m,attempt+1)},500)
   }else playbackFailed("Аудиофокус недоступен")
 }
 private fun play(name:String,raw:String){
    wantsPlayback=true;fade?.cancel();player?.release();player=null;title=name
    startForeground(43,notification(),ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);publish()
    try {
      val uri=Uri.parse(raw);require(uri.scheme=="content"||uri.scheme=="android.resource"&&uri.authority==packageName)
      val m=MediaPlayer();player=m
      m.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
      m.setDataSource(this,uri)
      m.isLooping=looping&&queue.size<=1
      m.setOnPreparedListener{startPrepared(it)}
      m.setOnCompletionListener{if(queue.size>1)next()else stopSelf()}
      m.setOnErrorListener{_,_,_->playbackFailed("Не удалось воспроизвести файл");true}
      m.prepareAsync()
    }catch(e:Exception){playbackFailed("Аудиофайл недоступен")}
 }
 override fun onStartCommand(i:Intent?,flags:Int,id:Int):Int{
  when(i?.action){
   "play"->{
      val fromTimer=i.getBooleanExtra("timerCompletion",false)
      val key=i.getStringExtra("completionKey").orEmpty()
      // The stop button can beat an asynchronous foreground-service launch.
      if(fromTimer&&!TimerMusic.canPlay(this,key)){
         if(title.isEmpty()){
            // A fresh startForegroundService must be promoted even when immediately cancelled.
            startForeground(43,notification(),ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            stopSelf()
         }
         return START_NOT_STICKY
      }
      timerCompletion=fromTimer;completionKey=key
      handler.removeCallbacks(progressTick);handler.post(progressTick)
      queue=(i.getIntArrayExtra("queue")?:intArrayOf()).filter{it in TrackLibrary.tracks.indices}.toIntArray();at=0;looping=i.getBooleanExtra("repeat",false)
      play(i.getStringExtra("title")?:"Чайная музыка",i.getStringExtra("uri")?:"")
   }
   "resume"->resume()
   "pause"->pause()
   "stop"->{if(timerCompletion){TeaClock.acknowledge(this,completionKey,stopPlayback=false);stopTimerPlayback()}else stopSmooth()}
   "stopTimerMusic"->{
      val key=i.getStringExtra("completionKey").orEmpty()
      if(timerCompletion&&(key.isEmpty()||key==completionKey))stopTimerPlayback()
      else if(title.isEmpty())stopSelf()
   }
   "next"->next()
   "sleep"->{handler.removeCallbacks(sleepAction);val minutes=i.getFloatExtra("value",0f).toInt().coerceIn(0,120);sleepUntil=if(minutes>0)System.currentTimeMillis()+minutes*60000L else 0;if(minutes>0)handler.postDelayed(sleepAction,minutes*60000L);publish()}
   "volume"->{volume=i.getFloatExtra("value",.6f).coerceIn(0f,1f);applyVolume();publish()}
   "repeat"->{looping=i.getBooleanExtra("repeat",false);runCatching{player?.isLooping=looping&&queue.size<=1}}
  }
  return START_NOT_STICKY
 }
 override fun onDestroy(){destroyed=true;MusicControl.onTimerSignal=null;fade?.cancel();handler.removeCallbacksAndMessages(null);audio.abandonAudioFocusRequest(focus);player?.release();player=null;session.release();MusicControl.state.value=Playing(error=MusicControl.state.value.error);stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy()}
}

