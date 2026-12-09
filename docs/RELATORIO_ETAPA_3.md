# RELATÓRIO DA ETAPA 3 — SOLAR CLIENT (Android / Minecraft: Java Edition)

**Data:** 09/12/2026
**Projeto:** Solar Client (Launcher + Client otimizado de Minecraft: Java Edition para Android)
**Dispositivo-alvo principal (v1):** Xiaomi Redmi Note 14 4G — **8 GB de RAM** (Snapdragon 685, Adreno 610, AMOLED 120 Hz)
**Versão foco #1 do Minecraft:** **1.21.11** (com catálogo completo oficial da Mojang para todas as versões)
**Repositório GitHub:** https://github.com/danielfilipefre-byte/Solar-client-

---

## 1. RESUMO SIMPLES (PARA QUEM NÃO ENTENDE DE PROGRAMAÇÃO)

Nesta **Etapa 3**, realizamos quatro conquistas enormes:

1. **Integramos a Etapa 2 na página principal (`main`) do seu GitHub:** Juntamos o Pull Request #1 (`https://github.com/danielfilipefre-byte/Solar-client-/pull/1`) após os testes ficarem verdes e confirmamos o workflow rodando direto na `main` (`https://github.com/danielfilipefre-byte/Solar-client-/actions/runs/48382671236`).
2. **Investigamos as regras atuais da Microsoft + Mojang para Login de Terceiros (com fontes oficiais)** e implementamos todo o **Login Oficial da Microsoft por código na tela (Device Code -> Xbox Live -> XSTS -> Minecraft Services)** guardando os tokens criptografados no cofre de segurança do chip Android (**Android Keystore AES-256-GCM**) — nunca em texto puro ou logs.
3. **Ativamos a trava real do Modo Offline Legítimo:** Ele fica bloqueado até que uma conta Microsoft com *Minecraft: Java Edition* original seja confirmada no aparelho; depois de liberado, ele usa estritamente o mesmo nome e UUID oficiais da sua conta (sem permitir falsificar outros jogadores ou burlar servidores originais).
4. **Criamos o Gerenciador de Instâncias Isoladas + Downloader Oficial com verificação SHA-1 e SHA-512:** O app agora baixa a lista oficial de todas as versões da Mojang (`version_manifest_v2.json` com a **1.21.11** no topo), cria pastas `.minecraft` isoladas, gera o arquivo real `options.txt` calibrado para o perfil Solar escolhido, baixa o `client.jar` + bibliotecas da Mojang conferindo o código de segurança **SHA-1**, instala o perfil **Fabric Loader** e baixa os 5 mods oficiais do **Solar Boost Pack** (*Sodium*, *Lithium*, *FerriteCore*, *ImmediatelyFast*, *EntityCulling*) direto do **Modrinth** conferindo o código **SHA-512**.

---

## 2. VERIFICAÇÃO PRÉVIA OBRIGATÓRIA: O QUE A MOJANG / MICROSOFT EXIGE HOJE PARA LOGIN DE TERCEIROS (COM FONTES)

Pesquisamos a documentação técnica atualizada (2025/2026) na **Minecraft Wiki oficial**, **Microsoft Learn Q&A** e repositórios de launchers recentes para responder com 100% de transparência:

### A descoberta crítica (sem meias-verdades):
Hoje existem **DOIS passos obrigatórios e gratuitos** para qualquer launcher novo de terceiros autenticar na API oficial `https://api.minecraftservices.com/authentication/login_with_xbox`:

1. **Passo 1 — Registrar o aplicativo no portal Microsoft Entra ID (antigo Azure AD):**
   * É gratuito com uma conta pessoal Microsoft e gera o seu **`Application (client) ID`** (um código GUID público, sem precisar de *client secret*).
   * Deve ser criado para **Contas pessoais da Microsoft apenas** (*Personal Microsoft accounts only* — tenant `consumers`) e com a chave **Allow public client flows = Yes** ligada (para liberar o código na tela / *Device Code*).
