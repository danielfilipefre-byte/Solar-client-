package com.solarclient.launcher.game

import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import com.solarclient.launcher.core.android.AndroidPerformanceDataSource
import com.solarclient.launcher.core.diagnostics.DiagnosticsLogCenter
import com.solarclient.launcher.core.diagnostics.PerformanceMonitor
import com.solarclient.launcher.core.game.RendererConfigurator
import com.solarclient.launcher.core.input.ControlLayoutStore
import com.solarclient.launcher.core.input.GameAction
import com.solarclient.launcher.core.input.InputRouter
import com.solarclient.launcher.core.input.InputState
import com.solarclient.launcher.core.input.KeyboardLayoutMapper
import androidx.compose.ui.platform.ComposeView
import com.solarclient.launcher.ui.SolarGameOverlay
import com.solarclient.launcher.ui.theme.SolarClientTheme
import java.io.File

/**
 * Janela do jogo.
 *
 * O que é REAL nesta etapa (4A):
 *  - `SolarGameSurfaceView` com contexto EGL **OpenGL ES 3.2**, `eglSwapInterval(0)`
 *    (para o Android não travar em 60 Hz) e escala de resolução 65/75/100 %.
 *  - HUD nativo com FPS, 1 % Low, RAM e temperatura medidos de verdade.
 *  - Controles de toque com layout editável (persistido em `custom_controls.json`) e
 *    roteamento de teclado/mouse/gamepad/giroscópio para o [InputRouter].
 *
 * O que **ainda não** acontece aqui (Etapa 4B): o desenho do mundo do Minecraft. Isso
 * depende de `libpojavexec.so` + JVM + LWJGL + MobileGlues desenhando neste mesmo
 * `SurfaceView`. A tela deixa isso explícito para o usuário — nada de fingir que abriu.
 *
 * Modo de teste interno: para provar que a superfície funciona sem o motor, a Activity
 * pode ser aberta com `EXTRA_SURFACE_SELF_TEST = true`; ela desenha e mede frames reais
 * da GPU do aparelho e mostra o HUD.
 */
