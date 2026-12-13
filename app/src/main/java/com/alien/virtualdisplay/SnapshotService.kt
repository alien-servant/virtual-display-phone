package com.alien.virtualdisplay

import android.app.*
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.util.DisplayMetrics
import android.view.WindowManager
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

class SnapshotService:Service(){
 @Volatile private var active=false
 private var projection:MediaProjection?=null
 private var virtualDisplay:VirtualDisplay?=null
 private var reader:ImageReader?=null
 private var captureThread:Thread?=null
 private var channel=""
 private var interval=1000L

 override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int{
  if(intent==null){stopSelf();return START_NOT_STICKY}
  channel=intent.getStringExtra("channel")?: ""
  val resultCode=intent.getIntExtra("resultCode",Activity.RESULT_CANCELED)
  val data=intent.getParcelableExtra<Intent>("data")
  interval=intent.getLongExtra("interval",1000L).coerceIn(500L,10000L)
  if(channel.isBlank()||resultCode!=Activity.RESULT_OK||data==null){stopSelf();return START_NOT_STICKY}
  try{
   startCaptureNotification()
   val mgr=getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
   projection=mgr.getMediaProjection(resultCode,data)
   val metrics=DisplayMetrics()
   @Suppress("DEPRECATION")
   (getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(metrics)
   val w=metrics.widthPixels.coerceAtLeast(1);val h=metrics.heightPixels.coerceAtLeast(1)
   reader=ImageReader.newInstance(w,h,android.graphics.PixelFormat.RGBA_8888,2)
   projection?.registerCallback(object:MediaProjection.Callback(){override fun onStop(){stopSelf()}},android.os.Handler(mainLooper))
   virtualDisplay=projection?.createVirtualDisplay("alienX-screen-snapshots",w,h,metrics.densityDpi,DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader?.surface,null,null)
   active=true
   captureThread=thread(name="alienx-snapshot-loop"){while(active){
    try{val image=reader?.acquireLatestImage();if(image!=null){image.use{uploadImage(it)}}}catch(_:Exception){}
    try{Thread.sleep(interval)}catch(_:InterruptedException){break}
   }}
  }catch(e:Exception){stopSelf()}
  return START_NOT_STICKY
 }
 private fun startCaptureNotification(){
  val manager=getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
  if(Build.VERSION.SDK_INT>=26)manager.createNotificationChannel(NotificationChannel("alienx_capture","Screen snapshots",NotificationManager.IMPORTANCE_LOW))
  val stop=PendingIntent.getService(this,4103,Intent(this,SnapshotService::class.java).setAction("STOP_SNAPSHOTS"),PendingIntent.FLAG_UPDATE_CURRENT or if(Build.VERSION.SDK_INT>=23)PendingIntent.FLAG_IMMUTABLE else 0)
  val n=Notification.Builder(this).setSmallIcon(android.R.drawable.ic_menu_camera).setContentTitle("alienX screen snapshots active").setContentText("Screen images are being sent to your control center.").addAction(android.R.drawable.ic_media_pause,"Stop snapshots",stop).setOngoing(true).apply{if(Build.VERSION.SDK_INT>=26)setChannelId("alienx_capture")}.build()
  if(Build.VERSION.SDK_INT>=29)startForeground(4102,n,android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION) else startForeground(4102,n)
 }
 override fun onStartCommandCompat(intent:Intent?){}
 private fun uploadImage(image:Image){
  val plane=image.planes[0];val buffer=plane.buffer
  val pixelStride=plane.pixelStride;val rowStride=plane.rowStride
  val rowPadding=rowStride-pixelStride*image.width
  val full=Bitmap.createBitmap(image.width+rowPadding/pixelStride,image.height,Bitmap.Config.ARGB_8888)
  full.copyPixelsFromBuffer(buffer)
  val cropped=Bitmap.createBitmap(full,0,0,image.width,image.height)
  val out=ByteArrayOutputStream();cropped.compress(Bitmap.CompressFormat.JPEG,55,out)
  val bytes=out.toByteArray();cropped.recycle();full.recycle()
  var conn:HttpURLConnection?=null
  try{
   conn=(URL("https://ntfy.sh/$channel").openConnection() as HttpURLConnection).apply{
    requestMethod="POST";doOutput=true;connectTimeout=10000;readTimeout=15000
    setRequestProperty("Content-Type","image/jpeg");setRequestProperty("Filename","alienx-screen-snapshot.jpg");setRequestProperty("Title","alienX screen snapshot")
   }
   conn.outputStream.use{it.write(bytes)}
   conn.responseCode
  }catch(_:Exception){}finally{conn?.disconnect()}
 }
 override fun onDestroy(){
  active=false;captureThread?.interrupt()
  try{virtualDisplay?.release()}catch(_:Exception){}
  try{reader?.close()}catch(_:Exception){}
  try{projection?.stop()}catch(_:Exception){}
  virtualDisplay=null;reader=null;projection=null
  if(Build.VERSION.SDK_INT>=24)stopForeground(STOP_FOREGROUND_REMOVE) else @Suppress("DEPRECATION") stopForeground(true)
  super.onDestroy()
 }
 override fun onBind(intent:Intent?):IBinder?=null
}