package com.candlepilot.floatingai
import kotlin.math.abs
object SignalEngine {
 fun evaluate(candles:List<PixelCandle>):String {
  if(candles.size<26)return "WAIT • LOW DATA"
  val c=candles.map{it.close}
  fun ema(p:Int):Double { val k=2.0/(p+1.0);var v=c.take(p).average().toDouble();for(i in p until c.size)v=c[i]*k+v*(1-k);return v }
  val fast=ema(9);val slow=ema(21)
  val d=c.zipWithNext{a,b->(b-a).toDouble()}.takeLast(14)
  val rs=d.filter{it>0}.sum()/( -d.filter{it<0}.sum()+1e-9)
  val rsi=100.0-100.0/(1.0+rs)
  val up=fast>slow&&rsi in 52.0..68.0
  val down=fast<slow&&rsi in 32.0..48.0
  if(abs(fast-slow)/(abs(slow)+1e-9)<0.000002||up==down)return "WAIT • LOW CONFIDENCE"
  return if(up)"LONG? • EXPERIMENTAL" else "SHORT? • EXPERIMENTAL"
 }
}
