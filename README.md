# Solar Client ☀️ (Android — Minecraft: Java Edition)

> **Aviso Legal (Mojang EULA):** O Solar Client **NÃO É UM PRODUTO OFICIAL DO MINECRAFT. NÃO É APROVADO PELA MOJANG NEM ASSOCIADO À MOJANG OU À MICROSOFT.** O Solar Client não redistribui arquivos proprietários do Minecraft; o download oficial do jogo requer uma conta Microsoft legítima com licença válida de *Minecraft: Java Edition*.

**Solar Client** é um launcher + client otimizado de *Minecraft: Java Edition* para Android, inspirado na experiência do **Lunar Client** (módulos na tela/HUD, perfis de desempenho, foco em PvP e FPS) — mas feito do zero para rodar no celular.

Feito em **Kotlin + Jetpack Compose (Material 3)**, com visual **Solar UI** (preto AMOLED + dourado/laranja) e foco em desempenho máximo em aparelhos como o **Redmi Note 14 4G (Snapdragon 685, Adreno 610, 6/8 GB RAM)**.

## ✨ Destaques (inspirado no Lunar Client)
- **Perfis de 1 toque:** Desempenho Máximo / Equilibrado / Qualidade (escala de resolução, chunks, FPS cap, RAM segura).
- **Solar Boost Pack (Fabric + mods oficiais):** Sodium, Lithium, FerriteCore, ImmediatelyFast, EntityCulling — baixados das fontes oficiais (Modrinth/Mojang) com verificação SHA-512/SHA-1.
- **Módulos estilo client (HUD):** FPS, CPS, Coordenadas, Keystrokes, Toggle Sprint, Fullbright, Zoom, Armor Status, Ping (modelo pronto, integração no motor na Etapa 4).
- **Instâncias isoladas** (estilo Prism): cada versão com seu próprio `.minecraft/` (mods/config/saves/options.txt).
- **Login oficial Microsoft (Device Code)** + cofre criptografado (Android Keystore AES-256-GCM) + **Modo Offline Legítimo** (só libera após validar licença; usa o mesmo nome/UUID oficiais).
- **Multi-versão:** prioridade **1.21.11**, suporte de 1.8.9/1.12.2 até 26.x (Java 8/17/21/25 selecionado automaticamente).
- **Anti-ban por design:** sem cheats, sem macros de combate, sem xray. Só otimização e HUD legítimo.
- **Zero anúncios.** Interface fluida em 120 Hz.

## 🧠 Otimizações de desempenho (meta)
- Orçamento de RAM seguro (evita Low Memory Killer/fechamento do Android).
- Flags JVM G1GC calibradas por perfil.
- Escala de resolução interna (65%/75%/100%) para aliviar a Adreno 610.
- `options.txt` gerado por perfil (distância, FPS, partículas, gráficos).
- Backend OpenGL preferido em 26.x para Adreno 610 (Vulkan 1.1 limitado).
- Mods de performance oficiais (Sodium/Lithium/FerriteCore/ImmediatelyFast/EntityCulling).

## 📦 O que já funciona (até Etapa 3)
- UI Solar (AMOLED, 120 Hz) + detector de hardware real (RAM/CPU/GPU/SOC/tela).
- Catálogo de versões Mojang (manifest v2), download/verificação SHA-1 do client + libs.
- Instalação Fabric + download de mods do Boost Pack via Modrinth (SHA-512).
- Login Microsoft Device Code, cofres AES-256, modo offline legítimo.
- CI GitHub Actions: testes + lint + APK debug (artefato).

> O motor nativo que abre o jogo (JNI + OpenJDK ARM64 + LWJGL3 + MobileGlues + controles touch) é a **Etapa 4** (em andamento no roadmap).

## 📁 Estrutura
- `app/` — app Android (Kotlin/Compose)
- `app/src/main/java/com/solarclient/launcher/core/` — lógica (auth, download, instâncias, perfis, hardware, módulos)
- `docs/` — relatórios por etapa e roadmap

## 🛠️ Build (GitHub Actions)
O APK debug é gerado pelo workflow `.github/workflows/android-build.yml`.  
Baixe em: **Actions -> build verde mais recente -> Artifacts -> `solar-client-debug-apk`**.

Build local (requer Android SDK):
```bash
gradle assembleDebug
```

## 🔐 Login Microsoft (opcional para testar)
1. Crie um *Application (client) ID* no Azure (contas pessoais, "Allow public client flows" = Yes).
2. Cole o ID na aba **Contas** do app (ou como secret `MICROSOFT_CLIENT_ID` no GitHub Actions).
3. Aprove o App ID na Mojang: https://aka.ms/mce-reviewappid (gratuito).

## 📜 Licença e créditos
- Código do Solar Client: **GPL-3.0-or-later** (ver `LICENSE`).
- Minecraft é marca da Mojang/Microsoft. O Solar não distribui assets do jogo.
- Mods do Boost Pack pertencem aos seus autores (Sodium, Lithium, FerriteCore, ImmediatelyFast, EntityCulling) e são baixados das fontes oficiais no momento do uso, respeitando suas licenças.
