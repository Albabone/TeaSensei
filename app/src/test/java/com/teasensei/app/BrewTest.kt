package com.teasensei.app
import org.junit.Assert.*
import org.junit.Test
import java.io.File
class BrewTest {
    private val teas=loadTeas(File("src/main/assets/tea.tsv").readLines())
    private val dhp=teas.first{it.name=="Да Хун Пао"}
    @Test fun catalog(){assertTrue(teas.size>=50);assertEquals(teas.size,teas.map{it.name}.distinct().size);assertTrue(teas.all{it.pours.isNotEmpty()&&it.temp in 70..100})}
    @Test fun gongfu(){val r=Brew.calculate(dhp,Method.GONGFU,120);assertEquals(7.2,r.grams,0.001);assertEquals(96,r.temp);assertEquals(listOf(10,12,15,20,30,45,65,90),r.times)}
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
}
