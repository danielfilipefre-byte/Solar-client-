package com.solarclient.launcher.core.input

import org.json.JSONArray
import org.json.JSONObject

/**
 * Ações de jogo que o jogador pode disparar. O nome é estável e usado na persistência.
 */
enum class GameAction(
    val id: String,
    val displayNamePt: String,
    val defaultKeyBindTranslation: String = ""
) {
    FORWARD("forward", "Frente"),
    BACKWARD("backward", "Trás"),
    STRAFE_LEFT("strafe_left", "Esquerda"),
    STRAFE_RIGHT("strafe_right", "Direita"),
    JUMP("jump", "Pular"),
    SNEAK("sneak", "Agachar"),
    SPRINT("sprint", "Correr"),
    ATTACK("attack", "Atacar"),
    USE("use", "Usar/Colocar"),
    INVENTORY("inventory", "Inventário"),
    DROP("drop", "Jogar item"),
    CHAT("chat", "Chat"),
    COMMAND("command", "Comando (/)"),
    PLAYER_LIST("player_list", "Lista de jogadores"),
    PERSPECTIVE("perspective", "Trocar câmera"),
    FULLSCREEN("fullscreen", "Tela cheia"),
    PAUSE("pause", "Pausar (ESC)"),
    HOTBAR_1("hotbar_1", "Slot 1"),
    HOTBAR_2("hotbar_2", "Slot 2"),
    HOTBAR_3("hotbar_3", "Slot 3"),
    HOTBAR_4("hotbar_4", "Slot 4"),
    HOTBAR_5("hotbar_5", "Slot 5"),
    HOTBAR_6("hotbar_6", "Slot 6"),
    HOTBAR_7("hotbar_7", "Slot 7"),
    HOTBAR_8("hotbar_8", "Slot 8"),
    HOTBAR_9("hotbar_9", "Slot 9"),
    FLY_UP("fly_up", "Subir (criativo)"),
    FLY_DOWN("fly_down", "Descer (criativo)")
}

enum class ControlKind {
    /** Botão simples (pressiona ao tocar). */
    BUTTON,

    /** Botão que fica ativo enquanto o dedo está sobre ele (ex.: agachar). */
    TOGGLE_HOLD,

    /** Alavanca de ativação (correr/agachar fixo). */
    TOGGLE_SWITCH,

    /** Área de olhar/arrastar (câmera). */
    LOOK_AREA
}

/**
 * Um controle na tela, em **coordenadas relativas** (0..1), para funcionar em qualquer
 * tela sem recalcular tudo. `sizePercent` é a fração da **menor dimensão** da tela —
 * assim o botão não vira uma pizza no tablet nem um grão de arroz no celular.
 */
data class TouchControl(
    val action: GameAction,
    val kind: ControlKind = ControlKind.BUTTON,
    val xFraction: Float,
    val yFraction: Float,
    val sizePercent: Float = 0.09f,
    val opacity: Float = 0.85f,
    val labelPt: String = action.displayNamePt,
    val visible: Boolean = true
) {
    fun sanitized(): TouchControl = copy(
        xFraction = xFraction.coerceIn(0f, 1f),
        yFraction = yFraction.coerceIn(0f, 1f),
        sizePercent = sizePercent.coerceIn(0.05f, 0.30f),
        opacity = opacity.coerceIn(0.25f, 1f)
    )
}

