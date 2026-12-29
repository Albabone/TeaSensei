package com.teasensei.app
import org.junit.Assert.*
import org.junit.Test
import java.io.File
class BrewTest {
    private val teas=loadTeas(File("src/main/assets/tea.tsv").readLines())
    private val dhp=teas.first{it.name=="Да Хун Пао"}
    @Test fun stableLegacyIds(){
        assertEquals("Шу пуэр|Шэн пуэр|Выдержанный шу|Молодой шэн|Выдержанный шэн|Гун Тин|Бин Дао|Ча Гао (смола пуэра)|Да Хун Пао|Жоу Гуй|Шуй Сянь|Лао Цун Шуй Сянь|Те Гуань Инь|Дун Дин|ГАБА-улун|Фэн Хуан Дан Цун|Я Ши Сян|Ми Лань Сян|Алишань|Дун Фан Мэй Жэнь|Цзинь Сюань|Бао Чжун|Лишань|Те Ло Хань|Бай Цзи Гуань|Дянь Хун|Цзинь Цзюнь Мэй|Ци Мэнь Хун Ча|Чжэн Шань Сяо Чжун|Ин Дэ Хун Ча|Жи Юэ Тань|Лун Цзин|Би Ло Чунь|Хуан Шань Мао Фэн|Тай Пин Хоу Куй|Лю Ань Гуа Пянь|Синь Ян Мао Цзянь|Эмэй Чжу Е Цин|Жасминовый чай|Бай Хао Инь Чжэнь|Бай Му Дань|Шоу Мэй|Гун Мэй|Юэ Гуан Бай|Цзюнь Шань Инь Чжэнь|Мэн Дин Хуан Я|Хо Шань Хуан Я|Лю Бао|Фу Чжуань|Цянь Лян Ча|Тянь Цзянь|Цзин Вэй Фу Ча".split('|'),teas.take(52).map{it.name})
    }
    @Test fun backupBoundaries(){
        checkBackupSize(10000,8000000)
        assertTrue(runCatching{checkBackupSize(10001,1)}.isFailure)
        assertTrue(runCatching{checkBackupSize(1,8000001)}.isFailure)
    }
    @Test fun editsSurviveChanges(){
        for(m in listOf(Method.POT,Method.THERMOS,Method.GONGFU)){
            val r=Brew.calculate(dhp,m,300).copy(grams=3.7,temp=85,times=listOf(240),autoPours=false)
            val n=Brew.revise(dhp,r,500,Strength.RICH,false)
            assertEquals(85,n.temp);assertEquals(3.7,n.grams,0.001);assertEquals(r.times,n.times)
        }
        val custom=Brew.calculate(dhp,Method.GONGFU,120).copy(autoPours=false,times=listOf(10,1,2,55,60,65,75,97),manualSeconds=setOf(3))
        assertEquals(custom,Brew.selectPourCount(dhp,Brew.selectPourCount(dhp,custom,4),8))
        assertEquals(listOf(10,1,2,55),Brew.adapt(custom,0,1).times.take(4))
    }
    @Test fun catalog(){assertTrue(teas.size>=50);assertEquals(teas.size,teas.map{it.name}.distinct().size);assertTrue(teas.all{it.pours.isNotEmpty()&&it.temp in 70..100})}
    @Test fun gongfu(){val r=Brew.calculate(dhp,Method.GONGFU,120);assertEquals(7.2,r.grams,0.001);assertEquals(96,r.temp);assertEquals(listOf(10,12,15,20,30,45,65,90),r.times)}
    @Test fun adaptiveNativeProfilesStayExact(){
        for(tea in teas.filter{it.category!="Концентрат"}){
            for(water in listOf(50,120,600)){
                val base=Brew.calculate(tea,Method.GONGFU,water)
                assertTrue(base.autoPours)
                assertEquals(tea.pours,Brew.recommendedPours(tea,base))
                assertEquals(base,Brew.useRecommendation(tea,base))
            }
        }
    }
    @Test fun adaptiveDifferentCountsAreNotTruncated(){
        val base=Brew.calculate(dhp,Method.GONGFU,120)
        val four=Brew.selectPourCount(dhp,base,4)
        val six=Brew.selectPourCount(dhp,four,6)
        assertEquals(4,four.times.size);assertEquals(6,six.times.size)
        assertNotEquals(base.times.take(4),four.times);assertNotEquals(base.times.take(6),six.times)
        assertEquals(base.times,Brew.selectPourCount(dhp,four,8).times)
        assertEquals(base.times,Brew.selectPourCount(dhp,six,8).times)
        assertEquals(six.times,Brew.selectPourCount(dhp,base,6).times)
        assertTrue(four.times.last()<base.times.last())
        assertTrue(four.times.sum()<base.times.sum())
    }
    @Test fun adaptiveBoundsAndTeaSpecificProfiles(){
        for(tea in teas.filter{it.category!="Концентрат"}){
            val base=Brew.calculate(tea,Method.GONGFU,120)
            for(count in 1..Brew.MAX_POURS){
                val p=Brew.recommendedPours(tea,base,count)
                assertEquals(count,p.size);assertTrue(p.all{it in 1..3600})
            }
            assertEquals(1,Brew.recommendedPours(tea,base,0).size)
            assertEquals(Brew.MAX_POURS,Brew.recommendedPours(tea,base,100).size)
        }
        val green=teas.first{it.name=="Лун Цзин"}
        assertNotEquals(Brew.recommendedPours(dhp,Brew.calculate(dhp,Method.GONGFU,120),4),Brew.recommendedPours(green,Brew.calculate(green,Method.GONGFU,120),4))
    }
    @Test fun adaptiveDoseTemperatureAndManualPreservation(){
        val base=Brew.selectPourCount(dhp,Brew.calculate(dhp,Method.GONGFU,120),4)
        val colder=Brew.refreshRecommendation(dhp,base.copy(temp=base.temp-10))
        val strongerDose=Brew.refreshRecommendation(dhp,base.copy(grams=base.grams*1.5))
        assertTrue(colder.times.sum()>base.times.sum())
        assertTrue(strongerDose.times.sum()<base.times.sum())
        val manual=base.copy(times=listOf(9,13,21,34),autoPours=false)
        assertEquals(manual.times,Brew.refreshRecommendation(dhp,manual.copy(temp=70,grams=4.0)).times)
        assertEquals(listOf(9,13),Brew.selectPourCount(dhp,manual,2).times)
        assertEquals(manual.times,Brew.selectPourCount(dhp,manual,4).times)
        assertEquals(base,Brew.useRecommendation(dhp,manual))
        assertFalse(Brew.adapt(base,0,1).autoPours)
        assertEquals(base,Brew.adapt(base,0,0))
        val pot=Brew.calculate(dhp,Method.POT,300)
        assertEquals(pot,Brew.selectPourCount(dhp,pot,4))
    }
    @Test fun customPourCount(){
        val times=listOf(8,12,17,25,40,60)
        assertEquals(listOf(8,12,17,25),Brew.withPourCount(times,4))
        assertEquals(times,Brew.withPourCount(times,6))
        assertEquals(listOf(8,12,17,25,40,60,65,70),Brew.withPourCount(times,8))
        assertEquals(1,Brew.withPourCount(times,0).size)
        assertEquals(Brew.MAX_POURS,Brew.withPourCount(times,100).size)
        assertEquals(listOf(3599,3600,3600),Brew.withPourCount(listOf(3599),3))
    }
    @Test fun previousPourRewindsAndRestoresCustomDuration(){
        val r=Brew.calculate(dhp,Method.GONGFU,120).copy(times=listOf(8,12,17,25))
        val s=ClockState(r,2,17000,0,100,2,false)
        val back=s.previous()!!
        assertEquals(1,back.index);assertEquals(12000L,back.remaining)
        assertEquals(r,back.recipe);assertFalse(back.running);assertFalse(back.finished)
        assertEquals(1,back.completed);assertEquals(setOf(0),back.completedIndices)
        val repeat=back.copy(deadline=10000).complete(10000)
        assertEquals(2,repeat.completed)
        assertEquals(CeremonyPhase.POURING,repeat.phase(10000))
    }
    @Test fun previousPourBoundariesAndSkippedSteps(){
        val r=Brew.calculate(dhp,Method.GONGFU,120)
        val s=ClockState(r,3,0,0,100,2,true,finishedAt=10000,completedIndices=setOf(0,3))
        val back=s.previous()!!
        assertEquals(2,back.index);assertEquals(1,back.completed)
        assertEquals(setOf(0),back.completedIndices);assertEquals(0L,back.finishedAt)
        assertNull(s.copy(deadline=15000).previous())
        assertNull(s.copy(index=0).previous())
        assertNull(s.copy(recipe=r.copy(method=Method.POT)).previous())
        assertNotNull(s.copy(finished=false,paused=true).previous())
    }
    @Test fun strength(){assertTrue(Brew.calculate(dhp,Method.GONGFU,120,Strength.SOFT).grams<Brew.calculate(dhp,Method.GONGFU,120,Strength.RICH).grams)}
    @Test fun distinctTeas(){val green=teas.first{it.name=="Лун Цзин"};assertNotEquals(Brew.calculate(green,Method.GONGFU,120).times,Brew.calculate(dhp,Method.GONGFU,120).times)}
    @Test fun thermos(){val a=Brew.calculate(dhp,Method.THERMOS,1000,basket=true);val b=Brew.calculate(dhp,Method.THERMOS,1000,basket=false);assertTrue(a.grams>b.grams);assertTrue(a.temp>b.temp);assertEquals(1,a.times.size)}
    @Test fun limits(){assertEquals(2000,Brew.calculate(dhp,Method.THERMOS,5000).water);assertEquals(100,Brew.calculate(dhp,Method.POT,1).water)}
    @Test fun resin(){val t=teas.first{it.category=="Концентрат"};assertEquals(0.0,Brew.calculate(t,Method.RESIN,500).grams,0.001);assertEquals(.7,Brew.calculate(t,Method.RESIN,500,Strength.RICH,.7).grams,0.001)}
    @Test fun feedback(){val r=Brew.calculate(dhp,Method.GONGFU,120);val a=Brew.adapt(r,0,1);assertEquals(r.times.first(),a.times.first());assertTrue(a.times[1]<r.times[1]);assertTrue(Brew.adapt(r,0,-1).times[1]>r.times[1])}
    @Test fun timer(){val r=Brew.calculate(dhp,Method.GONGFU,120);val s=ClockState(r,0,10000,15000,0,0,false);assertEquals(5000L,s.left(10000));assertEquals(0L,s.left(16000));assertEquals(10000L,s.copy(deadline=0).left(16000))}
    @Test fun ceremonyPhases(){val r=Brew.calculate(dhp,Method.GONGFU,120);val s=ClockState(r,0,10000,0,100,0,false,prepared=false);assertEquals(CeremonyPhase.PREPARING,s.phase(100));assertEquals(CeremonyPhase.IDLE,s.copy(prepared=true).phase(100));assertEquals(CeremonyPhase.BREWING,s.copy(deadline=10000).phase(100));assertEquals(CeremonyPhase.PAUSED,s.copy(prepared=true,paused=true).phase(100))}
    @Test fun completionCountAndNoReplay(){val r=Brew.calculate(dhp,Method.GONGFU,120);val s=ClockState(r,3,10000,10000,100,1,false);assertEquals(s,s.complete(9999));val completed=s.complete(10000);assertEquals(2,completed.completed);assertEquals(CeremonyPhase.POURING,completed.phase(10500));assertEquals(CeremonyPhase.COMPLETED,completed.phase(13000));assertEquals(completed,completed.complete(13000));assertEquals(0L,completed.left(13000))}
    @Test fun lateAlarmDoesNotReplayPour(){val r=Brew.calculate(dhp,Method.GONGFU,120);val s=ClockState(r,0,10000,10000,100,0,false);assertEquals(CeremonyPhase.COMPLETED,s.complete(20000).phase(20000))}
    @Test fun livingPourPose(){val start=pourPose(0f);val middle=pourPose(.55f);val end=pourPose(1f);assertEquals(0f,start.lift,.001f);assertEquals(0f,start.flow,.001f);assertEquals(0f,start.fill,.001f);assertTrue(middle.lift>.9f&&middle.tilt>.9f&&middle.flow>.9f);assertTrue(middle.fill in .01f.. .99f);assertEquals(0f,end.lift,.001f);assertEquals(0f,end.tilt,.001f);assertEquals(0f,end.flow,.001f);assertEquals(1f,end.fill,.001f)}
    @Test fun fluidDoesNotStartBeforeLift(){for(i in 0..29)assertEquals(0f,pourPose(i/100f).flow,.0001f);assertTrue(pourPose(.86f).tear in 0f..1f);assertEquals(0f,pourPose(.95f).flow,.0001f)}
    @Test fun fillMonotonicAndFinite(){var previous=0f;for(i in 0..1000){val a=pourPose(i/1000f);assertTrue(a.fill>=previous);assertTrue(listOf(a.lift,a.tilt,a.flow,a.fill).all{it.isFinite()&&it in 0f..1f});previous=a.fill}}
    @Test fun newPourWindowStillUsesDeadline(){val r=Brew.calculate(dhp,Method.GONGFU,120);val s=ClockState(r,0,1000,15000,0,0,false).complete(15000);assertEquals(CeremonyPhase.POURING,s.phase(15000+POUR_DURATION_MS-1));assertEquals(CeremonyPhase.COMPLETED,s.phase(15000+POUR_DURATION_MS));assertEquals(1,s.completed)}
    @Test fun zenTimerFormatting(){assertEquals("00:15",timerText(15));assertEquals("01:00",timerText(60));assertEquals("60:00",timerText(3600));assertEquals("00:00",timerText(-1))}
    @Test fun zenStylePersistenceFallback(){assertEquals(TimerStyle.GRADIENT,TimerStyle.from(null));assertEquals(TimerStyle.GRADIENT,TimerStyle.from("bad"));assertEquals(TimerStyle.IMMERSION,TimerStyle.from("IMMERSION"))}
    @Test fun runningTimeEditPersistsPlannedDurationRatherThanRemainingTime(){
        val r=Brew.calculate(dhp,Method.GONGFU,120).copy(times=listOf(10,12))
        val running=ClockState(r,0,10000,15000,0,0,false)
        val edited=running.adjusted(5,10000)
        assertEquals(10000L,edited.left(10000));assertEquals(20000L,edited.deadline)
        assertEquals(listOf(15,12),edited.recipe!!.times)
        val next=edited.complete(20000).copy(index=1,remaining=12000,finished=false)
        assertEquals(15000L,next.previous()!!.remaining)
    }
}

