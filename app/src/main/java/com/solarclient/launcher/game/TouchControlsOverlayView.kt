package com.solarclient.launcher.game

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import com.solarclient.launcher.core.input.ControlKind
import com.solarclient.launcher.core.input.ControlLayout
import com.solarclient.launcher.core.input.ControlLayoutStore
import com.solarclient.launcher.core.input.GameAction
import com.solarclient.launcher.core.input.InputEvent
import com.solarclient.launcher.core.input.InputRouter
import com.solarclient.launcher.core.input.InputState
import com.solarclient.launcher.core.input.TouchControl
import com.solarclient.launcher.core.input.TouchHitTester
import kotlin.math.min

/**
 * Overlay **nativo** (View, não Compose) dos controles de toque.
 *
 * Por que View nativa e não Compose:
 *  - O Compose redesenha no frame da UI; aqui o `onDraw` só é chamado quando um dedo se
 *    move, e o `SurfaceView` do jogo é uma camada separada (sem recomposição).
 *  - Latência de toque: `onTouchEvent` recebe o evento antes do frame do compose, e o
 *    roteamento para o `InputRouter` é O(número de botões) sem alocação por evento.
 *
 * Modo de edição: quando [editing] = true, arrastar um botão muda sua posição
 * (persistida em `custom_controls.json`), com "pinça" para redimensionar via dois dedos.
 * Fora do modo de edição, os toques viram ações de jogo.
 */
