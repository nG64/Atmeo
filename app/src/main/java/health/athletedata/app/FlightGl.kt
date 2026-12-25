package health.athletedata.app

import android.graphics.Bitmap
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20
import android.opengl.GLUtils
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/**
 * Zeichnet das Gelände mit der Grafikeinheit in ein unsichtbares Bild. Anlegen, zeichnen und schließen immer im selben Thread.
 * [photo] liefert das Luftbild einer Kachel, sobald sie zum ersten Mal zu sehen ist.
 */
class FlightGl(private val flight: Flight, tiles: List<MapTiles.Tile>, private val photo: (MapTiles.Tile) -> Bitmap?) : java.io.Closeable {
    private val w = flight.w; private val h = flight.h
    private val dpy = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
    private var ctx = EGL14.EGL_NO_CONTEXT; private var srf = EGL14.EGL_NO_SURFACE
    private class Part(val tile: MapTiles.Tile, val box: DoubleArray, val vbo: Int) { var tex = 0; var used = 0 }
    private var parts = emptyList<Part>()
    private var land = 0; private var sky = 0; private var index = 0; private var count = 0; private var frame = 0
    private val pixels = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
    private val quad = floats(FloatArray(20))

    init { try { open(); build(tiles) } catch (e: Throwable) { close(); throw e } }

