package com.alien.virtualdisplay
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.*
class MainActivity:Activity(){
 private lateinit var channel:EditText
 private lateinit var interval:EditText
 private val captureRequest=4102
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState)
  val root=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(24,32,24,24)}
  root.addView(TextView(this).apply{text="alienX display";textSize=26f})
  root.addView(TextView(this).apply{text="Transparent full-screen pixel layer. Unpainted pixels show your phone screen underneath.";textSize=16f;setPadding(0,16,0,16)})
  channel=EditText(this).apply{hint="Shared private channel code";singleLine=true};root.addView(channel)
  root.addView(Button(this).apply{text="Allow display over other apps";setOnClickListener{startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:$packageName")))}})
  root.addView(Button(this).apply{text="Start transparent pixel layer";setOnClickListener{val code=saveAndValidateChannel()?:return@setOnClickListener;if(!Settings.canDrawOverlays(this@MainActivity)){toast("Allow display over other apps first.");return@setOnClickListener};startService(Intent(this@MainActivity,PixelOverlayService::class.java).putExtra("channel",code));toast("alienX display started.")}})
  root.addView(Button(this).apply{text="Stop overlay";setOnClickListener{stopService(Intent(this@MainActivity,PixelOverlayService::class.java))}})
  root.addView(TextView(this).apply{text="OPTIONAL SCREEN SNAPSHOTS";textSize=18f;setPadding(0,24,0,8)})
  root.addView(TextView(this).apply{text="OFF by default. Captures the phone display through Android screen capture—not the camera. Android asks permission and displays a capture notification while snapshots run. Pixel controls work with snapshots OFF.";textSize=14f})
  interval=EditText(this).apply{hint="Interval in milliseconds (500–10000)";setText("1000");inputType=2;singleLine=true};root.addView(interval)
  root.addView(Button(this).apply{text="Enable snapshots (Android permission required)";setOnClickListener{if(saveAndValidateChannel()==null)return@setOnClickListener;val ms=(interval.text.toString().toLongOrNull()?:1000L).coerceIn(500L,10000L);getSharedPreferences("display",MODE_PRIVATE).edit().putLong("snapshot_interval",ms).apply();val mgr=getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager;startActivityForResult(mgr.createScreenCaptureIntent(),captureRequest)}})
  root.addView(Button(this).apply{text="Turn snapshots OFF";setOnClickListener{stopService(Intent(this@MainActivity,SnapshotService::class.java));toast("Snapshots stopped.")}})
  root.addView(TextView(this).apply{text="Wake lock helps the overlay CPU work while running, but does not keep the screen lit or guarantee Android will not stop the service.";textSize=13f;setPadding(0,20,0,0)})
  setContentView(ScrollView(this).apply{addView(root)});channel.setText(getSharedPreferences("display",MODE_PRIVATE).getString("channel",""))
 }
 private fun saveAndValidateChannel():String?{val code=channel.text.toString().trim();if(!code.matches(Regex("[A-Za-z0-9_-]{20,80}"))){toast("Use a random private channel code, 20–80 characters.");return null};getSharedPreferences("display",MODE_PRIVATE).edit().putString("channel",code).apply();return code}
 override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?){super.onActivityResult(requestCode,resultCode,data);if(requestCode==captureRequest){if(resultCode==RESULT_OK&&data!=null){val code=saveAndValidateChannel()?:return;val i=Intent(this,SnapshotService::class.java).putExtra("resultCode",resultCode).putExtra("data",data).putExtra("channel",code).putExtra("interval",getSharedPreferences("display",MODE_PRIVATE).getLong("snapshot_interval",1000L));try{if(android.os.Build.VERSION.SDK_INT>=26)startForegroundService(i)else startService(i);toast("Snapshots enabled. Use Turn snapshots OFF to stop.")}catch(e:Exception){toast("Could not start snapshots: "+(e.message?:"Android blocked the service."))}}else toast("Permission not granted. Snapshots remain OFF.")}}
 private fun toast(s:String)=Toast.makeText(this,s,Toast.LENGTH_LONG).show()
}