package com.teasensei.app

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

internal const val UPDATE_REPOSITORY="https://github.com/Albabone/TeaSensei-updates"
internal const val UPDATE_MANIFEST="$UPDATE_REPOSITORY/releases/latest/download/update.json"
private const val MAX_MANIFEST_BYTES=65_536
private const val MAX_APK_BYTES=150L*1024*1024

internal data class AppUpdate(val versionCode:Long,val versionName:String,val minSdk:Int,val apkUrl:String,val sha256:String){
    companion object {
        fun read(text:String):AppUpdate {
            val j=JSONObject(text)
            require(j.getString("packageName")=="com.teasensei.app")
            val update=AppUpdate(j.getLong("versionCode"),j.getString("versionName"),j.getInt("minSdk"),j.getString("apkUrl"),j.getString("sha256").lowercase())
            require(update.versionCode>0&&update.versionName.isNotBlank()&&update.versionName.length<=80&&update.minSdk>=29)
            require(update.sha256.matches(Regex("[0-9a-f]{64}")))
            require(update.apkUrl.startsWith("$UPDATE_REPOSITORY/releases/download/"))
            checkedUrl(update.apkUrl)
            return update
        }
    }
}
private fun checkedUrl(value:String):URL=URL(value).also{
    require(it.protocol=="https"&&it.host.isNotBlank()&&it.userInfo==null&&it.ref==null&&(it.port==-1||it.port==443))
}

/** Ordinary HTTPS only, bounded redirects and bodies; no GitHub credentials in the app. */
internal class UpdateClient(private val connect:(URL)->HttpURLConnection={it.openConnection() as HttpURLConnection}){
    private fun request(initial:String):HttpURLConnection {
        var url=checkedUrl(initial)
        repeat(6){
            val connection=connect(url)
            connection.instanceFollowRedirects=false
            connection.connectTimeout=15_000;connection.readTimeout=30_000
            connection.setRequestProperty("User-Agent","TeaSensei Android updater")
            val status=connection.responseCode
            if(status in 300..399){
                val location=connection.getHeaderField("Location")
                connection.disconnect()
                require(!location.isNullOrBlank())
                url=checkedUrl(URL(url,location).toString())
            }else return connection
        }
        throw IOException("Too many redirects")
    }
    suspend fun check():AppUpdate?=withContext(Dispatchers.IO){
        val connection=request(UPDATE_MANIFEST)
        try{
            if(connection.responseCode==404)return@withContext null
            check(connection.responseCode==200)
            require(connection.contentLengthLong<=MAX_MANIFEST_BYTES)
            val output=ByteArrayOutputStream()
            connection.inputStream.use{input->
                val buffer=ByteArray(4096)
                while(true){
                    ensureActive()
                    val count=input.read(buffer);if(count<0)break
                    require(output.size()+count<=MAX_MANIFEST_BYTES)
                    output.write(buffer,0,count)
                }
            }
            AppUpdate.read(output.toString(Charsets.UTF_8.name()))
        }finally{connection.disconnect()}
    }
    suspend fun download(update:AppUpdate,directory:File,progress:(Int)->Unit,verify:(File)->Unit):File=withContext(Dispatchers.IO){
        require(update.apkUrl.startsWith("$UPDATE_REPOSITORY/releases/download/"))
        check(directory.isDirectory||directory.mkdirs())
        val temporary=File.createTempFile("update-",".part",directory)
        var connection:HttpURLConnection?=null
        try{
            connection=request(update.apkUrl)
            check(connection.responseCode==200)
            val size=connection.contentLengthLong
            require(size<=MAX_APK_BYTES)
            val hash=MessageDigest.getInstance("SHA-256")
            var received=0L;var lastProgress=-1
            connection.inputStream.use{input->temporary.outputStream().use{output->
                val buffer=ByteArray(32*1024)
                while(true){
                    ensureActive()
                    val count=input.read(buffer);if(count<0)break
                    received+=count;require(received<=MAX_APK_BYTES)
                    hash.update(buffer,0,count);output.write(buffer,0,count)
                    val percent=if(size>0)(received*100/size).coerceIn(0,100).toInt()else 0
                    if(percent!=lastProgress){lastProgress=percent;progress(percent)}
                }
            }}
            require(received>0&&(size<0||received==size))
            require(hash.digest().joinToString(""){"%02x".format(it)}==update.sha256)
            verify(temporary)
            ensureActive()
            val apk=File(directory,"TeaSensei-update.apk")
            check(!apk.exists()||apk.delete())
            check(temporary.renameTo(apk))
            apk
        }finally{connection?.disconnect();temporary.delete()}
    }
}

