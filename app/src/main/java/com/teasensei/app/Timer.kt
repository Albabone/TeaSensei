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

data class ClockState(val recipe:Recipe?,val index:Int,val remaining:Long,val deadline:Long,val started:Long,val completed:Int,val finished:Boolean) {
    val running get()=deadline>0
    fun left(now:Long=System.currentTimeMillis())=if(running)(deadline-now).coerceAtLeast(0) else remaining
}
object TeaClock {
    private fun prefs(c:Context)=c.getSharedPreferences("clock",0)
    fun read(c:Context):ClockState {
        val p=prefs(c);return ClockState(runCatching{Recipe.read(p.getString("recipe","")!!)}.getOrNull(),p.getInt("index",0),p.getLong("remaining",0),p.getLong("deadline",0),p.getLong("started",0),p.getInt("completed",0),p.getBoolean("finished",false))
    }
    private fun save(c:Context,s:ClockState){
        prefs(c).edit().putString("recipe",s.recipe?.json()?.toString()).putInt("index",s.index).putLong("remaining",s.remaining).putLong("deadline",s.deadline).putLong("started",s.started).putInt("completed",s.completed).putBoolean("finished",s.finished).commit()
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
    fun begin(c:Context,r:Recipe){cancel(c);save(c,ClockState(r,0,r.times.first()*1000L,0,System.currentTimeMillis(),0,false))}
    fun start(c:Context){ val s=read(c);if(s.recipe==null||s.running)return;val n=s.copy(deadline=System.currentTimeMillis()+s.remaining.coerceAtLeast(1000),finished=false);save(c,n);schedule(c,n)}
    fun pause(c:Context){val s=read(c);if(!s.running)return;cancel(c);save(c,s.copy(remaining=s.left(),deadline=0))}
    fun reset(c:Context){val s=read(c);val r=s.recipe?:return;cancel(c);save(c,s.copy(remaining=r.times[s.index]*1000L,deadline=0,finished=false))}
    fun adjust(c:Context,delta:Int){val s=read(c); val r=s.recipe?:return;val rem=(s.left()+delta*1000L).coerceIn(1000,3600000);val n=s.copy(recipe=r.copy(times=r.times.mapIndexed{ i,v->if(i==s.index)(v+delta).coerceIn(1,3600) else v}),remaining=rem,deadline=if(s.running)System.currentTimeMillis()+rem else 0,finished=false);save(c,n);schedule(c,n)}
    fun feedback(c:Context,value:Int){val s=read(c);s.recipe?.let{save(c,s.copy(recipe=Brew.adapt(it,s.index,value)))}}
    fun next(c:Context):Boolean{val s=read(c);val r=s.recipe?:return false;if(s.index>=r.times.lastIndex)return false;cancel(c);val i=s.index+1;save(c,s.copy(index=i,remaining=r.times[i]*1000L,deadline=0,finished=false));return true}
    @Synchronized fun finishIfDue(c:Context):Boolean {
        val s=read(c);if(!s.running||s.left()>0)return false
        cancel(c);save(c,s.copy(remaining=0,deadline=0,finished=true,completed=maxOf(s.completed,s.index+1)))
        notify(c,s);return true
    }
    fun stop(c:Context){cancel(c);prefs(c).edit().clear().commit()}
    private fun notify(c:Context,s:ClockState){
        if(Build.VERSION.SDK_INT>=33&&c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return
        val p=c.getSharedPreferences("settings",0); val sound=p.getBoolean("signal",true);val vibrate=p.getBoolean("vibrate",true)
        val ids=TrackLibrary.tracks;val idx=if(p.getBoolean("random",false))ids.indices.random() else p.getInt("track",0).coerceIn(ids.indices)
        val channelId="tea_finish_${sound}_${vibrate}_${if(sound)idx else 0}"
        val n=c.getSystemService(NotificationManager::class.java)
        val ch=NotificationChannel(channelId,"Чай готов · ${if(sound)ids[idx].title else "без звука"}",NotificationManager.IMPORTANCE_HIGH)
        ch.enableVibration(vibrate)
        ch.setSound(if(sound)Uri.parse("android.resource://${c.packageName}/${ids[idx].signal}") else null,AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build())
        n.createNotificationChannel(ch);if(sound)MusicControl.onTimerSignal?.invoke()
        val open=PendingIntent.getActivity(c,1,Intent(c,MainActivity::class.java).putExtra("timer",true),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        n.notify(42,Notification.Builder(c,channelId).setSmallIcon(R.drawable.ic_tea).setContentTitle("Чай готов!").setContentText("Пролив ${s.index+1} завершён. Отделите настой от листьев, если необходимо.").setContentIntent(open).setAutoCancel(true).build())
    }
}
class TimerReceiver:BroadcastReceiver(){override fun onReceive(context:Context,intent:Intent){TeaClock.restore(context)}}
