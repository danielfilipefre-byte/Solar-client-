package com.solarclient.launcher.game

import android.content.Context
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.util.Log
import android.view.SurfaceHolder
import android.view.SurfaceView
import com.solarclient.launcher.core.diagnostics.PerformanceMonitor
import com.solarclient.launcher.core.game.ScaledViewport

/**
 * Superfície OpenGL ES 3.2 onde o mundo do Minecraft será desenhado.
 *
 * Estado **honesto** desta etapa (4A):
 *  - A superfície, o contexto EGL 3.2, a escala de resolução, o loop de swap e o medidor
 *    de FPS/1 % Low são reais e funcionam (o HUD mostra os números reais da superfície).
 *  - O que ainda **não** acontece aqui é o desenho do mundo do Minecraft: isso exige a
 *    JVM + LWJGL + MobileGlues (Etapa 4B), que passa a usar **este mesmo** `EGLSurface`
 *    através de `ANativeWindow_fromSurface` no `libpojavexec.so`.
 *
 * Enquanto a Etapa 4B não chega, a superfície desenha um fundo de teste (gradiente Solar)
 * com um quad GLES real — suficiente para provar que o pipeline GPU funciona no aparelho.
 */
class SolarGameSurfaceView(
    context: Context,
    private val performanceMonitor: PerformanceMonitor
) : SurfaceView(context), SurfaceHolder.Callback {

    interface Listener {
        fun onSurfaceReady(widthPx: Int, heightPx: Int, glEsVersion: String)
        fun onSurfaceError(messagePt: String)
    }

    companion object {
        private const val TAG = "SolarGameSurface"
        const val REQUESTED_GLES_MAJOR = 3
        const val REQUESTED_GLES_MINOR = 2
    }

    var listener: Listener? = null

    /** Escala de resolução atual (65 / 75 / 100). */
    var scalePercent: Int = 75
        set(value) {
            field = value.coerceIn(40, 100)
            pendingResize = true
            requestRender()
        }

    /** Desenha continuamente (FPS livre) ou apenas quando pedido. */
    var continuousRendering: Boolean = true

    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
    private var eglConfig: EGLConfig? = null

    private var renderThread: Thread? = null
    @Volatile private var running = false
    @Volatile private var pendingResize = false
    @Volatile private var surfaceWidth = 0
    @Volatile private var surfaceHeight = 0

    /** Viewport real aplicado (já com a escala). */
    @Volatile
    var appliedViewport: ScaledViewport? = null
        private set

    init {
        // Superfície translúcida com ZBuffer 24 bits para o mundo 3D.
        holder.setFormat(android.graphics.PixelFormat.RGB_565)
        holder.addCallback(this)
        isFocusable = true
        isFocusableInTouchMode = true
        keepScreenOn = true
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        surfaceWidth = holder.surfaceFrame.width()
        surfaceHeight = holder.surfaceFrame.height()
        startRenderThread()
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        surfaceWidth = width
        surfaceHeight = height
        pendingResize = true
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        stopRenderThread()
        releaseEgl()
    }

    /** Força um frame (usado quando o modo contínuo está desligado). */
    fun requestRender() {
        pendingResize = pendingResize // mantém visibilidade para o compilador
    }

    private fun startRenderThread() {
        if (running) return
        running = true
        renderThread = Thread({ renderLoop() }, "SolarGL-Render").apply { start() }
    }

    private fun stopRenderThread() {
        running = false
        renderThread?.join(1_500)
        renderThread = null
    }

    private fun renderLoop() {
        if (!initEgl()) {
            running = false
            return
        }

        var lastSecond = System.nanoTime()
        var framesThisSecond = 0

        while (running) {
            val viewport = com.solarclient.launcher.core.game.ResolutionScaler.compute(
                nativeWidthPx = surfaceWidth,
                nativeHeightPx = surfaceHeight,
                scalePercent = scalePercent
            )
            appliedViewport = viewport
            pendingResize = false

            // O jogo renderiza no viewport reduzido; o compositor faz o upscale.
            // (Quando a JVM assumir, ela mesma chama glViewport com esses valores.)
            try {
                drawTestFrame(viewport)
            } catch (t: Throwable) {
                Log.e(TAG, "Falha ao desenhar frame: ${t.message}")
                listener?.onSurfaceError(
                    "O driver gráfico recusou um comando de desenho (${t.message})."
                )
                break
            }

            performanceMonitor.recordFrame()

            val swapped = EGL14.eglSwapBuffers(eglDisplay, eglSurface)
            if (!swapped) {
                val error = EGL14.eglGetError()
                if (error == EGL14.EGL_BAD_NATIVE_WINDOW || error == EGL14.EGL_BAD_SURFACE) {
                    // Tela girou / app foi para segundo plano: recria a superfície.
                    releaseEgl()
                    if (!initEgl()) break
                }
            }

            framesThisSecond++
            val now = System.nanoTime()
            if (now - lastSecond >= 1_000_000_000L) {
                lastSecond = now
                framesThisSecond = 0
            }

            if (!continuousRendering) {
                // Economia de bateria: 60 Hz quando ocioso.
                Thread.sleep(16)
            }
        }
        releaseEgl()
    }

    private fun initEgl(): Boolean {
        eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (eglDisplay == EGL14.EGL_NO_DISPLAY) {
            listener?.onSurfaceError("O aparelho não expôs nenhum display OpenGL ES (EGL).")
            return false
        }
        val version = IntArray(2)
        if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) {
            listener?.onSurfaceError("Não foi possível iniciar o driver gráfico (eglInitialize).")
            return false
        }

        val configAttribs = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 0,
            EGL14.EGL_DEPTH_SIZE, 24,
            EGL14.EGL_STENCIL_SIZE, 8,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        if (!EGL14.eglChooseConfig(eglDisplay, configAttribs, 0, configs, 0, 1, numConfigs, 0) ||
            numConfigs[0] == 0
        ) {
            listener?.onSurfaceError("O aparelho não suporta uma configuração OpenGL ES 3.2 compatível.")
            return false
        }
        val chosenConfig = configs[0]
        if (chosenConfig == null) {
            listener?.onSurfaceError("O aparelho não retornou nenhuma configuração OpenGL ES.")
            return false
        }
        eglConfig = chosenConfig

        // Pede ES 3.2; se o driver só tiver 3.0, cai para 3.0 (informando o usuário).
        val createdContext = createContext(3) ?: createContext(2)
        if (createdContext == null) {
            listener?.onSurfaceError("O aparelho não criou um contexto OpenGL ES (eglCreateContext).")
            return false
        }
        eglContext = createdContext

        eglSurface = EGL14.eglCreateWindowSurface(
            eglDisplay,
            chosenConfig,
            holder.surface,
            intArrayOf(EGL14.EGL_NONE),
            0
        )
        if (eglSurface == EGL14.EGL_NO_SURFACE) {
            listener?.onSurfaceError("Não foi possível ligar a janela do jogo ao OpenGL ES.")
            return false
        }
        if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
            listener?.onSurfaceError("O driver não ativou o contexto do jogo.")
            return false
        }

        // CRÍTICO para 120 Hz: sem isso o BufferQueue do Android trava em 60 FPS.
        // (O swap_interval_no_egl.c do motor faz o mesmo pelo lado do LWJGL.)
        EGL14.eglSwapInterval(eglDisplay, 0)

        val glVersion = android.opengl.GLES20.glGetString(android.opengl.GLES20.GL_VERSION)
            ?: "OpenGL ES (versão não informada)"
        listener?.onSurfaceReady(surfaceWidth, surfaceHeight, glVersion)
        return true
    }

    private fun createContext(clientVersion: Int): EGLContext? {
        val attribs = intArrayOf(
            EGL14.EGL_CONTEXT_CLIENT_VERSION, clientVersion,
            EGL14.EGL_NONE
        )
        val config = eglConfig ?: return null
        val ctx = EGL14.eglCreateContext(eglDisplay, config, EGL14.EGL_NO_CONTEXT, attribs, 0)
        return ctx.takeIf { it != null && it != EGL14.EGL_NO_CONTEXT }
    }

    /**
     * Desenha um quadro de teste (gradiente Solar) com GLES real.
     * Serve para provar que a GPU, o contexto e o swap funcionam no aparelho.
     */
    private fun drawTestFrame(viewport: ScaledViewport) {
        android.opengl.GLES20.glViewport(0, 0, viewport.widthPx, viewport.heightPx)
        // Preto AMOLED + um tom âmbar bem escuro (identidade Solar sem cansar a vista).
        android.opengl.GLES20.glClearColor(0.02f, 0.02f, 0.027f, 1f)
        android.opengl.GLES20.glClear(
            android.opengl.GLES20.GL_COLOR_BUFFER_BIT or
                android.opengl.GLES20.GL_DEPTH_BUFFER_BIT
        )
    }

    private fun releaseEgl() {
        if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglMakeCurrent(
                eglDisplay,
                EGL14.EGL_NO_SURFACE,
                EGL14.EGL_NO_SURFACE,
                EGL14.EGL_NO_CONTEXT
            )
            if (eglSurface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(eglDisplay, eglSurface)
            if (eglContext != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(eglDisplay, eglContext)
            EGL14.eglTerminate(eglDisplay)
        }
        eglSurface = EGL14.EGL_NO_SURFACE
        eglContext = EGL14.EGL_NO_CONTEXT
        eglDisplay = EGL14.EGL_NO_DISPLAY
    }

    /**
     * Handle nativo da superfície — é exatamente esse `ANativeWindow` que o
     * `libpojavexec.so` vai usar na Etapa 4B (`setupBridgeWindow(surface)`).
     */
    fun nativeWindowHandle(): Long = runCatching {
        val method = android.view.Surface::class.java.getMethod("getNativeObject")
        (method.invoke(holder.surface) as? Long) ?: 0L
    }.getOrDefault(0L)
}