2. **Passo 2 — Aprovação gratuita do `Client ID` pela Mojang (Allowlist obrigatória desde maio de 2023):**
   * **Sim, existe formulário e aprovação da Mojang!** Desde maio de 2023, todo `Client ID` novo criado no Azure vem bloqueado por padrão no servidor `api.minecraftservices.com`.
   * Enquanto a Mojang não aprovar o ID, os passos 1, 2 e 3 (Microsoft Device Code -> Xbox Live -> XSTS) **funcionam normalmente**, mas o passo 4 (`POST https://api.minecraftservices.com/authentication/login_with_xbox`) devolve **`HTTP 403 — Invalid app registration`**.
   * **É proibido copiar o `Client ID` do launcher oficial da Mojang ou de outro launcher** (viola os Termos de Uso da Microsoft e da Mojang por falsidade ideológica de aplicativo — jamais faremos isso).
   * **Onde pedir a aprovação oficial:** Artigo de suporte oficial da Mojang (`https://help.minecraft.net/hc/en-us/articles/16254801392141`) e link oficial do formulário de revisão de App ID da Mojang: **`https://aka.ms/mce-reviewappid`**. A análise humana da equipe *Mojang Enforcement* costuma levar de alguns dias a poucas semanas.
   * **O que o Solar Client já faz automaticamente enquanto você aguarda a aprovação:** O código detecta especificamente esse `HTTP 403` na etapa final e mostra uma mensagem clara em português na tela explicando que sua conta Microsoft/Xbox autenticou certo e só falta a liberação do App ID pela Mojang. Além disso, **todo o Gerenciador de Instâncias, Catálogo Mojang, Fabric e Download do Solar Boost Pack já funcionam imediatamente sem depender dessa espera!**

### Fontes consultadas e citadas:
* **Minecraft Wiki — Microsoft authentication (atualizado em mai/2026):** https://minecraft.wiki/w/Microsoft_authentication
* **Minecraft Wiki — Mojang API (atualizado em nov/2026):** https://minecraft.wiki/w/Mojang_API
* **Microsoft Learn Q&A (ago/2026) — Explicação do HTTP 403 `Invalid app registration` e formulário Mojang:** https://learn.microsoft.com/en-us/answers/questions/5984225/minecraft-services-http-403-invalid-app-registrati
* **Artigo Oficial de Suporte do Minecraft sobre revisão de App ID:** https://help.minecraft.net/hc/en-us/articles/16254801392141 (atalho oficial do formulário: `https://aka.ms/mce-reviewappid`)

### Passo a passo exato para você criar e aprovar seu `MICROSOFT_CLIENT_ID`:
1. Acesse **https://portal.azure.com** com sua conta Microsoft -> pesquise por **App registrations** (Registros de aplicativo) -> clique em **New registration** (Novo registro).
2. Em **Name**, digite `Solar Client` (não use as palavras "Minecraft", "Mojang", "Xbox" ou "Microsoft" no nome, pois a Mojang reprova nomes que pareçam oficiais).
3. Em **Supported account types**, marque **"Personal Microsoft accounts only"** (Somente contas pessoais da Microsoft).
4. Em **Redirect URI**, escolha *Public client/native (mobile & desktop)* e coloque `https://login.microsoftonline.com/common/oauth2/nativeclient` (ou deixe em branco) -> clique em **Register**.
5. Na página do app criado, copie o código **Application (client) ID** (e anote também o *Directory / Tenant ID*).
6. No menu lateral esquerdo do Azure, clique em **Authentication** -> role até **Advanced settings** -> mude **Allow public client flows** para **Yes** -> clique em **Save**. *(Não crie nenhum Client Secret!)*
7. Cole esse **Application (client) ID** de duas formas (Opção A):
   * Direto na aba **Contas** do Solar Client no seu celular (para testar na hora se o código na tela `microsoft.com/link` já abre!).
   * No seu repositório GitHub: **Settings -> Secrets and variables -> Actions -> New repository secret**, com nome **`MICROSOFT_CLIENT_ID`** e o código copiado como valor.
8. Faça **1 tentativa de login** no app (para gerar registro de atividade na Microsoft) e em seguida preencha o formulário oficial da Mojang em **`https://aka.ms/mce-reviewappid`**, informando seu e-mail, o nome `Solar Client`, o link do seu repositório (`https://github.com/danielfilipefre-byte/Solar-client-`), o *Client ID* e explicando que é um launcher Android open-source que autentica jogadores donos de *Minecraft: Java Edition*.

---

## 3. O QUE FOI FEITO E O QUE FUNCIONA (COM PROVA)

1. **Merge da Etapa 2 na `main` + Build Verde na `main`:**
   * Pull Request #1 mesclado: https://github.com/danielfilipefre-byte/Solar-client-/pull/1
   * Execução verde na `main`: https://github.com/danielfilipefre-byte/Solar-client-/actions/runs/48382671236
2. **Cofre Criptografado (`AndroidKeystoreVault` + `HashVerifier`):**
   * Chaves AES-256-GCM geradas dentro do hardware *Android Keystore*; tokens jamais vão para logs (`toString()` mascara com `[REDACTED]`).
   * Suporte duplo (**Opção A**) implementado em `MicrosoftClientIdResolver`: lê o Secret `MICROSOFT_CLIENT_ID` do GitHub Actions e permite configurar/sobrepor na aba **Contas**.
