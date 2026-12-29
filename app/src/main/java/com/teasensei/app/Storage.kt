package com.teasensei.app

import android.app.Application
import android.content.SharedPreferences
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import org.json.JSONArray
import java.util.UUID

@Entity(tableName="entries")
data class Entry(@PrimaryKey val id:String=UUID.randomUUID().toString(),val kind:String,val title:String,val payload:String,val date:Long=System.currentTimeMillis())
@Dao interface Entries {
    @Query("SELECT * FROM entries WHERE kind != '_pending_settings' ORDER BY date DESC") fun observe():Flow<List<Entry>>
    @Query("SELECT * FROM entries WHERE kind != '_pending_settings'") suspend fun all():List<Entry>
    @Query("SELECT * FROM entries WHERE id=:id") suspend fun find(id:String):Entry?
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun put(e:Entry)
    @Query("DELETE FROM entries WHERE id=:id") suspend fun remove(id:String)
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun merge(e:List<Entry>)
}
@Database(entities=[Entry::class],version=1,exportSchema=false)
abstract class TeaDB:RoomDatabase(){abstract fun entries():Entries}

private val stringSettings=listOf("theme","font","taste","body","roast","time","liked","vessel","method","themeMusic","bitterness","signalMode","last","nightMusic","timerStyle")
private val booleanSettings=listOf("signal","vibrate","repeat","random","nightKeep","effects","reducedMotion","fullNight","dimNight","timerMusic")
internal const val PENDING_SETTINGS_ID="__teasensei_pending_settings_v1__"

/** Validate every imported setting before opening a write transaction. Unknown keys stay ignored. */
private fun readSettings(j:JSONObject):Map<String,Any> {
    val values=linkedMapOf<String,Any>()
    for(key in stringSettings)if(j.has(key)){
        val value=j.get(key);require(value is String)
        if(key=="last"&&value.isNotBlank())Recipe.read(value)
        values[key]=value
    }
    for(key in booleanSettings)if(j.has(key)){
        val value=j.get(key);require(value is Boolean);values[key]=value
    }
    if(j.has("track")){
        val value=j.get("track");require(value is Number)
        val number=value.toDouble();require(number.isFinite()&&number==value.toInt().toDouble())
        values["track"]=value.toInt()
    }
    return values
}

internal class BackupLimit:Exception()
internal fun checkBackupSize(count:Int,chars:Int) {
    if(count>10_000 || chars>8_000_000) throw BackupLimit()
}
internal class TeaStorage(private val db:TeaDB,private val prefs:SharedPreferences){
    private val dao=db.entries()
    private val importLock=Mutex()

    suspend fun export():String=importLock.withLock {
        check(applyPendingSettings())
        val rows=JSONArray()
        val entries=dao.all()
        checkBackupSize(entries.size,0)
        entries.forEach{rows.put(JSONObject().put("id",it.id).put("kind",it.kind).put("title",it.title).put("payload",it.payload).put("date",it.date))}
        val settings=JSONObject()
        (stringSettings+booleanSettings+"track").forEach{key->prefs.all[key]?.let{settings.put(key,it)}}
        JSONObject().put("version",1).put("entries",rows).put("settings",settings).toString().also{parseBackup(it)}
    }

    /** The settings outbox shares the existing Room transaction and survives process death.
     * Replaying preference writes is idempotent; the private row never enters UI or JSON exports. */
    private suspend fun applyPendingSettings():Boolean {
        val pending=dao.find(PENDING_SETTINGS_ID)?:return true
        check(pending.kind=="_pending_settings")
        val values=readSettings(JSONObject(pending.payload))
        val editor=prefs.edit()
        values.forEach{(key,value)->when(value){
            is String->editor.putString(key,value)
            is Boolean->editor.putBoolean(key,value)
            is Int->editor.putInt(key,value)
            else->error("Unsupported setting")
        }}
        if(!editor.commit())return false
        dao.remove(PENDING_SETTINGS_ID)
        return true
    }
    suspend fun recoverSettings():Boolean=importLock.withLock{applyPendingSettings()}

    /** Returns false only when Room is committed but settings still need durable replay. */
    private fun parseBackup(s:String):Pair<List<Entry>,Map<String,Any>> {
        checkBackupSize(0,s.length)
        val j=JSONObject(s);require(j.getInt("version")==1)
        val a=j.getJSONArray("entries");checkBackupSize(a.length(),s.length)
        val ids=hashSetOf<String>()
        val allowed=setOf("collection","journal","recipe","vessel","audio","favorite","playlist")
        val rows=List(a.length()){i->
            val o=a.getJSONObject(i);val kind=o.getString("kind");require(kind in allowed)
            val id=o.getString("id");require(id.isNotBlank() && id!=PENDING_SETTINGS_ID && ids.add(id))
            val payload=o.getString("payload");val data=JSONObject(payload)
            if(kind=="recipe"||kind=="journal")Recipe.read(payload)
            if(kind=="audio")require(android.net.Uri.parse(data.optString("uri")).scheme=="content")
            Entry(id,kind,o.getString("title"),payload,o.getLong("date"))
        }
        val settings=if(j.has("settings"))readSettings(j.getJSONObject("settings"))else emptyMap()
        return rows to settings
    }

