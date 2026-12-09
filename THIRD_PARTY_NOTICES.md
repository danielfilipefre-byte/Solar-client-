# Solar Client — Avisos de Terceiros (Third-Party Notices)

O **Solar Client** é licenciado sob **GPL-3.0-or-later** (ver `LICENSE`).

Este documento lista **todos** os componentes de terceiros que o Solar Client usa, pretende usar
ou estudou tecnicamente nas Etapas 1–4, com a respectiva licença e a análise de compatibilidade
com a GPL-3.0-or-later.

> **Regra de ouro do projeto:** nenhum binário grande (JRE, LWJGL, MobileGlues, GL4ES, OpenAL,
> CacioCavallo, JARs de patch) é armazenado neste repositório Git. Tudo é baixado em tempo de
> execução a partir das fontes oficiais dos autores originais, com verificação criptográfica
> (SHA-256 / SHA-1 / SHA-512), e as licenças originais são mantidas e exibidas dentro do app.

---

## 1. Situação real das Etapas 1–3 (o que o app já usa hoje)

### 1.1 AndroidX / Jetpack Compose / Kotlin

| Componente | Versão | Licença | Compatível com GPL-3.0-or-later? |
|---|---|---|---|
| AndroidX Core KTX, Lifecycle, Activity Compose | 1.15.0 / 2.8.7 / 1.9.3 | Apache-2.0 | Sim (Apache-2.0 é compatível com GPLv3) |
| Jetpack Compose (BOM 2024.12.01), Material 3, Material Icons Extended | 2024.12.01 | Apache-2.0 | Sim |
| Kotlin Standard Library / kotlinx.coroutines | 2.0.21 / 1.9.0 | Apache-2.0 | Sim |
| AndroidX Test / JUnit 4 | 4.13.2 | Apache-2.0 / EPL-1.0 | Sim |

### 1.2 Dados oficiais baixados em tempo de execução (não redistribuídos)

| Fonte | Licença / Termos | Observação |
|---|---|---|
| Mojang `piston-meta` / `piston-data` / `libraries.minecraft.net` (cliente, bibliotecas, assets) | Mojang EULA / Termos de Uso | **Nunca** redistribuído. Baixado do servidor oficial da Mojang, no aparelho do usuário, exigindo conta Microsoft legítima com licença de Minecraft: Java Edition. |
| Fabric Meta API (`meta.fabricmc.net`) e Fabric Maven (`maven.fabricmc.net`) | Apache-2.0 (Fabric Loader) / MIT (Fabric API) | Baixado em tempo de execução. |
| Modrinth API v2 (`api.modrinth.com`) — Solar Boost Pack | PolyForm Shield 1.0.0 (Sodium), LGPL-3.0 (Lithium, ImmediatelyFast), MIT (FerriteCore, EntityCulling) | Baixado em tempo de execução, com SHA-512 obrigatório. PolyForm Shield é um mod separado carregado dinamicamente — não é linkagem com o Solar Client, portanto a GPLv3 do launcher não conflita. |
| Microsoft Identity / Xbox Live / Minecraft Services | Termos Microsoft | Apenas via HTTPS Device Code Flow oficial. |

### 1.3 Ícone vetorial

`app/src/main/res/drawable/ic_solar_logo.xml` — desenhado do zero para o projeto (sol estilizado com raios),
autoral, sob GPL-3.0-or-later.

---

## 2. Componentes nativos previstos para o motor de jogo (Etapa 4A/4B)

Estes componentes **não** estão no repositório. O Solar Client os obtém das releases oficiais dos
autores e instala em armazenamento interno do aparelho. A tabela abaixo é a análise legal exigida
na Etapa 4.

### 2.1 Runtime Java

| Componente | Origem | Licença | Compatível? |
|---|---|---|---|
| AngelAuraMC OpenJDK builds (JRE 8 / 17 / 21 / 25 para `arm64-v8a`) | `github.com/AngelAuraMC/angelauramc-openjdk-build` (fork de `PojavLauncherTeam/openjdk-multiarch-jdk8u`, `openjdk-17-mobile`, `openjdk-21-mobile`) | **GPL-2.0-with-Classpath-exception** | **Sim.** O Classpath Exception remove a obrigação de relicenciar código que apenas *linka* contra a biblioteca; e GPLv2-or-later pode ser combinada com GPLv3 (GPLv3 §2, compatibilidade GPLv2-or-later → GPLv3). O Solar Client não modifica o JRE; apenas o executa como processo separado via `dlopen`/JNI. |
| Byte Buddy / `bytehook` (usado por `libexithook.so` no Amethyst/Zalith) | `github.com/bytedance/bytehook` | Apache-2.0 | Sim. |

> **O que o usuário precisa saber:** o JRE é um programa separado, baixado de terceiros. O Solar
> Client não o redistribui no APK. Se você quiser redistribuir um APK com o JRE embutido, precisa
> respeitar a GPLv2+CE do JRE (oferecer as fontes correspondentes).

### 2.2 Ponte gráfica / janela