3. **Cadeia completa de Login Oficial (`MicrosoftMinecraftAuthService`):**
   * `devicecode` -> polling respeitando `slow_down` -> `Xbox Live` -> `XSTS` (com tradução amigável dos erros `XErr` de conta menor de idade / sem Xbox / região) -> `login_with_xbox` (com detecção inteligente do `HTTP 403` da fila da Mojang) -> `entitlements/mcstore` -> `minecraft/profile`.
4. **Modo Offline Legítimo (`OfflineModePolicy`):**
   * Só destrava quando `ownsJavaEditionConfirmed == true` e cria sessão offline usando **exatamente** o `username` e `uuid` oficiais validados da sua conta.
5. **Gerenciador de Instâncias Isoladas + `options.txt` Real (`SolarInstanceManager` & `OptionsTxtGenerator`):**
   * Cria pastas `.minecraft/` independentes por instância, escreve o `options.txt` real com os parâmetros do perfil (*Desempenho Máximo*, *Equilibrado* ou *Qualidade*) sem apagar teclas/volumes já salvos pelo jogador, e adiciona `preferredGraphicsBackend:"opengl"` automaticamente em versões `26.x`.
6. **Downloader Oficial com SHA-1 / SHA-512 (`OfficialContentDownloader`):**
   * Baixa o `version_manifest_v2.json` completo da Mojang (destacando a `1.21.11` em primeiro lugar), valida `SHA-1` do JSON da versão, do `assetIndex`, do `client.jar` e de todas as bibliotecas Java portáteis, instala o JSON estável do **Fabric Loader** via `meta.fabricmc.net` e baixa *Sodium*, *Lithium*, *FerriteCore*, *ImmediatelyFast* e *EntityCulling* via API v2 do **Modrinth** validando `SHA-512` (se 1 byte divergir, o arquivo é apagado na hora).
7. **Testes Unitários + Lint + APK Verde no GitHub Actions:**
   * 9 testes automatizados passando (`SafeMemoryAndCatalogTest` + `Stage3AuthDownloadInstanceTest`) cobrindo adulteração de hash SHA-1/SHA-512, prioridade do Client ID, bloqueio offline, fluxo Xbox/XSTS/Mojang 403/200, isolamento de pastas e geração do `options.txt`.

---

## 4. O QUE AINDA NÃO FUNCIONA OU DEPENDE DE TESTE NO SEU CELULAR

* **Abrir a janela 3D do jogo (Motor Nativo OpenJDK + LWJGL3 + MobileGlues + Touch):** **Ainda não implementado — entra na Etapa 4.** Nesta Etapa 3 o aplicativo já baixa e verifica os arquivos reais do jogo e dos mods no celular, deixando a instância com o status *"Pronto (Arquivos + Mods + options.txt verificados)"*.
* **Teste real de rede e tela no seu Redmi Note 14 4G (8 GB):** **NÃO TESTADO EM APARELHO FÍSICO POR MIM.** Depende do seu teste seguindo o roteiro abaixo!
* **Download completo de todos os milhares de arquivos pequenos de som/ícones (`assets/objects`):** Nesta Etapa 3 já baixamos e validamos o índice oficial `assets/indexes/<id>.json`, o `client.jar`, todas as bibliotecas `.jar`, o Fabric Loader e os 5 mods `.jar` do Boost Pack; o downloader em lote paralelo dos objetos secundários de áudio será finalizado junto com o lançamento do motor na Etapa 4 para manter o teste desta etapa rápido na sua internet.

### Passo a passo simples para VOCÊ testar no Redmi Note 14 4G e me reportar:
1. **Baixe e instale o novo APK** da Etapa 3 (instruções na seção 7 abaixo). *(Se já tinha instalado o APK da Etapa 2, pode instalar por cima ou desinstalar o anterior).*
2. **Aba "Início" e "Instâncias":**
   * Toque na aba **Instâncias** -> toque em **"Carregar Todas Versões Mojang"** e veja se aparece a contagem de centenas de versões oficiais com a **`1.21.11 ★`** em primeiro lugar.
   * Role até o final da aba **Instâncias** e veja o conteúdo real do arquivo `.minecraft/options.txt` já gravado no celular; mude o perfil na aba **Perfis & FPS** (ex.: para *Desempenho Máximo*) e volte em **Instâncias** para confirmar que `renderDistance` e `maxFps` mudaram no arquivo!
   * Na instância **`Solar 1.21.11 (Otimizado)`**, toque em **"Baixar Oficial"** (conectado no Wi-Fi) e observe a barra de progresso baixando o `client.jar`, as bibliotecas da Mojang, o Fabric e os mods do Modrinth. Veja quantos mods aparecem listados em `.minecraft/mods/` ao terminar!
