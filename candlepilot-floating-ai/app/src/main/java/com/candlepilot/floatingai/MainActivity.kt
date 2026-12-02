package com.candlepilot.floatingai
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
class MainActivity:Activity(){
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState)
  val root=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(28,48,28,24)}
  root.addView(TextView(this).apply{text="CandlePilot Floating AI\n\n১) প্রথমে স্ক্রিন শেয়ার অনুমতি দিন।\n২) তারপর Accessibility settings থেকে CandlePilot Floating Button চালু করুন।\n৩) Pocket Option-এর M1 চার্ট খুলে ভাসমান বাটনে চাপুন।";textSize=18f})
  root.addView(Button(this).apply{text="১. Allow screen analysis";setOnClickListener{val mgr=getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager;startActivityForResult(mgr.createScreenCaptureIntent(),71)}})
  root.addView(Button(this).apply{text="২. Enable floating button";setOnClickListener{startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))}})
  root.addView(TextView(this).apply{text="\nসতর্কতা: চার্ট-পিক্সেল থেকে ক্যান্ডেল অনুমান করা হয়; এটি পরীক্ষামূলক, প্রকৃত OHLC নয়। WAIT/LOW DATA দেখালে ট্রেড করবেন না। লাভ বা নির্ভুলতার নিশ্চয়তা নেই।";textSize=14f})
  setContentView(root)
 }
 @Deprecated("Legacy result API required for simple consent flow")
 override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?){super.onActivityResult(requestCode,resultCode,data);if(requestCode==71&&resultCode==RESULT_OK&&data!=null){
  val i=Intent(this,ScreenCaptureService::class.java).putExtra("resultCode",resultCode).putExtra("data",data)
  if(Build.VERSION.SDK_INT>=26)startForegroundService(i)else startService(i)
 }}
}
