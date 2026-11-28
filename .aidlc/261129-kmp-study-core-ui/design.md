# Design — kmp-study-core-ui

## 2.1 Reverse Engineering

O codekb em `.aidlc/codekb/MIND/` está atual para o Electron: o código em `src/` não mudou desde o commit `ca35bd4`, que é o analisado (`git diff ca35bd4 HEAD -- src` vazio). Não foi preciso rodar o `ai-dlc-codekb` de novo. Esta seção resume só o que a fatia (estudo, tempo, estatísticas) precisa e o estado do app novo, lido do código em 2026-11-29. [src: `src/core/{study,today,time,stats}`; `kmp/`]

### Núcleo atual, na fatia

```mermaid
flowchart LR
  UI["Telas (renderer)"] -->|IPC tipado| STUDY["StudyService\nfila, rate, undo, ajustes"]
  UI --> TIME["TimeService\nmáquina de estados do cronômetro"]
  UI --> STATS["StatsService\nretenção, calibração, atividade, materiais"]
  STUDY --> SCH["Scheduler\nts-fsrs 6, studyDay, dayEnd"]
  STUDY --> DB[("workspace.db\nitem, card_state, review_log, meta")]
  TIME --> DB2[("study_session, meta")]
  STATS --> DB3[("review_log, attempt, study_session, item, topic")]
  STUDY -. "activity(cards)" .-> TIME
```

| Peça | O que faz hoje | Detalhe que importa para a paridade |
|---|---|---|
| `study/service.ts` (647 linhas) | Ajustes na tabela `meta`; `counts` e `queue` da fila (aprendendo, revisões até o fim do dia, novos limitados por `new_per_day` menos os novos já estudados); `rate`; `undo`; filtros e intercalação por tópico ou material | `rate` grava `card_state` (upsert) e `review_log` numa só transação. `undo` desfaz a última linha do `review_log` do workspace inteiro: se `previous_state_json` é nulo apaga o `card_state`, senão restaura. O `review_log.day` é gravado |
| `study/scheduler.ts` (167) | Agendador `ts-fsrs` 6; `studyDay` e `dayEnd` | O dia de estudo vira numa hora fixa de rollover, no **fuso do aparelho** (`systemOffset`, injetável). Não vem do banco |
| `today/summary.ts` (31) | `today:summary` só conta materiais, cards e questões aprovados | A "fila de hoje" é `study:today` (`TodayCounts`), não este canal |
| `time/service.ts` (611) | Cronômetro manual e contagem automática por atividade (`activity(source)`); ociosidade, pausa por `blur`, sessões em `study_session`, ajustes na `meta` (`time.dailyGoalMin`, `time.idleSeconds`, `time.autoEnabled`) | Estado em memória que grava o intervalo aberto a cada 30 s (`flush`) e o divide na virada do dia; relógio injetado. Ociosidade padrão de 120 s, meta padrão de 60 min |
| `stats/service.ts` (553) e `stats/topics.ts` (108) | `retention`, `calibration`, `activity`, `summary`, `materialStats`, `topicStats`, `weakestTopics`; tópicos (renomear, mesclar, apagar) | A calibração e as estatísticas por tópico leem `attempt` (respostas de prática, da R4b); sem dados de prática elas devolvem vazio. O CRUD de tópicos é da R4b |

### App novo (`kmp/`), o que a fatia herda

- **`core`** (comum, sem JVM): contrato (`Result`, 31 `ErrorCode`, DTOs), `DefaultCoreApi` com `listWorkspaces`, `openWorkspace`, `listItems`, `cardView`, `previewReview` (**não grava**); `StudyService` só com `cardView` e `previewReview`; FSRS-6 portado (`Fsrs6`, `FsrsEngine`, `Fuzz`, `FsrsScheduler`), `formatInterval`, `parseSteps`; portas `AppStore`, `WorkspaceStore` (**só leitura**: `appliedMigrations`, `items`, `cardState`, `item`, `meta`), `StoreFactory`; `WriterLock`.
- **`data`**: `BundledSqlDriver` sobre `androidx.sqlite` empacotado, `BundledStoreFactory` **sempre somente leitura**, SQLDelight com os `.sq` só das tabelas usadas (`item`, `card_state`, `meta`, workspace e migrações), `GeneratedMigrations`.
- **`ui`**: abas Skeleton, Cards e Estudo (`StudyTab`, `StudyModel`), `CardMarkdown` (biblioteca `huarangmeng`), `WriterActiveBanner`.
- **`androidApp` e `desktopApp`**: cascas finas; `androidApp` tem ainda o leitor com tinta (R2).
- **Paridade e qualidade**: `fixtures/parity/` gerado por `pnpm fixtures:parity`; Spotless, detekt, Kover (80% de linhas no `core`), `check-headers`; CI `kmp-ci.yml` (ainda não executada no GitHub).