| Componente | Origem | Licença | Compatível? | Observação |
|---|---|---|---|---|
| LWJGL 3.3.3 (núcleo + `lwjgl-opengl`, `lwjgl-openal`, `lwjgl-stb`, `lwjgl-tinyfd`, `lwjgl-freetype`, `lwjgl-nanovg`) | `github.com/LWJGL/lwjgl3` (recompilado para Android em `AngelAuraMC/amethyst-prebuilt-libraries` e `ZalithLauncher/ZalithLauncher2`) | **BSD-3-Clause** | Sim (BSD-3 é compatível com GPLv3). |
| LWJGL 3.4.1 (para Minecraft 26.x com SDL3) | idem | BSD-3-Clause | Sim. |
| `jre_lwjgl3glfw` / `CallbackBridge.java` (ponte GLFW → Android Surface) | `AngelAuraMC/Amethyst-Android` | **LGPL-3.0** | Sim. É uma biblioteca carregada dinamicamente pelo jogo; a LGPL-3.0 permite uso por software GPLv3 (e o Solar Client é GPLv3-or-later, então é compatível de qualquer forma). |
| `egl_bridge.c`, `input_bridge_v3.c`, `awt_bridge.c`, `java_exec_hooks.c`, `lwjgl_dlopen_hook.c`, `stdio_is.c`, `utils.c` | `AngelAuraMC/Amethyst-Android` (`v3_openjdk`) e `ZalithLauncher/ZalithLauncher2` | **LGPL-3.0** (Amethyst) / **GPL-3.0** (Zalith2) | Sim. O Solar Client é GPL-3.0-or-later. |
| `jre_launcher.c` (lançador da JVM) | `AngelAuraMC/Amethyst-Android` | **GPL-2.0-with-Classpath-exception** | Sim. |
| `awt_xawt/xawt_fake.c` (X11 falso para AWT) | `AngelAuraMC/Amethyst-Android` | LGPL-3.0 | Sim. |

### 2.3 Renderizador OpenGL → OpenGL ES

| Componente | Origem | Licença | Compatível? | Observação |
|---|---|---|---|---|
| **MobileGlues** (`libmobileglues.so`, `V2.0.1.1`) | `github.com/MobileGL-Dev/MobileGlues` / `MobileGlues-release` | **LGPL-2.1** | Sim. Biblioteca carregada dinamicamente (`dlopen`) em processo separado do jogo; LGPL-2.1 permite uso por software GPLv3 (GPLv3 §7 / compatibilidade de bibliotecas). O Solar Client mantém a licença original dentro do app e não modifica o `.so`. |
| **NG-GL4ES** (`libng_gl4es.so`) | `github.com/AngelAuraMC/NG-GL4ES` (fork de `ptitSeb/gl4es`) | **MIT** | Sim. |
| **Holy GL4ES** (`libgl4es_114.so`) | `github.com/AngelAuraMC/Holy-GL4ES` | **MIT** | Sim. |
| **SimpleFPEWrapper** | `AngelAuraMC/amethyst-prebuilt-libraries` | MIT | Sim. |
| `kopper-zink` (Vulkan → GLES para Adreno Turnip) | Mesa (`docs.mesa3d.org`) | MIT | Sim. **Não usado por padrão no Redmi Note 14 4G (Mali-G57 MC2 / Adreno 610 não suportam Turnip)**; só é baixado se o usuário escolher o renderizador Vulkan. |
| `spirv-cross` (usado por Zink) | `KhronosGroup/SPIRV-Cross` | Apache-2.0 | Sim. |
| **OpenAL Soft** (`libopenal.so`) | `github.com/kcat/openal-soft` | **GPL-2.0-or-later** *ou* LGPL-2.0-or-later (o projeto oferece dupla licença; os builds Android do Amethyst trazem `OPENAL-SOFT_GPL2` em `assets/licenses/`) | Sim — GPLv2-or-later é compatível com GPLv3. |
| Oboe (backend de áudio OpenAL) | `google/oboe` | Apache-2.0 | Sim. |
| PFFFT (FFT interna do OpenAL Soft) | UCAR / Julien Pommier (BSD-like) | BSD-like | Sim (aviso mantido em `assets/licenses/PFFFT_LICENSE` do build original). |
| SDL3 (usado pelo LWJGL 3.4.1 / Minecraft 26.x) | `libsdl-org/SDL` | **Zlib** | Sim. |
| `libshaderc` / `libvulkan` (LWJGL 3.3.3) | Khronos / Google | Apache-2.0 | Sim. |
| `libfreetype` | FreeType Project | FTL / GPLv2 dual | Sim (FTL é compatível). |
| `libstb`, `libnanovg`, `libtinyfd`, `libvma` | respectivos autores | MIT / public domain / Apache-2.0 | Sim. |

### 2.4 Bibliotecas Java de compatibilidade Android

