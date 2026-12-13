package com.alien.virtualdisplay
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.*
class MainActivity:Activity(){
 private lateinit var channel:EditText
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState)
  val root=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(24,32,24,24)}
  root.addView(TextView(this).apply{text="alienX display";textSize=26f})
  root.addView(TextView(this).apply{text="A transparent full-screen pixel layer. Pixels remain invisible until alienX display control center draws them.";textSize=16f;setPadding(0,16,0,16)})
  channel=EditText(this).apply{hint="Shared private channel code";singleLine=true};root.addView(channel)
  root.addView(Button(this).apply{text="Allow display over other apps";setOnClickListener{startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:$packageName")))}})
  root.addView(Button(this).apply{text="Start transparent pixel layer";setOnClickListener{
   val code=channel.text.toString().trim()
   if(!code.matches(Regex("[A-Za-z0-9_-]{20,80}"))){toast("Use a random private channel code, 20–80 characters.");return@setOnClickListener}
   if(!Settings.canDrawOverlays(this@MainActivity)){toast("Allow display over other apps first.");return@setOnClickListener}
   getSharedPreferences("display",MODE_PRIVATE).edit().putString("channel",code).apply()
   startService(Intent(this@MainActivity,PixelOverlayService::class.java).putExtra("channel",code));toast("alienX display started.")
  }})
  root.addView(Button(this).apply{text="Stop overlay";setOnClickListener{stopService(Intent(this@MainActivity,PixelOverlayService::class.java))}})
  root.addView(TextView(this).apply{text="Partial CPU wake lock is held only while the overlay service runs. It helps receive commands while the screen is off, but does not keep the screen lit or prevent Android from killing this no-notification background service. If stopped by Android, reopen this app and start again.";textSize=13f;setPadding(0,20,0,0)})
  setContentView(ScrollView(this).apply{addView(root)})
  channel.setText(getSharedPreferences("display",MODE_PRIVATE).getString("channel",""))
 }
 private fun toast(s:String)=Toast.makeText(this,s,Toast.LENGTH_LONG).show()
}