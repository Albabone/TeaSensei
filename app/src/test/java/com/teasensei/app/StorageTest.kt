package com.teasensei.app

import android.app.Application
import android.content.SharedPreferences
import androidx.room.Room
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[29])
class StorageTest {
    private lateinit var context:Application
    private lateinit var db:TeaDB
    private lateinit var prefs:SharedPreferences
    private lateinit var storage:TeaStorage
    private val recipe=Recipe(8,Method.GONGFU,120,7.2,96,listOf(10,12,15,20))
    private val session=ClockState(recipe,1,0,0,1234567,2,true,finishedAt=1234580)
    private val stock=Entry("stock","collection","Да Хун Пао",JSONObject().put("remaining",20.0).put("maker","Тест").toString(),42)

    @Before fun setup(){
        context=RuntimeEnvironment.getApplication()
        context.deleteDatabase("storage-test.db")
        prefs=context.getSharedPreferences("settings",0)
        prefs.edit().clear().putString("theme","Светлая").commit()
        db=openDatabase();storage=TeaStorage(db,prefs)
    }
    private fun openDatabase()=Room.databaseBuilder(context,TeaDB::class.java,"storage-test.db").allowMainThreadQueries().build()
    @After fun close(){db.close();context.deleteDatabase("storage-test.db")}
    private fun backup(rows:List<Entry>,settings:JSONObject?=JSONObject()):String {
        val entries=JSONArray()
        rows.forEach{entries.put(JSONObject().put("id",it.id).put("kind",it.kind).put("title",it.title).put("payload",it.payload).put("date",it.date))}
        return JSONObject().put("version",1).put("entries",entries).apply{if(settings!=null)put("settings",settings)}.toString()
    }
    private suspend fun fails(block:suspend ()->Unit){
        var failed=false
        try{block()}catch(_:Exception){failed=true}
        assertTrue("Expected operation to fail",failed)
    }
    private fun reject(kind:String){
        db.openHelper.writableDatabase.execSQL("CREATE TRIGGER reject_write BEFORE INSERT ON entries WHEN NEW.kind = '$kind' BEGIN SELECT RAISE(ABORT, 'injected disk write failure'); END")
    }