### Lacunas que esta intent fecha

| Falta | Onde |
|---|---|
| Abrir o banco em leitura e escrita (hoje a fábrica é só leitura) | `data` |
| Tabelas `review_log`, `study_session` e `attempt` nos `.sq` (só `item`, `card_state` e `meta` existem) | `data` |
| `rate`, `undo`, fila, `counts` e ajustes de estudo | `core` |
| Máquina de estados do tempo, sessões e ajustes | `core` |
| `StatsService` (retenção, calibração, atividade, materiais, sequências) | `core` |
| Relógio e fuso injetados com a regra do rollover | `core` |
| Telas de Hoje, Estudar, Tempo e Estatísticas, com layout adaptável | `ui` |
| Fixtures de paridade para fila, tempo e estatísticas | `scripts/parity`, `fixtures/parity` |

### Baseline de testes

Último comando de verificação da R2 (2026-11-29): Vitest 155 arquivos e 1686 testes verdes; Gradle (`spotlessCheck detekt allTests koverVerify :androidApp:assembleDebug`) verde, Kover 98,1% no agregado. Sem falhas preexistentes. [src: R2 `construction/build-and-test.md`]

### Assumptions & open questions

- A6 (corrigida em 2.1): o fuso do dia de estudo vem do aparelho (relógio injetável) com hora de rollover fixa, não da tabela `meta`; a premissa de 1.3 estava errada e foi substituída — confirmed: yes (gate 2.1, 2026-11-29)
- A10 (2.1): `review_log.day` guarda o dia de estudo calculado no fuso do aparelho que gravou; mudar de fuso entre revisões não reescreve dias antigos, igual ao Electron — confirmed: yes (gate 2.1, 2026-11-29)
- A11 (2.1): a calibração e as estatísticas por tópico funcionam sobre `attempt` mesmo antes de a prática existir no app novo (leem dados do Electron copiados, ou ficam vazias) — confirmed: yes (gate 2.1, 2026-11-29)

## 2.2 Team practices

As práticas do app em `kmp/` foram definidas e aprovadas na intent `261127-kmp-foundation` (seção 2.2) e estão em vigor no repositório: Gradle com wrapper e catálogo de versões, JDK 21 por toolchain, Spotless (ktlint a 120 colunas) e detekt, `kotlin.test` com cobertura mínima de 80% de linhas no `core` (Kover), fixtures de paridade geradas pelo núcleo TypeScript, cabeçalho em todo arquivo Kotlin, CI própria `kmp-ci.yml`, commits convencionais em inglês e textos de tela em pt-BR. Esta intent as herda sem mudança. [src: `kmp/`, `.github/workflows/kmp-ci.yml`, R2 § 2.2; mem: M-6, M-7, M-8, M-11]

### Práticas novas para esta intent (primeira que escreve no banco)

| Tema | Prática | Por quê |
|---|---|---|
| Testes de escrita | Todo teste que grava usa uma **cópia temporária** do banco de exemplo; as fixtures congeladas nunca são abertas em escrita | proteger `fixtures/parity` e o hash dos bancos originais (SM-4) |
| Reabertura no Electron | Depois de gravar com o Kotlin, um teste faz o núcleo TypeScript abrir a mesma cópia (script `pnpm` chamado pelo Gradle ou passo de verificação) e ler o resultado | provar que o formato gravado é compatível (K-1, A5) |
| Relógio e fuso | Nenhum código de domínio lê o relógio ou o fuso do sistema; tudo entra por portas injetadas, e os vetores de teste fixam datas, fusos e viradas de dia | paridade determinística do "hoje" e do tempo (K-3) |
| Paridade numérica | Inteiros e textos comparados por igualdade exata; reais com tolerância declarada por campo na fixture | estatísticas com ponto flutuante (K-4) |
| Telas | Testes de interface com `compose.ui.test` no desktop (`desktopTest`); capturas do desktop (Xvfb) e do emulador como evidência visual; a UI Compose segue fora da cobertura mínima | herdado da R2 |
| Mockups | HTML autocontido em `mockups/` com os tokens reais do app, dois formatos e estados | [mem: M-12] |
| Commits | Mesmas regras; nenhum `git push` sem pedido do autor, mas a primeira execução da CI do `kmp/` espera um push (pendência I-1) | [mem: M-7] |

Nenhuma memória nova é proposta neste estágio. As candidatas C2, C3 e C5 da R2 seguem sem aprovação e nada foi gravado delas.

### Assumptions & open questions

- A12 (2.2): o teste de reabertura no Electron pode rodar o núcleo TypeScript por um script do `pnpm` chamado a partir do Gradle (ou como passo separado do comando de verificação); a forma exata fica para o 2.9 — confirmed: yes (gate 2.2, 2026-11-29)

