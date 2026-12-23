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
}
