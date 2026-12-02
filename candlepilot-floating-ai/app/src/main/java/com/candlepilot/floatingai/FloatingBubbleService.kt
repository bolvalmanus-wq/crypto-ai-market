package com.candlepilot.floatingai
import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.TextView
import kotlin.math.abs
class FloatingBubbleService:AccessibilityService(){
 private lateinit var wm:WindowManager
 private var bubble:TextView?=null
 private val handler=Handler(Looper.getMainLooper())
 private var px=0;private var py=0;private var downX=0f;private var downY=0f;private var moved=false
 private val refresh=object:Runnable{override fun run(){
  val v=bubble
  if(v!=null){val p=getSharedPreferences("scan",MODE_PRIVATE);val result=p.getString("result","CP • READY")?:"CP • READY";v.text=result;v.contentDescription=result}
  handler.postDelayed(this,1000)
 }}
 override fun onServiceConnected(){
  super.onServiceConnected();wm=getSystemService(WINDOW_SERVICE) as WindowManager
  val v=TextView(this).apply{text="CP • READY";textSize=12f;setTextColor(Color.WHITE);gravity=Gravity.CENTER;setPadding(14,11,14,11);background=GradientDrawable().apply{setColor(Color.rgb(25,45,70));cornerRadius=48f;setStroke(2,Color.rgb(80,190,160))}}
  val p=WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT)
  p.gravity=Gravity.TOP or Gravity.START;p.x=24;p.y=220
  v.setOnTouchListener{view,e->when(e.action){
   MotionEvent.ACTION_DOWN->{px=p.x;py=p.y;downX=e.rawX;downY=e.rawY;moved=false;true}
   MotionEvent.ACTION_MOVE->{val dx=(e.rawX-downX).toInt();val dy=(e.rawY-downY).toInt();if(abs(dx)>5||abs(dy)>5)moved=true;p.x=px+dx;p.y=py+dy;wm.updateViewLayout(view,p);true}
   MotionEvent.ACTION_UP->{if(!moved){view.performClick();getSharedPreferences("scan",MODE_PRIVATE).edit().putBoolean("manual",true).putString("result","SCANNING…").apply();(view as TextView).text="SCANNING…"};true}
   else->true
  }}
  v.setOnClickListener{}
  wm.addView(v,p);bubble=v;handler.post(refresh)
 }
 override fun onAccessibilityEvent(event:AccessibilityEvent?){/* No broker UI tree access. */}
 override fun onInterrupt(){}
 override fun onDestroy(){handler.removeCallbacks(refresh);bubble?.let{wm.removeView(it)};bubble=null;super.onDestroy()}
}