## 2.5 Refined Mockups

Arquivo: `mockups/refined.html` (HTML autocontido, tokens reais do app, temas claro e escuro, valores fictícios) [mem: M-12]. Refina o rascunho de 1.6 com o fluxo completo e os estados que as histórias pedem.

| Tela | Estados e fluxos cobertos | Histórias |
|---|---|---|
| Hoje | normal, carregando, vazio (com a dica de copiar a pasta de dados), erro de leitura; meta de cards e de tempo; resumo da biblioteca (`today:summary`) | US-2 |
| Estudar | pergunta, resposta (as quatro notas com o intervalo de cada uma), sessão concluída (com "Voltar a Hoje" e "Estudar mais 10 novos"), fila vazia, erro de escrita com "Tentar de novo" e o card preservado, desfazer, atalhos | US-1 |
| Tempo | cronômetro, pausa por segundo plano, meta, sessões de hoje com apagar, últimos 7 dias, diálogo de ajustes, diálogo de confirmação de apagar | US-3 |
| Estatísticas | sequência, maior sequência, retenção, atividade de 30 dias, calibração, progresso por material com o foco sugerido | US-4 |
| Diálogos | Ajustes de estudo (novos por dia, meta de cards, retenção, passos de aprendizado), Ajustes de tempo (meta, ociosidade, contagem automática), Apagar sessão | US-1, US-3 |

**Decisões de layout fixadas aqui.**

- Navegação lateral no desktop e inferior no tablet, com as mesmas quatro entradas; alvos de toque de pelo menos 44 px [src: NFR-8, A9].
- O erro de escrita nunca tira o card da tela; a nota fica disponível para tentar de novo [src: FR-3, FR-12].
- Os intervalos mostrados nos botões vêm do agendador já portado (R2) [src: FR-5].
- Os textos reproduzem o `strings.ts` do app atual em pt-BR [src: FR-12].
- A tela vazia de Hoje diz como trazer dados do app atual (copiar a pasta), já que o app novo não importa sozinho [src: A3 de 1.1].

### Assumptions & open questions

- A15 (2.5): "Estudar mais 10 novos" na sessão concluída corresponde ao `extraNew` do núcleo atual, com o mesmo limite de segurança — confirmed: yes (gate 2.5, 2026-11-29)

## 2.6 Domain & components

A intent estende os módulos da R2 (`core`, `data`, `ui`) sem criar módulos novos. O `core` ganha os serviços de estudo, tempo e estatísticas, mais as portas de escrita; o `data` ganha a escrita e as consultas; o `ui` ganha as quatro telas.

```mermaid
flowchart TB
  subgraph ui["ui (Compose, comum)"]
    SHELL["AppShell adaptável\nlateral ou inferior"] --> SCREENS["Hoje, Estudar, Tempo, Estatísticas\n+ diálogos"]
    SCREENS --> MODELS["Modelos de tela\nestado + ações"]
  end
  subgraph core["core (comum, sem JVM)"]
    API["CoreApi = StudyApi + TimeApi + StatsApi\n+ sessão do workspace"]
    API --> STUDY["Study: ReviewService\nQueueBuilder, Interleave, Settings"]
    API --> TIME["Time: TimeEngine (estados)\nTimeService (sessões, estatísticas)"]
    API --> STATS["Stats: StatsService"]
    API --> GUARD["FolderGuard\nmarcador da pasta"]
    STUDY --> DAY["StudyDay\nClock + TzOffset"]
    TIME --> DAY
    STUDY --> SCHED["Fsrs (R2)"]
    STUDY --> PORTS
    TIME --> PORTS
    STATS --> PORTS
    PORTS["Portas de armazenamento\nleitura e transação de escrita"]
  end
  subgraph data["data (SQLDelight + SQLite empacotado)"]
    SQL["SqlStores\nconsultas e escrita"] --> DRV["BundledSqlDriver\nleitura e escrita, WAL, FK"]
  end
  MODELS --> API
  PORTS -.implementado por.-> SQL
  PLAT["Plataforma (desktop, Android)\nrelógio, fuso, foco, arquivos"] -.adaptadores.-> core
  PLAT -.-> data
```

### Modelo de domínio (o que já existe no banco)

```mermaid
erDiagram
  ITEM ||--o| CARD_STATE : "estado do agendador"
  ITEM ||--o{ REVIEW_LOG : "uma linha por avaliação"
  ITEM ||--o{ ATTEMPT : "respostas de prática (R4b)"
  TOPIC ||--o{ ITEM : classifica
  STUDY_SESSION }o--o| TOPIC : "tópico do cronômetro"
  META ||--|| WORKSPACE : "ajustes (study e time)"
```

O app novo não cria tabelas nem colunas (A7): só lê e grava `card_state`, `review_log`, `study_session` e `meta`, e lê `item`, `topic`, `material`, `generation_run` e `attempt`.

