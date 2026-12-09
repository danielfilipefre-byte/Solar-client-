# Solar Client — BACKLOG de Oportunidades (Etapa 4A)

> Ordem: **maior impacto primeiro**. Cada item traz o que é, por que importa, ganho esperado,
> esforço, risco e **como medir**. Status possíveis: **Entra agora** (implementado nesta etapa),
> **Fica para depois**, **Descartado** (com justificativa).
>
> Regra do projeto: nenhum ganho é anunciado sem medição. Quando a medição não é possível no
> ambiente de CI (sandbox sem GPU/Android), o item aparece como **"não medido"** em vez de um
> número inventado.

---

## Legenda de esforço

| Símbolo | Significado |
|---|---|
| **P** | Pequeno (1 arquivo, < 150 linhas de diff) |
| **M** | Médio (2–5 arquivos) |
| **G** | Grande (novo subsistema) |
| **GG** | Muito grande (exige NDK, binários de plataforma, engenharia reversa de hooks) |

---

## 1. Auditoria: trabalho pesado na thread principal (travamento na abertura)

| Campo | Valor |
|---|---|
| **O quê** | `HardwareDetector.detect()` (cria contexto EGL offscreen, lê `/sys/devices/system/cpu/...`), `AndroidKeystoreVault.loadAccount()` (descriptografa AES-GCM), `SolarInstanceManager.ensureDefaultPrimaryInstance()` (I/O de disco) e a leitura de `options.txt`/`listFiles()` rodavam **sincronamente dentro de `onCreate`** e dentro de `remember` na composição. |
| **Por que importa** | Em aparelhos com armazenamento lento (eMMC/UFS 2.x como o Redmi Note 14 4G), isso atrasa o primeiro frame e pode disparar ANR em aparelhos mais fracos. A criação de contexto EGL na thread principal ainda disputa o driver gráfico com a renderização da UI. |
| **Ganho esperado** | Primeiro frame do launcher aparece sem esperar I/O + EGL. |
| **Esforço** | **M** |
| **Risco** | Baixo (mudança mecânica para `Dispatchers.IO` + estado de "carregando"). |
| **Medição** | `Trace`/`Choreographer` de `onCreate` até o primeiro frame; no CI mede-se a parte pura (tempo de `SolarInstanceManager` em disco temporário) com JUnit. **Ganho no aparelho: não medido** (o sandbox não executa Android). |
| **Status** | **Entra agora** |

## 2. Auditoria: corrida de dados entre thread de I/O e UI (estado do Compose)

| Campo | Valor |
|---|---|
| **O quê** | Os callbacks `onProgress` do downloader escreviam `uiState = uiState.copy(...)` a partir de `Dispatchers.IO`. `MutableState` do Compose não é thread-safe para escrita fora da Main; o resultado prático é progresso "pulado", perda de atualização e, em casos raros, `IllegalStateException` de snapshot. |
| **Por que importa** | Download de Minecraft tem milhares de arquivos; progresso perdido faz o app parecer travado. Corrigir é obrigatório para UX confiável. |
| **Ganho esperado** | Progresso sempre monotônico e sem frames perdidos. |
| **Esforço** | **P** |
| **Risco** | Baixo |
| **Medição** | Teste JUnit com `ProgressThrottler` (contagem de emissões vs. itens concluídos). **Ganho visual no aparelho: não medido.** |
| **Status** | **Entra agora** |

## 3. Auditoria: escritas não atômicas (`instance.json`, `options.txt`, configs)

| Campo | Valor |
|---|---|
| **O quê** | `File.writeText()` direto. Se o app for morto (ou a bateria acabar) no meio da escrita, o `instance.json` fica truncado e a instância "desaparece" do launcher; o `options.txt` fica ilegível e o Minecraft reseta as opções. |
| **Por que importa** | Perda de instância/mods/opções é o pior tipo de bug percebido pelo jogador (parece "o app apagou meu jogo"). |
| **Ganho esperado** | Zero corrupção: escreve em `.tmp` e faz `rename` atômico. |
| **Esforço** | **P** |
| **Risco** | Muito baixo |
| **Medição** | Teste JUnit simulando arquivo antigo + escrita interrompida (`.tmp` órfão não é lido). |
| **Status** | **Entra agora** |

## 4. Segurança: backup automático do Android expondo dados sensíveis

