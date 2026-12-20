package com.teasensei.app

internal const val POUR_DURATION_MS = 2700L
internal data class PourPose(val lift:Float,val tilt:Float,val flow:Float,val fill:Float,val tear:Float)
internal fun smooth(a:Float,b:Float,t:Float):Float {val v=((t-a)/(b-a)).coerceIn(0f,1f);return v*v*(3f-2f*v)}
internal fun pourPose(progress:Float):PourPose {
    val p=progress.coerceIn(0f,1f)
    val lift=smooth(0f,.20f,p)*(1f-smooth(.78f,1f,p))
    val tilt=smooth(.08f,.30f,p)*(1f-smooth(.77f,.98f,p))
    val flow=smooth(.30f,.39f,p)*(1f-smooth(.72f,.81f,p))
    val fill=smooth(.34f,.81f,p)
    val tear=if(p in .80f.. .91f) ((p-.80f)/.11f) else -1f
    return PourPose(lift,tilt,flow,fill,tear)
}
