package com.teasensei.app
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.json.JSONArray
import java.util.UUID

@Entity(tableName="entries")
data class Entry(@PrimaryKey val id:String=UUID.randomUUID().toString(),val kind:String,val title:String,val payload:String,val date:Long=System.currentTimeMillis())
@Dao interface Entries {
    @Query("SELECT * FROM entries ORDER BY date DESC") fun observe():Flow<List<Entry>>
    @Query("SELECT * FROM entries") suspend fun all():List<Entry>
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun put(e:Entry)
    @Query("DELETE FROM entries WHERE id=:id") suspend fun remove(id:String)
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun merge(e:List<Entry>)
}
@Database(entities=[Entry::class],version=1,exportSchema=false)
abstract class TeaDB:RoomDatabase(){abstract fun entries():Entries}
class TeaModel(app:Application):AndroidViewModel(app){
    val teas=app.assets.open("tea.tsv").bufferedReader().use{loadTeas(it.readLines())}
    val prefs=app.getSharedPreferences("settings",0)
    private val dao=Room.databaseBuilder(app,TeaDB::class.java,"tea.db").build().entries()
    val entries=dao.observe().stateIn(viewModelScope,SharingStarted.Eagerly,emptyList())
    fun save(kind:String,title:String,payload:JSONObject,id:String=UUID.randomUUID().toString())=viewModelScope.launch{dao.put(Entry(id,kind,title,payload.toString()))}
    fun delete(e:Entry)=viewModelScope.launch{dao.remove(e.id)}
    suspend fun export():String {
        val a=JSONArray(); dao.all().forEach{a.put(JSONObject().put("id",it.id).put("kind",it.kind).put("title",it.title).put("payload",it.payload).put("date",it.date))}
        val settings=JSONObject(); listOf("theme","font","taste","body","roast","time","liked","vessel","method","signal","vibrate","track","repeat","random","nightKeep","themeMusic","effects","reducedMotion","fullNight","dimNight","bitterness","signalMode","last","nightMusic","timerStyle").forEach{ k->prefs.all[k]?.let{settings.put(k,it)} }
        return JSONObject().put("version",1).put("entries",a).put("settings",settings).toString(2)
    }
    suspend fun import(s:String){
        require(s.length<=8_000_000);val j=JSONObject(s);require(j.getInt("version")==1)
        val a=j.getJSONArray("entries");require(a.length()<=10000)
        val allowed=setOf("collection","journal","recipe","vessel","audio","favorite","playlist")
        val rows=List(a.length()){ i->val o=a.getJSONObject(i);val kind=o.getString("kind");require(kind in allowed);val payload=o.getString("payload");val data=JSONObject(payload);if(kind=="recipe"||kind=="journal")Recipe.read(payload);if(kind=="audio")require(android.net.Uri.parse(data.optString("uri")).scheme=="content");Entry(o.getString("id"),kind,o.getString("title"),payload,o.getLong("date"))}
        dao.merge(rows)
        val settings=j.optJSONObject("settings")?:return
        val e=prefs.edit(); listOf("theme","font","taste","body","roast","time","liked","vessel","method","themeMusic","bitterness","signalMode","last","nightMusic","timerStyle").forEach{if(settings.has(it)) e.putString(it,settings.getString(it))}
        listOf("signal","vibrate","repeat","random","nightKeep","effects","reducedMotion","fullNight","dimNight").forEach{if(settings.has(it))e.putBoolean(it,settings.getBoolean(it))}
        if(settings.has("track"))e.putInt("track",settings.getInt("track"));e.apply()
    }
}
fun Entry.data()=JSONObject(payload)