/** Layout completo, com presets prontos e serialização em `custom_controls.json`. */
data class ControlLayout(
    val namePt: String,
    val controls: List<TouchControl>,
    val lookSensitivity: Float = 1.0f,
    val invertY: Boolean = false,
    val gyroscopeEnabled: Boolean = false,
    val gyroSensitivity: Float = 1.0f,
    val mouseSupported: Boolean = true,
    val keyboardSupported: Boolean = true,
    val gamepadSupported: Boolean = true
) {

    fun toJson(): String {
        val array = JSONArray()
        controls.forEach { control ->
            array.put(
                JSONObject().apply {
                    put("action", control.action.id)
                    put("kind", control.kind.name)
                    put("x", control.xFraction.toDouble())
                    put("y", control.yFraction.toDouble())
                    put("size", control.sizePercent.toDouble())
                    put("opacity", control.opacity.toDouble())
                    put("label", control.labelPt)
                    put("visible", control.visible)
                }
            )
        }
        return JSONObject().apply {
            put("schemaVersion", SCHEMA_VERSION)
            put("name", namePt)
            put("lookSensitivity", lookSensitivity.toDouble())
            put("invertY", invertY)
            put("gyroscopeEnabled", gyroscopeEnabled)
            put("gyroSensitivity", gyroSensitivity.toDouble())
            put("mouseSupported", mouseSupported)
            put("keyboardSupported", keyboardSupported)
            put("gamepadSupported", gamepadSupported)
            put("controls", array)
        }.toString(2)
    }

    companion object {
        const val SCHEMA_VERSION = 1

        fun fromJson(raw: String): ControlLayout {
            val json = JSONObject(raw)
            val array = json.optJSONArray("controls") ?: JSONArray()
            val controls = ArrayList<TouchControl>(array.length())
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val action = GameAction.entries.firstOrNull { it.id == item.optString("action") }
                    ?: continue
                val kind = runCatching {
                    ControlKind.valueOf(item.optString("kind", ControlKind.BUTTON.name))
                }.getOrDefault(ControlKind.BUTTON)
                controls.add(
                    TouchControl(
                        action = action,
                        kind = kind,
                        xFraction = item.optDouble("x", 0.5).toFloat(),
                        yFraction = item.optDouble("y", 0.5).toFloat(),
                        sizePercent = item.optDouble("size", 0.09).toFloat(),
                        opacity = item.optDouble("opacity", 0.85).toFloat(),
                        labelPt = item.optString("label", action.displayNamePt),
                        visible = item.optBoolean("visible", true)
                    ).sanitized()
                )
            }
            return ControlLayout(
                namePt = json.optString("name", "Personalizado"),
                controls = controls,
                lookSensitivity = json.optDouble("lookSensitivity", 1.0).toFloat().coerceIn(0.2f, 3f),
                invertY = json.optBoolean("invertY", false),
                gyroscopeEnabled = json.optBoolean("gyroscopeEnabled", false),
                gyroSensitivity = json.optDouble("gyroSensitivity", 1.0).toFloat().coerceIn(0.1f, 3f),
                mouseSupported = json.optBoolean("mouseSupported", true),
                keyboardSupported = json.optBoolean("keyboardSupported", true),
                gamepadSupported = json.optBoolean("gamepadSupported", true)
            )
        }
    }
}

/**
 * Presets de layout. O usuário não respondeu qual combinação usa
 * (`[PREENCHER: só toque / giroscópio / mouse e teclado / controle Bluetooth]`),
 * então os três presets cobrem **todos** os casos e o layout continua editável.
 */
object ControlLayoutPresets {

    val PVP: ControlLayout = ControlLayout(
        namePt = "Solar PvP",
        lookSensitivity = 1.15f,
        controls = listOf(
            // Movimento (canto inferior esquerdo, polegar esquerdo)
            TouchControl(GameAction.FORWARD, xFraction = 0.13f, yFraction = 0.70f),
            TouchControl(GameAction.STRAFE_LEFT, xFraction = 0.05f, yFraction = 0.80f),
            TouchControl(GameAction.STRAFE_RIGHT, xFraction = 0.21f, yFraction = 0.80f),
            TouchControl(GameAction.BACKWARD, xFraction = 0.13f, yFraction = 0.90f),
            // Ações de combate (canto inferior direito, polegar direito)
            TouchControl(GameAction.ATTACK, xFraction = 0.93f, yFraction = 0.74f, sizePercent = 0.11f),
            TouchControl(GameAction.USE, xFraction = 0.80f, yFraction = 0.86f, sizePercent = 0.11f),
            TouchControl(GameAction.JUMP, xFraction = 0.92f, yFraction = 0.92f, sizePercent = 0.10f),
            TouchControl(GameAction.SNEAK, xFraction = 0.70f, yFraction = 0.93f, sizePercent = 0.09f, kind = ControlKind.TOGGLE_HOLD),
            TouchControl(GameAction.SPRINT, xFraction = 0.28f, yFraction = 0.93f, sizePercent = 0.08f, kind = ControlKind.TOGGLE_SWITCH),
            TouchControl(GameAction.INVENTORY, xFraction = 0.06f, yFraction = 0.10f, sizePercent = 0.08f),
            TouchControl(GameAction.CHAT, xFraction = 0.14f, yFraction = 0.06f, sizePercent = 0.07f),
            TouchControl(GameAction.PAUSE, xFraction = 0.60f, yFraction = 0.05f, sizePercent = 0.07f),
            TouchControl(GameAction.FLY_UP, xFraction = 0.30f, yFraction = 0.68f, sizePercent = 0.07f, visible = false),
            TouchControl(GameAction.FLY_DOWN, xFraction = 0.30f, yFraction = 0.90f, sizePercent = 0.07f, visible = false)
        )
    )

