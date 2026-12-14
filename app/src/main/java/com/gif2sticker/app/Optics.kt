package com.gif2sticker.app

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.drawPlainBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.effect
import kotlin.math.*

// Pixel coordinates in the captured sibling layer. Smooth union of the travelling lens
// and the contact patch gives a continuous surface normal through the neck.
internal const val LENS = """
uniform shader content;
uniform float2 extent;
uniform float inset;
uniform float power;
uniform float fringe;
uniform float2 finger;
uniform float pressure;
uniform float centerX;
uniform float stretch;

float capsule(float2 p, float2 mid, float w, float r) {
    float2 d=p-mid;
    d.x -= clamp(d.x,-w,w);
    return length(d)-r;
}
float surface(float2 p) {
    float r=extent.y*0.405;
    float a=capsule(p,float2(centerX,extent.y*.5),max(extent.x/6.0-r,0.0)+stretch,r);
    float b=length(p-finger)-r*.86*pressure;
    float k=r*.86;
    float h=max(k-abs(a-b),0.0)/k;
    return mix(a,min(a,b)-h*h*k*.25,pressure);
}
half4 main(float2 p) {
    float2 uv=p-inset;
    float2 halfSize=extent*.5;
    float edge=capsule(uv,halfSize,max(halfSize.x-halfSize.y,0.0),halfSize.y);
    float d=surface(uv);
    float2 g=float2(surface(uv+float2(1,0))-d,surface(uv+float2(0,1))-d);
    float2 q=uv-halfSize;
    q.x-=clamp(q.x,-halfSize.x+halfSize.y,halfSize.x-halfSize.y);
    float bevel=extent.y*.24;
    float2 slope=g*(1.0-smoothstep(0.0,bevel,abs(d)))+
        q/max(1.0,length(q))*(1.0-smoothstep(0.0,bevel,abs(edge)));
    float2 delta=(uv-finger)/max(1.0,extent.y);
    slope+=pressure*delta*exp(-dot(delta,delta)*5.0);
    float2 lo=float2(inset+.5);
    float2 hi=extent+inset-.5;
    float2 at=p-power*slope;
    half4 col=content.eval(clamp(at,lo,hi));
    if(fringe>0.0) {
        col.r=content.eval(clamp(at-slope*fringe,lo,hi)).r;
        col.b=content.eval(clamp(at+slope*fringe,lo,hi)).b;
    }
    float2 light=normalize(float2(-.48,-1.0)+pressure*delta*.55);
    float gloss=pow(clamp(dot(slope,light),0.0,1.0),5.0);
    float core=1.0-smoothstep(-1.0,1.0,d);
    col.rgb=clamp(col.rgb+half3((gloss*.31+core*.09)*float(col.a)),half3(0),half3(col.a));
    return col;
}
"""

internal const val WAVE = """
uniform shader content;
uniform float2 origin;
uniform float2 extent;
uniform float progress;
uniform float strength;
uniform float unitPx;
half4 main(float2 p) {
    float2 v=(p-origin)/unitPx;
    float r=length(v);
    float phase=r-progress*290.0;
    float envelope=exp(-phase*phase/1600.0)*smoothstep(0.0,.08,progress)*(1.0-progress);
    float wave=sin(phase*.19)*envelope*strength;
    float2 at=p+v/max(r,1.0)*wave*unitPx*14.0;
    half4 c=content.eval(clamp(at,float2(.5),extent-.5));
    c.rgb=clamp(c.rgb+half3(wave*.075*float(c.a)),half3(0.0),half3(c.a));
    return c;
}
"""

internal data class Motion(val reduced:Boolean, val damping:Float=.81f, val stiffness:Float=440f)
internal val LocalMotion = staticCompositionLocalOf { Motion(false) }

internal fun Modifier.elastic(enabled:Boolean=true):Modifier = composed {
    val motion=LocalMotion.current
    if (!enabled || motion.reduced) return@composed this
    var down by remember { mutableStateOf(false) }
    var anchor by remember { mutableStateOf(Offset(.5f,.5f)) }
    val amount=animateFloatAsState(if(down) 1f else 0f,spring(motion.damping,motion.stiffness),label="press")
    pointerInput(Unit) {
        awaitEachGesture {
            val point=awaitFirstDown(false,PointerEventPass.Initial)
            anchor=Offset(point.position.x/size.width,point.position.y/size.height)
            down=true
            try { waitForUpOrCancellation(PointerEventPass.Initial) } finally { down=false }
        }
    }.graphicsLayer {
        val t=amount.value
        transformOrigin=TransformOrigin(anchor.x,anchor.y)
        scaleX=1f+.018f*t
        scaleY=1f-.075f*t
        rotationZ=(anchor.x-.5f)*1.6f*t
        translationY=t*1.5.dp.toPx()
    }
}

internal class Ripple {
    var center by mutableStateOf(Offset.Zero)
    var pulse by mutableIntStateOf(0)
    fun at(point:Offset) { center=point; pulse++ }
}