### Componentes

| Componente | Responsabilidade | Requisitos |
|---|---|---|
| `FolderGuard` (core) | Decide se a pasta pode ser gravada: o marcador `.mind-kmp-data` existe; numa pasta sem marcador devolve "precisa de confirmação"; `claim` cria o marcador | FR-1 |
| Portas de escrita (core) | `WorkspaceStore` ganha leituras novas (fila, registro, sessões, tentativas) e a transação de escrita com operações por tarefa (`recordReview`, `undoLastReview`, `saveSession`, `deleteSession`, `saveMeta`) | FR-2, FR-3, FR-4 |
| `StudyDay` (core) | `studyDay` e `dayEnd` com rollover às 4 h, sobre `Clock` e `TzOffset` injetados | FR-5, FR-8, NFR-7 |
| `ReviewService` (core) | `rate` e `undo` com as validações do TypeScript e o agendador FSRS da R2 | FR-3, FR-4 |
| `QueueBuilder` e `Interleave` (core) | Fila (aprendendo, revisões do dia, novos com o limite diário), contagens, `early`, `extraNew`, filtros e intercalação por tópico ou material | FR-5 |
| `StudySettings` (core) | Lê e valida os ajustes na `meta` e grava | FR-6 |
| `TodaySummary` (core) | Contagens da biblioteca | FR-7 |
| `TimeEngine` (core) | Máquina de estados do cronômetro (idle, running, paused; manual ou automático; ociosidade, `blur`, fontes) sobre o relógio injetado; não conhece o banco | FR-8, FR-10 |
| `TimeService` (core) | Grava o intervalo aberto (`flush`), divide na virada do dia, sessões, estatísticas de 7 e 30 dias, atividade, ajustes e meta | FR-8, FR-9 |
| `StatsService` (core) | Sequências, retenção, calibração, atividade, materiais e tópicos | FR-11 |
| `CoreApi` (core) | Fachada em três interfaces (`StudyApi`, `TimeApi`, `StatsApi`) mais a sessão do workspace, todas com `Result` | FR-13 |
| `SqlStores` e driver (data) | Consultas SQLDelight, transações (`BEGIN IMMEDIATE`) e abertura em leitura e escrita com `foreign_keys` e WAL; marcador e arquivos via `expect/actual` | FR-1, FR-2 |
| Plataforma (desktop, Android) | `Clock`, `TzOffset`, foco do app (janela ou ciclo de vida), arquivos | FR-10, NFR-7 |
| Modelos e telas (ui) | `AppShell` adaptável, quatro telas, três diálogos, estados de carga, vazio e erro | FR-12, NFR-8 |
| Impedir rede nas bibliotecas de Markdown (ui) | Imagens remotas viram marcador, sem requisição | FR-15 |

### Decisões (ADR)

**ADR-1 Escrita com os pragmas do Electron.** *Contexto:* a fábrica da R2 só abre em leitura; o Electron usa `foreign_keys = ON` e `journal_mode = WAL`. *Decisão:* uma conexão de leitura e escrita por workspace aberto, com os mesmos pragmas, `busy_timeout` e transação `BEGIN IMMEDIATE` por operação, serializada por um `Mutex` por workspace; a leitura continua com `READONLY` quando não se pede escrita. *Consequências:* a reabertura no Electron é um teste obrigatório (A5, K-1); se falhar, a intent para. Atende FR-2, NFR-2.

*Resultado do UNIT-1 (2026-11-30):* a reabertura funcionou. O núcleo TypeScript abriu a cópia gravada pelo Kotlin (com WAL não consolidado), reaplicou as migrações sem mudar nada, passou o `integrity_check` e o `foreign_key_check` e leu exatamente as linhas gravadas. A intent segue. Uma pasta marcada com trava viva de outro app fica somente leitura.

**ADR-2 Pasta própria com marcador.** *Contexto:* o app novo nunca grava no banco do Electron (BL-23 adiado). *Decisão do autor:* o app só grava numa pasta com o arquivo `.mind-kmp-data`; numa pasta sem ele, a tela oferece "Usar esta pasta como minha cópia?" e, confirmado, cria o marcador. *Consequências:* funciona em qualquer caminho e não depende de conhecer o caminho do Electron; o marcador não é copiado junto com o banco, então uma cópia do Electron sempre pede a confirmação uma vez. A pasta do Electron, se aberta por engano, também pede confirmação; a tela diz que a pasta deve ser uma cópia. Atende FR-1, NFR-2.