    @Test fun safeMergeAndDuplicateIds()=runBlocking{
        db.entries().put(stock)
        val changed=stock.copy(title="Старая пачка")
        val fresh=stock.copy(id="fresh")
        fails{storage.import(backup(listOf(changed,changed,fresh)),replace=true)}
        assertNull(db.entries().find("fresh"))
        assertTrue(storage.import(backup(listOf(changed,fresh),JSONObject().put("theme","AMOLED"))))
        assertEquals(stock,db.entries().find(stock.id))
        assertEquals(fresh,db.entries().find("fresh"))
        assertEquals("Светлая",prefs.getString("theme",null))
    }
    @Test fun hiddenStepsSurviveRecipeJson(){
        val custom=recipe.copy(manualSeconds=setOf(3),manualHeat=true)
        val tea=loadTeas(java.io.File("src/main/assets/tea.tsv").readLines())[8]
        val small=Brew.selectPourCount(tea,custom,2)
        assertEquals(custom,Brew.selectPourCount(tea,Recipe.read(small.json().toString()),4))
    }
    @Test fun everySettingIsValidatedBeforeReplacingRows()=runBlocking{
        db.entries().put(stock)
        val invalid=listOf(JSONObject().put("signal","yes"),JSONObject().put("track","two"),JSONObject().put("theme",5),JSONObject().put("last","bad recipe"),JSONObject().put("timerMusic",1))
        for(settings in invalid){
            fails{storage.import(backup(listOf(stock.copy(title="Replacement")),settings))}
            assertEquals(stock,db.entries().find(stock.id))
            assertEquals("Светлая",prefs.getString("theme",null))
            assertNull(db.entries().find(PENDING_SETTINGS_ID))
        }
    }
    @Test fun invalidSettingsObjectOrLaterRowDoesNotWriteAnything()=runBlocking{
        val badSettings=JSONObject(backup(listOf(stock))).put("settings",JSONArray())
        fails{storage.import(badSettings.toString())}
        fails{storage.import(backup(listOf(stock,stock.copy(id="bad",kind="recipe",payload="{}"))))}
        assertTrue(db.entries().all().isEmpty())
    }
    @Test fun legacyBackupMergesByIdAndPreservesUnrelatedRows()=runBlocking{
        val other=stock.copy(id="other",title="Другой чай")
        db.entries().merge(listOf(stock,other))
        val replacement=stock.copy(payload=JSONObject().put("remaining",30.0).toString())
        assertTrue(storage.import(backup(listOf(replacement),null),replace=true))
        assertEquals(replacement,db.entries().find("stock"))
        assertEquals(other,db.entries().find("other"))
        assertFalse(prefs.getBoolean("timerMusic",false))
    }
    @Test fun transactionFailureRollsBackRowsAndSettings()=runBlocking{
        db.entries().put(stock);reject("_pending_settings")
        fails{storage.import(backup(listOf(stock.copy(title="Replacement")),JSONObject().put("theme","AMOLED")),replace=true)}
        assertEquals(stock,db.entries().find(stock.id))
        assertEquals("Светлая",prefs.getString("theme",null))
        assertNull(db.entries().find(PENDING_SETTINGS_ID))
    }
    @Test fun failedPreferenceWriteSurvivesDatabaseReopenAndCanBeReplayed()=runBlocking{
        val failing=FailingPreferences(prefs)
        val interrupted=TeaStorage(db,failing)
        assertFalse(interrupted.import(backup(listOf(stock),JSONObject().put("theme","AMOLED").put("timerMusic",true)),replace=true))
        assertNotNull(db.entries().find(PENDING_SETTINGS_ID))
        assertEquals(listOf(stock),db.entries().all())
        assertEquals(listOf(stock),db.entries().observe().first())
        fails{interrupted.export()}
        db.close();db=openDatabase();storage=TeaStorage(db,prefs)
        assertTrue(storage.recoverSettings())
        assertTrue(storage.recoverSettings())
        assertEquals("AMOLED",prefs.getString("theme",null));assertTrue(prefs.getBoolean("timerMusic",false))
        assertNull(db.entries().find(PENDING_SETTINGS_ID))
        assertEquals(1,JSONObject(storage.export()).getJSONArray("entries").length())
    }
    @Test fun replayAfterPreferencesCommitIsHarmless()=runBlocking{
        val settings=JSONObject().put("theme","AMOLED").put("timerMusic",true)
        db.entries().put(Entry(PENDING_SETTINGS_ID,"_pending_settings","",settings.toString()))
        prefs.edit().putString("theme","AMOLED").putBoolean("timerMusic",true).commit()
        assertTrue(storage.recoverSettings());assertNull(db.entries().find(PENDING_SETTINGS_ID))
        assertTrue(prefs.getBoolean("timerMusic",false));assertTrue(db.entries().all().isEmpty())
    }
    @Test fun privateRecoveryRowCannotBeOverwrittenThroughBackup()=runBlocking{
        fails{storage.import(backup(listOf(stock.copy(id=PENDING_SETTINGS_ID))))}
        assertTrue(db.entries().all().isEmpty())
    }
    @Test fun versionOneBackupRoundTripsManualRecipesAndMusicChoice()=runBlocking{
        val oldJson=recipe.json().apply{remove("autoPours")}.toString()
        val row=Entry("recipe","recipe","Да Хун Пао",oldJson,10)
        assertTrue(storage.import(backup(listOf(row),JSONObject().put("timerMusic",true).put("track",3))))
        val exported=storage.export()
        assertEquals(1,JSONObject(exported).getInt("version"))
        assertTrue(JSONObject(exported).getJSONObject("settings").getBoolean("timerMusic"))
        assertFalse(Recipe.read(db.entries().find("recipe")!!.payload).autoPours)
        assertTrue(storage.import(exported));assertEquals(1,db.entries().all().size)
    }
    @Test fun ceremonySavesJournalFavoriteAndStockTogether()=runBlocking{
        db.entries().put(stock)
        storage.saveCeremony(session,stock.title,9,"Мягкий вкус",true,stock.id)
        val rows=db.entries().all()
        val journal=rows.single{it.kind=="journal"}
        assertEquals(9,journal.data().getInt("rating"));assertEquals("Мягкий вкус",journal.data().getString("note"))
        assertEquals(2,journal.data().getInt("completed"));assertEquals(recipe,Recipe.read(journal.payload))
        assertEquals(recipe,Recipe.read(rows.single{it.kind=="recipe"}.payload))
        assertEquals(12.8,db.entries().find(stock.id)!!.data().getDouble("remaining"),.001)
    }
    @Test fun failedStockWriteRollsBackJournalAndFavoriteAndAllowsRetry()=runBlocking{
        db.entries().put(stock);reject("collection")
        TeaClock.begin(context,recipe)
        val active=TeaClock.read(context)
        fails{storage.saveCeremony(active,stock.title,8,"",true,stock.id)}
        assertEquals(listOf(stock),db.entries().all())
        assertEquals(active,TeaClock.read(context))
        db.openHelper.writableDatabase.execSQL("DROP TRIGGER reject_write")
        storage.saveCeremony(active,stock.title,8,"",true,stock.id)
        assertEquals(3,db.entries().all().size)
    }
    @Test fun retriesAfterDatabaseReopenDoNotDuplicateOrDeductTwice()=runBlocking{
        db.entries().put(stock)
        storage.saveCeremony(session,stock.title,8,"",true,stock.id)
        db.close();db=openDatabase();storage=TeaStorage(db,prefs)
        storage.saveCeremony(session,stock.title,8,"",true,stock.id)
        assertEquals(3,db.entries().all().size)
        assertEquals(12.8,db.entries().find(stock.id)!!.data().getDouble("remaining"),.001)
    }
    @Test fun concurrentSaveRequestsAreIdempotent()=runBlocking{
        db.entries().put(stock)
        listOf(async{storage.saveCeremony(session,stock.title,8,"",true,stock.id)},async{storage.saveCeremony(session,stock.title,8,"",true,stock.id)}).awaitAll()
        assertEquals(3,db.entries().all().size)
        assertEquals(12.8,db.entries().find(stock.id)!!.data().getDouble("remaining"),.001)
    }
    @Test fun missingOrInsufficientStockKeepsAllDataUnchanged()=runBlocking{
        fails{storage.saveCeremony(session,stock.title,8,"",true,"missing")}
        val little=stock.copy(payload=JSONObject().put("remaining",1.0).toString())
        db.entries().put(little)
        fails{storage.saveCeremony(session,stock.title,8,"",true,stock.id)}
        assertEquals(listOf(little),db.entries().all())
    }
    @Test fun savingWithoutFavoriteOrStockStillWorks()=runBlocking{
        storage.saveCeremony(session,stock.title,8,"",false,null)
        assertEquals("journal",db.entries().all().single().kind)
    }
    @Test fun differentCeremoniesWithSameWallClockTimeAreNotDeduplicated()=runBlocking{
        storage.saveCeremony(session.copy(ceremonyId="session-one"),stock.title,8,"",false,null)
        storage.saveCeremony(session.copy(ceremonyId="session-two"),stock.title,8,"",false,null)
        assertEquals(2,db.entries().all().size)
    }
    @Test fun ceremonyIdSurvivesTimerOperationsAndOldClockStateStillLoads(){
        TeaClock.begin(context,recipe)
        val id=TeaClock.read(context).ceremonyId
        assertTrue(id.isNotBlank())
        TeaClock.prepare(context);TeaClock.start(context);TeaClock.pause(context)
        assertEquals(id,TeaClock.read(context).ceremonyId)
        context.getSharedPreferences("clock",0).edit().remove("ceremonyId").commit()
        assertEquals("",TeaClock.read(context).ceremonyId)
        assertEquals(recipe,TeaClock.read(context).recipe)
    }
    private class FailingPreferences(private val original:SharedPreferences):SharedPreferences by original {
        override fun edit():SharedPreferences.Editor {
            val editor=original.edit()
            return object:SharedPreferences.Editor by editor{override fun commit()=false}
        }
    }
}