| Campo | Valor |
|---|---|
| **O quê** | `android:allowBackup="true"` sem `dataExtractionRules` permitia que o Auto Backup do Google copiasse o diretório de dados — incluindo `instance.json`, `options.txt` e possíveis resíduos de cache de autenticação — para a nuvem do usuário (e para outro aparelho via transferência). |
| **Por que importa** | Privacidade: dados de conta/launcher não devem sair do aparelho sem ação explícita. É também exigência de "zero PII" do projeto. |
| **Ganho esperado** | Nenhum dado do launcher sai do aparelho em backup/transferência. |
| **Esforço** | **P** |
| **Risco** | Baixo (o usuário perde "restaurar no aparelho novo", o que é desejável aqui). |
| **Medição** | Verificação estática do manifesto + `lint` (regra `DataExtractionRules`). |
| **Status** | **Entra agora** |

## 5. Distribuição: APK com assinatura de debug diferente em cada build

| Campo | Valor |
|---|---|
| **O quê** | O CI gera APK debug assinado com a chave de debug gerada em cada runner. Instalar por cima de uma versão anterior falha com `INSTALL_FAILED_UPDATE_INCOMPATIBLE`, obrigando a desinstalar (perdendo mundos e instâncias). |
| **Por que importa** | Sem atualização limpa, o usuário perde dados a cada nova versão — inviável para um cliente que evolui rápido. |
| **Ganho esperado** | "Atualizar por cima" funcionando sempre. |
| **Esforço** | **P** |
| **Risco** | Médio se o segredo vazar → por isso a chave só existe em **GitHub Secrets** e o `keystore.properties` só é gerado efemeramente no runner; `.jks`/`keystore.properties` continuam no `.gitignore`. |
| **Medição** | `apksigner verify --print-certs` mostrando o mesmo digest SHA-256 em builds consecutivos. |
| **Status** | **Entra agora** |

## 6. Motor: download de assets do Mojang em paralelo com retomada (HTTP Range)

| Campo | Valor |
|---|---|
| **O quê** | A Etapa 3 baixava apenas o `client.jar` + bibliotecas, **em série**, e não baixava `assets/objects` (sons, ícones, idiomas, fontes). Sem assets, o jogo abre mas fica mudo e sem texturas de UI. |
| **Por que importa** | É bloqueador absoluto para "abrir o Minecraft de verdade". Além disso, ~3.000–4.000 arquivos pequenos em série levam minutos; em paralelo com 6 conexões, segundos. |
| **Ganho esperado** | Tempo de instalação de primeira execução cai drasticamente; retomada após queda de rede não recomeça do zero. |
| **Esforço** | **M** |
| **Risco** | Médio (paralelismo + retomada = mais estados para testar) — mitigado com verificação SHA-1 obrigatória ao final de cada arquivo. |
| **Medição** | JUnit com servidor HTTP local: (a) N arquivos baixados em paralelo; (b) interrupção no meio → `Range` retoma do byte correto; (c) hash errado → arquivo rejeitado. Comparação antes/depois do número de conexões simultâneas em log. |
| **Status** | **Entra agora** |

## 7. Motor: bibliotecas Java de terceiros incompatíveis com Android (filtro + substituição)

| Campo | Valor |
|---|---|
| **O quê** | O manifesto da Mojang inclui `org.lwjgl*` desktop, `jinput-platform`, `twitch-platform` e versões antigas de `jna`, `oshi-core` e `asm-all` que **crasham** no Android (bibliotecas nativas Windows/Linux x86, `/proc/cpuinfo` bloqueado por SELinux, bytecode ASM antigo incompatível com o ART). |
| **Por que importa** | Sem isso o jogo morre em `UnsatisfiedLinkError` ou `NoSuchMethodError` antes de desenhar o primeiro frame. |
| **Ganho esperado** | Elimina a classe inteira de crashes de "biblioteca errada". |
| **Esforço** | **M** |
| **Risco** | Baixo (regras determinísticas, cada substituição com SHA-1 oficial). |
| **Medição** | Teste JUnit com manifesto sintético: LWJGL desktop filtrado, `jna`→5.13.0, `oshi-core`→6.3.0, `asm-all`→5.0.4. |
| **Status** | **Entra agora** |