| Componente | Origem | Licença | Compatível? | Observação |
|---|---|---|---|---|
| **CacioCavallo** (`cacio-shared`, `cacio-androidnw`, `ResConfHack.jar`) | `Caciocavallo/caciocavallo` | **GPL-2.0-with-Classpath-exception** | Sim. Fornece AWT headless para mods que abrem janelas. |
| **CacioCavallo/17** (`cacio-shared-1.19.1`, `cacio-tta`, `cacio-agent.jar`) | `Caciocavallo/caciocavallo17` | GPL-2.0-with-Classpath-exception | Sim. |
| **JNA** `net.java.dev.jna:jna:5.13.0` + `libjnidispatch.so` | `java-native-access/jna` | **LGPL-2.1 / Apache-2.0 (dupla)** | Sim. Necessário para mods que chamam APIs nativas. |
| **oshi-core** 6.3.0 | `oshi/oshi` | **Apache-2.0** (o `oshi-core` é Apache-2.0; a versão para Android é trocada para evitar `/proc/cpuinfo` bloqueado) | Sim. |
| **ASM 5.0.4** (`org.ow2.asm:asm-all`) | `OW2 ASM` | **BSD-3-Clause** | Sim. Substitui versões antigas que quebram em Android. |
| `opennbt-1.6` (usado por instaladores de mod loader) | `Querz/NBT` | MIT | Sim. |
| **MioLibPatcher** (agente Java que corrige crashes: Narrador TTS, `Library.checkHash`, `oshi` no Android, detecção de Pojav em Sodium/Embeddium, GUI de erro do Fabric) | `AngelAuraMC/MioLibPatcher` | **GPL-3.0** | **Sim** — mesma licença do Solar Client. |
| **MioLaunchWrapper** (pequeno wrapper de `Main-Class`) | `AngelAuraMC/MioLibPatcher` | GPL-3.0 | Sim. |
| `log4j-1.12.xml` / `log4j-1.7.xml` (configs de log) | `AngelAuraMC/Amethyst-Android` | LGPL-3.0 | Sim. |

### 2.5 Componentes explicitamente **evitados** por incompatibilidade

| Componente | Licença | Por que não entra |
|---|---|---|
| `AngelAuraMC/unified-mobile-natives-distribution` | **AGPL-3.0** | AGPL-3.0 exige que qualquer serviço de rede que use o código ofereça as fontes; é incompatível com a política do Solar Client de manter o launcher limpo e sem obrigações de servidor. **Descartado.** O Solar Client baixa os componentes individualmente das fontes MIT/LGPL/BSD. |
| **Terracotta** (`Terracotta/src/main/jniLibs/libterracotta.so`) | **AGPL-3.0** | Mesmo motivo. **Descartado** na Etapa 4. |
| `nide8auth.jar` / `authlib-injector.jar` | GPL-3.0 / AGPL-3.0 (authlib-injector) | Autenticação de servidores de terceiros não faz parte do escopo (apenas Microsoft oficial + offline legítimo). **Descartado.** |

---

## 3. Avisos obrigatórios no app

O Solar Client mantém uma tela **Sobre & Licenças** com:

1. O texto da GPL-3.0-or-later do próprio Solar Client.
2. A lista de componentes acima com autor, licença e link do código-fonte.
3. Aviso legal: *"O Solar Client NÃO É UM PRODUTO OFICIAL DO MINECRAFT. NÃO É APROVADO PELO MOJANG NEM ASSOCIADO AO MOJANG OU À MICROSOFT."*

As licenças originais dos componentes baixados em tempo de execução (por exemplo
`assets/licenses/mobileglues-lgplv2.1-license.txt`, `OPENAL-SOFT_GPL2`, `PFFFT_LICENSE`) são
preservadas dentro do diretório de runtime instalado, sem alteração.

---

## 4. Como obter o código-fonte destes componentes

| Componente | Código-fonte |
|---|---|
| Solar Client | este repositório |
| AngelAuraMC OpenJDK | https://github.com/AngelAuraMC/angelauramc-openjdk-build |
| Amethyst-Android (ponte JNI) | https://github.com/AngelAuraMC/Amethyst-Android |
| amethyst-prebuilt-libraries | https://github.com/AngelAuraMC/amethyst-prebuilt-libraries |
| ZalithLauncher2 | https://github.com/ZalithLauncher/ZalithLauncher2 |
| MobileGlues | https://github.com/MobileGL-Dev/MobileGlues |
| NG-GL4ES | https://github.com/AngelAuraMC/NG-GL4ES |
| Holy GL4ES | https://github.com/AngelAuraMC/Holy-GL4ES |
| LWJGL 3 | https://github.com/LWJGL/lwjgl3 |
| OpenAL Soft | https://github.com/kcat/openal-soft |
| SDL3 | https://github.com/libsdl-org/SDL |
| CacioCavallo | https://github.com/Caciocavallo/caciocavallo |
| MioLibPatcher | https://github.com/AngelAuraMC/MioLibPatcher |
| JNA | https://github.com/java-native-access/jna |
| oshi | https://github.com/oshi/oshi |
| ASM | https://gitlab.ow2.org/asm/asm |
| SPIRV-Cross | https://github.com/KhronosGroup/SPIRV-Cross |
| Oboe | https://github.com/google/oboe |

*Última atualização: Etapa 4A — 2026-12-09.*
