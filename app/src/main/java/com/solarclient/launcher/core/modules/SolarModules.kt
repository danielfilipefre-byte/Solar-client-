package com.solarclient.launcher.core.modules

/**
 * Módulos/HUD do Solar Client (inspirado no Lunar Client).
 *
 * Importante (conformidade/anti-ban): apenas módulos cosméticos e de desempenho.
 * Nada de cheats (xray, kill aura, auto-clicker, macros de combate, fly, etc.).
 *
 * O estado dos módulos é salvo por instância e aplicado quando o motor (Etapa 4)
 * injeta a camada de HUD/controles no processo do jogo.
 */
enum class SolarModuleCategory(val labelPt: String) {
    HUD("HUD"),
    DESEMPENHO("Desempenho"),
    JOGABILIDADE("Jogabilidade")
}

data class SolarModule(
    val id: String,
    val name: String,
    val descriptionPt: String,
    val category: SolarModuleCategory,
    val enabledByDefault: Boolean,
    val allowedOnServers: Boolean = true
)

object SolarModuleCatalog {

    val all: List<SolarModule> = listOf(
        SolarModule(
            id = "fps",
            name = "FPS",
            descriptionPt = "Mostra FPS atual e 1% low para medir fluidez real.",
            category = SolarModuleCategory.HUD,
            enabledByDefault = true
        ),
        SolarModule(
            id = "cps",
            name = "CPS",
            descriptionPt = "Cliques por segundo (esquerdo/direito), útil para PvP.",
            category = SolarModuleCategory.HUD,
            enabledByDefault = true
        ),
        SolarModule(
            id = "coordinates",
            name = "Coordinates",
            descriptionPt = "Mostra suas coordenadas X/Y/Z na tela.",
            category = SolarModuleCategory.HUD,
            enabledByDefault = true
        ),
        SolarModule(
            id = "keystrokes",
            name = "Keystrokes",
            descriptionPt = "Mostra teclas/botões pressionados (WASD/cliques/touch).",
            category = SolarModuleCategory.HUD,
            enabledByDefault = true
        ),
        SolarModule(
            id = "toggle_sprint",
            name = "Toggle Sprint",
            descriptionPt = "Ativa corrida automática (sem macro de combate).",
            category = SolarModuleCategory.JOGABILIDADE,
            enabledByDefault = true
        ),
        SolarModule(
            id = "fullbright",
            name = "Fullbright",
            descriptionPt = "Aumenta brilho/gamma para visão em cavernas (cliente).",
            category = SolarModuleCategory.JOGABILIDADE,
            enabledByDefault = true
        ),
        SolarModule(
            id = "zoom",
            name = "Zoom",
            descriptionPt = "Zoom estilo OptiFine ao segurar um botão (cliente).",
            category = SolarModuleCategory.JOGABILIDADE,
            enabledByDefault = true
        ),
        SolarModule(
            id = "armor_status",
            name = "Armor Status",
            descriptionPt = "Mostra durabilidade/estado da armadura e itens.",
            category = SolarModuleCategory.HUD,
            enabledByDefault = true
        ),
        SolarModule(
            id = "ping",
            name = "Ping",
            descriptionPt = "Mostra latência do servidor.",
            category = SolarModuleCategory.HUD,
            enabledByDefault = false
        ),
        SolarModule(
            id = "clock",
            name = "Clock",
            descriptionPt = "Relógio/hora real na HUD.",
            category = SolarModuleCategory.HUD,
            enabledByDefault = false
        ),
        SolarModule(
            id = "memory",
            name = "RAM Usage",
            descriptionPt = "Uso de memória do jogo para evitar travamentos.",
            category = SolarModuleCategory.DESEMPENHO,
            enabledByDefault = true
        ),
        SolarModule(
            id = "quick_settings",
            name = "Quick Settings",
            descriptionPt = "Atalhos rápidos: partículas, render distance, FPS cap.",
            category = SolarModuleCategory.DESEMPENHO,
            enabledByDefault = true
        )
    )

    val defaultEnabledIds: Set<String> = all.filter { it.enabledByDefault }.map { it.id }.toSet()

    fun isSafeForServers(moduleId: String): Boolean =
        all.firstOrNull { it.id == moduleId }?.allowedOnServers ?: false
}

data class ModuleToggleState(
    val enabledIds: Set<String> = SolarModuleCatalog.defaultEnabledIds
) {
    fun isEnabled(id: String): Boolean = id in enabledIds
    fun toggled(id: String): ModuleToggleState =
        if (id in enabledIds) copy(enabledIds = enabledIds - id) else copy(enabledIds = enabledIds + id)
}