@SuppressLint("ClickableViewAccessibility")
class TouchControlsOverlayView(
    context: Context,
    private val router: InputRouter,
    private val layoutStore: ControlLayoutStore
) : View(context) {

    interface Listener {
        fun onGameAction(action: GameAction, pressed: Boolean)
        fun onInputStateChanged(state: InputState)
        fun onLayoutEdited(layout: ControlLayout)
        fun onOpenChat()
        fun onOpenInventory()
        fun onPauseRequested()
    }

    var listener: Listener? = null

    var editing: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    var layout: ControlLayout = router.layout
        set(value) {
            field = value
            router.layout = value
            invalidate()
        }

    private val buttonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(200, 24, 20, 10)
        style = Paint.Style.FILL
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(230, 255, 183, 3)
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    private val activePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(235, 255, 158, 0)
        style = Paint.Style.FILL
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val editPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(120, 46, 196, 182)
        style = Paint.Style.STROKE
        strokeWidth = 2f
    }

    private val activePointers = mutableMapOf<Int, TouchControl>()
    private val lookPointers = mutableSetOf<Int>()
    private var lastLookX = 0f
    private var lastLookY = 0f
    private var draggedControl: TouchControl? = null

    /** Fator de tamanho relativo à menor dimensão da tela. */
    private fun buttonSizePx(control: TouchControl): Float =
        min(width, height) * control.sizePercent

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width == 0 || height == 0) return

        for (control in layout.controls) {
            if (!control.visible) continue
            val radius = buttonSizePx(control) / 2f
            val cx = control.xFraction * width
            val cy = control.yFraction * height
            val isActive = control.action in activePointers.values.map { it.action } ||
                control.kind == ControlKind.TOGGLE_SWITCH && router.currentState().isActive(control.action)

            buttonPaint.alpha = (control.opacity * 255).toInt()
            canvas.drawCircle(cx, cy, radius, if (isActive) activePaint else buttonPaint)
            canvas.drawCircle(cx, cy, radius, borderPaint)

            if (editing) {
                canvas.drawCircle(cx, cy, radius + 6f, editPaint)
            }

            textPaint.textSize = radius * 0.42f
            val lines = control.labelPt.split(" ")
            if (lines.size > 1 && lines[0].length > 3) {
                canvas.drawText(lines[0].take(6), cx, cy - radius * 0.08f, textPaint)
                canvas.drawText(lines[1].take(6), cx, cy + radius * 0.38f, textPaint)
            } else {
                canvas.drawText(control.labelPt.take(9), cx, cy + radius * 0.16f, textPaint)
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val index = event.actionIndex
                val x = event.getX(index)
                val y = event.getY(index)
                val found = TouchHitTester.findControlAt(
                    layout = layout,
                    touchXFraction = x / width.toFloat(),
                    touchYFraction = y / height.toFloat(),
                    minScreenDimensionPx = min(width, height)
                )

                if (editing) {
                    draggedControl = found
                    if (found != null) invalidate()
                    return true
                }

                if (found == null) {
                    // Nenhum botão: a área vira "olhar" (câmera).
                    lookPointers.add(event.getPointerId(index))
                    lastLookX = x
                    lastLookY = y
                    return true
                }

                activePointers[event.getPointerId(index)] = found
                when (found.kind) {
                    ControlKind.TOGGLE_SWITCH -> {
                        val state = router.currentState()
                        val newValue = !state.isActive(found.action)
                        val updated = router.route(InputEvent.ActionToggle(found.action, newValue))
                        listener?.onGameAction(found.action, newValue)
                        listener?.onInputStateChanged(updated)
                    }

                    ControlKind.TOGGLE_HOLD, ControlKind.BUTTON -> {
                        val updated = router.route(InputEvent.ActionDown(found.action))
                        listener?.onGameAction(found.action, true)
                        listener?.onInputStateChanged(updated)
                        when (found.action) {
                            GameAction.CHAT -> listener?.onOpenChat()
                            GameAction.COMMAND -> listener?.onOpenChat()
                            GameAction.INVENTORY -> listener?.onOpenInventory()
                            GameAction.PAUSE -> listener?.onPauseRequested()
                            else -> Unit
                        }
                    }

                    ControlKind.LOOK_AREA -> Unit
                }
                invalidate()
            }

            MotionEvent.ACTION_MOVE -> {
                if (editing) {
                    val control = draggedControl ?: return true
                    val x = event.getX(0) / width.toFloat()
                    val y = event.getY(0) / height.toFloat()
                    if (event.pointerCount >= 2) {
                        // Dois dedos: redimensiona pelo espaçamento entre eles.
                        val distance = kotlin.math.hypot(
                            event.getX(0) - event.getX(1),
                            event.getY(0) - event.getY(1)
                        )
                        val newSize = (distance / min(width, height)).coerceIn(0.05f, 0.30f)
                        layout = layoutStore.resizeControl(layout, control.action, newSize)
                    } else {
                        layout = layoutStore.moveControl(layout, control.action, x, y)
                    }
                    listener?.onLayoutEdited(layout)
                    invalidate()
                    return true
                }

                // Olhar: usa apenas o dedo mais baixo (evita "câmera tremida").
                var handledLook = false
                for (pointerIndex in 0 until event.pointerCount) {
                    val pointerId = event.getPointerId(pointerIndex)
                    if (pointerId in lookPointers && !handledLook) {
                        val x = event.getX(pointerIndex)
                        val y = event.getY(pointerIndex)
                        val dx = x - lastLookX
                        val dy = y - lastLookY
                        if (dx != 0f || dy != 0f) {
                            val state = router.route(
                                InputEvent.LookDelta(dx, dy, com.solarclient.launcher.core.input.LookSource.TOUCH)
                            )
                            listener?.onInputStateChanged(state)
                        }
                        lastLookX = x
                        lastLookY = y
                        handledLook = true
                    }
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL -> {
                val index = event.actionIndex.coerceIn(0, event.pointerCount - 1)
                val pointerId = event.getPointerId(index)
                if (editing) {
                    draggedControl = null
                    invalidate()
                    return true
                }
                lookPointers.remove(pointerId)
                val control = activePointers.remove(pointerId)
                if (control != null && control.kind != ControlKind.TOGGLE_SWITCH) {
                    val updated = router.route(InputEvent.ActionUp(control.action))
                    listener?.onGameAction(control.action, false)
                    listener?.onInputStateChanged(updated)
                }
                invalidate()
            }
        }
        return true
    }

    /** Região de toque de cada botão (para acessibilidade e para os testes). */
    fun hitRegions(): List<RectF> = layout.controls.filter { it.visible }.map { control ->
        val radius = buttonSizePx(control) / 2f
        val cx = control.xFraction * width
        val cy = control.yFraction * height
        RectF(cx - radius, cy - radius, cx + radius, cy + radius)
    }
}