@Composable internal fun Modifier.water(ripple:Ripple, enabled:Boolean, seconds:Float, intensity:Float):Modifier {
    if(!enabled) return this
    val shader=remember { runCatching { RuntimeShader(WAVE) }.getOrNull() } ?: return this
    val t=remember { Animatable(1f) }
    LaunchedEffect(ripple.pulse) {
        if(ripple.pulse>0) {
            t.snapTo(0f)
            t.animateTo(1f,tween((seconds*1000).toInt(),easing=LinearEasing))
        }
    }
    return graphicsLayer {
        renderEffect=if(t.value>=1f) null else runCatching {
            shader.setFloatUniform("origin",ripple.center.x,ripple.center.y)
            shader.setFloatUniform("extent",size.width,size.height)
            shader.setFloatUniform("progress",t.value)
            shader.setFloatUniform("strength",intensity)
            shader.setFloatUniform("unitPx",density)
            RenderEffect.createRuntimeShaderEffect(shader,"content").asComposeRenderEffect()
        }.getOrNull()
    }
}

internal data class Glass(val on:Boolean,val depth:Float,val blur:Float,val dispersion:Boolean,val tint:Float)

private fun BackdropEffectScope.refract(glass:Glass, center:Float, finger:Offset, pressure:Float, stretch:Float) {
    if(size.minDimension<2f)return
    if(glass.blur>0f)blur(glass.blur*density*.35f)
    runCatching {
        val shader=obtainRuntimeShader("gifpeel-nav",LENS)
        shader.setFloatUniform("extent",size.width,size.height)
        shader.setFloatUniform("inset",padding)
        shader.setFloatUniform("power",glass.depth*.43f*density)
        shader.setFloatUniform("fringe",if(glass.dispersion) 1.25f*density else 0f)
        shader.setFloatUniform("centerX",center*size.width)
        shader.setFloatUniform("pressure",pressure.coerceIn(0f,1f))
        shader.setFloatUniform("finger",finger.x,finger.y)
        shader.setFloatUniform("stretch",stretch*size.height)
        effect(RenderEffect.createRuntimeShaderEffect(shader,"content"))
    }
}

@Composable internal fun Dock(backdrop:LayerBackdrop, glass:Glass, selected:Int, modifier:Modifier, choose:(Int)->Unit) {
    val motion=LocalMotion.current
    val colors=MaterialTheme.colorScheme
    val select by rememberUpdatedState(choose)
    var drag by remember { mutableStateOf<Float?>(null) }
    var point by remember { mutableStateOf(Offset.Zero) }
    var pressing by remember { mutableStateOf(false) }
    val target=drag ?: selected.toFloat()
    val slide=animateFloatAsState(target,if(motion.reduced || drag!=null) snap() else spring(motion.damping,motion.stiffness),label="travel")
    val contact=animateFloatAsState(if(pressing && !motion.reduced)1f else 0f,spring(.83f,560f),label="contact")
    val shape=CircleShape
    BoxWithConstraints(modifier.fillMaxWidth().heightIn(min=68.dp).clip(shape).then(
        if(glass.on) Modifier.drawPlainBackdrop(backdrop=backdrop,shape={shape},effects={
            refract(glass,(slide.value+.5f)/3f,point,contact.value,
                if(motion.reduced)0f else min(.22f,abs(target-slide.value)*.16f+contact.value*.055f))
        }) else Modifier
    ).background(colors.surface.copy(alpha=if(glass.on) .46f+glass.tint*.8f else 1f))
        .border(1.dp,colors.onSurface.copy(alpha=.14f),shape)) {
        val cell=maxWidth/3
        Box(Modifier.matchParentSize().padding(vertical=6.dp)) {
            Box(Modifier.offset { IntOffset((slide.value*cell.toPx()).roundToInt(),0) }
                .width(cell).fillMaxHeight().padding(horizontal=5.dp).background(colors.primary.copy(alpha=.18f),shape))
        }
        Row(Modifier.fillMaxWidth().pointerInput(Unit) {
            awaitEachGesture {
                point=awaitFirstDown(false,PointerEventPass.Initial).position
                pressing=true
                try {
                    do {
                        val event=awaitPointerEvent(PointerEventPass.Initial)
                        point=event.changes.first().position
                    } while(event.changes.any { it.pressed })
                } finally { pressing=false }
            }
        }.pointerInput(motion) {
            val velocity=VelocityTracker()
            detectHorizontalDragGestures(
                onDragStart={velocity.resetTracking()},
                onDragEnd={
                    val speed=velocity.calculateVelocity().x / size.width
                    val projected=(drag ?: 0f)+(if(motion.reduced)0f else (speed*.16f).coerceIn(-.45f,.45f))
                    drag=null
                    select(projected.roundToInt().coerceIn(0,2))
                },onDragCancel={drag=null}
            ){change,_ ->
                change.consume()
                velocity.addPosition(change.uptimeMillis,change.position)
                drag=(change.position.x/size.width*3-.5f).coerceIn(-.05f,2.05f)
            }
        }) {
            listOf("Import","Editor","Library").forEachIndexed { i,title ->
                val tint=if(selected==i)colors.primary else colors.onSurface
                Column(Modifier.weight(1f).heightIn(min=68.dp).clip(shape)
                    .selectable(selected==i,role=Role.Tab,onClick={select(i)}).padding(vertical=10.dp),
                    horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                    NavGlyph(i,tint,20)
                    Text(title,color=tint,fontSize=12.sp,lineHeight=17.sp,fontWeight=FontWeight.SemiBold)
                }
            }
        }
    }
}