## 8. Motor: runtime Java ARM64 (OpenJDK 8/17/21/25) com hash e extração de `.tar.xz`

| Campo | Valor |
|---|---|
| **O quê** | Baixar o JRE correto **por versão do Minecraft** (8 → ≤1.16.5, 17 → 1.17–1.20.4, 21 → 1.20.5–1.21.11, 25 → 26.x), verificar SHA-256 e extrair `.tar.xz` preservando symlinks e bits de execução. |
| **Por que importa** | É o item mais caro da etapa (~28–38 MB) e o único caminho legítimo: o JRE não pode ir no APK nem no Git. Extrair `.tar.xz` no Android exige `commons-compress` + `xz` (não existe `tar` no Android). |
| **Ganho esperado** | Runtime instalado e reutilizado em todas as instâncias (uma vez por versão de Java). |
| **Esforço** | **M** |
| **Risco** | Médio (extração de arquivo malicioso → mitigado com *path traversal guard* e verificação de SHA-256 antes de extrair). |
| **Medição** | JUnit: `.tar.xz` sintético com symlink + bit `x` → verificar symlink recriado e `canExecute()`; SHA-256 errado → aborta sem extrair; entrada `../evil` → rejeitada. **Download real no aparelho: não medido** (rede do sandbox bloqueia as releases). |
| **Status** | **Entra agora** (download + extração); verificação de que a JVM realmente **sobe** no aparelho: **fica para a Etapa 4B**. |

## 9. Segurança/robustez: downloads parciais e retomada em todas as fontes

| Campo | Valor |
|---|---|
| **O quê** | `.part` era apagado/sobrescrito a cada tentativa; sem `Range`, uma queda de Wi-Fi no meio de um `client.jar` de 25 MB recomeçava tudo. |
| **Por que importa** | Rede móvel instável é a realidade do público-alvo. |
| **Ganho esperado** | Retomada do byte exato; menos dados móveis gastos. |
| **Esforço** | **M** |
| **Risco** | Baixo (sempre revalidar hash no final). |
| **Medição** | JUnit com `HttpURLConnection` local respondendo `206 Partial Content` + `Content-Range`. |
| **Status** | **Entra agora** |

## 10. Jogabilidade: janela de jogo OpenGL ES 3.2 com escala de resolução (65/75/100 %)

| Campo | Valor |
|---|---|
| **O quê** | `SurfaceView` + `EGL 3.2` (`SolarGameSurfaceView`) desenhando na resolução real × escala do perfil, com `eglSwapInterval(0)` para o BufferQueue não estrangular o FPS, e `setFixedSize` para o jogo renderizar em menos pixels e o compositor fazer o upscale. |
| **Por que importa** | Escala de resolução é o maior ganho de FPS/energia em GPU fraca como a Adreno 610 e a Mali-G57 MC2. É também o que permite 120 Hz de verdade (o painel do Redmi Note 14 4G é 120 Hz). |
| **Ganho esperado** | Em 65 % da resolução, ~2,3× menos pixels por frame (0,65² ≈ 0,42) → ganho proporcional quando o gargalo é *fill rate*. |
| **Esforço** | **M** |
| **Risco** | Médio (ciclo de vida do EGL: `onPause/onResume`, `surfaceDestroyed`). |
| **Medição** | Contagem de pixels renderizados por frame (calculada e testada) + HUD real no aparelho. **FPS real no aparelho: não medido no sandbox.** |
| **Status** | **Entra agora** (superfície + EGL + escala). A renderização do jogo dentro dela: **Etapa 4B**. |

## 11. Jogabilidade: controles de toque com layout editável + giroscópio/mouse/teclado/controle

| Campo | Valor |
|---|---|
| **O quê** | Modelo de layout persistido em `custom_controls.json` (posição/tamanho/opacidade de cada botão), com presets `Solar PvP`, `Solar Survival` e `Clássico`, botões que já existem no jogo (WASD, salto, agachar, correr, ataque, usar, inventário, drop, chat, ESC), suporte a redimensionar/arrastar e **hooks** para giroscópio (mirar), mouse+teclado (USB/OTG/Bluetooth) e controle Bluetooth (gamepad → botões/eixos). |
| **Por que importa** | O usuário não respondeu qual combinação usa (`[PREENCHER: ...]`), então o correto é suportar **todas** com layout editável — sem chutar uma e travar o jogador. |
| **Ganho esperado** | Latência de toque percebida menor (sem esperar frame de UI do Compose: overlay é View nativa) e possibilidade de ajustar ao tamanho da mão/tela. |
| **Esforço** | **G** |
| **Risco** | Médio (persistência + validação de coordenadas fora da tela). |
| **Medição** | JUnit: serialização/desserialização do layout, clamp em coordenadas inválidas, mapeamento tecla→ação e eixo do gamepad→movimento. Latência real de toque: **não medido**. |
| **Status** | **Entra agora** (layout + roteamento + hooks). O envio efetivo dos eventos ao LWJGL depende da ponte JNI: **Etapa 4B**. |

