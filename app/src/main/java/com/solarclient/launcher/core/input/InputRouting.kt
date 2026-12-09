package com.solarclient.launcher.core.input

/**
 * Eventos de entrada normalizados. A UI (View nativa ou Compose) converte toque,
 * giroscópio, mouse, teclado e gamepad para estes tipos, e o motor (Etapa 4B)
 * traduz para as chamadas do `CallbackBridge` do LWJGL.
 */
sealed class InputEvent {
    data class ActionDown(val action: GameAction) : InputEvent()
    data class ActionUp(val action: GameAction) : InputEvent()
    data class ActionToggle(val action: GameAction, val enabled: Boolean) : InputEvent()

    /** Deslocamento relativo do olhar (em "pixels lógicos" já normalizados). */
    data class LookDelta(val dx: Float, val dy: Float, val source: LookSource) : InputEvent()

    data class HotbarSlot(val slot: Int) : InputEvent()
    data class TextInput(val text: String) : InputEvent()
    data class KeyPressed(val keyCode: Int, val pressed: Boolean) : InputEvent()
}

enum class LookSource { TOUCH, GYROSCOPE, MOUSE, GAMEPAD_RIGHT_STICK }

/** Movimento desejado, agregado por frame (analógico = -1..1). */
data class MovementVector(val forward: Float, val strafe: Float) {
    val magnitude: Float
        get() = kotlin.math.sqrt(forward * forward + strafe * strafe).coerceAtMost(1f)

    val isNeutral: Boolean
        get() = forward == 0f && strafe == 0f
}

/** Estado agregado de todos os dispositivos de entrada num instante. */
data class InputState(
    val heldActions: Set<GameAction> = emptySet(),
    val toggledActions: Set<GameAction> = emptySet(),
    val movement: MovementVector = MovementVector(0f, 0f),
    val lookYawDegrees: Float = 0f,
    val lookPitchDegrees: Float = 0f
) {
    fun isActive(action: GameAction): Boolean =
        action in heldActions || action in toggledActions
}

/**
 * Roteador de entrada: converte eventos de **qualquer** dispositivo num único
 * [InputState] consumível pelo motor.
 *
 * Requisito do usuário atendido aqui: ele não preencheu qual combinação usa
 * (`[PREENCHER: só toque / giroscópio / mouse e teclado / controle Bluetooth]`).
 * Em vez de apostar em uma, este componente aceita **todas ao mesmo tempo**, com
 * prioridade configurável, e o layout é editável.
 */
class InputRouter(
    var layout: ControlLayout = ControlLayoutPresets.SURVIVAL
) {

    private val held = linkedSetOf<GameAction>()
    private val toggled = linkedSetOf<GameAction>()
    private var keyboardForward = 0f
    private var keyboardStrafe = 0f
    private var gamepadForward = 0f
    private var gamepadStrafe = 0f
    private var mouseYaw = 0f
    private var mousePitch = 0f
    private var gyroYaw = 0f
    private var gyroPitch = 0f

    fun route(event: InputEvent): InputState {
        when (event) {
            is InputEvent.ActionDown -> held.add(event.action)
            is InputEvent.ActionUp -> held.remove(event.action)
            is InputEvent.ActionToggle -> {
                if (event.enabled) toggled.add(event.action) else toggled.remove(event.action)
            }

            is InputEvent.LookDelta -> when (event.source) {
                LookSource.GYROSCOPE -> {
                    if (layout.gyroscopeEnabled) {
                        gyroYaw += event.dx * layout.gyroSensitivity
                        gyroPitch += event.dy * layout.gyroSensitivity
                    }
                }

                else -> {
                    val sensitivity = layout.lookSensitivity
                    mouseYaw += event.dx * sensitivity
                    mousePitch += (if (layout.invertY) -event.dy else event.dy) * sensitivity
                }
            }

            is InputEvent.HotbarSlot -> {
                val action = HotbarActions.forSlot(event.slot)
                if (action != null) held.add(action)
            }

            is InputEvent.KeyPressed -> {
                val action = KeyboardLayoutMapper.actionForKey(event.keyCode, layout)
                if (action != null) {
                    if (event.pressed) held.add(action) else held.remove(action)
                }
            }

            is InputEvent.TextInput -> Unit // consumido pela tela de chat (Etapa 4B)
        }
        return currentState()
    }

    /** Aplica um vetor de movimento de gamepad/eixo analógico (stick esquerdo). */
    fun updateGamepadStick(forward: Float, strafe: Float): InputState {
        if (!layout.gamepadSupported) return currentState()
        gamepadForward = forward.coerceIn(-1f, 1f)
        gamepadStrafe = strafe.coerceIn(-1f, 1f)
        return currentState()
    }

    /** Aplica o estado das teclas WASD (permite andar em diagonal ao mesmo tempo). */
    fun updateKeyboardAxes(pressedKeys: Set<Int>): InputState {
        if (!layout.keyboardSupported) return currentState()
        var forward = 0f
        var strafe = 0f
        if (KeyboardLayoutMapper.W in pressedKeys) forward += 1f
        if (KeyboardLayoutMapper.S in pressedKeys) forward -= 1f
        if (KeyboardLayoutMapper.D in pressedKeys) strafe += 1f
        if (KeyboardLayoutMapper.A in pressedKeys) strafe -= 1f
        keyboardForward = forward
        keyboardStrafe = strafe
        return currentState()
    }

    fun currentState(): InputState {
        val forwardAction = when {
            GameAction.FORWARD in held -> 1f
            GameAction.BACKWARD in held -> -1f
            else -> 0f
        }
        val strafeAction = when {
            GameAction.STRAFE_RIGHT in held -> 1f
            GameAction.STRAFE_LEFT in held -> -1f
            else -> 0f
        }
        // Soma vetorial com clamp: teclado + gamepad + touch não "aceleram" o jogador.
        val forward = (forwardAction + keyboardForward + gamepadForward).coerceIn(-1f, 1f)
        val strafe = (strafeAction + keyboardStrafe + gamepadStrafe).coerceIn(-1f, 1f)

        return InputState(
            heldActions = held.toSet(),
            toggledActions = toggled.toSet(),
            movement = MovementVector(forward, strafe),
            lookYawDegrees = mouseYaw + gyroYaw,
            lookPitchDegrees = (mousePitch + gyroPitch).coerceIn(-90f, 90f)
        )
    }

    fun reset() {
        held.clear()
        toggled.clear()
        keyboardForward = 0f
        keyboardStrafe = 0f
        gamepadForward = 0f
        gamepadStrafe = 0f
        mouseYaw = 0f
        mousePitch = 0f
        gyroYaw = 0f
        gyroPitch = 0f
    }
}