    suspend fun import(s:String,replace:Boolean=false):Boolean {
        val (rows,settings)=parseBackup(s)
        return importLock.withLock{
            check(applyPendingSettings())
            db.withTransaction{
                val existing=dao.all().associateBy{it.id}
                val changes=rows.filter{row->
                    val local=existing[row.id]
                    if(local!=null && replace)require(local.kind==row.kind)
                    local==null || (replace && local!=row)
                }
                checkBackupSize(existing.size+changes.count{it.id !in existing},0)
                dao.merge(changes)
                val settings=if(replace)settings else settings.filterKeys{!prefs.contains(it)}
                if(settings.isNotEmpty())dao.put(Entry(PENDING_SETTINGS_ID,"_pending_settings","",JSONObject(settings).toString()))
            }
            try{applyPendingSettings()}
            catch(e:CancellationException){throw e}
            catch(_:Exception){false}
        }
    }

    /** One transaction and a stable ceremony ID make retries safe after rotation or process death. */
    suspend fun saveCeremony(s:ClockState,title:String,rating:Int,note:String,favorite:Boolean,stockId:String?){
        val recipe=requireNotNull(s.recipe);require(s.started>0&&rating in 1..10)
        Recipe.read(recipe.json().toString())
        val id=s.ceremonyId.ifBlank{UUID.nameUUIDFromBytes("TeaSensei ceremony:${s.started}".toByteArray(Charsets.UTF_8)).toString()}
        db.withTransaction{
            val saved=dao.find(id)
            if(saved!=null){check(saved.kind=="journal");return@withTransaction}
            val stock=stockId?.let{key->
                val entry=requireNotNull(dao.find(key))
                require(entry.kind=="collection"&&entry.title==title)
                val remaining=entry.data().optDouble("remaining",Double.NaN)
                require(remaining.isFinite()&&remaining>=recipe.grams)
                entry.copy(payload=entry.data().put("remaining",remaining.toBigDecimal().subtract(recipe.grams.toBigDecimal()).toDouble()).toString())
            }
            dao.put(Entry(id,"journal",title,recipe.json().put("rating",rating).put("note",note).put("completed",s.completed).put("duration",(System.currentTimeMillis()-s.started).coerceAtLeast(0)).toString()))
            if(favorite)dao.put(Entry("$id-favorite","recipe",title,recipe.json().toString()))
            if(stock!=null)dao.put(stock)
        }
    }
}

class TeaModel(app:Application):AndroidViewModel(app){
    val teas=app.assets.open("tea.tsv").bufferedReader().use{loadTeas(it.readLines())}
    val prefs=app.getSharedPreferences("settings",0)
    private val db=Room.databaseBuilder(app,TeaDB::class.java,"tea.db").build()
    private val dao=db.entries()
    private val storage=TeaStorage(db,prefs)
    internal val updater=AppUpdater(app,viewModelScope)
    val storageReady=MutableStateFlow(false)
    val storageError=MutableStateFlow(false)
    val entries=dao.observe().stateIn(viewModelScope,SharingStarted.Eagerly,emptyList())
    init{restoreStorage()}
    fun restoreStorage()=viewModelScope.launch{
        storageError.value=false
        try{storageReady.value=withContext(Dispatchers.IO){storage.recoverSettings()};storageError.value=!storageReady.value}
        catch(e:CancellationException){throw e}
        catch(_:Exception){storageError.value=true}
    }
    fun save(kind:String,title:String,payload:JSONObject,id:String=UUID.randomUUID().toString())=viewModelScope.launch{dao.put(Entry(id,kind,title,payload.toString()))}
    fun delete(e:Entry)=viewModelScope.launch{dao.remove(e.id)}
    suspend fun export():String=withContext(Dispatchers.IO){storage.export()}
    suspend fun import(s:String,replace:Boolean=false):Boolean=viewModelScope.async(Dispatchers.IO){
        storage.import(s,replace).also{if(!it){storageReady.value=false;storageError.value=true}}
    }.await()
    suspend fun saveCeremony(s:ClockState,rating:Int,note:String,favorite:Boolean,stockId:String?)=
        storage.saveCeremony(s,teas[requireNotNull(s.recipe).teaId].name,rating,note,favorite,stockId)
}
fun Entry.data()=JSONObject(payload)
