# RELATÓRIO DA ETAPA 2 — SOLAR CLIENT (Android / Minecraft: Java Edition)

**Data:** 09/12/2026
**Projeto:** Solar Client (Launcher + Client otimizado de Minecraft: Java Edition para Android)
**Dispositivo-alvo principal (v1):** Xiaomi Redmi Note 14 4G — **8 GB de RAM** (Snapdragon 685, Adreno 610, tela AMOLED 6,67" 2400x1080 120 Hz), com suporte automático também a variantes de 6 GB e aparelhos parecidos.
**Versão foco #1 do Minecraft:** **1.21.11** (com arquitetura multi-versão universal de **1.8.9 até 26.x**).
**Repositório GitHub:** https://github.com/danielfilipefre-byte/Solar-client-
**Status do Build no GitHub Actions:** **PASSOU (VERDE / SUCCESS)**
**Prova da execução verde:** https://github.com/danielfilipefre-byte/Solar-client-/actions/runs/48378624586
**Artefato gerado:** `solar-client-debug-apk` (~15,2 MB, SHA-256 `fece722750e8a9eaef369245952e657200f9a94235dbc2737676abfde8ed2ed4`)

---

## 1. RESUMO SIMPLES (PARA QUEM NÃO ENTENDE DE PROGRAMAÇÃO)

Nesta **Etapa 2**, saímos do papel e construímos a **fundação real do aplicativo Android do Solar Client do zero**, além do robô de compilação automática no seu GitHub (**GitHub Actions**).

Agora já existe um **APK real e instalável (`solar-client-debug.apk`)** compilado nos servidores do GitHub! Quando aberto no celular, ele traz:
* O **Tema Solar** em preto verdadeiro (que apaga os pixels pretos na tela AMOLED do seu Redmi Note 14 4G para economizar bateria e esquentar menos) com detalhes em dourado e laranja e suporte a **120 Hz** de fluidez.
* Um **Detector Real de Hardware**, que lê direto do Android o modelo do aparelho, processador, placa de vídeo (GPU OpenGL ES), versão do Android, taxa de Hz da tela e quanta memória RAM total e livre o celular tem naquele exato segundo.
* As telas com os **3 Perfis de Desempenho** (*Desempenho Máximo*, *Equilibrado* e *Qualidade*), já calibrando automaticamente a memória segura para o seu **Redmi Note 14 4G de 8 GB** (e também funcionando em 4 GB / 6 GB / 12 GB) e destacando a versão **1.21.11** como alvo número 1, junto com o seletor preparado para todas as outras versões (1.8.9, 1.12.2, 1.16.5, 1.20.1, 1.21.4, 26.3 etc.).
* A tela completa de **Contas e Modo Offline Legítimo** (desenho + regras claras em linguagem simples, exatamente como você pediu: trancado até validar uma conta Microsoft oficial na Etapa 3, sem qualquer brecha para pirataria ou falsificação de identidade).

---

## 2. O QUE FOI FEITO E O QUE FUNCIONA (COM PROVA)

1. **Projeto Android criado do zero em Kotlin 2.0.21 + Jetpack Compose + Material 3 (`compileSdk 35`, `minSdk 26`):**
   * Estrutura limpa, sem código copiado ilegalmente e sem nenhuma chave ou senha exposta no código (o campo `MICROSOFT_CLIENT_ID` lê apenas variável de ambiente/Secret de build).
2. **Permissão `workflows` no GitHub testada e aprovada:**
   * Criamos `.github/workflows/android-build.yml` e fizemos `git push` sem bloqueio — você **não precisou** mexer em nenhum botão extra de permissão de workflow.
3. **Correção honesta de erro real durante a Etapa 2:**
   * Na primeira tentativa de build (Run [`48377614640`](https://github.com/danielfilipefre-byte/Solar-client-/actions/runs/48377614640)), a etapa `lintDebug` falhou porque o verificador estrito do Android Lint acusou duas checagens desnecessárias de nulidade em `Build.SOC_MODEL` (que é não-nulo a partir do Android 12) e alertas de versão de dependência.
   * Corrigimos o código Kotlin (`HardwareDetector.kt` e `MainActivity.kt`), melhoramos o diagnóstico do workflow e rodamos novamente.
   * Na segunda execução (Run [`48378624586`](https://github.com/danielfilipefre-byte/Solar-client-/actions/runs/48378624586)), **todos os testes unitários (`testDebugUnitTest`), o Android Lint (`lintDebug`), a geração do APK (`assembleDebug`) e o upload do artefato `solar-client-debug-apk` passaram 100% no verde** em `3m51s`!
4. **Cálculo Automático de Memória Segura validado por Testes Unitários (`SafeMemoryAndCatalogTest`):**
   * No seu **Redmi Note 14 4G de 8 GB** (~7.680 MB visíveis ao sistema), o calculador reserva ~2.900 MB para o Android/HyperOS e ~800–1.150 MB para gráficos nativos OpenGL ES, recomendando automaticamente:
     * **Desempenho Máximo:** `2.432 MB` de Heap Java (`-Xmx2432M`) + escala 65% + 6 chunks.
     * **Equilibrado (Padrão):** `2.816 MB` de Heap Java (`-Xmx2816M`) + escala 75% + 8 chunks.
     * **Qualidade:** `3.264 MB` de Heap Java (`-Xmx3264M`) + escala 100% + 12 chunks.
5. **Catálogo Multi-Versão com foco #1 na `1.21.11`:**
   * A `1.21.11` já abre selecionada por padrão na tela inicial com `OpenJDK 21 LTS (ARM64)` + `MobileGlues 2.0`.
   * O resolvedor universal (`resolveRuntimeForAnyVersion`) já mapeia automaticamente qualquer versão: `Java 8 + GL4ES/Krypton` (1.16.5 para baixo / 1.8.9 / 1.12.2), `Java 17` (1.17 a 1.20.4), `Java 21` (1.20.5 a 1.21.11) e `Java 25 + OpenGL forçado` (linha 26.x).

---

## 3. O QUE AINDA NÃO FOI TESTADO EM APARELHO FÍSICO OU FICA PARA AS PRÓXIMAS ETAPAS

Seguindo nossa regra inegociável de honestidade:
* **Execução física no seu Redmi Note 14 4G (8 GB):** **NÃO TESTADO EM APARELHO FÍSICO AINDA.** O APK compilou e passou nos testes automatizados e no Lint nos servidores do GitHub, mas como eu não tenho o seu celular plugado aqui, você será o primeiro a instalar este APK de base e ver o Raio-X real do seu hardware na aba *Hardware*.
* **Login real da Microsoft e ativação real do Modo Offline Legítimo:** **Fica para a Etapa 3** (conforme você definiu no escopo, nesta Etapa 2 fizemos apenas o desenho das telas, a trava visual e os textos explicativos claros).
* **Download real dos arquivos do Minecraft (Mojang), Fabric Loader e Mods de FPS (Modrinth):** **Fica para a Etapa 3.** Ao tocar em *"Preparar Jogo"* hoje, o app exibe um aviso honesto explicando que os downloads entram na Etapa 3 e o motor nativo entra na Etapa 4.
* **Execução do jogo 3D (OpenJDK + LWJGL3 + MobileGlues + Controles Touch):** **Fica para a Etapa 4.**
* **Solar Client Mod (HUD estilo Lunar + Multiplayer 1-clique + Benchmark real de FPS/Temperatura):** **Fica para a Etapa 5.**

---

## 4. DECISÕES TOMADAS E POR QUÊ

1. **Prioridade máxima na `1.21.11` sem abrir mão das demais versões:** A `1.21.11` usa **Java 21** e o pipeline OpenGL clássico (antes da transição experimental para Vulkan da Mojang no 26.2+), o que é **excelente notícia para o Redmi Note 14 4G**: ela combina perfeitamente com `MobileGlues 2.0 + Sodium + Lithium + FerriteCore` na Adreno 610! Ao mesmo tempo, construímos o seletor multi-runtime (Java 8 / 17 / 21 / 25) para que você possa abrir desde a `1.8.9` até a `26.3`.
2. **Modo Offline Legítimo com trava ética:** Na aba *Contas*, o botão de sessão offline nasce desabilitado com o selo *"AGUARDANDO CONTA OFICIAL"* e lista em português simples tanto os usos permitidos quanto as 3 limitações claras (não entra em `online-mode=true`, não carrega skin/capa oficial sem internet e não falsifica nome/UUID).
3. **Solicitação ativa de 120 Hz (`preferredDisplayModeId`):** Por padrão, vários aparelhos Xiaomi/HyperOS rodam apps novos em 60 Hz se a janela não pedir explicitamente o modo de maior taxa da mesma resolução física. Adicionamos essa chamada nativa na `MainActivity` com botão liga/desliga na aba *Perfis & FPS*.
4. **Política de Branch:** Todo o trabalho foi feito em commits pequenos e limpos na branch dedicada `arena/ee5a191c-solar-client`, mantendo a `main` original intacta até você revisar.

---

## 5. RISCOS E PROBLEMAS ENCONTRADOS NESTA ETAPA

* **Restrição de download de logs ZIP brutos no sandbox local:** O proxy de rede deste ambiente corta conexões externas ao domínio secundário `results-receiver.actions.githubusercontent.com` quando tentamos baixar o `.zip` bruto de logs, embora permita consultar normalmente `api.github.com` (status, jobs, steps, artefatos e anotações). *Solução aplicada:* Configuramos o próprio workflow `.github/workflows/android-build.yml` para publicar automaticamente qualquer erro do Gradle ou do Lint direto nas **Annotations da API do GitHub**, permitindo ler e corrigir erros de compilação com 100% de precisão.
* **Comportamento do HyperOS em 120 Hz:** No HyperOS da Xiaomi, se o "Economizador de Bateria" do celular estiver ligado, o sistema operacional ignora o pedido de 120 Hz do aplicativo e fixa em 60 Hz (isso é normal do Android para poupar carga).

---

## 6. ESTADO ATUAL DO REPOSITÓRIO E COMO BAIXAR O APK

* **Repositório:** `https://github.com/danielfilipefre-byte/Solar-client-`
* **Branches:**
  * `main` -> intacta no commit inicial `2b0acb3` (*"Initial commit"*).
  * `arena/ee5a191c-solar-client` -> branch ativa com todos os commits da Etapa 2 enviados ao GitHub.
* **Últimos commits na branch `arena/ee5a191c-solar-client`:**
  * `0feb142` — `build: bootstrap Android Kotlin + Compose Material 3 project structure`
  * `ae51102` — `feat(core): add hardware detector, safe RAM budget calculator, version catalog and offline policy`
  * `e3fc995` — `feat(ui): implement 120Hz AMOLED Solar theme, profile screens, offline mode UI and hardware view`
  * `154c38e` — `ci: add GitHub Actions workflow to test, lint and build solar-client-debug-apk`
  * `ba7fb5b` — `ci: surface Gradle/Lint diagnostics in annotations and clean up display mode API` *(build verde)*
* **Resultado do último build (Prova):**
  * **Status:** **PASSOU (SUCCESS / VERDE)**
  * **ID da execução:** `48378624586` (Job `148570179520`)
  * **Link direto:** https://github.com/danielfilipefre-byte/Solar-client-/actions/runs/48378624586
* **Como baixar e instalar o APK no seu Redmi Note 14 4G agora:**
  1. Acesse (logado na sua conta do GitHub): https://github.com/danielfilipefre-byte/Solar-client-/actions/runs/48378624586
  2. Role até o final da página, na seção **Artifacts**.
  3. Toque em **`solar-client-debug-apk`** (vai baixar um arquivo `.zip` de ~15,2 MB).
  4. Extraia o `.zip` no celular (usando o gerenciador Arquivos do próprio Xiaomi) e toque em **`solar-client-debug.apk`** para instalar.

---

## 7. PRÓXIMO PASSO SUGERIDO (ETAPA 3) E PERGUNTAS PARA VOCÊ

**Próximo passo sugerido — Etapa 3 (Contas Reais + Gerenciador de Instâncias + Downloader Oficial Multi-Versão):**
1. Implementar o **Login Oficial da Microsoft (Device Code OAuth2 -> Xbox Live -> XSTS -> Minecraft Services)**, verificando se a conta possui o Minecraft Java e destravando de forma persistente e segura o **Modo Offline Legítimo** no aparelho.
2. Implementar o **Gerenciador de Instâncias Isoladas** + **Downloader Oficial com verificação SHA-1 / SHA-512**:
   * Catálogo completo de **todas as versões oficiais da Mojang** (`version_manifest_v2.json`), com destaque rápido na **1.21.11**.
   * Instalador automático do **Fabric Loader** para qualquer versão compatível (incluindo `1.21.11`).
   * Instalador automático do **Solar Boost Pack via API oficial do Modrinth** (*Sodium*, *Lithium*, *FerriteCore*, *ImmediatelyFast*, *EntityCulling*) para a versão escolhida.
   * Gerador real do arquivo `options.txt` e das pastas da instância aplicando o perfil escolhido (*Desempenho Máximo*, *Equilibrado* ou *Qualidade*).

**Perguntas para você antes de iniciarmos a Etapa 3:**
1. Se você instalar o APK desta Etapa 2 no seu **Redmi Note 14 4G (8 GB)**, o visual Solar (preto/dourado), a fluidez 120 Hz e os dados mostrados na aba **Hardware** ficaram certinhos para o seu gosto, ou quer ajustar alguma cor/tamanho de letra/layout?
2. Para o **Login Oficial da Microsoft** na Etapa 3, você prefere:
   * **(Opção A — Recomendada):** Eu já deixar suporte duplo — lendo o Secret `MICROSOFT_CLIENT_ID` do GitHub Actions **e também** permitindo colar/configurar o *Client ID* da Azure direto numa tela de configuração do app (assim você consegue testar sem travar mesmo antes de configurar o Secret)?
   * **(Opção B):** Usar exclusivamente o Secret do GitHub Actions (eu te passo o passo a passo de 2 minutos para criar o ID gratuito no portal da Microsoft e colar nos Secrets do repositório)?
3. Quer que eu abra um Pull Request desta branch para a `main` agora ou prefere manter tudo evoluindo nesta branch até o jogo estar abrindo?