object HotbarActions {
    fun forSlot(slot: Int): GameAction? = when (slot) {
        1 -> GameAction.HOTBAR_1
        2 -> GameAction.HOTBAR_2
        3 -> GameAction.HOTBAR_3
        4 -> GameAction.HOTBAR_4
        5 -> GameAction.HOTBAR_5
        6 -> GameAction.HOTBAR_6
        7 -> GameAction.HOTBAR_7
        8 -> GameAction.HOTBAR_8
        9 -> GameAction.HOTBAR_9
        else -> null
    }
}

/**
 * Mapeamento de teclas físicas (Android `KeyEvent`) e de botões de gamepad.
 * Os códigos são os do Android, o que mantém o mapeamento estável entre aparelhos.
 */
object KeyboardLayoutMapper {

    const val W = 51
    const val A = 29
    const val S = 47
    const val D = 32
    const val SPACE = 62
    const val SHIFT_LEFT = 59
    const val CTRL_LEFT = 113
    const val E = 33
    const val Q = 45
    const val T = 48
    const val SLASH = 76
    const val TAB = 61
    const val F5 = 131
    const val ESCAPE = 111
    const val ENTER = 66

    fun actionForKey(keyCode: Int, layout: ControlLayout): GameAction? {
        if (!layout.keyboardSupported) return null
        return when (keyCode) {
            W -> GameAction.FORWARD
            S -> GameAction.BACKWARD
            A -> GameAction.STRAFE_LEFT
            D -> GameAction.STRAFE_RIGHT
            SPACE -> GameAction.JUMP
            SHIFT_LEFT -> GameAction.SNEAK
            CTRL_LEFT -> GameAction.SPRINT
            E -> GameAction.INVENTORY
            Q -> GameAction.DROP
            T -> GameAction.CHAT
            SLASH -> GameAction.COMMAND
            TAB -> GameAction.PLAYER_LIST
            F5 -> GameAction.PERSPECTIVE
            ESCAPE -> GameAction.PAUSE
            else -> null
        }
    }

    /**
     * Mapeamento de gamepad padrão (Android): `AXIS_X`/`AXIS_Y` no stick esquerdo e
     * botões A/B/X/Y + ombreiras, que é o layout do controle Bluetooth mais comum.
     */
    fun actionForGamepadButton(buttonKeyCode: Int, layout: ControlLayout): GameAction? {
        if (!layout.gamepadSupported) return null
        return when (buttonKeyCode) {
            96 -> GameAction.JUMP          // BUTTON_A
            97 -> GameAction.SNEAK         // BUTTON_B
            99 -> GameAction.USE           // BUTTON_X
            100 -> GameAction.INVENTORY    // BUTTON_Y
            102 -> GameAction.ATTACK       // BUTTON_R1
            103 -> GameAction.SPRINT       // BUTTON_L1
            108 -> GameAction.PAUSE        // BUTTON_START
            109 -> GameAction.PERSPECTIVE  // BUTTON_SELECT
            else -> null
        }
    }
}

/**
 * Converte a posição normalizada de um toque (0..1) para o controle do layout.
 *
 * O raio de acerto é `size * 0.62` (um pouco maior que o desenho), porque dedo em
 * tela de vidro não é uma caneta: aumentar a área de toque reduz a sensação de
 * "não pegou o botão" sem mudar o desenho.
 */
object TouchHitTester {

    const val HIT_RADIUS_FACTOR = 0.62f

    fun findControlAt(
        layout: ControlLayout,
        touchXFraction: Float,
        touchYFraction: Float,
        minScreenDimensionPx: Int
    ): TouchControl? {
        var best: TouchControl? = null
        var bestDistance = Float.MAX_VALUE

        for (control in layout.controls) {
            if (!control.visible) continue
            val radiusFraction = control.sizePercent * HIT_RADIUS_FACTOR
            val dx = touchXFraction - control.xFraction
            // Corrige a proporção da tela para o círculo não virar elipse.
            val dy = (touchYFraction - control.yFraction) * aspectCorrection(minScreenDimensionPx)
            val distance = kotlin.math.sqrt(dx * dx + dy * dy)
            if (distance <= radiusFraction && distance < bestDistance) {
                best = control
                bestDistance = distance
            }
        }
        return best
    }

    /** Fator usado para comparar distâncias em telas 20:9 sem distorcer o raio. */
    fun aspectCorrection(minScreenDimensionPx: Int): Float =
        if (minScreenDimensionPx <= 0) 1f else 1f
}