**ADR-3 Relógio, fuso e dia de estudo injetados.** *Decisão:* portas `Clock` (instante em milissegundos) e `TzOffset` (minutos atrás do UTC, como `getTimezoneOffset`) com adaptadores por plataforma; `StudyDay` reproduz `studyDay` e `dayEnd` com rollover às 4 h. Formatação de datas reaproveita `Iso` da R2; não se adiciona `kotlinx-datetime`. *Consequências:* os testes fixam relógio e fuso; o `review_log.day` guarda o dia no fuso de quem gravou (A10). Atende FR-5, FR-8, NFR-7.

**ADR-4 Tempo em duas camadas.** *Decisão:* `TimeEngine` puro, sem banco nem timer, reproduz as transições do `TimeService` do TypeScript; `TimeService` o liga ao armazenamento. Um laço de coroutine do app chama `tick()` a cada 5 s (e o `flush` a cada 30 s); o foco do app chega por uma porta `AppFocus` (no desktop, foco da janela; no Android, ciclo de vida do app), que dispara `blur`. *Consequências:* a máquina de estados é testada sem relógio real; o encerramento limpo chama `shutdown`. Atende FR-8, FR-10, NFR-10.

**ADR-5 Contrato por interfaces.** *Decisão:* a fachada `CoreApi` vira composição de `StudyApi`, `TimeApi` e `StatsApi` (mantém cada interface pequena para o detekt e para as próximas intents); os DTOs `@Serializable` usam os nomes e formatos dos esquemas do TypeScript, e as fixtures decodificam todos os campos. Um código de erro novo só entra se nenhum dos 31 servir (A13, decidido no 2.8). Atende FR-13.

*Ajuste do UNIT-2:* a fachada ficou em quatro interfaces (`StudyApi`, `TimeApi`, `TimeReportApi` e `StatsApi`), porque o controle do cronômetro e os relatórios de tempo somavam 12 funções e o detekt limita a 11 por interface. Cada método recebe o DTO de entrada do seu canal e devolve `Result` do DTO de saída.

**ADR-6 Paridade por cenários.** *Decisão:* `scripts/parity` ganha cenários (sequências de `rate` e `undo` sobre o banco de exemplo; filas com datas, fusos e viradas; eventos de tempo com relógio fixo; estatísticas), cada um com a entrada e a saída produzidas pelo núcleo TypeScript, e um passo de reabertura que faz o núcleo TypeScript abrir a cópia gravada pelo Kotlin. *Consequências:* o gerador segue determinístico; tolerância declarada por campo (NFR-3). Atende FR-14.

**ADR-7 Interface adaptável sem biblioteca nova.** *Decisão:* o `AppShell` escolhe navegação lateral ou inferior pela largura disponível (`BoxWithConstraints`, limiar de cerca de 840 dp) e as telas são as mesmas; estado de cada tela num modelo (como o `StudyModel` da R2), sem biblioteca de navegação. *Consequências:* menos dependências; a navegação de verdade (pilha, retorno) entra se a R4b pedir. Atende FR-12, NFR-8.

**ADR-8 Sem rede nas bibliotecas de Markdown.** *Decisão:* o renderizador de Markdown é configurado para não resolver URLs remotas; imagens remotas mostram um marcador. Se a biblioteca não permitir, troca-se a configuração do carregador de imagens por um que recuse rede e se acrescenta um teste. *Consequências:* o manifesto continua sem `INTERNET`. Atende FR-15.

### Assumptions & open questions

- A16 (2.6): a biblioteca `huarangmeng/markdown-renderer` permite desligar a busca de imagens remotas por configuração (ou trocando o carregador de imagens) — confirmed: no (verificar no Unit de telas; se não permitir, o plano B é um adaptador que recuse rede)
- A17 (2.6): uma conexão por workspace com `Mutex` basta para a concorrência do app (um usuário, uma janela) — confirmed: yes (gate 2.6, 2026-11-29)
- Aberta: a pergunta de se o Android pede o foco por `ON_STOP` (segundo plano) ou por `ON_PAUSE` (qualquer sobreposição) fica para o Unit do tempo.

## 2.7 Units of work

Nove Units, em ordem de dependência. O risco que pode parar a intent (escrever um banco que o Electron abre, K-1) vem primeiro; as telas vêm depois dos serviços. O walking skeleton fica desligado porque a fundação da R2 já existe.