## 12. Diagnóstico: medidor real de FPS, 1 % Low, RAM e temperatura

| Campo | Valor |
|---|---|
| **O quê** | `PerformanceMonitor` calculando FPS por janela de tempo, **1 % Low** (média do 1 % pior dos frame times), RAM do processo (`Debug.MemoryInfo` / `ActivityManager`) e temperatura da bateria/CPU (`BatteryManager` + zonas térmicas quando legíveis), com estado honesto de "não disponível" quando o Android esconde o dado. |
| **Por que importa** | É a única forma do jogador (e de nós) sabermos se o perfil realmente melhorou algo. "1 % Low" é o número que denuncia engasgo — FPS médio esconde isso. |
| **Ganho esperado** | Visibilidade; sem ele, otimização é chute. |
| **Esforço** | **M** |
| **Risco** | Baixo (leitura de sensores é somente leitura; zonas térmicas variam por fabricante → tratadas como opcionais). |
| **Medição** | JUnit com sequências de frame times conhecidas: FPS médio e 1 % Low conferem com o cálculo manual. |
| **Status** | **Entra agora** |

## 13. Diagnóstico: Centro de Logs com exportação sem PII + erros em português

| Campo | Valor |
|---|---|
| **O quê** | Buffer de log em memória + arquivo, **filtro de PII** (tokens, e-mails, `accessToken`, `refreshToken`, `Authorization`, `XboxLive`, CPF, UUID completo opcional) e exportação via `FileProvider` (`.txt`). Tradutor de erros conhecidos (`OutOfMemoryError`, `UnsatisfiedLinkError`, `GL error`, `exit code 1`, `Session ID is`) para frases em português com **o que fazer**. |
| **Por que importa** | Sem exportar log, o usuário não consegue relatar problema e nós não conseguimos corrigir. Sem filtro, o log vaza token — inaceitável. |
| **Ganho esperado** | Suporte viável e seguro. |
| **Esforço** | **M** |
| **Risco** | Alto se o filtro falhar → por isso o filtro é testado com tokens sintéticos e é **default-deny** para padrões conhecidos. |
| **Medição** | JUnit: inserir `accessToken=abc`, e-mail e UUID → export não contém nenhum deles; mensagens de erro mapeadas para PT-BR. |
| **Status** | **Entra agora** |

## 14. Motor: launcher da JVM (`VMLauncher.launchJVM`) + ponte JNI completa

| Campo | Valor |
|---|---|
| **O quê** | Compilar `libpojavexec.so` (NDK) com `jre_launcher.c`, `egl_bridge.c`, `input_bridge_v3.c`, `java_exec_hooks.c`, `lwjgl_dlopen_hook.c`, `stdio_is.c`, `utils.c`, `awt_bridge.c`, `libexithook.so` + fornecer os JARs `lwjgl-3.3.3` Java + `CallbackBridge` + `CacioCavallo` + `MioLibPatcher` + `openal-soft` + `MobileGlues`. |
| **Por que importa** | É **o** passo que efetivamente abre o jogo. Sem ele, o Solar Client é um launcher impecável que ainda não desenha o mundo. |
| **Ganho esperado** | Minecraft 1.21.11 rodando. |
| **Esforço** | **GG** |
| **Risco** | Alto: exige cadeia NDK + ~100 MB de binários de plataforma + depuração em aparelho real (que ainda não testamos). |
| **Medição** | Log `libpojavexec: JVM started` + `org.lwjgl.glfw.CallbackBridge` inicializado + primeiro frame no `SurfaceView`. |
| **Status** | **Fica para depois (Etapa 4B)** — explicitamente separado para não prometer o que ainda não foi validado em aparelho. |