class SolarGameActivity : ComponentActivity(),
    SolarGameSurfaceView.Listener,
    TouchControlsOverlayView.Listener {

    companion object {
        const val EXTRA_INSTANCE_ID = "solar.extra.instanceId"
        const val EXTRA_DISPLAY_NAME = "solar.extra.displayName"
        const val EXTRA_MC_VERSION = "solar.extra.mcVersion"
        const val EXTRA_SCALE_PERCENT = "solar.extra.scalePercent"
        const val EXTRA_SURFACE_SELF_TEST = "solar.extra.surfaceSelfTest"
        private const val HUD_REFRESH_MS = 500L
    }

    private lateinit var performanceMonitor: PerformanceMonitor
    private lateinit var memorySource: AndroidPerformanceDataSource
    private lateinit var logCenter: DiagnosticsLogCenter
    private lateinit var layoutStore: ControlLayoutStore
    private var inputRouter = InputRouter()

    private lateinit var gameView: SolarGameSurfaceView
    private lateinit var hudView: HudOverlayView
    private lateinit var controlsView: TouchControlsOverlayView
    private lateinit var overlayComposeView: ComposeView
    private lateinit var settingsFab: android.widget.TextView

    private val uiHandler = Handler(Looper.getMainLooper())
    private var editingLayout = false

    private var instanceDisplayName: String = "Solar Client"
    private var minecraftVersion: String = "1.21.11"
    private var scalePercent: Int = 75

    private val hudTick = object : Runnable {
        override fun run() {
            val viewport = gameView.appliedViewport
            hudView.update(
                frameStats = performanceMonitor.snapshot(),
                memory = runCatching { memorySource.readMemory() }.getOrNull(),
                thermal = runCatching { memorySource.readThermal() }
                    .getOrDefault(com.solarclient.launcher.core.diagnostics.ThermalSnapshot.UNAVAILABLE),
                resolutionLabel = viewport?.let { "${it.scalePercent}% (${it.widthPx}x${it.heightPx})" }
                    ?: "$scalePercent%"
            )
            uiHandler.postDelayed(this, HUD_REFRESH_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.setSustainedPerformanceMode(true)

        instanceDisplayName = intent.getStringExtra(EXTRA_DISPLAY_NAME) ?: "Solar Client"
        minecraftVersion = intent.getStringExtra(EXTRA_MC_VERSION) ?: "1.21.11"
        scalePercent = intent.getIntExtra(EXTRA_SCALE_PERCENT, 75)
        val selfTest = intent.getBooleanExtra(EXTRA_SURFACE_SELF_TEST, false)

        performanceMonitor = PerformanceMonitor()
        memorySource = AndroidPerformanceDataSource(applicationContext)
        logCenter = DiagnosticsLogCenter(File(filesDir, "diagnostics"))
        layoutStore = ControlLayoutStore(File(filesDir, "controls"))
        inputRouter.layout = layoutStore.load()

        logCenter.info("SolarGameActivity", "Abrindo $instanceDisplayName (MC $minecraftVersion)")

        applyImmersiveMode()

        val root = FrameLayout(this).apply {
            setBackgroundColor(android.graphics.Color.BLACK)
        }

        gameView = SolarGameSurfaceView(this, performanceMonitor).apply {
            this.scalePercent = this@SolarGameActivity.scalePercent
            listener = this@SolarGameActivity
        }
        root.addView(
            gameView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        controlsView = TouchControlsOverlayView(this, inputRouter, layoutStore).apply {
            layout = inputRouter.layout
            listener = this@SolarGameActivity
        }
        root.addView(
            controlsView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        hudView = HudOverlayView(this)
        root.addView(
            hudView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        )

        // Overlay Compose (painel de pausa/edição) como FILHO do FrameLayout.
        // Importante: NÃO usar setContent() aqui — ele substituiria o contentView e
        // destruiria a SurfaceView do jogo. O ComposeView começa escondido para não
        // roubar toque da superfície.
        overlayComposeView = ComposeView(this).apply {
            visibility = View.GONE
            setContent {
                SolarClientTheme(amoledPitchBlack = true) {
                    SolarGameOverlay(
                        instanceName = instanceDisplayName,
                        minecraftVersion = minecraftVersion,
                        selfTestMode = selfTest,
                        expanded = true,
                        rendererLabel = RendererConfigurator
                            .recommendRenderer(minecraftVersion, "")
                            .first
                            .displayName,
                        onExpandToggle = { expanded -> setOverlayVisible(expanded) },
                        onToggleHud = { hudView.visibleHud = !hudView.visibleHud },
                        onToggleLayoutEditor = {
                            editingLayout = !editingLayout
                            controlsView.editing = editingLayout
                        },
                        onToggleGyroscope = { enabled ->
                            val updated = layoutStore.setGyroscope(
                                inputRouter.layout,
                                enabled,
                                inputRouter.layout.gyroSensitivity
                            )
                            inputRouter.layout = updated
                            controlsView.layout = updated
                        },
                        onChangeScale = { newScale ->
                            scalePercent = newScale
                            gameView.scalePercent = newScale
                        },
                        onExit = { finish() }
                    )
                }
            }
        }
        root.addView(
            overlayComposeView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        // Botão flutuante nativo (não intercepta o resto da tela).
        val fab = android.widget.TextView(this).apply {
            text = "\u2699"
            textSize = 20f
            gravity = android.view.Gravity.CENTER
            setTextColor(android.graphics.Color.parseColor("#FFD166"))
            setBackgroundColor(android.graphics.Color.parseColor("#CC11131A"))
            setOnClickListener { setOverlayVisible(true) }
        }
        val fabSize = (56 * resources.displayMetrics.density).toInt()
        val fabParams = FrameLayout.LayoutParams(fabSize, fabSize).apply {
            gravity = android.view.Gravity.TOP or android.view.Gravity.START
            val margin = (12 * resources.displayMetrics.density).toInt()
            leftMargin = margin
            topMargin = margin
        }
        settingsFab = fab
        root.addView(fab, fabParams)

        setContentView(root)

        uiHandler.postDelayed(hudTick, HUD_REFRESH_MS)

        // Renderizador recomendado (informativo nesta etapa; usado pela Etapa 4B).
        val renderer = RendererConfigurator.recommendRenderer(minecraftVersion, "")
        logCenter.info(
            "SolarGameActivity",
            "Renderizador recomendado: ${renderer.first.displayName} — ${renderer.second}"
        )
    }

    /**
     * Mostra/esconde o painel Compose. Escondido, ele não recebe toque, então os
     * controles do jogo continuam respondendo em toda a tela.
     */
    private fun setOverlayVisible(visible: Boolean) {
        overlayComposeView.visibility = if (visible) View.VISIBLE else View.GONE
        // O botão flutuante não pode ficar por cima do painel.
        if (::settingsFab.isInitialized) {
            settingsFab.visibility = if (visible) View.GONE else View.VISIBLE
        }
    }

    private fun applyImmersiveMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.let { controller ->
                controller.hide(WindowInsets.Type.systemBars())
                controller.systemBarsBehavior =
                    WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                    View.SYSTEM_UI_FLAG_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                )
        }
    }

    // ------------------------------------------------------------------
    // SolarGameSurfaceView.Listener
    // ------------------------------------------------------------------

    override fun onSurfaceReady(widthPx: Int, heightPx: Int, glEsVersion: String) {
        logCenter.info(
            "SolarGameSurface",
            "Superfície pronta: ${widthPx}x$heightPx — $glEsVersion — escala ${scalePercent}%"
        )
        uiHandler.post {
            hudView.visibility = View.VISIBLE
        }
    }

    override fun onSurfaceError(messagePt: String) {
        logCenter.error("SolarGameSurface", messagePt)
    }

    // ------------------------------------------------------------------
    // TouchControlsOverlayView.Listener
    // ------------------------------------------------------------------

    override fun onGameAction(action: GameAction, pressed: Boolean) {
        // Nesta etapa registramos a ação; na 4B ela vira chamada ao CallbackBridge.
        logCenter.debug("SolarInput", "${action.id} ${if (pressed) "pressionado" else "solto"}")
    }

    override fun onInputStateChanged(state: InputState) {
        // O estado agregado é consumido pelo motor por frame (Etapa 4B).
    }

    override fun onLayoutEdited(layout: com.solarclient.launcher.core.input.ControlLayout) {
        inputRouter.layout = layout
        controlsView.layout = layout
    }

    override fun onOpenChat() {
        logCenter.info("SolarInput", "Chat solicitado (aguardando a ponte JNI da Etapa 4B).")
    }

    override fun onOpenInventory() {
        logCenter.debug("SolarInput", "Inventário solicitado.")
    }

    override fun onPauseRequested() {
        logCenter.info("SolarInput", "Pausa solicitada.")
    }

    // ------------------------------------------------------------------
    // Teclado / mouse / gamepad
    // ------------------------------------------------------------------

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val action = KeyboardLayoutMapper.actionForKey(keyCode, inputRouter.layout)
        if (action != null && !event.isCtrlPressed) {
            onInputStateChanged(inputRouter.route(com.solarclient.launcher.core.input.InputEvent.KeyPressed(keyCode, true)))
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        val action = KeyboardLayoutMapper.actionForKey(keyCode, inputRouter.layout)
        if (action != null) {
            onInputStateChanged(inputRouter.route(com.solarclient.launcher.core.input.InputEvent.KeyPressed(keyCode, false)))
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.source and android.view.InputDevice.SOURCE_JOYSTICK ==
            android.view.InputDevice.SOURCE_JOYSTICK
        ) {
            val forward = -event.getAxisValue(MotionEvent.AXIS_Y)
            val strafe = event.getAxisValue(MotionEvent.AXIS_X)
            val yaw = event.getAxisValue(MotionEvent.AXIS_Z)
            val pitch = event.getAxisValue(MotionEvent.AXIS_RZ)
            inputRouter.updateGamepadStick(forward, strafe)
            if (yaw != 0f || pitch != 0f) {
                inputRouter.route(
                    com.solarclient.launcher.core.input.InputEvent.LookDelta(
                        yaw * 12f,
                        pitch * 12f,
                        com.solarclient.launcher.core.input.LookSource.GAMEPAD_RIGHT_STICK
                    )
                )
            }
            return true
        }
        return super.onGenericMotionEvent(event)
    }

    override fun onResume() {
        super.onResume()
        uiHandler.postDelayed(hudTick, HUD_REFRESH_MS)
        // Reaplica o modo de 120 Hz da janela (o sistema pode ter voltado para 60).
        applyPreferredRefreshRate()
    }

    private fun applyPreferredRefreshRate() {
        val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) display else null
        val modes = display?.supportedModes ?: return
        val best = modes.maxByOrNull { it.refreshRate } ?: return
        window.attributes = window.attributes.apply {
            preferredDisplayModeId = best.modeId
        }
    }

    override fun onPause() {
        super.onPause()
        uiHandler.removeCallbacks(hudTick)
        performanceMonitor.reset()
        logCenter.info("SolarGameActivity", "Jogo em segundo plano (recursos liberados).")
    }

    override fun onDestroy() {
        uiHandler.removeCallbacks(hudTick)
        logCenter.info("SolarGameActivity", "Janela do jogo fechada.")
        super.onDestroy()
    }
}
