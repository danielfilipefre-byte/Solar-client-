package com.solarclient.launcher.core.input

import com.solarclient.launcher.core.io.AtomicFiles
import java.io.File

/**
 * Persistência do layout de controles (`custom_controls.json`) e do preset escolhido.
 *
 * Por que arquivo e não `SharedPreferences`: o layout pode crescer (dezenas de botões,
 * múltiplos perfis por instância) e o jogador precisa poder **exportar/importar** o
 * layout. JSON legível é a escolha natural. A escrita é atômica ([AtomicFiles]) para
 * não perder o layout se o app morrer no meio de um arraste.
 */
class ControlLayoutStore(private val storageDir: File) {

    companion object {
        const val LAYOUT_FILE_NAME = "custom_controls.json"
        const val PRESET_ID_FILE_NAME = "custom_controls.preset"
    }

    val layoutFile: File
        get() = File(storageDir, LAYOUT_FILE_NAME).apply { parentFile?.mkdirs() }

    private val presetFile: File
        get() = File(storageDir, PRESET_ID_FILE_NAME)

    /** Layout salvo, ou o preset padrão (Survival) se ainda não existir. */
    fun load(): ControlLayout {
        val raw = AtomicFiles.readTextOrNull(layoutFile) ?: return ControlLayoutPresets.SURVIVAL
        return runCatching { ControlLayout.fromJson(raw) }
            .getOrElse { ControlLayoutPresets.SURVIVAL }
    }

    fun save(layout: ControlLayout) {
        storageDir.mkdirs()
        AtomicFiles.writeText(layoutFile, layout.toJson())
    }

    fun loadPreset(): ControlLayout {
        val raw = AtomicFiles.readTextOrNull(layoutFile)
        if (raw == null) {
            return when (AtomicFiles.readTextOrNull(presetFile)?.trim()) {
                ControlLayoutPresets.PVP.namePt -> ControlLayoutPresets.PVP
                ControlLayoutPresets.CLASSIC.namePt -> ControlLayoutPresets.CLASSIC
                else -> ControlLayoutPresets.SURVIVAL
            }
        }
        return runCatching { ControlLayout.fromJson(raw) }
            .getOrElse { ControlLayoutPresets.SURVIVAL }
    }

    fun applyPreset(preset: ControlLayout) {
        storageDir.mkdirs()
        AtomicFiles.writeText(layoutFile, preset.toJson())
        AtomicFiles.writeText(presetFile, preset.namePt)
    }

    /** Move um controle e persiste (chamado durante o modo "editar layout"). */
    fun moveControl(layout: ControlLayout, action: GameAction, newX: Float, newY: Float): ControlLayout {
        val updated = layout.copy(
            controls = layout.controls.map { control ->
                if (control.action == action) {
                    control.copy(xFraction = newX, yFraction = newY).sanitized()
                } else {
                    control
                }
            }
        )
        save(updated)
        return updated
    }

    /** Redimensiona um controle e persiste. */
    fun resizeControl(layout: ControlLayout, action: GameAction, newSizePercent: Float): ControlLayout {
        val updated = layout.copy(
            controls = layout.controls.map { control ->
                if (control.action == action) {
                    control.copy(sizePercent = newSizePercent).sanitized()
                } else {
                    control
                }
            }
        )
        save(updated)
        return updated
    }

    fun setGyroscope(layout: ControlLayout, enabled: Boolean, sensitivity: Float): ControlLayout {
        val updated = layout.copy(
            gyroscopeEnabled = enabled,
            gyroSensitivity = sensitivity.coerceIn(0.1f, 3f)
        )
        save(updated)
        return updated
    }

    fun resetToDefault(): ControlLayout {
        layoutFile.delete()
        presetFile.delete()
        return ControlLayoutPresets.SURVIVAL
    }
}