## 15. Distribuição: auto-atualização do launcher (verificar nova versão e avisar)

| Campo | Valor |
|---|---|
| **O quê** | Consultar a API de releases do GitHub, comparar `versionCode` e mostrar "Nova versão disponível" com link direto do APK. |
| **Por que importa** | O usuário não precisa procurar o link no GitHub a cada versão. |
| **Ganho esperado** | Menos fricção de atualização. |
| **Esforço** | **P** |
| **Risco** | Baixo (sem download automático; só aviso + link). |
| **Medição** | Teste JUnit do comparador de versões (`1.10 > 1.9`). |
| **Status** | **Fica para depois** (depende de release pública estável). |

## 16. Mundos: backup/restauração de `saves/` com um toque (`.zip`)

| Campo | Valor |
|---|---|
| **O quê** | Empacotar `saves/` em `.zip` datado e restaurar. |
| **Por que importa** | Mundo perdido é o dano mais grave para o jogador; e permite migrar entre instâncias. |
| **Ganho esperado** | Recuperação em 1 toque. |
| **Esforço** | **M** |
| **Risco** | Baixo (só leitura/escrita dentro do diretório da instância). |
| **Medição** | JUnit: zip → apagar → restaurar → arquivos idênticos. |
| **Status** | **Fica para depois** (prioridade menor que abrir o jogo). |

## 17. Performance: JIT/AOT e `dex2oat` do APK, baseline profile do Compose

| Campo | Valor |
|---|---|
| **O quê** | Baseline Profiles do Compose para acelerar a primeira composição do launcher. |
| **Por que importa** | Reduz o tempo de abertura da UI em ~20–30 % em aparelhos de entrada. |
| **Ganho esperado** | Abertura mais rápida do launcher. |
| **Esforço** | **M** |
| **Risco** | Baixo, mas exige `androidx.benchmark` + gravação de perfil em aparelho — **não medido** aqui. |
| **Medição** | Macrobenchmark em aparelho real. |
| **Status** | **Fica para depois** (precisa de aparelho para gerar o perfil; fazer sem medir seria fé). |

## 18. Performance: shaders pré-compilados / cache de pipeline (MobileGlues `maxGlslCacheSize`)

| Campo | Valor |
|---|---|
| **O quê** | Ajustar o cache de shaders do MobileGlues (`config.json`) para o tamanho do armazenamento e do perfil. |
| **Por que importa** | Compilar shader é o "engasgo" clássico de primeiro frame em Adreno/Mali. |
| **Ganho esperado** | Menos stutter no início de cada mundo. |
| **Esforço** | **P** |
| **Risco** | Baixo (config pré-existente do próprio MobileGlues). |
| **Medição** | Tempo até primeiro frame estável; **não medido** sem o motor. |
| **Status** | **Entra agora** (configurador escrito e testável); efeito real: **não medido**. |

## 19. Performance: limite térmico adaptativo (baixar resolução quando a temperatura sobe)

| Campo | Valor |
|---|---|
| **O quê** | Se a temperatura passar de um limiar por N segundos, reduzir escala de resolução/perfil automaticamente. |
| **Por que importa** | O Snapdragon 685 faz *thermal throttling* agressivo; cair de 60 para 35 FPS é pior que cair de 75 % para 65 % de resolução. |
| **Ganho esperado** | FPS mais estável em sessões longas. |
| **Esforço** | **M** |
| **Risco** | Médio (sensores de temperatura variam por ROM; precisa de histerese para não oscilar). |
| **Medição** | Precisa de sessão real de 20+ min em aparelho → **não medido**. |
| **Status** | **Fica para depois** (Etapa 4B, junto com o motor que gera calor). |

## 20. Tamanho do APK: mover ícones/texturas do launcher para WebP e remover `material-icons-extended`

| Campo | Valor |
|---|---|
| **O quê** | `material-icons-extended` adiciona ~1,5–3 MB depois do R8 (muitos vetores). Trocar por ícones próprios/`material-icons-core`. |
| **Por que importa** | APK menor = download e instalação mais rápidos em 4G. |
| **Ganho esperado** | −1 a −3 MB no APK final. |
| **Esforço** | **M** |
| **Risco** | Baixo, mas exige revisar todos os ícones usados na UI. |
| **Medição** | `unzip -l app-debug.apk` comparando `classes.dex` antes/depois. |
| **Status** | **Fica para depois** (não bloqueia jogar; ganho pequeno comparado ao motor). |

