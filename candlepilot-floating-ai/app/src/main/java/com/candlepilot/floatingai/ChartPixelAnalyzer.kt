package com.candlepilot.floatingai
import android.graphics.Bitmap
import kotlin.math.max
import kotlin.math.min
data class PixelCandle(val open:Float,val high:Float,val low:Float,val close:Float,val green:Boolean)
object ChartPixelAnalyzer {
 fun extract(bitmap:Bitmap):List<PixelCandle>{
  val w=bitmap.width;val h=bitmap.height;if(w<100||h<100)return emptyList()
  val top=(h*.12f).toInt();val bottom=(h*.86f).toInt()
  val active=ArrayList<Triple<Int,Pair<Int,Int>,Boolean>>()
  for(x in (w*.04f).toInt() until (w*.96f).toInt() step 2){
   var minY=bottom;var maxY=top;var green=0;var red=0
   for(y in top until bottom step 2){
    val c=bitmap.getPixel(x,y);val r=(c shr 16)and 255;val g=(c shr 8)and 255;val b=c and 255
    if(g>105&&g>r*1.28&&g>b*1.12){green++;minY=minOf(minY,y);maxY=maxOf(maxY,y)}
    if(r>120&&r>g*1.28&&r>b*1.12){red++;minY=minOf(minY,y);maxY=maxOf(maxY,y)}
   }
   if(green+red>=max(3,(bottom-top)/180))active.add(Triple(x,minY to maxY,green>=red))
  }
  val groups=ArrayList<MutableList<Triple<Int,Pair<Int,Int>,Boolean>>>()
  for(p in active){val last=groups.lastOrNull();if(last==null||p.first-last.last().first>10)groups.add(mutableListOf(p))else last.add(p)}
  return groups.mapNotNull{g->
   val isGreen=g.count{it.third}*2>=g.size
   val yTop=g.map{it.second.first}.minOrNull()?:return@mapNotNull null
   val yBottom=g.map{it.second.second}.maxOrNull()?:return@mapNotNull null
   val mid=(yTop+yBottom)/2f
   // Vertical chart coordinate is a relative price proxy, not a quoted asset price.
   val close=10000f-mid*.01f;val body=max(.005f,(yBottom-yTop)*.002f)
   val open=if(isGreen)close-body else close+body
   PixelCandle(open,max(open,close)+body,min(open,close)-body,close,isGreen)
  }.takeLast(80)
 }
}
