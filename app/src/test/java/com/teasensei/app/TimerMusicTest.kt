package com.teasensei.app

import android.app.Application
import android.app.NotificationManager
import android.content.ComponentName
import android.content.ContextWrapper
import android.content.Intent
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[29])
class TimerMusicTest {
    private lateinit var context:Application
    private val recipe=Recipe(8,Method.GONGFU,120,7.2,96,listOf(10,12))
    @Before fun setup(){
        context=RuntimeEnvironment.getApplication()
        context.getSharedPreferences("settings",0).edit().clear().commit()
        context.getSharedPreferences("clock",0).edit().clear().commit()
        MusicControl.state.value=Playing()
        MusicControl.onTimerSignal=null
    }
    private fun enable(){context.getSharedPreferences("settings",0).edit().putBoolean("timerMusic",true).putInt("track",3).commit()}
    private fun due(age:Long=1){
        TeaClock.begin(context,recipe)
        context.getSharedPreferences("clock",0).edit().putLong("deadline",System.currentTimeMillis()-age).commit()
    }
    @Test fun usualTimerHasNoFullMusicByDefault(){
        due();assertTrue(TeaClock.finishIfDue(context))
        assertNull(shadowOf(context).nextStartedService)
        val manager=context.getSystemService(NotificationManager::class.java)
        val notification=shadowOf(manager).allNotifications.single()
        assertNotNull(manager.getNotificationChannel(notification.channelId).sound)
    }
    @Test fun selectedFullTrackStartsOnlyAfterCompletionAndOnlyOnce(){
        enable();TeaClock.begin(context,recipe);TeaClock.prepare(context);TeaClock.start(context)
        assertFalse(TeaClock.finishIfDue(context));assertNull(shadowOf(context).nextStartedService)
        context.getSharedPreferences("clock",0).edit().putLong("deadline",System.currentTimeMillis()-1).commit()
        assertTrue(TeaClock.finishIfDue(context))
        val request=shadowOf(context).nextStartedService!!
        assertEquals("play",request.action)
        assertEquals(TrackLibrary.tracks[3].title,request.getStringExtra("title"))
        assertEquals("android.resource://${context.packageName}/${TrackLibrary.tracks[3].raw}",request.getStringExtra("uri"))
        assertTrue(request.getBooleanExtra("timerCompletion",false))
        assertFalse(request.getBooleanExtra("repeat",true))
        assertTrue(TeaClock.read(context).finished)
        assertFalse(TeaClock.finishIfDue(context));TeaClock.restore(context)
        assertNull(shadowOf(context).nextStartedService)
        val manager=context.getSystemService(NotificationManager::class.java)
        val notification=shadowOf(manager).allNotifications.single()
        assertNull(manager.getNotificationChannel(notification.channelId).sound)
    }
    @Test fun musicChoiceCanBeTurnedOffBeforeCompletion(){
        enable();due()
        TimerMusic.setEnabled(context,false)
        TeaClock.finishIfDue(context)
        assertNull(shadowOf(context).nextStartedService)
    }
    @Test fun silenceVibrationOnlyAndSoundDisabledPreventMusic(){
        enable()
        val prefs=context.getSharedPreferences("settings",0)
        for(mode in listOf("Тишина","Только вибрация")){
            prefs.edit().putString("signalMode",mode).commit()
            assertFalse(TimerMusic.playAfterTimer(context))
        }
        prefs.edit().putString("signalMode","Мелодия").putBoolean("signal",false).commit()
        assertFalse(TimerMusic.playAfterTimer(context));assertNull(shadowOf(context).nextStartedService)
    }
    @Test fun oldCompletedDeadlineDoesNotUnexpectedlyPlayMusic(){
        enable();due(60_000);assertTrue(TeaClock.finishIfDue(context))
        assertNull(shadowOf(context).nextStartedService)
    }
    @Test fun forbiddenBackgroundStartFallsBackToUsualNotification(){
        enable();due()
        val blocked=object:ContextWrapper(context){
            override fun startForegroundService(service:Intent):ComponentName?=throw IllegalStateException("Background start denied")
        }
        assertTrue(TeaClock.finishIfDue(blocked))
        assertTrue(TeaClock.read(context).finished)
        val manager=context.getSystemService(NotificationManager::class.java)
        val notification=shadowOf(manager).allNotifications.single()
        assertNotNull(manager.getNotificationChannel(notification.channelId).sound)
    }
    @Test fun nextCountdownStopsOnlyMusicStartedByTimer(){
        MusicControl.state.value=Playing("Manual track",true)
        TeaClock.begin(context,recipe);TeaClock.prepare(context);TeaClock.start(context)
        assertNull(shadowOf(context).nextStartedService)
        TeaClock.pause(context)
        MusicControl.state.value=Playing("Timer track",true,timerCompletion=true)
        TeaClock.start(context)
        assertEquals("stopTimerMusic",shadowOf(context).nextStartedService!!.action)
    }
    @Test fun withoutMusicStopsCompletionPlaybackButKeepsManualMusic(){
        enable();MusicControl.state.value=Playing("Manual track",true)
        TimerMusic.setEnabled(context,false)
        assertNull(shadowOf(context).nextStartedService)
        MusicControl.state.value=Playing("Timer track",true,timerCompletion=true)
        TimerMusic.setEnabled(context,false)
        assertFalse(context.getSharedPreferences("settings",0).getBoolean("timerMusic",true))
        assertEquals("stopTimerMusic",shadowOf(context).nextStartedService!!.action)
    }
    @Test fun asynchronousPlaybackFailureRestoresSignalOnlyForCompletedTimer(){
        enable();due();TeaClock.finishIfDue(context)
        val manager=context.getSystemService(NotificationManager::class.java)
        val silent=shadowOf(manager).allNotifications.single()
        assertNull(manager.getNotificationChannel(silent.channelId).sound)
        TeaClock.musicFailed(context)
        val fallback=shadowOf(manager).allNotifications.single()
        assertNotNull(manager.getNotificationChannel(fallback.channelId).sound)
        manager.cancelAll()
        TeaClock.begin(context,recipe)
        TeaClock.musicFailed(context)
        assertTrue(shadowOf(manager).allNotifications.isEmpty())
    }
    @Test fun acknowledgementStopsOnlyThisSignalAndPreventsLatePlayback(){
        enable();due();assertTrue(TeaClock.finishIfDue(context))
        val request=shadowOf(context).nextStartedService!!
        val key=TeaClock.read(context).completionKey!!
        assertEquals(key,request.getStringExtra("completionKey"))
        assertTrue(TimerMusic.canPlay(context,key))
        val manager=context.getSystemService(NotificationManager::class.java)
        assertEquals("Остановить",shadowOf(manager).allNotifications.single().actions.single().title.toString())
        MusicControl.state.value=Playing("Timer track",true,timerCompletion=true,completionKey=key)
        TimerReceiver().onReceive(context,Intent(TeaClock.ACTION_ACKNOWLEDGE).putExtra("completionKey",key))
        val stop=shadowOf(context).nextStartedService!!
        assertEquals("stopTimerMusic",stop.action)
        assertEquals(key,stop.getStringExtra("completionKey"))
        assertTrue(TeaClock.read(context).signalAcknowledged)
        assertTrue(TeaClock.read(context).finished)
        assertTrue(context.getSharedPreferences("settings",0).getBoolean("timerMusic",false))
        assertFalse(TimerMusic.canPlay(context,key))
        assertFalse(TimerMusic.playAfterTimer(context))
        TeaClock.musicFailed(context,key)
        assertTrue(shadowOf(manager).allNotifications.isEmpty())
        assertFalse(TeaClock.acknowledge(context,key))
        assertNull(shadowOf(context).nextStartedService)
    }
    @Test fun acknowledgeDoesNotStopUserSelectedMusic(){
        due();assertTrue(TeaClock.finishIfDue(context))
        MusicControl.state.value=Playing("Manual track",true)
        assertTrue(TeaClock.acknowledge(context,TeaClock.read(context).completionKey))
        assertNull(shadowOf(context).nextStartedService)
    }
    @Test fun nextAndPreviousStopCompletionAndIgnoreOldNotification(){
        enable();due();assertTrue(TeaClock.finishIfDue(context))
        val first=TeaClock.read(context).completionKey!!
        shadowOf(context).nextStartedService
        MusicControl.state.value=Playing("Timer track",true,timerCompletion=true,completionKey=first)
        assertTrue(TeaClock.next(context))
        assertEquals("stopTimerMusic",shadowOf(context).nextStartedService!!.action)
        assertFalse(TimerMusic.canPlay(context,first))
        MusicControl.state.value=Playing()
        TeaClock.start(context)
        context.getSharedPreferences("clock",0).edit().putLong("deadline",System.currentTimeMillis()-1).commit()
        assertTrue(TeaClock.finishIfDue(context))
        val second=TeaClock.read(context).completionKey!!
        assertNotEquals(first,second)
        shadowOf(context).nextStartedService
        assertFalse(TeaClock.acknowledge(context,first))
        assertTrue(TimerMusic.canPlay(context,second))
        MusicControl.state.value=Playing("Second timer track",true,timerCompletion=true,completionKey=second)
        assertTrue(TeaClock.previous(context))
        assertEquals("stopTimerMusic",shadowOf(context).nextStartedService!!.action)
        assertFalse(TimerMusic.canPlay(context,second))
        assertEquals(0,TeaClock.read(context).index)
    }
    @Test fun editedDurationIsSavedAndRecoveredOnRewind(){
        TeaClock.begin(context,recipe);TeaClock.prepare(context);TeaClock.adjust(context,5)
        assertEquals(listOf(15,12),TeaClock.read(context).recipe!!.times)
        TeaClock.start(context)
        context.getSharedPreferences("clock",0).edit().putLong("deadline",System.currentTimeMillis()-1).commit()
        assertTrue(TeaClock.finishIfDue(context));assertTrue(TeaClock.next(context))
        TeaClock.restore(context);assertTrue(TeaClock.previous(context))
        val restored=TeaClock.read(context)
        assertEquals(15000L,restored.remaining)
        assertEquals(setOf(0),restored.manualTimeIndices)
        TeaClock.reset(context);assertEquals(15000L,TeaClock.read(context).remaining)
    }
    @Test fun feedbackDoesNotUndoExplicitEditAfterRewinding(){
        TeaClock.begin(context,recipe.copy(times=listOf(10,12,20)));TeaClock.prepare(context)
        assertTrue(TeaClock.next(context));TeaClock.adjust(context,5)
        assertTrue(TeaClock.previous(context));TeaClock.start(context)
        context.getSharedPreferences("clock",0).edit().putLong("deadline",System.currentTimeMillis()-1).commit()
        assertTrue(TeaClock.finishIfDue(context));TeaClock.feedback(context,1)
        assertEquals(listOf(10,17,15),TeaClock.read(context).recipe!!.times)
        assertTrue(TeaClock.next(context));assertEquals(17000L,TeaClock.read(context).remaining)
    }
}

