package com.alien.virtualdisplay
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.ViewGroup
import android.widget.*
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

class MainActivity:Activity(){
 private lateinit var channel:EditText
 private lateinit var pixelLabel:TextView
 private lateinit var behaviorLabel:TextView
 private lateinit var command:EditText
 private var selectedPixel=1
 private var selectedBehavior=3
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState)
  val root=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(20,24,20,24)}
  root.addView(TextView(this).apply{text="alienX display";textSize=26f})
  root.addView(TextView(this).apply{text="1200 × 1200 virtual pixels • 1,440,000 total";textSize=14f})
  channel=EditText(this).apply{hint="Shared private channel code";singleLine=true};root.addView(channel)
  root.addView(Button(this).apply{text="Allow display over other apps";setOnClickListener{startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:$packageName")))}})
  root.addView(Button(this).apply{text="Start transparent pixel layer";setOnClickListener{
   val code=channel.text.toString().trim()
   if(!validChannel(code)){toast("Use a private channel code, 20–80 letters, numbers, _ or -.");return@setOnClickListener}
   if(!Settings.canDrawOverlays(this@MainActivity)){toast("Allow display over other apps first.");return@setOnClickListener}
   getSharedPreferences("display",MODE_PRIVATE).edit().putString("channel",code).apply()
   startService(Intent(this@MainActivity,PixelOverlayService::class.java).putExtra("channel",code));toast("Overlay started.")
  }})
  root.addView(TextView(this).apply{text="Pixel controls";textSize=20f;setPadding(0,20,0,8)})
  pixelLabel=TextView(this);behaviorLabel=TextView(this)
  fun refresh(){pixelLabel.text="Pixel: $selectedPixel";behaviorLabel.text="Behavior: $selectedBehavior"}
  root.addView(pixelLabel);root.addView(behaviorLabel)
  root.addView(LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL
   addView(Button(this@MainActivity).apply{text="Pixel −";setOnClickListener{selectedPixel=(selectedPixel-1).coerceAtLeast(1);refresh()}})
   addView(Button(this@MainActivity).apply{text="Pixel +";setOnClickListener{selectedPixel=(selectedPixel+1).coerceAtMost(1440000);refresh()}})
  })
  root.addView(LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL
   addView(Button(this@MainActivity).apply{text="Behavior −";setOnClickListener{selectedBehavior=(selectedBehavior-1).coerceAtLeast(1);refresh()}})
   addView(Button(this@MainActivity).apply{text="Behavior +";setOnClickListener{selectedBehavior=(selectedBehavior+1).coerceAtMost(999999);refresh()}})
  })
  root.addView(Button(this).apply{text="Apply to selected pixel";setOnClickListener{send("=p$selectedPixel=$selectedBehavior")}})
  root.addView(Button(this).apply{text="Apply behavior to ALL pixels";setOnClickListener{send("=pall=$selectedBehavior")}})
  root.addView(Button(this).apply{text="Clear selected pixel";setOnClickListener{send("=p$selectedPixel=1")}})
  root.addView(Button(this).apply{text="STOP overlay";setOnClickListener{send("STOP")}})
  root.addView(TextView(this).apply{text="Terminal";textSize=20f;setPadding(0,20,0,4)})
  command=EditText(this).apply{hint="Example: =p1=3 or =pall=120";singleLine=true}
  root.addView(command)
  root.addView(Button(this).apply{text="Send command";setOnClickListener{val s=command.text.toString().trim();if(s.isNotEmpty())send(s)}})
  root.addView(TextView(this).apply{text="Behavior 1 clears (transparent); 2–14 are preset colors/effects. Every number from 15 through 999999 maps to its own distinct RGB color. The overlay only draws pixels; it does not capture the screen.";textSize=13f;setPadding(0,16,0,0)})
  root.addView(TextView(this).apply{text="A partial CPU wake lock is held while the overlay service runs. Android may stop a background service; reopen the app and start it again if needed.";textSize=12f;setPadding(0,12,0,0)})
  refresh()
  setContentView(ScrollView(this).apply{addView(root)})
  channel.setText(getSharedPreferences("display",MODE_PRIVATE).getString("channel","123"))
 }
 private fun validChannel(s:String)=s.matches(Regex("[A-Za-z0-9_-]{1,80}"))
 private fun send(message:String){
  val code=channel.text.toString().trim().ifBlank{getSharedPreferences("display",MODE_PRIVATE).getString("channel","")?:""}
  if(!validChannel(code)){toast("Enter the same private channel code used by the control center.");return}
  thread(name="pixel-command"){try{
   val c=(URL("https://ntfy.sh/$code").openConnection() as HttpURLConnection)
   c.requestMethod="POST";c.doOutput=true;c.connectTimeout=10000;c.readTimeout=10000
   c.setRequestProperty("Content-Type","text/plain; charset=utf-8")
   c.outputStream.use{it.write(message.toByteArray(Charsets.UTF_8))}
   val ok=c.responseCode in 200..299;c.disconnect()
   runOnUiThread{toast(if(ok)"Sent: $message" else "Command send failed.")}
  }catch(_:Exception){runOnUiThread{toast("Could not send command. Check internet and channel.")}}}
 }
 private fun toast(s:String)=Toast.makeText(this,s,Toast.LENGTH_LONG).show()
}