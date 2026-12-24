package com.teasensei.app

import android.app.Application
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[29])
class UpdatesTest {
    private lateinit var context:Application
    private lateinit var directory:File
    private val bytes="test APK bytes".toByteArray()
    private val offer=AppUpdate(7,"1.4.2",29,"$UPDATE_REPOSITORY/releases/download/v1.4.2/TeaSensei.apk",hash(bytes))
    @Before fun setup(){
        context=RuntimeEnvironment.getApplication()
        directory=File(context.cacheDir,"updates-test");directory.mkdirs()
    }
    @After fun cleanup(){directory.deleteRecursively()}
    private fun json(update:AppUpdate=offer)=JSONObject().put("packageName","com.teasensei.app").put("versionCode",update.versionCode).put("versionName",update.versionName).put("minSdk",update.minSdk).put("apkUrl",update.apkUrl).put("sha256",update.sha256)
    private suspend fun fails(block:suspend ()->Unit){
        var failed=false
        try{block()}catch(_:Exception){failed=true}
        assertTrue("Expected update to be rejected",failed)
    }
    private fun client(body:ByteArray=bytes,status:Int=200,length:Long=body.size.toLong())=UpdateClient{Reply(it,body,status,length)}

    @Test fun releaseManifestUsesOriginalProjectRepository(){
        assertEquals("https://github.com/Albabone/TeaSensei",UPDATE_REPOSITORY)
        assertEquals("https://github.com/Albabone/TeaSensei/releases/latest/download/update.json",UPDATE_MANIFEST)
        assertEquals(offer,AppUpdate.read(json().toString()))
        assertTrue(UPDATE_MANIFEST.startsWith(UPDATE_REPOSITORY))
    }
    @Test fun invalidManifestCannotOfferAnInstall()=runBlocking{
        val invalid=listOf(json().put("packageName","other.app"),json().put("apkUrl","http://example.org/app.apk"),json().put("apkUrl","https://example.org/app.apk"),json().put("apkUrl","https://github.com/Albabone/TeaSensei-updates/releases/download/v1.4.2/TeaSensei.apk"),json().put("sha256","bad"),json().put("versionCode",0),json().put("versionName",""),json().put("minSdk",28))
        for(value in invalid)fails{AppUpdate.read(value.toString())}
    }
    @Test fun absentReleaseIsNotReportedAsNetworkFailure()=runBlocking{
        assertNull(client(status=404).check())
        val updater=AppUpdater(context,this,client(status=404))
        updater.check()
        val result=withTimeout(5000){updater.state.first{it.phase==UpdatePhase.CURRENT}}
        assertEquals("Обновления пока не опубликованы.",result.message)
    }
    @Test fun constructionDoesNotAccessNetwork(){
        var requests=0
        val updater=AppUpdater(context,kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined),UpdateClient{requests++;Reply(it,bytes)})
        assertEquals(UpdatePhase.IDLE,updater.state.value.phase);assertEquals(0,requests)
    }
    @Test fun offlineCheckShowsRetryableError()=runBlocking{
        val updater=AppUpdater(context,this,UpdateClient{throw IOException("offline")})
        updater.check()
        val result=withTimeout(5000){updater.state.first{it.phase==UpdatePhase.ERROR}}
        assertNull(result.file);assertTrue(result.message.isNotBlank())
    }
    @Test fun manifestBodyIsBoundedEvenWithoutContentLength()=runBlocking{
        fails{client(ByteArray(65_537),length=-1).check()}
        fails{client(length=65_537).check()}
    }
    @Test fun redirectsCannotDowngradeToPlainHttp()=runBlocking{
        var requests=0
        val client=UpdateClient{requests++;Reply(it,bytes,302,bytes.size.toLong(),"http://example.org/file")}
        fails{client.check()};assertEquals(1,requests)
    }
    @Test fun redirectLoopsAreBounded()=runBlocking{
        var requests=0
        val client=UpdateClient{requests++;Reply(it,bytes,302,bytes.size.toLong(),UPDATE_MANIFEST)}
        fails{client.check()};assertEquals(6,requests)
    }
    @Test fun successfulDownloadIsPromotedOnlyAfterVerification()=runBlocking{
        var verified=false
        val progress=mutableListOf<Int>()
        val apk=client().download(offer,directory,{progress.add(it)}){temporary->
            assertTrue(temporary.name.endsWith(".part"))
            assertArrayEquals(bytes,temporary.readBytes())
            assertFalse(File(directory,"TeaSensei-update.apk").exists())
            verified=true
        }
        assertTrue(verified);assertArrayEquals(bytes,apk.readBytes())
        assertEquals(100,progress.last());assertEquals(listOf(apk),directory.listFiles()!!.toList())
    }
    @Test fun corruptOrTruncatedDownloadNeverReachesInstaller()=runBlocking{
        var verified=false
        fails{client("corrupt".toByteArray()).download(offer,directory,{}){verified=true}}
        fails{client(length=bytes.size+1L).download(offer,directory,{}){verified=true}}
        assertFalse(verified);assertTrue(directory.listFiles()!!.isEmpty())
    }
    @Test fun oversizedApkIsRejectedBeforeWriting()=runBlocking{
        fails{client(length=151L*1024*1024).download(offer,directory,{}){}}
        assertTrue(directory.listFiles()!!.isEmpty())
    }
    @Test fun failedSignatureValidationPreservesPreviouslyVerifiedFile()=runBlocking{
        val old=File(directory,"TeaSensei-update.apk").apply{writeText("previous verified APK")}
        fails{client().download(offer,directory,{}){throw IllegalArgumentException("Wrong signing certificate")}}
        assertEquals("previous verified APK",old.readText())
        assertEquals(listOf(old),directory.listFiles()!!.toList())
    }
    @Test fun onlyNewCompatiblePackageWithSameSignerIsAccepted()=runBlocking{
        val installed=PackageIdentity("com.teasensei.app",6,"1.4.1",29,setOf("certificate-a"))
        val archive=installed.copy(versionCode=7,versionName="1.4.2")
        verifyUpdate(installed,archive,offer,29)
        val rejected=listOf(archive.copy(name="other.app"),archive.copy(versionCode=6),archive.copy(versionCode=8),archive.copy(versionName="different"),archive.copy(minSdk=30),archive.copy(signers=setOf("certificate-b")),archive.copy(signers=emptySet()))
        for(value in rejected)fails{verifyUpdate(installed,value,offer,29)}
        fails{verifyUpdate(installed,null,offer,29)}
        fails{verifyUpdate(installed.copy(signers=emptySet()),archive,offer,29)}
    }
    @Test fun equalOrOlderReleaseDoesNotOfferDownload()=runBlocking{
        val installedCode=context.packageManager.getPackageInfo(context.packageName,0).longVersionCode
        val text=json(offer.copy(versionCode=installedCode)).toString().toByteArray()
        val updater=AppUpdater(context,this,client(text));updater.check()
        val result=withTimeout(5000){updater.state.first{it.phase==UpdatePhase.CURRENT}}
        assertNull(result.offer);assertNull(result.file)
    }
    @Test fun incompatibleAndroidReleaseIsNotOffered()=runBlocking{
        val installedCode=context.packageManager.getPackageInfo(context.packageName,0).longVersionCode
        val text=json(offer.copy(minSdk=35,versionCode=installedCode+1)).toString().toByteArray()
        val updater=AppUpdater(context,this,client(text));updater.check()
        val result=withTimeout(5000){updater.state.first{it.phase==UpdatePhase.ERROR}}
        assertNull(result.offer)
    }
    private class Reply(url:URL,private val body:ByteArray,private val status:Int=200,private val length:Long=body.size.toLong(),private val location:String?=null):HttpURLConnection(url){
        override fun connect(){}
        override fun disconnect(){}
        override fun usingProxy()=false
        override fun getResponseCode()=status
        override fun getInputStream()=ByteArrayInputStream(body)
        override fun getContentLengthLong()=length
        override fun getHeaderField(name:String)=if(name=="Location")location else null
    }
    companion object {
        private fun hash(bytes:ByteArray)=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it)}
    }
}

