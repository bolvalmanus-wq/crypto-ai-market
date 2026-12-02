package com.candlepilot.floatingai
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.*
import android.view.WindowManager
class ScreenCaptureService:Service(){
 private var projection:MediaProjection?=null
 private var display:VirtualDisplay?=null
 private var reader:ImageReader?=null
 private var thread:HandlerThread?=null
 private var lastMinute=-1L
 private val prefs by lazy{getSharedPreferences("scan",Context.MODE_PRIVATE)}
 override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int{
  createNotification()
  val code=intent?.getIntExtra("resultCode",0)?:0
  val data:Intent?=if(Build.VERSION.SDK_INT>=33) intent?.getParcelableExtra("data",Intent::class.java) else @Suppress("DEPRECATION") (intent?.getParcelableExtra("data") as? Intent)
  if(code==0||data==null){stopSelf();return START_NOT_STICKY}
  try{val mgr=getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager;projection=mgr.getMediaProjection(code,data);startCapture()}catch(e:Exception){prefs.edit().putString("result","CAPTURE ERROR").apply();stopSelf()}
  return START_NOT_STICKY
 }
 private fun createNotification(){
  val id="candlepilot_capture";val nm=getSystemService(NOTIFICATION_SERVICE) as NotificationManager
  if(Build.VERSION.SDK_INT>=26)nm.createNotificationChannel(NotificationChannel(id,"Chart screen analysis",NotificationManager.IMPORTANCE_LOW))
  val n=if(Build.VERSION.SDK_INT>=26)Notification.Builder(this,id) else Notification.Builder(this)
  n.setContentTitle("CandlePilot").setContentText("Screen analysis active").setSmallIcon(android.R.drawable.ic_menu_view)
  if(Build.VERSION.SDK_INT>=29)startForeground(21,n.build(),ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)else startForeground(21,n.build())
 }
 private fun startCapture(){
  val dm=resources.displayMetrics;val w=dm.widthPixels;val h=dm.heightPixels
  reader=ImageReader.newInstance(w,h,PixelFormat.RGBA_8888,2)
  thread=HandlerThread("CandlePilotCapture").also{it.start()};val handler=Handler(thread!!.looper)
  reader!!.setOnImageAvailableListener({src->
   val image=src.acquireLatestImage()?:return@setOnImageAvailableListener
   try{
    val plane=image.planes[0];val pad=plane.rowStride/plane.pixelStride-w
    val padded=android.graphics.Bitmap.createBitmap(w+pad,h,android.graphics.Bitmap.Config.ARGB_8888)
    padded.copyPixelsFromBuffer(plane.buffer)
    val bitmap=android.graphics.Bitmap.createBitmap(padded,0,0,w,h);padded.recycle()
    val minute=System.currentTimeMillis()/60000L;val manual=prefs.getBoolean("manual",false)
    if(manual||minute!=lastMinute){
     lastMinute=minute;val candles=ChartPixelAnalyzer.extract(bitmap)
     val result=if(candles.size<26)"WAIT • LOW DATA (${candles.size})" else SignalEngine.evaluate(candles)
     prefs.edit().putString("result",result).putLong("updated",System.currentTimeMillis()).putBoolean("manual",false).apply()
    }
    bitmap.recycle()
   }catch(e:Exception){prefs.edit().putString("result","WAIT • SCAN ERROR").apply()}finally{image.close()}
  },handler)
  projection?.registerCallback(object:MediaProjection.Callback(){override fun onStop(){stopSelf()}},handler)
  display=projection?.createVirtualDisplay("CandlePilot",w,h,dm.densityDpi,DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader!!.surface,null,handler)
 }
 override fun onDestroy(){display?.release();reader?.close();projection?.stop();thread?.quitSafely();super.onDestroy()}
 override fun onBind(intent:Intent?):IBinder?=null
}
