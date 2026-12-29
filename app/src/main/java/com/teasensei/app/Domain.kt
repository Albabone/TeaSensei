package com.teasensei.app
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.math.abs
import org.json.JSONObject
import org.json.JSONArray

data class Tea(val id:Int,val name:String,val chinese:String,val pinyin:String,val category:String,val region:String,val taste:String,val astringency:Int,val body:Int,val roast:String,val temp:Int,val grams:Double,val pours:List<Int>,val potSeconds:Int,val fact:String) {
    val storage:String get()=if(category=="Пуэр"||category=="Тёмный") "Сухое чистое место без посторонних запахов и прямого света; избегать сырости и конденсата." else "Герметичная непрозрачная упаковка, прохлада и сухость; вдали от запахов."
    val caffeine:String get()="Содержит кофеин. Его количество зависит от сырья, партии, массы и экстракции; точное значение без анализа неизвестно."
}
enum class Method(val title:String,val min:Int,val max:Int,val defaultWater:Int) { GONGFU("Проливы",50,600,120), POT("Чайник",100,1500,500), THERMOS("Термос",250,2000,1000), RESIN("Смола",100,2000,500) }
enum class Strength(val title:String,val factor:Double){ SOFT("Мягкий",.8), BALANCED("Сбалансированный",1.0), RICH("Насыщенный",1.2) }
data class Recipe(val teaId:Int,val method:Method,val water:Int,val grams:Double,val temp:Int,val times:List<Int>,val str:Strength=Strength.BALANCED,val basket:Boolean=true,val autoPours:Boolean=false,
    val manualDose:Boolean=false, val manualHeat:Boolean=false,
    val manualSeconds:Set<Int> = emptySet(), val hiddenTimes:List<Int> = emptyList()) {
    fun json()=JSONObject().put("tea",teaId).put("method",method.name).put("water",water).put("grams",grams).put("temp",temp).put("times",JSONArray(times)).put("strength",str.name).put("basket",basket).put("autoPours",autoPours)
        .put("manualDose",manualDose).put("manualHeat",manualHeat)
        .put("manualSeconds",JSONArray(manualSeconds.toList())).put("hiddenTimes",JSONArray(hiddenTimes))
    companion object { fun read(s:String):Recipe { val j=JSONObject(s); val a=j.getJSONArray("times"); val method=Method.valueOf(j.getString("method"));val r=Recipe(j.getInt("tea"),method,j.getInt("water"),j.getDouble("grams"),j.getInt("temp"),List(a.length()){a.getInt(it)},Strength.valueOf(j.optString("strength","BALANCED")),j.optBoolean("basket",true),j.optBoolean("autoPours",false));require(r.teaId in 0..51&&r.water in method.min..method.max&&r.grams.isFinite()&&r.grams in 0.0..200.0&&r.temp in 50..100&&r.times.size in 1..30&&r.times.all{it in 1..3600});fun numbers(key:String):List<Int>{
            val values=j.optJSONArray(key)?:return emptyList()
            require(values.length()<=30)
            return List(values.length()){values.getInt(it)}
        }
        val tail=numbers("hiddenTimes")
        val edited=numbers("manualSeconds")
        require(tail.size+r.times.size<=30 && tail.all{it in 1..3600})
        require(edited.all{it in 0 until r.times.size+tail.size})
        return r.copy(manualDose=j.optBoolean("manualDose"),manualHeat=j.optBoolean("manualHeat"),
            manualSeconds=edited.toSet(),hiddenTimes=tail)
    } }
}
object Brew {
    /** Retain the selected durations and suggest a duration for each additional pour. */
    const val MAX_POURS = 30
    fun withPourCount(times:List<Int>,count:Int):List<Int> {
        require(times.isNotEmpty())
        val target=count.coerceIn(1,MAX_POURS)
        return List(target){i->if(i<times.size)times[i] else (times.last()+(i-times.lastIndex)*5).coerceIn(1,3600)}
    }
    /**
     * A conservative starting point based on the tea's existing catalogue profile.
     * Fewer infusions sample later points on that profile without forcing the longest
     * exhaustion steep. More infusions spread the same profile across more steps.
     * The temperature and dose factors are bounded taste heuristics, not extraction physics.
     */
    fun recommendedPours(t:Tea,r:Recipe,count:Int=r.times.size):List<Int> {
        require(r.method==Method.GONGFU&&r.teaId==t.id&&t.pours.isNotEmpty())
        val target=count.coerceIn(1,MAX_POURS)
        val native=t.pours
        val last=native.lastIndex.toDouble()
        val end=if(target<native.size)last*(0.65+0.35*target.toDouble()/native.size) else last
        // Typical dose already includes the chosen strength; do not cancel that choice.
        val expected=(t.grams*r.water/100.0*r.str.factor*10).roundToInt()/10.0
        val doseFactor=if(expected<=0.0||abs(r.grams-expected)<.051)1.0 else
            (1.0/sqrt((r.grams/expected).coerceIn(.5,2.0))).coerceIn(.8,1.25)
        val tempFactor=(1+(t.temp-r.temp)*.012).coerceIn(.8,1.25)
        val factor=(doseFactor*tempFactor).coerceIn(.7,1.4)
        return List(target){i->
            val pos=if(target==1)minOf(2.0,end) else end*i/(target-1)
            val lo=pos.toInt().coerceIn(0,native.lastIndex)
            val hi=(lo+1).coerceAtMost(native.lastIndex)
            val seconds=native[lo]+(native[hi]-native[lo])*(pos-lo)
            (seconds*factor).roundToInt().coerceIn(1,3600)
        }
    }
    fun useRecommendation(t:Tea,r:Recipe,count:Int=r.times.size):Recipe =
        if(r.method==Method.GONGFU)r.copy(times=recommendedPours(t,r,count),autoPours=true,manualSeconds=emptySet(),hiddenTimes=emptyList()) else r
    fun refreshRecommendation(t:Tea,r:Recipe):Recipe =
        if(r.method==Method.GONGFU&&r.autoPours)useRecommendation(t,r) else r
    fun selectPourCount(t:Tea,r:Recipe,count:Int):Recipe {
        if(r.method!=Method.GONGFU)return r
        if(r.autoPours)return useRecommendation(t,r,count)
        val all=r.times+r.hiddenTimes
        val selected=withPourCount(all,count)
        return r.copy(times=selected,hiddenTimes=all.drop(selected.size))
    }
    fun revise(t:Tea,r:Recipe,water:Int=r.water,strength:Strength=r.str,basket:Boolean=r.basket):Recipe {
        val old=calculate(t,r.method,r.water,r.str,r.grams,r.basket)
        val next=calculate(t,r.method,water,strength,r.grams,basket)
        // v1 backups have no edit flags. Preserve deviations from the original defaults.
        val dose=r.manualDose || r.grams!=old.grams
        val heat=r.manualHeat || r.temp!=old.temp
        val timed=r.manualSeconds.isNotEmpty() || r.times!=old.times
        return refreshRecommendation(t,r.copy(water=next.water,str=strength,basket=basket,
            manualDose=dose,manualHeat=heat,grams=if(dose)r.grams else next.grams,
            temp=if(heat)r.temp else next.temp,
            times=if(timed || r.method==Method.GONGFU)r.times else next.times))
    }
    fun calculate(t:Tea, m:Method, water:Int, strength:Strength=Strength.BALANCED, resin:Double=0.0, basket:Boolean=true):Recipe {
        val mode=if(t.category=="Концентрат") Method.RESIN else m
        val w=water.coerceIn(mode.min,mode.max)
        val g=when(mode) {
            Method.GONGFU -> t.grams*w/100
            Method.POT -> (if(t.category in listOf("Зелёный","Жёлтый","Ароматизированный")) 1.1 else if(t.category=="Белый") 1.3 else 1.25)*w/100
            Method.THERMOS -> (if(basket) .85 else .45)*w/100
            Method.RESIN -> resin
        }
        val grams=if(mode==Method.RESIN) resin.coerceAtLeast(0.0) else (g*strength.factor*10).roundToInt()/10.0
        val time=when(mode){
            Method.GONGFU -> t.pours
            Method.POT -> listOf(t.potSeconds)
            Method.THERMOS -> listOf(if(basket) (t.potSeconds*1.5).roundToInt() else 300)
            Method.RESIN -> listOf(45)
        }
        val temp=if(mode==Method.THERMOS&&!basket) (t.temp-5).coerceAtLeast(70) else t.temp
        return Recipe(t.id,mode,w,grams,temp,time,strength,basket,autoPours=mode==Method.GONGFU)
    }
    fun adapt(r:Recipe,index:Int,feedback:Int):Recipe {
        if(feedback==0||index>=r.times.lastIndex)return r
        val factor=when(feedback){-1->1.2;1->.75;else->1.0}
        val times=r.times.mapIndexed { i,v -> if(i>index && i !in r.manualSeconds) (v*factor).roundToInt().coerceIn(1,3600) else v }
        return if(times==r.times)r else r.copy(times=times,autoPours=false)
    }
}
fun loadTeas(lines:List<String>)=lines.filter{it.isNotBlank()}.mapIndexed { i,line ->
    val p=line.split("|");Tea(i,p[0],p[1],p[2],p[3],p[4],p[5],p[6].toInt(),p[7].toInt(),p[8],p[9].toInt(),p[10].toDouble(),p[11].split(",").map{it.toInt()},p[12].toInt(),p[13])
}
