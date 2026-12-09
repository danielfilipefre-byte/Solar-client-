# Roadmap Solar Client (Android)

## Visão
Solar Client: launcher+client Minecraft Java para Android, inspirado no Lunar Client, focado em FPS alto, RAM segura e visual bonito no Redmi Note 14 4G (Snapdragon 685 / Adreno 610 / 6-8GB).

## Feito (Etapas 1-3)
- [x] Pesquisa/arquitetura/legal (EULA Mojang, licenças).
- [x] App Android Kotlin + Compose (Solar UI AMOLED 120Hz).
- [x] Detector de hardware real + perfis (Max/Equilibrado/Qualidade) + orçamento RAM seguro.
- [x] Login Microsoft Device Code (MSA -> XBL -> XSTS -> Minecraft Services) + Keystore AES-256.
- [x] Modo Offline Legítimo (bloqueado até validar licença; usa nome/UUID oficiais).
- [x] Catálogo Mojang v2, instâncias isoladas, options.txt por perfil.
- [x] Downloader oficial (SHA-1) + Fabric + Boost Pack Modrinth (SHA-512): Sodium, Lithium, FerriteCore, ImmediatelyFast, EntityCulling.
- [x] Módulos/HUD estilo Lunar (config UI): FPS, CPS, Coords, Keystrokes, ToggleSprint, Fullbright, Zoom, ArmorStatus, Ping, Clock, RAM, Quick Settings (sem cheats).
- [x] CI GitHub Actions (test+lint+APK).

## Etapa 4 (Motor nativo - próxima)
- [ ] Runtime Java ARM64 (JRE 8/17/21/25) gerenciado por versão.
- [ ] LWJGL3 + GLFW stub + OpenGL ES via MobileGlues/GL4ES.
- [ ] Ponte JNI/Processo, argumentos Minecraft, assets completos.
- [ ] Controles touch + gamepad/teclado/mouse + giroscópio.
- [ ] Injeção HUD Solar Modules no jogo.
- [ ] Medidor FPS/1%low/RAM/temp no overlay.

## Etapa 5
- [ ] Modpack .mrpack/CurseForge (leve), shaders leves (Iris) opcionais.
- [ ] Multiplayer helpers (e4mc/World Host integração), lista servidores.
- [ ] Telemetria local de desempenho, crash reporter amigável.
- [ ] Assinatura release + Play-ready compliance.