| Unit | Título | Requisitos e histórias | Conteúdo | Pronto quando |
|---|---|---|---|---|
| UNIT-1 | Escrita segura e proteção da pasta | FR-1, FR-2, NFR-2; US-5 | Conexão de leitura e escrita com `foreign_keys` e WAL, `BEGIN IMMEDIATE` por operação, `Mutex` por workspace, `FolderGuard` e marcador `.mind-kmp-data`, teste que faz o núcleo TypeScript abrir a cópia gravada | O banco gravado pelo Kotlin abre no Electron; o original tem o mesmo hash; pasta sem marcador pede confirmação |
| UNIT-2 | Contrato e fixtures de paridade | FR-13, FR-14; US-8 | DTOs e interfaces `StudyApi`, `TimeApi`, `StatsApi`; cenários em `scripts/parity` (avaliar e desfazer, fila, ajustes, resumo, tempo, estatísticas) e o teste de frescor | Fixtures determinísticas; o Kotlin decodifica todos os campos; código de erro novo decidido (A13) |
| UNIT-3 | Estudar: avaliar, desfazer e ajustes | FR-3, FR-4, FR-6; US-1 | `Clock`, `TzOffset` e `StudyDay`; `ReviewService`; `StudySettings` com validação; adaptadores de relógio e fuso por plataforma | `rate` e `undo` iguais ao TypeScript nos vetores; falha no meio não grava nada |
| UNIT-4 | Fila e hoje | FR-5, FR-7; US-1, US-2; NFR-1 | `QueueBuilder`, `Interleave`, contagens, `early`, `extraNew`, filtros e facetas; `TodaySummary`; medição com 10 mil itens | Fila e contagens iguais ao TypeScript (datas, fusos, viradas); metas de 300 ms e 100 ms |
| UNIT-5 | Tempo de estudo | FR-8, FR-9, FR-10; US-3; NFR-10 | `TimeEngine`, `TimeService`, `AppFocus`, laço de `tick`, sessões, estatísticas de 7 e 30 dias, atividade, ajustes e meta | Sequências de eventos iguais ao TypeScript; interromper o cronômetro perde no máximo 30 s |
| UNIT-6 | Estatísticas | FR-11; US-4; NFR-3 | `StatsService`: sequências, retenção, calibração, atividade, materiais e tópicos | Números iguais ao TypeScript (inteiros exatos, reais até 1e-9) |
| UNIT-7 | Telas de Hoje e Estudar | FR-12 (parte), FR-15; US-1, US-2, US-6, US-7; NFR-8 | `AppShell` adaptável, telas Hoje e Estudar, diálogo de ajustes de estudo, aviso de pasta sem marcador, erro de escrita com o card preservado, Markdown sem rede | Sessão de estudo completa no desktop e no emulador, offline; captura das duas; aprovação visual do autor |
| UNIT-8 | Telas de Tempo e Estatísticas | FR-12 (resto); US-3, US-4, US-6; NFR-8 | Telas Tempo e Estatísticas, diálogos de ajustes e de apagar sessão, adaptadores de foco (janela no desktop, ciclo de vida no Android) | Cronômetro pausa ao sair do app e retoma ao interagir; estatísticas iguais às do Electron; captura das duas |
| UNIT-9 | CI e fechamento | FR-16; US-8 | `kmp-ci.yml` cobrindo fixtures e testes novos; passo de reabertura no Electron na CI; atualização da matriz de paridade e do README | CI localmente validada (`actionlint`); matriz atualizada; resumo de riscos |

### Ordem de dependência

```mermaid
flowchart LR
  U1["UNIT-1 escrita segura"] --> U3["UNIT-3 avaliar e desfazer"]
  U2["UNIT-2 contrato e fixtures"] --> U3
  U3 --> U4["UNIT-4 fila e hoje"]
  U1 --> U5["UNIT-5 tempo"]
  U2 --> U5
  U3 --> U5
  U2 --> U6["UNIT-6 estatísticas"]
  U3 --> U6
  U4 --> U7["UNIT-7 telas de Hoje e Estudar"]
  U5 --> U8["UNIT-8 telas de Tempo e Estatísticas"]
  U6 --> U8
  U7 --> U8
  U8 --> U9["UNIT-9 CI e fechamento"]
```

Ordem topológica sugerida: UNIT-1, UNIT-2, UNIT-3, UNIT-4, UNIT-5, UNIT-6, UNIT-7, UNIT-8, UNIT-9. O grafo é acíclico.

### Propriedade de requisitos e histórias

| Requisito | Unit |
|---|---|
| FR-1, FR-2 | UNIT-1 |
| FR-3, FR-4, FR-6 | UNIT-3 |
| FR-5, FR-7 | UNIT-4 |
| FR-8, FR-9, FR-10 | UNIT-5 |
| FR-11 | UNIT-6 |
| FR-12 | UNIT-7 (Hoje, Estudar) e UNIT-8 (Tempo, Estatísticas) |
| FR-13, FR-14 | UNIT-2 |
| FR-15 | UNIT-7 |
| FR-16 | UNIT-9 |

| História | Unit |
|---|---|
| US-1 | UNIT-3, UNIT-4, UNIT-7 |
| US-2 | UNIT-4, UNIT-7 |
| US-3 | UNIT-5, UNIT-8 |
| US-4 | UNIT-6, UNIT-8 |
| US-5 | UNIT-1 |
| US-6 | UNIT-7, UNIT-8 |
| US-7 | UNIT-7 |
| US-8 | UNIT-2, UNIT-9 |

