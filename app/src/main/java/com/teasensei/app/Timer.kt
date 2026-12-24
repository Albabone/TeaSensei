package com.teasensei.app
import android.app.*
import android.content.*
import android.os.Build
import android.media.AudioAttributes
import android.net.Uri
import android.Manifest
import android.content.pm.PackageManager
import android.os.SystemClock
import kotlin.math.ceil
import java.util.UUID

data class ClockState(val recipe:Recipe?,val index:Int,val remaining:Long,val deadline:Long,val started:Long,val completed:Int,val finished:Boolean,val prepared:Boolean=true,val paused:Boolean=false,val finishedAt:Long=0,val rated:Boolean=false,val completedIndices:Set<Int> = (0 until completed.coerceIn(0,30)).toSet(),val ceremonyId:String="",val manualTimeIndices:Set<Int> = emptySet(),val signalAcknowledged:Boolean=false) {
    val running get()=deadline>0
    // Include the deadline so a stale notification cannot acknowledge a repeated pour.
    val completionKey get()=if(finished&&finishedAt>0)"$ceremonyId:$index:$finishedAt" else null
    fun adjusted(delta:Int,now:Long):ClockState {
        val r=recipe?:return this
        val old=r.times.getOrNull(index)?:return this
        if(finished||running&&left(now)==0L)return this
        val seconds=(old.toLong()+delta).coerceIn(1L,3600L).toInt()
        if(seconds==old)return this
        val rem=(left(now)+(seconds-old)*1000L).coerceIn(1000L,3600000L)
        val times=r.times.mapIndexed{i,v->if(i==index)seconds else v}
        return copy(recipe=r.copy(times=times,autoPours=false),manualTimeIndices=manualTimeIndices+index,
            remaining=rem,deadline=if(running)now+rem else 0)
    }
    fun withFeedback(value:Int):ClockState {
        val r=recipe?:return this
        if(!finished||rated)return this
        val adapted=Brew.adapt(r,index,value)
        // Feedback may adapt suggested future pours, but never undo an explicit in-session edit.
        return copy(recipe=adapted.copy(times=adapted.times.mapIndexed{i,v->if(i in manualTimeIndices)r.times[i] else v}),rated=true)
    }
    fun phase(now:Long): CeremonyPhase=when {
        finished && finishedAt>0 && now-finishedAt in 0 until POUR_DURATION_MS -> CeremonyPhase.POURING
        finished -> CeremonyPhase.COMPLETED
        running -> CeremonyPhase.BREWING
        paused -> CeremonyPhase.PAUSED
        !prepared -> CeremonyPhase.PREPARING
        else -> CeremonyPhase.IDLE
    }
    fun complete(now:Long):ClockState {
        if(!running||left(now)>0)return this
        val done=completedIndices+index
        return copy(remaining=0,deadline=0,finished=true,completed=done.size,completedIndices=done,finishedAt=deadline,paused=false,rated=false,signalAcknowledged=false)
    }
    /** Rewind the plan, without restarting the countdown or counting repeated steps twice. */
    fun previous():ClockState? {
        val r=recipe?:return null
        if(r.method!=Method.GONGFU||running||index<=0||index>=r.times.size)return null
        val target=index-1
        val done=completedIndices.filter{it<target}.toSet()
        return copy(index=target,remaining=r.times[target]*1000L,deadline=0,completed=done.size,completedIndices=done,finished=false,prepared=true,paused=false,finishedAt=0,rated=false,signalAcknowledged=false)
    }
    fun left(now:Long=System.currentTimeMillis())=if(running)(deadline-now).coerceAtLeast(0) else remaining
}
enum class CeremonyPhase { IDLE, PREPARING, BREWING, PAUSED, POURING, COMPLETED }
object TeaClock {
    internal const val ACTION_ACKNOWLEDGE="com.teasensei.app.ACKNOWLEDGE_TIMER"
    private const val NOTIFICATION_ID=42
    private fun prefs(c:Context)=c.getSharedPreferences("clock",0)
    private fun indices(value:String?)=value?.split(",")?.mapNotNull{it.toIntOrNull()?.takeIf{n->n in 0 until 30}}?.toSet()
    private fun clearCompletionSignal(c:Context){
        TimerMusic.stopForCountdown(c)
        c.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
    }
    internal fun isCompletionActive(c:Context,key:String):Boolean {
        val s=read(c)
        return key.isNotEmpty()&&s.completionKey==key&&!s.signalAcknowledged
    }
    @Synchronized fun acknowledge(c:Context,key:String?,stopPlayback:Boolean=true):Boolean {
        val s=read(c)
        if(key==null||s.completionKey!=key||s.signalAcknowledged)return false
        // Persist first, so an asynchronously preparing player or fallback can't restart the sound.
        save(c,s.copy(signalAcknowledged=true))
        if(stopPlayback)TimerMusic.stopForCountdown(c)
        c.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
        return true
    }
    fun read(c:Context):ClockState {
        val p=prefs(c)
        val done=indices(p.getString("completedIndices",null))?: (0 until p.getInt("completed",0).coerceIn(0,30)).toSet()
        return ClockState(runCatching{Recipe.read(p.getString("recipe","")!!)}.getOrNull(),p.getInt("index",0),p.getLong("remaining",0),p.getLong("deadline",0),p.getLong("started",0),p.getInt("completed",0),p.getBoolean("finished",false),p.getBoolean("prepared",true),p.getBoolean("paused",false),p.getLong("finishedAt",0),p.getBoolean("rated",false),done,p.getString("ceremonyId","").orEmpty(),indices(p.getString("manualTimeIndices",null)).orEmpty(),p.getBoolean("signalAcknowledged",false))
    }
    private fun save(c:Context,s:ClockState){
        prefs(c).edit().putString("recipe",s.recipe?.json()?.toString()).putInt("index",s.index).putLong("remaining",s.remaining).putLong("deadline",s.deadline).putLong("started",s.started).putString("ceremonyId",s.ceremonyId).putInt("completed",s.completed).putString("completedIndices",s.completedIndices.sorted().joinToString(",")).putBoolean("finished",s.finished).putBoolean("prepared",s.prepared).putBoolean("paused",s.paused).putLong("finishedAt",s.finishedAt).putBoolean("rated",s.rated).putString("manualTimeIndices",s.manualTimeIndices.sorted().joinToString(",")).putBoolean("signalAcknowledged",s.signalAcknowledged).commit()
    }
    private fun pi(c:Context)=PendingIntent.getBroadcast(c,42,Intent(c,TimerReceiver::class.java),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    fun exact(c:Context)=Build.VERSION.SDK_INT<31||c.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    fun cancel(c:Context)=c.getSystemService(AlarmManager::class.java).cancel(pi(c))
    private fun schedule(c:Context,s:ClockState){
        val a=c.getSystemService(AlarmManager::class.java);cancel(c)
        if(s.deadline<=0)return
        val at=s.deadline
        try {if(exact(c))a.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,pi(c)) else a.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,pi(c))}
        catch(_:SecurityException){a.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,pi(c))}
    }
    fun restore(c:Context){val s=read(c);if(s.running&&!finishIfDue(c))schedule(c,s)}
    fun begin(c:Context,r:Recipe){cancel(c);save(c,ClockState(r,0,r.times.first()*1000L,0,System.currentTimeMillis(),0,false,prepared=false,ceremonyId=UUID.randomUUID().toString()));clearCompletionSignal(c)}
    fun prepare(c:Context){val s=read(c);if(s.recipe!=null&&!s.running)save(c,s.copy(prepared=true))}
    fun start(c:Context){ val s=read(c);if(s.recipe==null||s.running||s.finished||!s.prepared)return;clearCompletionSignal(c);val n=s.copy(deadline=System.currentTimeMillis()+s.remaining.coerceAtLeast(1000),finished=false,paused=false,finishedAt=0);save(c,n);schedule(c,n)}
    fun pause(c:Context){val s=read(c);if(!s.running||finishIfDue(c))return;cancel(c);save(c,s.copy(remaining=s.left(),deadline=0,paused=true))}
    fun reset(c:Context){val s=read(c);val r=s.recipe?:return;if(s.finished)return;cancel(c);save(c,s.copy(remaining=r.times[s.index]*1000L,deadline=0,finished=false,paused=false,finishedAt=0))}
    fun adjust(c:Context,delta:Int){
        if(finishIfDue(c))return
        val s=read(c);val n=s.adjusted(delta,System.currentTimeMillis())
        if(n==s)return
        save(c,n);schedule(c,n)
    }
    fun feedback(c:Context,value:Int){val s=read(c);val n=s.withFeedback(value);if(n!=s)save(c,n)}
    fun next(c:Context):Boolean{
        val s=read(c);val r=s.recipe?:return false
        if(s.index>=r.times.lastIndex||s.running)return false
        cancel(c);val i=s.index+1
        save(c,s.copy(index=i,remaining=r.times[i]*1000L,deadline=0,finished=false,prepared=true,paused=false,finishedAt=0,rated=false,signalAcknowledged=false))
        clearCompletionSignal(c)
        return true
    }
    fun previous(c:Context):Boolean {
        val next=read(c).previous()?:return false
        cancel(c);save(c,next);clearCompletionSignal(c)
        return true
    }
    @Synchronized fun finishIfDue(c:Context):Boolean {
        val s=read(c);val now=System.currentTimeMillis()
        if(!s.running||s.left(now)>0)return false
        val completed=s.complete(now)
        cancel(c);save(c,completed)
        // A late app restore must not unexpectedly start a full song minutes later.
        val musicStarted=now-s.deadline in 0L..30_000L && TimerMusic.playAfterTimer(c)
        notify(c,completed,musicStarted);return true
    }
    fun end(c:Context){finishIfDue(c);val s=read(c);cancel(c);save(c,s.copy(remaining=s.left(),deadline=0,paused=false,signalAcknowledged=true));clearCompletionSignal(c)}
    fun stop(c:Context){cancel(c);prefs(c).edit().clear().commit();clearCompletionSignal(c)}
    fun musicFailed(c:Context,key:String?=null){
        val s=read(c)
        if(s.finished&&!s.signalAcknowledged&&(key==null||key==s.completionKey)&&System.currentTimeMillis()-s.finishedAt in 0L..30_000L)notify(c,s,false)
    }
    private fun notify(c:Context,s:ClockState,musicStarted:Boolean){
        if(Build.VERSION.SDK_INT>=33&&c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return
        val p=c.getSharedPreferences("settings",0); val mode=p.getString("signalMode","Мелодия")?:"Мелодия";val sound=!musicStarted&&p.getBoolean("signal",true)&&mode !in listOf("Только вибрация","Тишина");val vibrate=p.getBoolean("vibrate",true)&&mode!="Тишина"
        val ids=TrackLibrary.tracks;val idx=if(mode=="Случайный"||p.getBoolean("random",false))ids.indices.random() else p.getInt("track",0).coerceIn(ids.indices)
        val signalId=when(mode){"Короткий"->R.raw.short_chime;"Колокольчик"->R.raw.bell_chime;else->ids[idx].signal}
        val channelId=if(mode=="Мелодия")"tea_finish_${sound}_${vibrate}_${if(sound)idx else 0}" else "tea_finish_${sound}_${vibrate}_${mode.hashCode()}_${if(sound)idx else 0}"
        val n=c.getSystemService(NotificationManager::class.java)
        val ch=NotificationChannel(channelId,"Чай готов · ${if(sound)if(mode=="Мелодия"||mode=="Случайный")ids[idx].title else mode else "без звука"}",NotificationManager.IMPORTANCE_HIGH)
        ch.enableVibration(vibrate)
        ch.setSound(if(sound)Uri.parse("android.resource://${c.packageName}/${signalId}") else null,AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build())
        n.createNotificationChannel(ch);if(sound)MusicControl.onTimerSignal?.invoke()
        val open=PendingIntent.getActivity(c,1,Intent(c,MainActivity::class.java).putExtra("timer",true),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val key=s.completionKey?:return
        val stop=PendingIntent.getBroadcast(c,44,Intent(c,TimerReceiver::class.java).setAction(ACTION_ACKNOWLEDGE)
            .setData(Uri.parse("teasensei://timer/ack/${Uri.encode(key)}")).putExtra("completionKey",key),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        n.notify(NOTIFICATION_ID,Notification.Builder(c,channelId).setSmallIcon(R.drawable.ic_tea).setContentTitle("Чай готов!").setContentText("Пролив ${s.index+1} завершён. Отделите настой от листьев, если необходимо.").setContentIntent(open).setAutoCancel(true)
            .addAction(Notification.Action.Builder(R.drawable.ic_tea,"Остановить",stop).build()).build())
    }
}
class TimerReceiver:BroadcastReceiver(){
    override fun onReceive(context:Context,intent:Intent){
        if(intent.action==TeaClock.ACTION_ACKNOWLEDGE)TeaClock.acknowledge(context,intent.getStringExtra("completionKey"))
        else TeaClock.restore(context)
    }
}