    val SURVIVAL: ControlLayout = ControlLayout(
        namePt = "Solar Survival",
        lookSensitivity = 1.0f,
        controls = listOf(
            TouchControl(GameAction.FORWARD, xFraction = 0.14f, yFraction = 0.72f, sizePercent = 0.10f),
            TouchControl(GameAction.STRAFE_LEFT, xFraction = 0.05f, yFraction = 0.82f, sizePercent = 0.10f),
            TouchControl(GameAction.STRAFE_RIGHT, xFraction = 0.23f, yFraction = 0.82f, sizePercent = 0.10f),
            TouchControl(GameAction.BACKWARD, xFraction = 0.14f, yFraction = 0.92f, sizePercent = 0.10f),
            TouchControl(GameAction.JUMP, xFraction = 0.92f, yFraction = 0.88f, sizePercent = 0.10f),
            TouchControl(GameAction.SNEAK, xFraction = 0.78f, yFraction = 0.93f, sizePercent = 0.10f, kind = ControlKind.TOGGLE_HOLD),
            TouchControl(GameAction.ATTACK, xFraction = 0.93f, yFraction = 0.70f, sizePercent = 0.11f),
            TouchControl(GameAction.USE, xFraction = 0.79f, yFraction = 0.76f, sizePercent = 0.11f),
            TouchControl(GameAction.INVENTORY, xFraction = 0.06f, yFraction = 0.12f, sizePercent = 0.09f),
            TouchControl(GameAction.DROP, xFraction = 0.66f, yFraction = 0.08f, sizePercent = 0.07f),
            TouchControl(GameAction.PERSPECTIVE, xFraction = 0.76f, yFraction = 0.08f, sizePercent = 0.07f),
            TouchControl(GameAction.CHAT, xFraction = 0.15f, yFraction = 0.08f, sizePercent = 0.07f),
            TouchControl(GameAction.PAUSE, xFraction = 0.93f, yFraction = 0.06f, sizePercent = 0.07f)
        )
    )

    val CLASSIC: ControlLayout = ControlLayout(
        namePt = "Clássico (Pojav)",
        lookSensitivity = 0.9f,
        controls = listOf(
            TouchControl(GameAction.FORWARD, xFraction = 0.12f, yFraction = 0.74f),
            TouchControl(GameAction.STRAFE_LEFT, xFraction = 0.04f, yFraction = 0.84f),
            TouchControl(GameAction.STRAFE_RIGHT, xFraction = 0.20f, yFraction = 0.84f),
            TouchControl(GameAction.BACKWARD, xFraction = 0.12f, yFraction = 0.94f),
            TouchControl(GameAction.JUMP, xFraction = 0.90f, yFraction = 0.90f),
            TouchControl(GameAction.SNEAK, xFraction = 0.76f, yFraction = 0.94f),
            TouchControl(GameAction.ATTACK, xFraction = 0.91f, yFraction = 0.74f),
            TouchControl(GameAction.USE, xFraction = 0.77f, yFraction = 0.82f),
            TouchControl(GameAction.INVENTORY, xFraction = 0.08f, yFraction = 0.40f),
            TouchControl(GameAction.PAUSE, xFraction = 0.92f, yFraction = 0.06f),
            TouchControl(GameAction.CHAT, xFraction = 0.86f, yFraction = 0.06f)
        )
    )

    val all: List<ControlLayout> = listOf(PVP, SURVIVAL, CLASSIC)
}