Cada FR e cada história cabe a um Unit dono (FR-12 e as histórias divididas têm o dono por tela). NFR-1 fica no UNIT-4, NFR-2 no UNIT-1, NFR-3 no UNIT-6, NFR-8 nos UNIT-7 e UNIT-8, NFR-10 no UNIT-5; NFR-4, NFR-5, NFR-9 valem para todos (Definition of Done) e NFR-6 e NFR-7 são verificados no `core` de cada Unit.

### Assumptions & open questions

- A18 (2.7): o aviso de pasta sem marcador e o "Usar esta pasta como minha cópia?" ficam no UNIT-7 (tela), enquanto a lógica (`FolderGuard`) fica no UNIT-1 — confirmed: yes (gate 2.7, 2026-11-29)
- A19 (2.7): a aprovação visual do autor é um gate no UNIT-7 e no UNIT-8, como nos Units de tela da R2 — confirmed: yes (gate 2.7, 2026-11-29)


## 2.8 Contract design

O contrato espelha os esquemas zod de `src/core/contracts/channels.ts` do núcleo atual: mesmos nomes de campos, mesmos tipos, entradas estritas (campo desconhecido ou tipo frouxo vira `VALIDATION_ERROR`). Os 21 canais da intent ficam em três interfaces de `core`. `Contract.VERSION` continua 2: nada muda no TypeScript e tudo o que o Kotlin acrescenta é aditivo (regra da R2). [src: `src/core/contracts/channels.ts`; R2 § 2.8]

### Superfície

| Interface | Método (Kotlin) | Canal | Entrada | Saída |
|---|---|---|---|---|
| `CoreApi` (sessão) | `claimDataFolder(workspaceId)` | novo, só Kotlin | `workspaceId` | `WorkspaceSession` com `readOnly = false` |
| `StudyApi` | `today(workspaceId, filter?)` | `study:today` | `StudyFilter?` | `TodayStudy` (contagens, ajustes, padrões, facetas) |
| `StudyApi` | `next(workspaceId, request)` | `study:next` | `StudyFilter?`, `extraNew`, `early`, `mix`, `itemId` | `NextCard` (cartão ou nulo, contagens, `waiting`, `mixKey`) |
| `StudyApi` | `rate(workspaceId, itemId, rating, durationMs?)` | `study:rate` | `itemId > 0`, `rating` 1 a 4, `durationMs` 0 a 86 400 000 | vazio |
| `StudyApi` | `undo(workspaceId)` | `study:undo` | | `itemId` ou nulo |
| `StudyApi` | `saveSettings(workspaceId, update)` | `study:saveSettings` | campos opcionais dos ajustes | `StudySettings` |
| `StudyApi` | `summary(workspaceId)` | `today:summary` | | `TodaySummary` (`materials`, `cards`, `questions`, `pendingFeedback`) |
| `TimeApi` | `state`, `start(topicId?)`, `pause`, `resume`, `stop` | `time:state`, `start`, `pause`, `resume`, `stop` | | `TimeState` |
| `TimeApi` | `activity(source, itemId?, materialId?)` | `time:activity` | `source` em `cards`, `practice`, `reading` | vazio |
| `TimeApi` | `blur()` | `time:blur` | | vazio |
| `TimeApi` | `settings()`, `saveSettings(update)` | `time:getSettings`, `time:saveSettings` | `dailyGoalMin`, `idleSeconds`, `autoEnabled` | `TimeSettings` |
| `TimeApi` | `stats(days)` | `time:stats` | `days` igual a 7 ou 30 | `TimeStats` |
| `TimeApi` | `sessions(limit?)` | `time:sessions` | `limit` 1 a 200 | `SessionList` |
| `TimeApi` | `deleteSession(id)` | `time:deleteSession` | `id > 0` | vazio |
| `TimeApi` | `changes: Flow<TimeState>` | evento `time:changed` | | `TimeState` a cada mudança |
| `StatsApi` | `overview(workspaceId)` | `stats:overview` | | `StatsOverview` |
| `StatsApi` | `calibration(workspaceId, days?)` | `stats:calibration` | `days` 1 a 365 | `Calibration` |
| `StatsApi` | `materials(workspaceId)` | `stats:materials` | | `MaterialStats` |

O `workspaceId` é inteiro, como no TypeScript. Os DTOs reaproveitam os da R2 quando existem (`CardView` cobre o cartão de `study:next`, com `previews` e as peças `front` e `back`).

### Regras de validação

