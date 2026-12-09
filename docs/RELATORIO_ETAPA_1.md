# RELATÓRIO DA ETAPA 1 — SOLAR CLIENT (Android / Minecraft: Java Edition)

**Data:** 09/12/2026
**Projeto:** Solar Client (Launcher + Client otimizado de Minecraft: Java Edition para Android)
**Dispositivo-alvo principal (v1):** Xiaomi Redmi Note 14 4G (Qualcomm Snapdragon 685, GPU Adreno 610, 6 GB ou 8 GB de RAM, tela AMOLED 6,67" 2400x1080 120 Hz)
**Repositório GitHub:** https://github.com/danielfilipefre-byte/Solar-client-
**Status atual:** Etapa 1 concluída (Pesquisa, Auditoria Legal, Arquitetura e Plano de Etapas). Nenhum código do repositório original foi apagado ou sobrescrito.

---

## 1. RESUMO SIMPLES (PARA QUEM NÃO ENTENDE DE PROGRAMAÇÃO)

Estamos criando do zero o **Solar Client**, um aplicativo para celular Android que faz duas coisas ao mesmo tempo:
1. **Launcher:** baixa os arquivos oficiais do Minecraft de computador (Java Edition), organiza versões, contas e mods, e faz o jogo rodar no Android.
2. **Client (estilo Lunar Client):** melhora muito o desempenho (FPS mais alto, menos gasto de memória RAM, menos calor e menos gasto de bateria), traz um visual bonito em preto e dourado/laranja ("tema Solar") e já vem com ferramentas prontas na tela (medidor de FPS, cliques por segundo, coordenadas, zoom, corrida automática, controles na tela e modo multiplayer para jogar com amigos).

Nesta **Etapa 1**, conforme combinado, não saímos programando no escuro: primeiro testamos nossas permissões no seu GitHub, estudamos todos os principais concorrentes de PC e celular, analisamos o hardware exato do **Redmi Note 14 4G**, verificamos as leis/regras da Mojang para não correr risco de bloqueio e montamos a planta completa do projeto.

---

## 2. O QUE FOI FEITO E O QUE JÁ FUNCIONA (COM PROVA)

* **Verificação de permissões no GitHub (Funcionando):**
  * Leitura do repositório e histórico Git: **OK** (commit base `2b0acb3` na branch `main`).
  * Permissão de administrador identificada via API (`viewerPermission: ADMIN`).
  * Permissão de envio de código (`git push --dry-run origin arena/ee5a191c-solar-client`): **OK** (`exit_code = 0`).
  * Leitura de execuções e artefatos do GitHub Actions (`gh run list`, `gh workflow list`, `actions/artifacts`): **OK** (HTTP 200).
* **Pesquisa completa de mercado e engenharia (Concluída):**
  * Analisados: Lunar Client, Badlion Client, Feather Client (atual Dawn Client), Prism Launcher, PojavLauncher / Amethyst / MojoLauncher, Zalith Launcher 1 e 2, carregadores Fabric e Quilt, tradutores gráficos mobile (MobileGlues 2.0, GL4ES/Krypton, LTW, Freedreno, Zink) e mods de otimização (Sodium, Lithium, FerriteCore, ImmediatelyFast, EntityCulling, Iris, e4mc, World Host).
* **Auditoria Jurídica / EULA da Mojang e Licenças (Concluída):**
  * Mapeado o caminho 100% legal: sem pirataria, sem redistribuir arquivos da Mojang no APK/GitHub e respeitando as licenças abertas (GPL-3.0, LGPL, MIT, PolyForm Shield).
* **Arquitetura e Metas de Desempenho definidas:**
  * Desenhados os 3 perfis pedidos (**Desempenho Máximo**, **Equilibrado** e **Qualidade**) calibrados para o Snapdragon 685 / Adreno 610 e para 6 GB / 8 GB de RAM.
* **Compilação / APK nesta etapa:**
  * **Não testado / ainda não iniciado** (cumprindo a regra de entregar primeiro a pesquisa, a arquitetura e o plano antes de começar a codar).

---

## 3. O QUE NÃO FUNCIONA OU FICOU PENDENTE

1. **Código do aplicativo Android e APK:** Ainda não foram criados (começam na **Etapa 2**).
2. **Teste prático de criação de arquivo de Workflow (`.github/workflows/`):** A conexão atual usa um token de integração GitHub App. No primeiro commit da Etapa 2 vamos enviar o workflow de compilação; caso o GitHub bloqueie especificamente a pasta `.github/workflows/` por permissão de App (`workflows: write`), avisarei imediatamente qual botão ativar nas configurações do GitHub.
3. **Leitura direta da lista de Secrets pelo agente:** Bloqueada por segurança pelo GitHub (`HTTP 403`), o que é **normal e seguro** (impede que qualquer IA veja suas chaves secretas, mas o GitHub Actions consegue usá-las normalmente na hora de compilar).
4. **Chave de Login Oficial da Microsoft (`MICROSOFT_CLIENT_ID`):** Quando chegarmos na Etapa 3 (Login e Multiplayer), você precisará criar um ID gratuito no portal da Microsoft (Azure) e salvar nos *Secrets* do GitHub (também deixaremos um campo nas configurações do app para facilitar testes).

---

## 4. PESQUISA RESUMIDA E TABELA DE DECISÃO (V1 vs. DEPOIS vs. DESCARTADO)

### Descobertas técnicas mais importantes para o Redmi Note 14 4G:
1. **Placa de vídeo Adreno 610 (OpenGL ES 3.2 vs Vulkan 1.1):** Em 2026, o Minecraft (versões 26.2 a 26.4) começou a adotar gráficos em *Vulkan*, exigindo **Vulkan 1.2+**. Porém, a Adreno 610 do Snapdragon 685 só tem **Vulkan 1.1** de fábrica, e tradutores Vulkan (como Zink) deixam o jogo lento nessa GPU. Portanto, o caminho mais rápido no seu celular é forçar **OpenGL** traduzido direto para **OpenGL ES 3.2** usando **MobileGlues 2.0** (ou GL4ES/Krypton em versões antigas) + **escala de resolução inteligente (65% a 75%)**, o que praticamente dobra o FPS mantendo ótima nitidez na tela de 6,67".
2. **Limite real de memória RAM (6 GB / 8 GB):** O sistema Android/HyperOS + memória gráfica fora do Java já gastam de 3 GB a 3,8 GB. Se alocarmos 4 GB para o jogo num celular de 6 GB, o Android fecha o Minecraft sozinho. O Solar Client vai limitar automaticamente a memória Java para a faixa segura (**~1,85 GB a 2,3 GB em aparelhos de 6 GB**, e **~2,4 GB a 3,3 GB em aparelhos de 8 GB**) junto com o mod **FerriteCore** (que reduz o gasto de RAM quase pela metade).
3. **Fabric venceu o Quilt:** O mod **Sodium** (maior ganho de FPS do Minecraft) encerrou suporte dedicado ao Quilt. Usaremos **Fabric** como base oficial do Solar Client.
4. **Arquitetura inspirada no melhor de Lunar + Dawn + Prism + Zalith 2:** Interface linda, rápida e pronta para jogar como o Lunar, isolamento limpo de pastas como o Prism, motor Android nativo comprovado estilo Pojav/Zalith 2, e mods oficiais baixados direto do Modrinth na hora.

### Tabela de Decisão do Produto:

| Funcionalidade | Entra na v1? | Justificativa |
|---|---|---|
| Interface "Solar UI" (Preto AMOLED + Laranja/Dourado, fluida em 120 Hz) | **SIM (v1)** | Beleza, identidade visual própria e economia real de bateria na tela AMOLED. |
| 3 Perfis de 1 toque: Desempenho Máximo, Equilibrado e Qualidade | **SIM (v1)** | Ajusta resolução, distância de visão, memória RAM e flags Java sem complicação. |
| Motor Java Android (`arm64-v8a`, OpenJDK 17/21/25 sob demanda + LWJGL3) | **SIM (v1)** | Essencial para abrir o Minecraft Java moderno (1.20.x, 1.21.x e 26.x) no celular. |
| Renderizadores MobileGlues 2.0 + GL4ES/Krypton (foco OpenGL ES 3.2) | **SIM (v1)** | Melhor desempenho e compatibilidade com Sodium na GPU Adreno 610. |
| Login Oficial Microsoft (código na tela / Device Code) + Conta Local pós-validação | **SIM (v1)** | Seguro (não digita senha dentro do app), legal e necessário para servidores originais. |
| Instâncias Isoladas + Instalação automática Vanilla e Fabric | **SIM (v1)** | Impede que mods de uma versão quebrem outra versão do jogo. |
| "Solar Boost Pack" automático via Modrinth (Sodium, Lithium, FerriteCore, ImmediatelyFast, EntityCulling) | **SIM (v1)** | Máximo FPS e menor uso de RAM baixando direto das fontes oficiais (100% legal). |
| "Solar Client Mod" próprio (HUD editável: FPS, 1% Low, RAM, Ping, CPS, Keystrokes, Coords, Armor, Zoom, ToggleSprint, Fullbright + trava Anti-Ban) | **SIM (v1)** | Entrega a experiência verdadeira de Client estilo Lunar e protege contra banimentos. |
| Controles Touch personalizáveis + Giroscópio + Mouse/Teclado/Controle Bluetooth | **SIM (v1)** | Indispensável para jogar bem no celular ou com periféricos. |
| Multiplayer com amigos (Servidores IP + LAN Wi-Fi + abrir mundo via `e4mc` / `World Host`) | **SIM (v1)** | Permite jogar com amigos pela internet sem pagar servidor e sem abrir portas no roteador. |
| Loja interna simplificada Modrinth (Mods e Texturas leves) | **SIM (v1)** | Facilita baixar texturas de PvP ou mods extras sem sair do launcher. |
| Medidor/Benchmark embutido (FPS médio, 1% low, RAM, Temperatura °C e leitor de erros) | **SIM (v1)** | Garante medições reais (antes vs. depois) sem inventar números. |
| Suporte a Forge / NeoForge e modpacks gigantes (`.mrpack` / CurseForge) | **DEPOIS (v1.1)** | Pesado demais para 6 GB na largada; estabilizaremos Vanilla + Fabric primeiro. |
| Shaders via Iris (catálogo ultra-leve para celular) | **DEPOIS (v1.1)** | Adreno 610 sofre com shaders comuns; entrará depois apenas com presets super leves. |
| Gravação de Replay (estilo Rewind) e Chat de Voz por proximidade | **DEPOIS (v2.0)** | Alto consumo de CPU/armazenamento no celular durante partidas. |
| Quilt Loader, OptiFine embutido, Vulkan padrão na Adreno 610, Pirataria e Cheats | **DESCARTADO** | Sem suporte do Sodium (Quilt), licença fechada (OptiFine), perda de FPS (Vulkan 1.1), ilegal (EULA Mojang) ou dá banimento (Cheats). |

---

## 5. DECISÕES TOMADAS E POR QUÊ

1. **Não modificar nem redistribuir o `client.jar` da Mojang:** O EULA da Mojang proíbe distribuir versões modificadas do jogo, mas permite distribuir Launchers independentes e Mods originais. Assim, o Solar baixa o jogo limpo direto da Mojang e aplica otimizações via Fabric + Mods oficiais + Mod próprio do Solar.
2. **Não copiar código fechado nem violar a licença do Sodium:** O Sodium usa licença *PolyForm Shield* (não pode ser clonado como concorrente fechado). Por isso, o Solar baixa o arquivo oficial do Sodium direto da API do Modrinth (dando os créditos e downloads aos autores) e mantém nosso código sob licença aberta **GPL-3.0-or-later**.
3. **Trabalhar em etapas com compilação real no GitHub Actions:** Como este ambiente de desenvolvimento não tem celular físico nem SDK Android local, toda alteração será compilada nos servidores oficiais do GitHub Actions, lendo os logs reais até passar sem erros e gerando o APK como artefato baixável.

---

## 6. METAS DE DESEMPENHO (AINDA NÃO TESTADAS — SERÃO MEDIDAS NO APARELHO)

* *FPS Médio alvo no Redmi Note 14 4G:* **75 a 90 FPS** no perfil *Desempenho Máximo* (escala 65%, 6 chunks) em PvP/mundos leves e **60 FPS estáveis** no perfil *Equilibrado* (escala 75%, 8 chunks).
* *Estabilidade (1% Low):* Acima de **65% do FPS médio** (sem travadinhas longas de memória).
* *Uso total de RAM do processo:* Até **3,1 GB** no modelo de 6 GB RAM (evitando fechamento sozinho) e até **3,9 GB** no modelo de 8 GB RAM.
* *Temperatura alvo da bateria após 20 min (Perfil Equilibrado, 60 FPS):* Até **41 °C**.
* *Tempo de abertura:* Launcher em **< 1,2s**; entrada até o menu do Minecraft em **< 25–35s** após o primeiro preparo.

---

## 7. RISCOS E PROBLEMAS ENCONTRADOS

* **Mudanças gráficas recentes no Minecraft 26.2 / 26.3:** Algumas versões novas de mods gráficos quebraram em tradutores antigos de celular. *Mitigação:* Vamos manter uma lista automática de versões testadas e compatíveis por versão do jogo, além de configurar `preferredGraphicsBackend:"opengl"` por padrão nas versões 26.2+.
* **Celular hospedando mundo para muitos amigos:** Quando o próprio celular abre o mundo (`e4mc` / `World Host`), ele vira cliente e servidor ao mesmo tempo. Recomendaremos até 2–4 amigos quando o Redmi Note 14 4G for o anfitrião, ou usar servidores externos para grupos maiores.
* **Falta de medição física no GitHub Actions:** O servidor do GitHub testa se o APK compila e se a lógica funciona, mas o FPS real só existe rodando na GPU física do celular. Nunca inventaremos benchmarks; os números reais virão do medidor embutido quando testarmos o APK no aparelho.

---

## 8. ESTADO ATUAL DO REPOSITÓRIO (PARA CONTINUIDADE POR OUTRA IA OU AUDITORIA)

* **URL do Repositório:** `https://github.com/danielfilipefre-byte/Solar-client-`
* **Branches atuais:**
  * `main` -> commit `2b0acb321159b175a3bcb6c01486b3b79cf626a1` ("Initial commit")
  * `arena/ee5a191c-solar-client` -> branch ativa desta sessão, ramificada a partir de `2b0acb3` (ainda sem commits novos no GitHub para não alterar nada antes da sua aprovação; este arquivo `RELATORIO_ETAPA_1.md` foi gerado apenas localmente na área de trabalho para seu download).
* **Último build no GitHub Actions:** Nenhum workflow executado ainda (`total_count: 0`).
* **Como baixar o APK:** Ainda não há APK nesta Etapa 1 (planejamento). Na **Etapa 2**, assim que o primeiro build passar no GitHub Actions, o APK ficará disponível em: **GitHub -> aba Actions -> clicar no build verde mais recente -> seção Artifacts -> `solar-client-debug-apk`**.

---

## 9. PRÓXIMO PASSO SUGERIDO (ETAPA 2) E DECISÕES DO USUÁRIO

**Próximo passo técnico (Etapa 2):**
Criar do zero a estrutura do projeto Android (Kotlin + Jetpack Compose + Material 3), configurar o workflow `.github/workflows/android-build.yml`, implementar o **Tema Solar AMOLED (120 Hz)**, o **Detector de Hardware** (RAM/CPU/GPU do Redmi Note 14 4G) e as telas base com os **3 Perfis de Desempenho**, rodar o build no GitHub Actions até ficar 100% verde e entregar o primeiro APK instalável com o link de prova.

**Perguntas rápidas para o usuário responder antes ou junto com a Etapa 2:**
1. Você aprova este plano da versão 1?
2. Qual versão do Minecraft você e seus amigos mais jogam hoje (ex.: `1.21.1`, `1.21.4`, `26.3`, `1.20.1` ou `1.8.9`) para darmos prioridade máxima nela primeiro?
3. O seu Redmi Note 14 4G tem **6 GB** ou **8 GB** de RAM?
