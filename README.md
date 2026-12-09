# Solar Client (Android — Minecraft: Java Edition)

> **Aviso Legal (Mojang EULA):** O Solar Client **NÃO É UM PRODUTO OFICIAL DO MINECRAFT. NÃO É APROVADO PELO MOJANG NEM ASSOCIADO AO MOJANG OU À MICROSOFT.** O Solar Client não redistribui arquivos proprietários do Minecraft; o download oficial do jogo requer uma conta Microsoft legítima com licença válida de *Minecraft: Java Edition*.

**Solar Client** é um Launcher + Client otimizado de *Minecraft: Java Edition* para Android, projetado do zero em **Kotlin + Jetpack Compose (Material 3)** com foco em três pilares:

1. **Desempenho:** FPS alto e estável, orçamento inteligente de memória RAM (evitando fechamentos por falta de memória), controle térmico e carregamento rápido — calibrado com foco especial no **Xiaomi Redmi Note 14 4G (Snapdragon 685, Adreno 610, 8 GB / 6 GB de RAM)** e aparelhos equivalentes.
2. **Beleza:** Interface **Solar UI** em preto AMOLED real (`#050507`) com acentos em Ouro/Laranja Solar (`#FF9E00` / `#FFD166`), fluida em telas de **120 Hz** e zero anúncios.
3. **Funções:** Suporte multi-versão universal (com prioridade máxima na **1.21.11** e compatibilidade desde clássicas 1.8.9/1.12.2 até a linha **26.x**), perfis de desempenho de 1 toque (*Desempenho Máximo*, *Equilibrado*, *Qualidade*), modo offline legítimo pós-validação Microsoft e suporte a multiplayer com amigos.

## Documentação e Relatórios de Etapas

* [`docs/RELATORIO_ETAPA_1.md`](docs/RELATORIO_ETAPA_1.md) — Pesquisa, Auditoria Legal, Arquitetura e Plano.
* [`docs/RELATORIO_ETAPA_2.md`](docs/RELATORIO_ETAPA_2.md) — Fundação Android, CI/CD GitHub Actions, Solar UI 120 Hz, Detector de Hardware e Perfis de Memória.
* [`docs/RELATORIO_ETAPA_3.md`](docs/RELATORIO_ETAPA_3.md) — Login Oficial Microsoft (Device Code + Cofre AES-256), Modo Offline Legítimo, Instâncias Isoladas e Downloader Oficial SHA-1/SHA-512.

## Licença

Código autoral do Solar Client licenciado sob **GNU General Public Consulte `LICENSE` (GPL-3.0-or-later)**.
