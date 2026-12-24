package com.zerr.agente.wear

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.SystemClock
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Ojos pixelados blancos sobre negro. Cada píxel se anima con un retardo
 * según su distancia al centro, así el cambio de forma se ve como una onda.
 * Port de la versión web del prototipo.
 */
class EyesView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    enum class Mode { IDLE, LISTENING, THINKING, SPEAKING, HAPPY, DOUBT, DIZZY }

    private companion object {
        const val G = 14                 // píxeles por ojo
        const val GAP = 3               // separación entre ojos
        const val COLS = G * 2 + GAP
        const val CX = 6.5f
        const val CY = 6.5f
        const val BLINK_MS = 200L
        const val FRAME_MS = 33L        // ~30 fps, ahorra batería
    }

    // Máscaras
    private val idle = shape(6.5f, 6.6f, 3f)
    private val listenA = shape(6.5f, 6.8f, 2.6f)
    private val listenB = shape(6.5f, 7.8f, 2.6f)
    private val think = shape(6.5f, 5.2f, 3f)
    private val talkA = shape(6.5f, 4.8f, 3f)
    private val talkB = shape(6.5f, 6.6f, 3f)
    private val happy = chevron()
    private val doubt = shape(5f, 4.6f, 2.4f)

    // Estado de animación
    private val cur = FloatArray(G * G)
    private val from = FloatArray(G * G)
    private val to = FloatArray(G * G)
    private val buf = FloatArray(G * G)
    private val bufRight = FloatArray(G * G)   // ojo derecho, espejado al izquierdo
    private var tStart = 0L
    private var tDur = 1L
    private var tweening = false

    private var mode = Mode.IDLE
    private var loopIdx = 0
    private var nextLoop = 0L
    private var nextWander = 0L
    private var nextBlink = 0L
    private var blinkStart = -100_000L

    // Toques: 4 toques en 3 segundos lo marean
    private var tapCount = 0
    private var lastTap = 0L
    private var dizzyUntil = 0L

    private var gx = 0f
    private var gy = 0f
    private var tgx = 0
    private var tgy = 0

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private val ticker = object : Runnable {
        override fun run() {
            step()
            invalidate()
            postDelayed(this, FRAME_MS)
        }
    }

    init {
        setBackgroundColor(Color.BLACK)
        setMode(Mode.IDLE)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        post(ticker)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(ticker)
        super.onDetachedFromWindow()
    }

    /** Cambia la expresión de los ojos con transición suave. */
    fun setMode(m: Mode) {
        mode = m
        loopIdx = 0
        nextLoop = SystemClock.uptimeMillis()
        setTarget(maskFor(m), if (m == Mode.DIZZY) 150 else 380)
        when (m) {
            Mode.DOUBT -> { tgx = -2; tgy = 1 }
            Mode.LISTENING, Mode.HAPPY -> { tgx = 0; tgy = 0 }
            else -> Unit
        }
    }

    /** Cada toque en la pantalla hace pestañear; 4 toques seguidos marean. */
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_UP) {
            val now = SystemClock.uptimeMillis()
            tapCount = if (now - lastTap > 3000) 1 else tapCount + 1
            lastTap = now
            blinkStart = now
            nextBlink = now + 3000 + Random.nextLong(3000)
            if (tapCount >= 4) {
                tapCount = 0
                dizzyUntil = now + 5000
                setMode(Mode.DIZZY)
            }
            performClick()
        }
        return true
    }

    private fun maskFor(m: Mode): FloatArray = when (m) {
        Mode.IDLE -> idle
        Mode.LISTENING -> listenA
        Mode.THINKING -> think
        Mode.SPEAKING -> talkB
        Mode.HAPPY -> happy
        Mode.DOUBT -> doubt
        Mode.DIZZY -> idle
    }

    private fun loopFor(m: Mode): List<FloatArray>? = when (m) {
        Mode.LISTENING -> listOf(listenA, listenB)
        Mode.SPEAKING -> listOf(talkA, talkB)
        else -> null
    }

    private fun loopIntervalFor(m: Mode): Long = when (m) {
        Mode.LISTENING -> 500L
        else -> 300L
    }

    private fun step() {
        val now = SystemClock.uptimeMillis()

        // Mirada
        when (mode) {
            Mode.IDLE, Mode.SPEAKING -> if (now > nextWander) {
                tgx = Random.nextInt(-2, 3)
                tgy = Random.nextInt(-1, 2)
                nextWander = now + 2200 + Random.nextInt(2500)
            }
            Mode.THINKING -> {
                tgx = (sin(now / 500.0) * 2).roundToInt()
                tgy = -1
            }
            Mode.DIZZY -> {
                // Mirada fija: solo giran las espirales
                tgx = 0
                tgy = 0
                if (now > dizzyUntil) setMode(Mode.IDLE)
            }
            else -> Unit
        }
        gx += (tgx - gx) * 0.18f
        gy += (tgy - gy) * 0.18f

        // Bucle de forma (escuchar y hablar)
        loopFor(mode)?.let { loop ->
            if (now > nextLoop) {
                loopIdx = (loopIdx + 1) % loop.size
                setTarget(loop[loopIdx], 200)
                nextLoop = now + loopIntervalFor(mode)
            }
        }

        // Transición entre formas
        val p = if (tweening) (now - tStart).toFloat() / tDur else 1f
        if (tweening && p >= 1f) {
            tweening = false
            to.copyInto(cur)
        }
        for (i in 0 until G * G) {
            buf[i] = if (tweening) valueAt(i, p) else cur[i]
        }

        // Pensando: brillo que titila
        if (mode == Mode.THINKING) {
            val k = 0.7f + 0.3f * sin(now / 220.0).toFloat()
            for (i in buf.indices) buf[i] *= k
        }
        // Mareado: dos espirales de Arquímedes (2,25 vueltas) espejadas entre los ojos.
        // Cada una hace un vaivén de 135° a cada lado, a ritmos distintos.
        if (mode == Mode.DIZZY) {
            val secs = now / 1000.0
            val rotL = (0.75 * PI * sin(secs * 2.2)).toFloat()
            val rotR = (0.75 * PI * sin(secs * 1.5 + 2.0)).toFloat()
            for (y in 0 until G) for (x in 0 until G) {
                val i = y * G + x
                val inside = idle[i] >= 0.5f
                buf[i] = if (inside) spiralOn(x - CX, y - CY, rotL) else 0f
                bufRight[i] = if (inside) spiralOn(CX - x, y - CY, rotR) else 0f
            }
        }

        // Parpadeo
        if (now > nextBlink && now - blinkStart > BLINK_MS + 50) {
            blinkStart = now
            nextBlink = now + 3000 + Random.nextLong(3000)
        }
        val bq = (now - blinkStart).toFloat() / BLINK_MS
        if (mode != Mode.DIZZY && bq in 0f..1f) {
            val raw = if (bq < 0.5f) bq * 2 else (1 - bq) * 2
            val k = ease(raw)
            val lim = 0.5f + (1 - k) * ((G - 1) / 2f)
            for (y in 0 until G) {
                if (abs(y - CY) > lim) for (x in 0 until G) {
                    buf[y * G + x] = 0f
                    bufRight[y * G + x] = 0f
                }
            }
        }
    }

    private fun setTarget(mask: FloatArray, durMs: Long) {
        val now = SystemClock.uptimeMillis()
        if (tweening) {
            val p = ((now - tStart).toFloat() / tDur).coerceIn(0f, 1f)
            for (i in 0 until G * G) from[i] = valueAt(i, p)
        } else {
            cur.copyInto(from)
        }
        mask.copyInto(to)
        tStart = now
        tDur = durMs
        tweening = true
    }

    private fun valueAt(i: Int, p: Float): Float {
        val x = i % G
        val y = i / G
        val d = (abs(x - CX) + abs(y - CY)) / G
        val lp = ((p - d * 0.45f) / 0.55f).coerceIn(0f, 1f)
        return from[i] + (to[i] - from[i]) * ease(lp)
    }

    private fun ease(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return if (c < 0.5f) 4 * c * c * c else 1 - (-2 * c + 2).let { it * it * it } / 2
    }

    private fun shape(rx: Float, ry: Float, p: Float, cy: Float = CY): FloatArray {
        val m = FloatArray(G * G)
        for (y in 0 until G) for (x in 0 until G) {
            val a = abs(x - CX) / rx
            val b = abs(y - cy) / ry
            val v = Math.pow(a.toDouble(), p.toDouble()) + Math.pow(b.toDouble(), p.toDouble())
            m[y * G + x] = if (v <= 1.0) 1f else 0f
        }
        return m
    }

    /**
     * Espiral de Arquímedes de 2,25 vueltas: el ángulo del brazo crece con el radio
     * (4,5π en el borde). rot es el giro actual del brazo. Devuelve 1 si el píxel cae sobre el brazo.
     */
    private fun spiralOn(dx: Float, dy: Float, rot: Float): Float {
        val r = sqrt(dx * dx + dy * dy) / 6.5f
        if (r > 1f) return 0f
        val theta = atan2(dy, dx).toDouble()
        val armAngle = 4.5 * PI * r + rot
        var d = theta - armAngle
        d -= 2 * PI * floor((d + PI) / (2 * PI))   // llevar a [-π, π)
        return if (abs(d) < 0.9) 1f else 0f
    }

    private fun chevron(): FloatArray {
        val m = FloatArray(G * G)
        for (y in 0 until G) for (x in 0 until G) {
            val top = 2f + abs(x - CX) * 1.1f
            if (y >= top && y < top + 2.6f) m[y * G + x] = 1f
        }
        return m
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.BLACK)

        val w = width.toFloat()
        val h = height.toFloat()
        val cell = maxOf(2f, (minOf(w, h) * 0.8f / COLS).toInt().toFloat())
        val ox = (w - COLS * cell) / 2f
        val oy = (h - G * cell) / 2f
        val pad = cell * 0.1f
        val sx = gx.roundToInt()
        val sy = gy.roundToInt()

        for (eyeX in intArrayOf(0, G + GAP)) {
            for (y in 0 until G) for (x in 0 until G) {
                val mx = x - sx
                val my = y - sy
                if (mx < 0 || my < 0 || mx >= G || my >= G) continue
                val src = if (eyeX != 0 && mode == Mode.DIZZY) bufRight else buf
                val v = src[my * G + mx]
                if (v < 0.02f) continue
                paint.color = Color.argb((v * 255).toInt(), 255, 255, 255)
                canvas.drawRect(
                    ox + (eyeX + x) * cell + pad,
                    oy + y * cell + pad,
                    ox + (eyeX + x + 1) * cell - pad,
                    oy + (y + 1) * cell - pad,
                    paint
                )
            }
        }
    }
}