- Entrada fora dos limites da tabela acima, campo desconhecido ou tipo errado: `VALIDATION_ERROR`, sem gravar nada.
- `rate`: item inexistente é `ITEM_NOT_FOUND`; item que não é card aprovado é `VALIDATION_ERROR`.
- Os ajustes de estudo e de tempo são validados com os limites do TypeScript (`MAX_NEW_PER_DAY` 500, `MAX_DAILY_GOAL` 2000, ociosidade de 30 a 600 s, meta de tempo até 600 min, passos de aprendizado até `MAX_STEPS` 5); fora dos limites, `VALIDATION_ERROR` e nada muda.
- `deleteSession` de sessão inexistente: `SESSION_NOT_FOUND`.

### Erros e avisos (A13 resolvida)

Nenhum código de erro novo: o vocabulário de 31 códigos espelha o TypeScript e continua o mesmo. A proteção da pasta (ADR-2) usa o mecanismo de avisos que a R2 criou para `WRITER_ACTIVE`:

- `openWorkspace` devolve a sessão com `readOnly = true` e o aviso `FOLDER_NOT_CLAIMED` enquanto a pasta não tem o marcador `.mind-kmp-data`.
- Toda operação que grava, numa sessão somente leitura, falha com `VALIDATION_ERROR` e a mensagem em pt-BR "Esta pasta ainda não foi marcada como cópia do app novo."; nada é aberto em escrita.
- `claimDataFolder`, chamado pela tela depois da confirmação do usuário, cria o marcador e reabre a sessão com escrita.
- Falha de gravação (disco cheio, banco bloqueado, transação desfeita): `OPEN_FAILED` com a causa, ou `INTERNAL_ERROR` para o inesperado; a transação é desfeita por inteiro.

### Fluxos

```mermaid
sequenceDiagram
  participant T as Tela Estudar
  participant A as StudyApi
  participant S as ReviewService
  participant D as Banco (transação)
  T->>A: next(workspaceId, request)
  A-->>T: cartão com as quatro prévias
  T->>A: rate(workspaceId, itemId, rating, durationMs)
  A->>S: valida item e nota
  S->>D: BEGIN IMMEDIATE, upsert card_state, insert review_log, COMMIT
  alt falha em qualquer ponto
    D-->>S: erro, ROLLBACK
    S-->>T: Fail OPEN_FAILED, card continua na tela
  else sucesso
    S-->>T: Ok
    T->>A: next(...)
  end
```

```mermaid
sequenceDiagram
  participant T as Tela
  participant C as CoreApi
  participant G as FolderGuard
  T->>C: openWorkspace(id)
  C->>G: a pasta tem o marcador?
  G-->>C: não
  C-->>T: Ok(readOnly=true) + aviso FOLDER_NOT_CLAIMED
  T->>T: pergunta "Usar esta pasta como minha cópia?"
  T->>C: claimDataFolder(id)
  C->>G: cria .mind-kmp-data
  C-->>T: Ok(readOnly=false)
```

### Fixtures de paridade (UNIT-2)

Geradas por `pnpm fixtures:parity` a partir do núcleo TypeScript, em `fixtures/parity/study/`, e determinísticas.

| Arquivo | Conteúdo |
|---|---|
| `rate-undo.json` | Bancos de exemplo em um estado inicial, sequências de `rate` e `undo` com relógio e fuso fixos e as linhas de `card_state` e `review_log` depois de cada passo |
| `queue.json` | Fila, contagens, `waiting` e `mixKey` para datas fixas, fusos diferentes, viradas de dia às 4 h, `early`, `extraNew`, filtros e intercalação |
| `settings.json` | Leituras e gravações dos ajustes de estudo e de tempo, inclusive os casos fora dos limites |
| `time.json` | Sequências de eventos (`start`, `pause`, `resume`, `stop`, `activity`, `blur`, passagem de tempo, virada de dia) com o estado e as sessões depois de cada passo |
| `stats.json` | `overview`, `calibration` e `materials` sobre bancos de exemplo com revisões, sessões e tentativas, com a tolerância (1e-9) declarada por campo |
| `contract/*.json` | Payloads de entrada e saída de cada canal, para o teste de decodificação de todos os campos |
| `reopen/` | Cópias gravadas pelo Kotlin e o script do `pnpm` que faz o núcleo TypeScript abri-las e compará-las (gerado na CI, não versionado) |

### Assumptions & open questions

- A13 (resolvida em 2.8): nenhum código de erro novo; `FOLDER_NOT_CLAIMED` é um aviso (como `WRITER_ACTIVE`) e a escrita numa sessão somente leitura falha com `VALIDATION_ERROR` — confirmed: yes (gate 2.8, 2026-11-29)
- A20 (2.8): `today:summary` devolve `pendingFeedback` igual a 0 enquanto a prática (R4b) não existir; o campo é lido da tabela `attempt` como no TypeScript — confirmed: yes (gate 2.8, 2026-11-29)
- A21 (2.8): o `time:changed` vira um `Flow<TimeState>` no Kotlin, sem canal de evento separado — confirmed: yes (gate 2.8, 2026-11-29)
