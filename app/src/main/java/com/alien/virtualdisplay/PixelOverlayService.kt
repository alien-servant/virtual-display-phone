package com.alien.virtualdisplay
import android.app.Service
import android.content.Intent
import android.graphics.*
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import android.view.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
class PixelOverlayService:Service(){
 private val running=AtomicBoolean(false);private lateinit var wm:WindowManager;private lateinit var layer:PixelLayer
 private var wake:PowerManager.WakeLock?=null;private var channel=""
 override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int{
  channel=intent?.getStringExtra("channel")?:getSharedPreferences("display",MODE_PRIVATE).getString("channel","")?:""
  if(channel.isBlank()||!Settings.canDrawOverlays(this)){stopSelf();return START_NOT_STICKY}
  if(running.compareAndSet(false,true)){
   val pm=getSystemService(POWER_SERVICE) as PowerManager
   wake=pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"VirtualDisplay:PixelRelay").apply{setReferenceCounted(false);acquire()}
   wm=getSystemService(WINDOW_SERVICE) as WindowManager;layer=PixelLayer()
   val p=WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,PixelFormat.TRANSLUCENT)
   p.gravity=Gravity.TOP or Gravity.START;wm.addView(layer,p);thread(name="pixel-relay"){listen()}
  };return START_NOT_STICKY
 }
 private fun listen(){while(running.get()){var c:HttpURLConnection?=null;try{
  c=(URL("https://ntfy.sh/$channel/json?poll=1").openConnection() as HttpURLConnection).apply{connectTimeout=10000;readTimeout=25000}
  c.inputStream.bufferedReader().useLines{it.forEach{line->if(running.get())try{JSONObject(line).optString("message").takeIf{m->m.isNotBlank()}?.let{execute(it)}}catch(_:Exception){}}}
 }catch(_:Exception){try{Thread.sleep(3000)}catch(_:Exception){}}finally{c?.disconnect()}}}
 private fun execute(raw:String){raw.split('+').map{it.trim()}.filter{it.isNotEmpty()}.forEach{cmd->when{
  cmd.equals("STOP",true)||cmd.equals("=stop",true)->{stopSelf();return}
  cmd.equals("=01x1",true)||cmd.equals("=alienx",true)||cmd.equals("CLEAR",true)->layer.clear()
  cmd.equals("=01x2",true)->layer.fill(Color.WHITE)
  cmd.startsWith("=p10x",true)->{val s=cmd.substring(5).split('=',limit=2);if(s.size==2)color(s[1])?.let{layer.spec(s[0],it)}}
  cmd.startsWith("PIXEL ",true)->{val p=cmd.split(Regex("\\s+"));if(p.size==4)color(p[3])?.let{layer.pixel(p[1].toIntOrNull()?:-1,p[2].toIntOrNull()?:-1,it)}}
  cmd.startsWith("FILL ",true)->color(cmd.substringAfter(' '))?.let{layer.fill(it)}
 }}}
 private fun color(s:String):Int?=try{when{
  s.startsWith("#")->Color.parseColor(s)
  s.matches(Regex("[0-9]{1,8}"))->s.toLong().let{Color.rgb(((it shr 16)and 255).toInt(),((it shr 8)and 255).toInt(),(it and 255).toInt())}
  else->when(s.lowercase()){"red"->Color.RED;"green"->Color.GREEN;"blue"->Color.BLUE;"white"->Color.WHITE;"black"->Color.BLACK;"yellow"->Color.YELLOW;else->null}
 }}catch(_:Exception){null}
 override fun onDestroy(){running.set(false);if(::wm.isInitialized&&::layer.isInitialized)try{wm.removeView(layer)}catch(_:Exception){};wake?.let{if(it.isHeld)it.release()};wake=null;super.onDestroy()}
 override fun onBind(intent:Intent?):IBinder?=null
 private inner class PixelLayer:View(this@PixelOverlayService){
  private val bitmap=Bitmap.createBitmap(1200,1200,Bitmap.Config.ARGB_8888);private val canvas=Canvas(bitmap);private val paint=Paint().apply{isFilterBitmap=false}
  override fun onDraw(c:Canvas){super.onDraw(c);c.drawBitmap(bitmap,null,Rect(0,0,width,height),paint)}
  @Synchronized fun clear(){canvas.drawColor(Color.TRANSPARENT,PorterDuff.Mode.CLEAR);postInvalidate()}
  @Synchronized fun fill(v:Int){canvas.drawColor(v);postInvalidate()}
  @Synchronized fun pixel(x:Int,y:Int,v:Int){if(x in 0..1199&&y in 0..1199){paint.color=v;canvas.drawRect(x.toFloat(),y.toFloat(),x+1f,y+1f,paint);postInvalidate()}}
  @Synchronized fun spec(s:String,v:Int){when{
   s.equals("all",true)->fill(v)
   s.matches(Regex("row[0-9]+",RegexOption.IGNORE_CASE))->s.drop(3).toIntOrNull()?.minus(1)?.takeIf{it in 0..1199}?.let{paint.color=v;canvas.drawRect(0f,it.toFloat(),1200f,it+1f,paint);postInvalidate()}
   s.matches(Regex("col[0-9]+",RegexOption.IGNORE_CASE))->s.drop(3).toIntOrNull()?.minus(1)?.takeIf{it in 0..1199}?.let{paint.color=v;canvas.drawRect(it.toFloat(),0f,it+1f,1200f,paint);postInvalidate()}
   s.matches(Regex("p[0-9]+",RegexOption.IGNORE_CASE))->s.drop(1).toIntOrNull()?.takeIf{it in 1..1440000}?.let{pixel((it-1)%1200,(it-1)/1200,v)}
   s.matches(Regex("p[0-9]+-p?[0-9]+",RegexOption.IGNORE_CASE))->Regex("[0-9]+").findAll(s).mapNotNull{it.value.toIntOrNull()}.toList().takeIf{it.size==2&&it[0] in 1..it[1]&&it[1]<=1440000}?.let{for(n in it[0]..it[1])pixel((n-1)%1200,(n-1)/1200,v)}
  }}
 }
}