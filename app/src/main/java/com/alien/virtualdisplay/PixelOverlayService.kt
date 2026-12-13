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
  cmd.matches(Regex("^=p(all|[0-9]+(?:\\s*,\\s*p?[0-9]+)*|[0-9]+(?:\\s+p[0-9]+)*)=[0-9]+$",RegexOption.IGNORE_CASE))->{
   val target=cmd.substringAfter("=p", "").substringBefore("=")
   val behavior=cmd.substringAfterLast("=").toIntOrNull()?:0
   if(behavior in 1..999999)layer.behavior(target,behavior)
  }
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
  @Synchronized fun behavior(spec:String,op:Int){
   val ids=if(spec.equals("all",true)) (1..1440000).asSequence() else Regex("[0-9]+").findAll(spec).mapNotNull{it.value.toIntOrNull()}.asSequence()
   ids.forEach{n->if(n in 1..1440000){
    val x=(n-1)%1200;val y=(n-1)/1200
    if(op==1){canvas.drawRect(x.toFloat(),y.toFloat(),x+1f,y+1f,Paint().apply{xfermode=PorterDuffXfermode(PorterDuff.Mode.CLEAR)})}
    else{
     val old=bitmap.getPixel(x,y);var r=if(Color.alpha(old)==0)0 else Color.red(old);var g=if(Color.alpha(old)==0)0 else Color.green(old);var b=if(Color.alpha(old)==0)0 else Color.blue(old)
     when(op){
      2->{r=255;g=255;b=255};3->{r=255;g=0;b=0};4->{r=0;g=255;b=0};5->{r=0;g=0;b=255}
      6->{r=255-r;g=255-g;b=255-b}
      7->{r=(r+24).coerceAtMost(255);g=(g+24).coerceAtMost(255);b=(b+24).coerceAtMost(255)}
      8->{r=(r-24).coerceAtLeast(0);g=(g-24).coerceAtLeast(0);b=(b-24).coerceAtLeast(0)}
      9->{val gray=(.299*r+.587*g+.114*b).toInt();r=gray;g=gray;b=gray}
      10->{val rr=r;val gg=g;val bb=b;r=(.393*rr+.769*gg+.189*bb).toInt().coerceAtMost(255);g=(.349*rr+.686*gg+.168*bb).toInt().coerceAtMost(255);b=(.272*rr+.534*gg+.131*bb).toInt().coerceAtMost(255)}
      11->{r=0;g=255;b=255};12->{r=255;g=0;b=255};13->{r=255;g=255;b=0};14->{val t=r;r=b;b=t}
      else->{val hsv=FloatArray(3);Color.RGBToHSV(r,g,b,hsv);hsv[0]=(hsv[0]+((op-14)*17)%360)%360;val rgb=Color.HSVToColor(hsv);r=Color.red(rgb);g=Color.green(rgb);b=Color.blue(rgb)}
     }
     paint.color=Color.rgb(r,g,b);canvas.drawRect(x.toFloat(),y.toFloat(),x+1f,y+1f,paint)
    }
   }}
   postInvalidate()
  }
  @Synchronized fun spec(s:String,v:Int){when{
   s.equals("all",true)->fill(v)
   s.matches(Regex("row[0-9]+",RegexOption.IGNORE_CASE))->s.drop(3).toIntOrNull()?.minus(1)?.takeIf{it in 0..1199}?.let{paint.color=v;canvas.drawRect(0f,it.toFloat(),1200f,it+1f,paint);postInvalidate()}
   s.matches(Regex("col[0-9]+",RegexOption.IGNORE_CASE))->s.drop(3).toIntOrNull()?.minus(1)?.takeIf{it in 0..1199}?.let{paint.color=v;canvas.drawRect(it.toFloat(),0f,it+1f,1200f,paint);postInvalidate()}
   s.matches(Regex("p[0-9]+",RegexOption.IGNORE_CASE))->s.drop(1).toIntOrNull()?.takeIf{it in 1..1440000}?.let{pixel((it-1)%1200,(it-1)/1200,v)}
   s.matches(Regex("p[0-9]+-p?[0-9]+",RegexOption.IGNORE_CASE))->Regex("[0-9]+").findAll(s).mapNotNull{it.value.toIntOrNull()}.toList().takeIf{it.size==2&&it[0] in 1..it[1]&&it[1]<=1440000}?.let{for(n in it[0]..it[1])pixel((n-1)%1200,(n-1)/1200,v)}
  }}
 }
}