## 21. Downloads: CDN própria / espelho para JRE e JARs

| Campo | Valor |
|---|---|
| **O quê** | Servir os binários de runtime por um espelho sob nosso controle, para não depender de limites do GitHub Releases. |
| **Por que importa** | GitHub Releases tem limite de banda e pode falhar. |
| **Ganho esperado** | Menos falhas de instalação. |
| **Esforço** | **G** |
| **Risco** | Alto: hospedar binários cria obrigação de redistribuição (GPL/LGPL) e custo. |
| **Medição** | — |
| **Status** | **Descartado** (responsabilidade legal e custo desproporcionais; a política é baixar da fonte oficial do autor). |

## 22. Autenticação de terceiros (`authlib-injector` / `nide8auth`)

| Campo | Valor |
|---|---|
| **O quê** | Login em servidores que usam autenticação própria. |
| **Por que importa** | Alguns servidores BR usam. |
| **Ganho esperado** | Alcance de servidores. |
| **Esforço** | **G** |
| **Risco** | Alto: `authlib-injector` é AGPL-3.0 e mexe no `authlib` do jogo; conflita com a política de licenças e com a regra de "offline só com licença Microsoft validada". |
| **Medição** | — |
| **Status** | **Descartado** (incompatível com as regras do projeto). |

## 23. Renderizador Vulkan/Turnip (`kopper-zink`, `libvulkan_freedreno`)

| Campo | Valor |
|---|---|
| **O quê** | Caminho Vulkan via Zink para Adreno com driver Turnip. |
| **Por que importa** | Pode dar mais FPS **em Adreno**. |
| **Ganho esperado** | Potencialmente positivo em Adreno; **nulo ou negativo** no Redmi Note 14 4G, que usa **Mali-G57 MC2 (Mali não roda Turnip)**. |
| **Esforço** | **G** |
| **Risco** | Alto (drivers de terceiros, crashes de driver). |
| **Medição** | Só em aparelho Adreno. |
| **Status** | **Descartado por agora** (não beneficia o aparelho-alvo; MobileGlues em GLES 3.2 é o caminho). |

## 24. Emulador de x86 para rodar o jogo em ARM (`box64`, `houdini`)

| Campo | Valor |
|---|---|
| **O quê** | Rodar a build x86_64 do Java em ARM. |
| **Por que importa** | Nada. |
| **Ganho esperado** | Negativo (tradução de instruções custa caro). |
| **Esforço** | **GG** |
| **Risco** | Alto. |
| **Medição** | — |
| **Status** | **Descartado** (usar JRE ARM64 nativo é estritamente melhor). |

---

## Resumo do que entrou agora (Etapa 4A)

| # | Item | Tipo |
|---|---|---|
| 1 | Trabalho pesado fora da thread principal | Correção de auditoria |
| 2 | Estado do Compose sempre na Main + throttle de progresso | Correção de auditoria |
| 3 | Escritas atômicas (`.tmp` + `rename`) | Correção de auditoria |
| 4 | `allowBackup=false` + `dataExtractionRules` | Segurança |
| 5 | Assinatura fixa via GitHub Secrets | Distribuição |
| 6 | Assets Mojang paralelos + retomada | Motor |
| 7 | Filtro/substituição de bibliotecas Java | Motor |
| 8 | JRE ARM64 `.tar.xz` com SHA-256 | Motor |
| 9 | Retomada `Range` em todos os downloads | Robustez |
| 10 | `SolarGameSurfaceView` GLES 3.2 + escala 65/75/100 % | Jogabilidade |
| 11 | Layout de controles editável + giroscópio/mouse/teclado/gamepad | Jogabilidade |
| 12 | HUD real FPS / 1 % Low / RAM / temperatura | Diagnóstico |
| 13 | Centro de Logs sem PII + erros em português | Diagnóstico |
| 18 | Configurador do MobileGlues | Performance |

**Fica para depois:** 14 (motor JNI completo → Etapa 4B), 15, 16, 17, 19, 20.
**Descartado:** 21, 22, 23, 24.

*Última atualização: Etapa 4A — 2026-12-09.*
