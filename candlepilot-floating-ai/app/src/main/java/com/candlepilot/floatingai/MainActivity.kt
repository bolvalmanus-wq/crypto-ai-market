package com.candlepilot.floatingai
import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.os.Handler
import android.os.Looper

class MainActivity:Activity(){
 private lateinit var status:TextView
 private val handler=Handler(Looper.getMainLooper())
 private val refresh=object:Runnable{override fun run(){
  if(::status.isInitialized){
   val p=getSharedPreferences("scan",Context.MODE_PRIVATE)
   status.text=p.getString("result","CP • READY") ?: "CP • READY"
  }
  handler.postDelayed(this,1000)
 }}
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState)
  val root=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(24,36,24,24);gravity=Gravity.CENTER}
  status=TextView(this).apply{text="CANDLEPILOT • READY";textSize=18f;gravity=Gravity.CENTER}
  root.addView(status)
  root.addView(TextView(this).apply{text="১) স্ক্রিন বিশ্লেষণের অনুমতি দিন। ২) Pocket Option-এর M1 চার্ট খুলুন। ৩) অ্যাপের Float বাটন চাপুন। PiP উইন্ডোটি স্ক্রিনে ভাসবে।";textSize=15f;setPadding(0,20,0,20)})
  root.addView(Button(this).apply{text="১. Allow screen analysis";setOnClickListener{val mgr=getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager;startActivityForResult(mgr.createScreenCaptureIntent(),71)}})
  root.addView(Button(this).apply{text="২. Float CandlePilot";setOnClickListener{enterFloatingMode()}})
  root.addView(TextView(this).apply{text="নিরাপত্তা: এই সংস্করণে Accessibility Service নেই। PiP ব্যবহার করে ভাসমান উইন্ডো দেখায়। চার্ট-পিক্সেল বিশ্লেষণ পরীক্ষামূলক; প্রকৃত OHLC নয় এবং লাভ/নির্ভুলতার নিশ্চয়তা নেই।";textSize=13f;setPadding(0,18,0,0)})
  setContentView(root)
  handler.post(refresh)
 }
 private fun enterFloatingMode(){
  if(Build.VERSION.SDK_INT>=26){
   val params=PictureInPictureParams.Builder().setAspectRatio(Rational(4,1)).build()
   enterPictureInPictureMode(params)
  }
 }
 @Deprecated("Legacy result API required for simple consent flow")
 override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?){super.onActivityResult(requestCode,resultCode,data);if(requestCode==71&&resultCode==RESULT_OK&&data!=null){
  val i=Intent(this,ScreenCaptureService::class.java).putExtra("resultCode",resultCode).putExtra("data",data)
  if(Build.VERSION.SDK_INT>=26)startForegroundService(i)else startService(i)
  status.text="CP • SCANNING"
 }}
 override fun onDestroy(){handler.removeCallbacks(refresh);super.onDestroy()}
}