    private fun open() {
        check(EGL14.eglInitialize(dpy, IntArray(2), 0, IntArray(2), 1)) { "eglInitialize" }
        val cfg = arrayOfNulls<EGLConfig>(1); val n = IntArray(1)
        // Mit Kantenglättung, wenn das Handy sie hier anbietet
        for (samples in intArrayOf(4, 0)) { EGL14.eglChooseConfig(dpy, intArrayOf(EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT, EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_DEPTH_SIZE, 24, EGL14.EGL_SAMPLES, samples, EGL14.EGL_NONE), 0, cfg, 0, 1, n, 0); if (n[0] > 0) break }
        val c = checkNotNull(cfg[0]) { "no egl config" }
        ctx = EGL14.eglCreateContext(dpy, c, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
        srf = EGL14.eglCreatePbufferSurface(dpy, c, intArrayOf(EGL14.EGL_WIDTH, w, EGL14.EGL_HEIGHT, h, EGL14.EGL_NONE), 0)
        check(ctx != EGL14.EGL_NO_CONTEXT && srf != EGL14.EGL_NO_SURFACE && EGL14.eglMakeCurrent(dpy, srf, srf, ctx)) { "egl ${EGL14.eglGetError()}" }
    }

    private fun program(v: String, f: String, vararg attrs: String): Int {
        val p = GLES20.glCreateProgram()
        for ((type, src) in listOf(GLES20.GL_VERTEX_SHADER to v, GLES20.GL_FRAGMENT_SHADER to f)) { val s = GLES20.glCreateShader(type); GLES20.glShaderSource(s, src); GLES20.glCompileShader(s)
            val ok = IntArray(1); GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0); check(ok[0] != 0) { "shader: " + GLES20.glGetShaderInfoLog(s) }; GLES20.glAttachShader(p, s) }
        attrs.forEachIndexed { i, a -> GLES20.glBindAttribLocation(p, i, a) }
        GLES20.glLinkProgram(p); val ok = IntArray(1); GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0); check(ok[0] != 0) { "link: " + GLES20.glGetProgramInfoLog(p) }
        return p
    }
    private fun floats(a: FloatArray): FloatBuffer = ByteBuffer.allocateDirect(a.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(a); position(0) }

    private fun build(tiles: List<MapTiles.Tile>) {
        land = program(LAND_V, LAND_F, "p", "t"); sky = program(SKY_V, SKY_F, "p", "d")
        val m = G + 2; val ix = ShortArray((m - 1) * (m - 1) * 6); var q = 0
        for (j in 0 until m - 1) for (i in 0 until m - 1) { val a = j * m + i; for (e in intArrayOf(a, a + m, a + 1, a + 1, a + m, a + m + 1)) ix[q++] = e.toShort() }
        count = ix.size; val ids = IntArray(tiles.size + 1); GLES20.glGenBuffers(ids.size, ids, 0); index = ids[0]
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, index)
        GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, ix.size * 2, ByteBuffer.allocateDirect(ix.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer().apply { put(ix); position(0) }, GLES20.GL_STATIC_DRAW)
        parts = tiles.mapIndexed { n, t -> val b = flight.world(t); val s = b[2] - b[0]; val v = FloatArray(m * m * 5)
            for (j in 0 until m) for (i in 0 until m) {
                // Ein Rand ringsum hängt nach unten und schließt Lücken zu gröberen Nachbarn
                val a = (i - 1).coerceIn(0, G - 1); val c = (j - 1).coerceIn(0, G - 1); val fx = a / (G - 1f); val fy = c / (G - 1f)
                val x = b[0] + s * fx; val y = b[3] - (b[3] - b[1]) * fy; val o = (j * m + i) * 5
                v[o] = x.toFloat(); v[o + 1] = y.toFloat(); v[o + 2] = flight.height(x, y) - if (a != i - 1 || c != j - 1) (s * 0.06).toFloat() else 0f; v[o + 3] = fx; v[o + 4] = fy }
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, ids[n + 1]); GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, v.size * 4, floats(v), GLES20.GL_STATIC_DRAW); Part(t, b, ids[n + 1]) }
        GLES20.glViewport(0, 0, w, h); GLES20.glEnable(GLES20.GL_DEPTH_TEST); GLES20.glDepthFunc(GLES20.GL_LEQUAL); GLES20.glDisable(GLES20.GL_DITHER)
        check(GLES20.glGetError() == 0) { "gl build" }
    }

    private fun texture(p: Part) {
        val b = photo(p.tile) ?: Bitmap.createBitmap(intArrayOf(FlightTiles.LAND, FlightTiles.LAND, FlightTiles.LAND, FlightTiles.LAND), 2, 2, Bitmap.Config.ARGB_8888)
        // Halber Speicher je Punkt: Fürs Auge kein Unterschied, aber Platz für alle Kacheln im Blick
        val small = if (b.config == Bitmap.Config.RGB_565) b else b.copy(Bitmap.Config.RGB_565, false).also { b.recycle() }
        val id = IntArray(1); GLES20.glGenTextures(1, id, 0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR); GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE); GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        if (GLES20.glGetString(GLES20.GL_EXTENSIONS)?.contains("texture_filter_anisotropic") == true) GLES20.glTexParameterf(GLES20.GL_TEXTURE_2D, 0x84FE, 4f)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, small, 0); GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D); small.recycle(); p.tex = id[0]
    }

    /** Zeichnet den Blick [c] nach [out] (Größe w × h). */
    fun draw(c: Flight.Cam, out: Bitmap) {
        frame++
        GLES20.glClearColor(0f, 0f, 0f, 1f); GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT); GLES20.glDepthMask(false); GLES20.glUseProgram(sky)
        quad.position(0); for ((x, y) in listOf(-1f to -1f, 1f to -1f, -1f to 1f, 1f to 1f)) { quad.put(x); quad.put(-y); quad.put(c.ray(x, y)) }
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0); GLES20.glEnableVertexAttribArray(0); GLES20.glEnableVertexAttribArray(1)
        quad.position(0); GLES20.glVertexAttribPointer(0, 2, GLES20.GL_FLOAT, false, 20, quad); quad.position(2); GLES20.glVertexAttribPointer(1, 3, GLES20.GL_FLOAT, false, 20, quad)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4); GLES20.glDepthMask(true)

        GLES20.glUseProgram(land); GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(land, "m"), 1, false, c.matrix(), 0); GLES20.glUniform2f(GLES20.glGetUniformLocation(land, "fog"), c.fogNear.toFloat(), c.fogFar.toFloat())
        GLES20.glUniform1i(GLES20.glGetUniformLocation(land, "s"), 0); GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, index)
        for (p in parts) if (flight.sees(c, p.box)) {
            if (p.tex == 0) texture(p) else GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, p.tex)
            p.used = frame; GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, p.vbo); GLES20.glVertexAttribPointer(0, 3, GLES20.GL_FLOAT, false, 20, 0); GLES20.glVertexAttribPointer(1, 2, GLES20.GL_FLOAT, false, 20, 12)
            GLES20.glDrawElements(GLES20.GL_TRIANGLES, count, GLES20.GL_UNSIGNED_SHORT, 0)
        }
        pixels.position(0); GLES20.glReadPixels(0, 0, w, h, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixels); val e = GLES20.glGetError()
        if (e == GLES20.GL_OUT_OF_MEMORY) throw OutOfMemoryError("gl"); check(e == 0) { "gl $e" }
        pixels.position(0); out.copyPixelsFromBuffer(pixels)
        // Was lange nicht zu sehen war, macht Platz
        parts.filter { it.tex != 0 && frame - it.used > 20 }.forEach { GLES20.glDeleteTextures(1, intArrayOf(it.tex), 0); it.tex = 0 }
    }

    override fun close() {
        if (dpy == EGL14.EGL_NO_DISPLAY) return
        EGL14.eglMakeCurrent(dpy, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        // Mit dem Kontext verschwinden auch alle Bilder und Punkte; die Anzeige selbst gehört der ganzen App und bleibt
        if (srf != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(dpy, srf); if (ctx != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(dpy, ctx)
        srf = EGL14.EGL_NO_SURFACE; ctx = EGL14.EGL_NO_CONTEXT; parts = emptyList(); EGL14.eglReleaseThread()
    }

    private companion object {
        /** Stützpunkte je Kante einer Kachel. */
        const val G = 33
        const val LAND_V = "uniform mat4 m;attribute vec3 p;attribute vec2 t;varying vec2 v;varying highp float d;void main(){v=t;gl_Position=m*vec4(p,1.);d=gl_Position.w;}"
        const val LAND_F = "precision mediump float;uniform sampler2D s;uniform highp vec2 fog;varying vec2 v;varying highp float d;void main(){vec3 c=texture2D(s,v).rgb;float l=dot(c,vec3(.3,.59,.11));" +
            "c=clamp(mix(vec3(l),c,1.2)*1.16,0.,1.);highp float f=clamp((d-fog.x)/(fog.y-fog.x),0.,1.);gl_FragColor=vec4(mix(c,vec3(.663,.749,.839),float(f)),1.);}"
        const val SKY_V = "attribute vec2 p;attribute vec3 d;varying highp vec3 v;void main(){v=d;gl_Position=vec4(p,0.,1.);}"
        const val SKY_F = "precision highp float;varying highp vec3 v;void main(){float h=normalize(v).z;vec3 q=mix(vec3(.663,.749,.839),vec3(.15,.23,.36),smoothstep(-.005,.075,h));q=mix(q,vec3(.05,.085,.15),smoothstep(.05,.42,h));gl_FragColor=vec4(q,1.);}"
    }
}