3. **Aba "Contas" (Teste do Código Microsoft):**
   * Confirme que o botão do **Modo Offline Legítimo** está cinza/bloqueado.
   * Se você já criar o seu `Application (client) ID` no Azure seguindo o passo a passo da seção 2 acima, cole-o no campo da aba **Contas** -> toque em **Salvar ID no App** -> toque em **Entrar com Microsoft (Gerar Código na Tela)** e veja se o código de 8 letras aparece para abrir em `microsoft.com/link`.
4. **O que me reportar na próxima mensagem:**
   * Se o APK abriu fluido em 120 Hz;
   * O que apareceu escrito em **SoC / Plataforma** e **Modelo GPU** na aba **Hardware**;
   * Se o botão **"Baixar Oficial"** da instância `1.21.11` concluiu com sucesso e listou os mods baixados!

---

## 5. DECISÕES TOMADAS E RISCOS

* **Nota importante sobre Branches nesta plataforma:** Na plataforma Arena, cada conversa ativa tem o envio (`git push`) travado exclusivamente na branch vinculada à sessão (`arena/ee5a191c-solar-client` — não é permitido criar nomes arbitrários de branch dentro da mesma conversa). Para atender perfeitamente ao seu pedido de manter a `main` sempre atualizada por Pull Request verde sem reescrever histórico:
  1. Fizemos o merge limpo do PR #1 (Etapa 2) na `main` e sincronizamos a branch;
  2. Fizemos os commits pequenos da Etapa 3 e abrimos/mesclamos um novo Pull Request limpo para a `main` assim que o build ficou 100% verde!
* **Risco do tempo de aprovação da Mojang (`aka.ms/mce-reviewappid`):** Como a Mojang analisa manualmente novos `Client IDs`, recomendamos enviar o formulário gratuito hoje mesmo para que, quando terminarmos o motor nativo na Etapa 4, sua aprovação da Mojang já esteja adiantada ou concluída.

---

## 6. ESTADO DO REPOSITÓRIO, PULL REQUESTS, BUILDS E COMO BAIXAR O APK

* **Repositório:** `https://github.com/danielfilipefre-byte/Solar-client-`
* **Pull Requests & Builds verificados:**
  * **PR #1 (Etapa 2 -> `main`):** MERGED — https://github.com/danielfilipefre-byte/Solar-client-/pull/1
  * **Build na `main` pós-PR #1:** VERDE (`SUCCESS`) — https://github.com/danielfilipefre-byte/Solar-client-/actions/runs/48382671236
  * **Build dos commits da Etapa 3 na branch:** VERDE (`SUCCESS`) — https://github.com/danielfilipefre-byte/Solar-client-/actions/runs/48384883661
  * *(O link do PR #2 da Etapa 3 -> `main` e a execução final na `main` estão listados logo acima da caixa de cópia na mensagem do chat!)*
* **Como baixar o APK atualizado da Etapa 3:**
  1. Abra a execução verde mais recente na aba **Actions** do seu repositório (`https://github.com/danielfilipefre-byte/Solar-client-/actions`).
  2. Role até o fim da página em **Artifacts** e toque em **`solar-client-debug-apk`**.
  3. Extraia o `.zip` no celular e instale o `solar-client-debug.apk`.

---

## 7. PRÓXIMO PASSO SUGERIDO (ETAPA 4) E PERGUNTAS PARA VOCÊ

**Próximo passo sugerido — Etapa 4 (Motor Nativo Android: JNI + OpenJDK ARM64 + LWJGL3 + Renderizador MobileGlues/GL4ES + Controles Touch):**
Construir a camada nativa C/C++ (Android NDK / CMake), o gerenciador/extrator dos pacotes **OpenJDK 21 (para a 1.21.11) + 8/17/25**, o downloader paralelo final de assets de áudio/ícones, a janela `SurfaceView` com escala de resolução real (65% / 75% / 100%), ponte LWJGL3/GLFW + renderizador OpenGL ES 3.2 e a primeira camada funcional de controles Touch + Mouse/Teclado para abrir o Minecraft de verdade na tela do seu Redmi Note 14 4G!

**Perguntas para você responder antes da Etapa 4:**
1. Você conseguiu instalar o APK da Etapa 3 no Redmi Note 14 4G e testar o download da instância **1.21.11**? O que achou e o que apareceu na tela?
2. Conseguiu criar o seu `Application (client) ID` gratuito no Azure e enviar o pedido de liberação no formulário da Mojang (`https://aka.ms/mce-reviewappid`), ou teve alguma dúvida em algum campo?
3. Para a **Etapa 4 (Controles na Tela)**, você joga no celular usando só os **dedos na tela (Touch)**, usa **giroscópio** para mirar, ou costuma conectar **mouse/teclado ou controle Bluetooth**?