internal data class PackageIdentity(val name:String,val versionCode:Long,val versionName:String,val minSdk:Int,val signers:Set<String>)
private fun PackageInfo.identity()=PackageIdentity(packageName,longVersionCode,versionName.orEmpty(),applicationInfo?.minSdkVersion?:Int.MAX_VALUE,signingInfo?.apkContentsSigners.orEmpty().map{it.toCharsString()}.toSet())
internal fun verifyUpdate(installed:PackageIdentity,archive:PackageIdentity?,update:AppUpdate,sdk:Int){
    requireNotNull(archive)
    require(archive.name==installed.name&&archive.name=="com.teasensei.app")
    require(archive.versionCode==update.versionCode&&archive.versionCode>installed.versionCode)
    require(archive.versionName==update.versionName&&archive.minSdk<=sdk&&update.minSdk<=sdk)
    require(installed.signers.isNotEmpty()&&archive.signers==installed.signers)
}

internal enum class UpdatePhase{IDLE,CHECKING,CURRENT,AVAILABLE,DOWNLOADING,READY,ERROR}
internal data class UpdateUi(val phase:UpdatePhase=UpdatePhase.IDLE,val offer:AppUpdate?=null,val file:File?=null,val percent:Int=0,val message:String="")

internal class AppUpdater(private val context:Context,private val scope:CoroutineScope,private val client:UpdateClient=UpdateClient()){
    private val mutable=MutableStateFlow(UpdateUi())
    val state=mutable.asStateFlow()
    private var job:Job?=null
    private fun installed()=context.packageManager.getPackageInfo(context.packageName,PackageManager.GET_SIGNING_CERTIFICATES).identity()
    fun check(){
        if(job?.isActive==true)return
        mutable.value=UpdateUi(UpdatePhase.CHECKING)
        job=scope.launch{
            try{
                val offer=client.check()
                mutable.value=when{
                    offer==null->UpdateUi(UpdatePhase.CURRENT,message="Обновления пока не опубликованы.")
                    offer.versionCode<=installed().versionCode->UpdateUi(UpdatePhase.CURRENT,message="Установлена последняя версия.")
                    offer.minSdk>Build.VERSION.SDK_INT->UpdateUi(UpdatePhase.ERROR,message="Для этой версии нужен более новый Android.")
                    else->UpdateUi(UpdatePhase.AVAILABLE,offer=offer)
                }
            }catch(e:CancellationException){throw e}
            catch(_:Exception){mutable.value=UpdateUi(UpdatePhase.ERROR,message="Не удалось проверить обновления. Проверь интернет и повтори позже.")}
        }
    }
    private fun verify(file:File,offer:AppUpdate){
        val archive=context.packageManager.getPackageArchiveInfo(file.absolutePath,PackageManager.GET_SIGNING_CERTIFICATES)?.identity()
        verifyUpdate(installed(),archive,offer,Build.VERSION.SDK_INT)
    }
    fun download(){
        if(job?.isActive==true)return
        val offer=mutable.value.offer?:return
        mutable.value=UpdateUi(UpdatePhase.DOWNLOADING,offer=offer)
        job=scope.launch{
            try{
                val file=client.download(offer,File(context.cacheDir,"updates"),{percent->mutable.value=UpdateUi(UpdatePhase.DOWNLOADING,offer=offer,percent=percent)},{verify(it,offer)})
                mutable.value=UpdateUi(UpdatePhase.READY,offer,file)
            }catch(e:CancellationException){throw e}
            catch(_:IllegalArgumentException){mutable.value=UpdateUi(UpdatePhase.ERROR,offer=offer,message="Проверка APK не пройдена. Установка отменена.")}
            catch(_:Exception){mutable.value=UpdateUi(UpdatePhase.ERROR,offer=offer,message="Не удалось загрузить обновление. Проверь интернет и свободное место.")}
        }
    }
    fun install(activity:Context){
        if(job?.isActive==true)return
        val value=mutable.value;val file=value.file?:return;val offer=value.offer?:return
        job=scope.launch{
            try{
                withContext(Dispatchers.IO){verify(file,offer)}
                if(!context.packageManager.canRequestPackageInstalls()){
                    activity.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:${context.packageName}")))
                }else{
                    val uri=FileProvider.getUriForFile(context,"${context.packageName}.updates",file)
                    activity.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                }
            }catch(e:CancellationException){throw e}
            catch(_:Exception){mutable.value=UpdateUi(UpdatePhase.ERROR,offer=offer,message="Не удалось открыть установку. Повтори загрузку обновления.")}
        }
    }
}
