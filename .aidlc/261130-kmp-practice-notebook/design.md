# Design — kmp-practice-notebook

## 2.1 Reverse Engineering

O codekb em `.aidlc/codekb/MIND/` segue atual para o Electron: `git diff ca35bd4 HEAD -- src` está vazio, o mesmo commit analisado na R4. Não foi preciso rodar o `ai-dlc-codekb` de novo; li à mão o código da fatia desta intent (`practice/`, `notebook/`, `workspaces/registry.ts`, `stats/topics.ts`, `main/ipc/handlers.ts`).

### Núcleo atual, na fatia

```mermaid
flowchart LR
  UI["Telas (renderer)"] -->|IPC tipado| PRA["PracticeService\nfila, responder, feedback"]
  UI --> PRE["PretestService\nrodadas por material"]
  UI --> NB["ErrorNotebook\nentradas e card do erro"]
  UI --> TOP["TopicService\nrenomear, mesclar, excluir"]
  UI --> REG["WorkspaceRegistry\ncriar, renomear, excluir"]
  PRA --> SET["PracticeSettings\nmeta: practice.feedback, practice.confidence, study.interleave"]
  PRA --> POL["feedback-policy\nreleaseFor"]
  PRA --> DB[("workspace.db\nitem, attempt")]
  PRE --> DB2[("pretest_attempt")]
  NB --> DB3[("item, generation_run, review_log, attempt")]
  TOP --> DB4[("topic, item")]
  REG --> APP[("app.db: workspace")]
  REG --> FS["pasta workspaces/&lt;uuid&gt;/{workspace.db,files}"]
  PRA -. "activity(practice)" .-> TIME["TimeService"]
```

| Peça | O que faz hoje | Detalhe que importa para a paridade |
|---|---|---|
| `practice/service.ts` (445 linhas) | `queue` (nunca vistas, depois erradas da última vez, e com `redo` as certas; intercalação opcional), `counts`, `answer`, `feedback`, `openFeedback`, `releaseBlock`, `releaseAbandoned`, `pendingCount` | Só questões aprovadas; valida a alternativa e a confiança (1 a 3, obrigatória se o ajuste pede); grava `attempt` com `day` do dia de estudo no fuso do aparelho; o gabarito só sai se `seen`; `openFeedback` marca como visto até 200 |
| `practice/feedback-policy.ts` | `releaseFor(modo, instante)` | `immediate`: libera já e visto; `block`: `releaseAt` nulo; `next_day`: libera na virada do dia (rollover de 4 h) |
| `practice/settings.ts` | três chaves na `meta` | Valores inválidos recusam tudo (`VALIDATION_ERROR` com campos); padrão `immediate`, sem confiança, sem mistura |
| `practice/pretest.ts` | `start` sorteia as elegíveis do material (aprovadas, nunca respondidas na prática, as ainda não perguntadas primeiro), `answer`, `summary`, `history` | Grava em `pretest_attempt`, que nunca conta como prática; a rodada é um UUID gerado na hora (a fixture não pode depender dele) |
| `notebook/service.ts` (275) | `entries` (cards de origem de erro ou com nota "Errei" no `review_log`), `counts`, `createCard` | `createCard` cria uma vez só o card aprovado, dentro de uma execução sintética (`generation_run` do tipo caderno, por material); exige questão aprovada e ao menos um erro |
| `stats/topics.ts` (108) | `list` com contagem de cards e questões aprovados, `rename` (nome limpo e único sem diferenciar maiúsculas), `merge` (transação), `delete` (itens ficam sem tópico) | Mensagens e `TOPIC_NOT_FOUND` iguais |
| `workspaces/registry.ts` (252) | `create` (UUID, pasta, `workspace.db` migrado, linha em `app.db`), `rename`, `delete` (apaga a linha e a pasta), `list`, `get` | Nome limpo, até 80 caracteres, único sem diferenciar maiúsculas e acentos (`NFKC` e minúsculas); apaga pastas órfãs ao abrir (o app novo não faz) |
| `main/ipc/handlers.ts` | cola dos canais | `practice:answer` só devolve o feedback se já visível; `errors:list` junta entradas, contagens e tópicos |

### App novo (`kmp/`), o que a fatia herda

- **`core`**: `OpenWorkspaces`, `DefaultCoreApi` com `study`, `time`, `timeReport` e `stats`; filtros, `Interleave`, `QueueBuilder`, `StudyDay`, `TimeEngines` (aceita a fonte `practice`), contrato com 31 `ErrorCode` e DTOs.
- **`data`**: escrita transacional por workspace (`WritableWorkspaceStore`), `SqlStores`, SQLDelight já com `Item`, `Topic`, `Attempt`, `GenerationRun`, `Material`, `Chunk`, `ReviewLog`, `Meta`; `GeneratedMigrations` com as migrações do TS; `app.db` só tem leitura (`Workspace.sq`).
- **`ui`**: menu adaptável (Hoje, Estudar, Tempo, Estatísticas), `CardMarkdown`, telas de workspaces somente de abrir, `ClaimDialog`.
- **Paridade e CI**: gerador `scripts/make-parity-fixtures.ts` com `scripts/parity/*`, `ScenarioReplay`, `reopen.ts`, `kmp-ci.yml` verde nos três jobs.

### Lacunas que esta intent fecha

| Falta | Onde |
|---|---|
| Visão de questão (alternativas, imagens, comentário, fonte) e `ReviewService.get` do TS para questões | `core` e `data` |
| `PracticeService`, ajustes, política de feedback, fila de questões | `core` |
| `PretestService` e a tabela `pretest_attempt` | `core` e `data` |
| Caderno: entradas, contagens e criar card | `core` e `data` |
| `TopicService` (lista, renomear, mesclar, excluir) | `core` e `data` |
| Escrita no registro `app.db`, criação de `workspace.db` com as migrações e remoção de pasta | `core`, `data` e portas por plataforma |
| Telas Praticar, Feedback pendente, Pré-teste, Caderno, Tópicos e criar, renomear, excluir workspace | `ui` |
| Fixtures de paridade das cinco áreas | `scripts/parity`, `fixtures/parity` |

### Baseline de testes

Estado de 2026-11-30, depois da R4: Vitest 156 arquivos e 1715 testes verdes; Gradle (`spotlessCheck detekt allTests koverVerify :androidApp:assembleDebug`) verde, Kover 97,6% no `core`; CI do `kmp/` e do Electron verdes. Sem falhas preexistentes.

### Assumptions & open questions

- A10 (2.1): o card do caderno depende da `generation_run` sintética por material, então o Kotlin precisa criar essa linha igual à do TS — confirmed: no (cobrir na fixture)
- A11 (2.1): `delete` de tópico deixa `topic_id` nulo pelo `ON DELETE SET NULL` do esquema, com `foreign_keys=ON`, que o Kotlin já liga — confirmed: no (verificar no teste)
- A12 (2.1): `pdfSource` do feedback e do caderno vem do trecho (`chunk`) e entra no DTO como no TS — confirmed: no (decidir em 2.8)

## 2.2 Team practices

As práticas do app em `kmp/` vêm das intents `261127-kmp-foundation` e `261129-kmp-study-core-ui` e seguem em vigor: Gradle com wrapper e catálogo, JDK 21, Spotless (ktlint a 120 colunas) e detekt, `kotlin.test` com Kover (80% de linhas no `core`), fixtures gravadas pelo TypeScript e repetidas pelo Kotlin, reabertura no Electron, testes de interface com `compose.ui.test`, mockups em HTML [mem: M-12], testes só em cópias temporárias [mem: M-21], mensagens do autor reescritas nos artefatos [mem: M-19], commits em inglês no formato Conventional Commits.

### Práticas novas para esta intent

| Tema | Prática | Por quê |
|---|---|---|
| Aleatório e identificadores | O UUID da rodada do pré-teste e o da pasta do workspace entram por uma porta (`IdSource`), com valor fixo nos testes | as fixtures precisam ser determinísticas (K-1, K-2) |
| Operações destrutivas | Apagar workspace e tópico só em cópias temporárias, com a pasta removida por uma porta de arquivos; a tela pede digitar o nome para apagar workspace | evitar perda de dados reais (K-4) [mem: M-21] |
| Criação de banco | O `workspace.db` novo sai das migrações do TS e o teste compara o esquema (`sqlite_master`) com o criado pelo núcleo TypeScript | A5 de 1.3 |
| Dois bancos | Escrita em `app.db` e em `workspace.db` na mesma operação tem ordem e desfaz o que fez em caso de erro, como no TS | K-3 |
| Telas | Cada tela nova tem os estados vazio, carregando, erro e somente leitura, com texto próprio; a dica de teclado só aparece no desktop, e no toque as ações têm botão | aprendido na R4 (as dicas de teclado não cabem no tablet) |
| Capturas | Desktop (Xvfb) e emulador, tema escuro e claro, antes da aprovação visual do autor | herdado da R4 |

**Memória candidata (a propor no fim da Inception).** C-1: toda ação da tela que no desktop tem atalho de teclado também tem botão, e a dica de teclado só aparece no desktop.

### Assumptions & open questions

- A13 (2.2): a porta `IdSource` basta para fixar os identificadores nos testes sem mudar o formato gravado (UUID sem hífens para a pasta) — confirmed: yes (gate 2.2, 2026-11-30)

## 2.5 Refined Mockups

Arquivo: `mockups/refined.html` (HTML autocontido; seis telas, passos de cada fluxo, cinco estados, desktop e tablet, tema escuro e claro; 200 combinações renderizadas sem erro) [mem: M-12].

| Tela | Passos | O que muda do rascunho |
|---|---|---|
| Praticar | questão, respondida (imediato), registrada (bloco), fim do bloco com o feedback, ajustes das práticas | confiança com três botões (números só no desktop), comentário e fonte depois de responder, aviso "Resposta registrada…" no modo bloco |
| Feedback pendente | lista | contador, "Ver o feedback agora" e as respostas liberadas |
| Pré-teste | começar (quantas, elegíveis), rodada com o aviso, resumo, histórico | diálogo de começo com o limite 1 a 20 |
| Caderno | lista com filtro por tópico, virar card | aviso "Card criado" e o botão vira "card criado" |
| Tópicos (em Estatísticas) | lista, renomear, mesclar, excluir | diálogos próprios; o aviso de exclusão do app atual |
| Workspaces | lista, novo, renomear, excluir | excluir só habilita depois de digitar o nome |

**Estados.** Normal, vazio, carregando, erro e somente leitura em todas as telas; em somente leitura os botões que gravam ficam desabilitados e o aviso de sempre aparece no topo. **Tablet:** barra embaixo, alvos de 44 px, sem dicas de teclado. **Desktop:** menu lateral e atalhos (A a D escolhem a alternativa, Enter responde, 1 a 3 marcam a confiança).

### Assumptions & open questions

- A15 (2.5): o refinado mostra a tela de Workspaces como parte da navegação inicial (fora do menu das seções), com Abrir, Novo, Renomear e Excluir por linha — confirmed: no (gate 2.5)

## 2.6 Domain Design

### Componentes novos (`kmp/core`, comum; `kmp/data`, adaptadores; `kmp/ui`)

```mermaid
flowchart TB
  subgraph UI["ui (Compose)"]
    PS[PraticarScreen / PraticarModel]
    FS[FeedbackPendenteScreen]
    TS[PretestScreen]
    CS[CadernoScreen]
    TOP[Tópicos em Estatísticas]
    WS[WorkspacesScreen + diálogos]
  end
  subgraph CORE["core (comum)"]
    PA[PracticeApi]
    PTA[PretestApi]
    NA[NotebookApi]
    TA[TopicsApi]
    WA[WorkspacesApi]
    PR[PracticeService]
    FP[FeedbackPolicy.releaseFor]
    PSR[PracticeSettingsRules]
    PT[PretestService]
    NB[NotebookService]
    TP[TopicService + cleanTopic]
    WN[WorkspaceNames.normalize]
    QV[QuestionViews]
    ID[IdSource]
  end
  subgraph DATA["data (SQLDelight + SQLite empacotado)"]
    PRD[PracticeReads / NotebookReads / TopicReads]
    WR[WorkspaceWriter: tentativa, pretest, tópico, item, execução]
    AW[AppWritableStore: workspace]
    WF[WorkspaceFolders: criar banco com migrações, apagar pasta]
  end
  PS --> PA --> PR --> FP
  PR --> PSR
  PR --> QV
  TS --> PTA --> PT --> QV
  CS --> NA --> NB
  TOP --> TA --> TP
  WS --> WA --> WN
  WA --> AW
  WA --> WF
  PT --> ID
  WA --> ID
  PR --> PRD
  PR --> WR
  PT --> WR
  NB --> WR
  TP --> WR
  PR -. activity(practice) .-> TE[TimeEngines]
```

| Componente | Responsabilidade |
|---|---|
| `PracticeService` | fila (`queue`, `next`), contagens, `answer`, `feedback`, `openFeedback`, `pendingCount`, `releaseBlock`, `releaseAbandoned`; reaproveita `StudyDay`, filtros e `Interleave` da R4 |
| `FeedbackPolicy` | `releaseFor(modo, instante, fuso)`: o `releaseAt` e se já está visto |
| `PracticeSettingsRules` | lê e grava `practice.feedback`, `practice.confidence`, `study.interleave` na `meta`, tudo ou nada (como `StudySettingsRules`) |
| `QuestionViews` | transforma o item em `QuestionView` (sem gabarito) ou em `Feedback` (com gabarito, fonte e `pdfSource`) a partir do JSON do item |
| `PretestService` | elegíveis, `start` (UUID pelo `IdSource`), `answer` em `pretest_attempt`, `summary`, `history` |
| `NotebookService` | `entries`, `counts`, `createCard` (execução sintética por material, card aprovado, uma vez só) |
| `TopicService` | `list`, `rename`, `merge` (transação), `delete`; `cleanTopic` portado |
| `WorkspaceNames` | `normalize`: espaços reduzidos, vazio e mais de 80 recusados, chave única por NFKC e minúsculas (normalização por expect/actual: `java.text.Normalizer` no desktop e no Android) |
| `WorkspacesApi` | `create`, `rename`, `delete` sobre `app.db` e as pastas, com a regra de dois bancos |
| `IdSource` | porta do identificador novo (UUID); valor fixo nos testes |

### Portas e esquema

- **Leituras novas** no `WorkspaceStore`: `PracticeReads` (questões aprovadas filtradas, histórico de tentativas, contagens do dia, pendências), `NotebookReads` (cards com nota "Errei" no `review_log`, cards de origem de erro, tentativas erradas por questão) e `TopicReads` (tópicos com contagens por tipo).
- **Escritas novas** no `WorkspaceWriter` (dentro da transação): `insertAttempt`, `releaseAttempts`, `markSeen`, `releaseAbandoned`, `insertPretestAttempt`, `insertGenerationRun`, `insertItem`, `renameTopic`, `moveItems`, `deleteTopic`.
- **`AppWritableStore`**: `write { AppWriter }` com `insertWorkspace`, `renameWorkspace`, `deleteWorkspace` e a leitura de `nameKey` único, também com `BEGIN IMMEDIATE`.
- **`WorkspaceFolders`** (na `StoreFactory`): criar `workspaces/<uuid>/{workspace.db,files}` aplicando as migrações do TS, e apagar a pasta inteira; não há limpeza de órfãs.
- **Tabelas nos `.sq`:** `PretestAttempt` (nova), escritas em `Attempt`, `Item`, `GenerationRun`, `Topic` e `Workspace`.

```mermaid
erDiagram
  WORKSPACE ||--o{ ATTEMPT : "workspace.db"
  ITEM ||--o{ ATTEMPT : responde
  ITEM ||--o{ PRETEST_ATTEMPT : "rodada sem contar"
  ITEM }o--|| TOPIC : tema
  ITEM }o--|| GENERATION_RUN : "origem"
  ITEM ||--o{ ITEM : "origin_item_id (card do erro)"
  REVIEW_LOG }o--|| ITEM : nota
```

### Sequências críticas

```mermaid
sequenceDiagram
  participant UI
  participant PA as PracticeApi
  participant PR as PracticeService
  participant W as WorkspaceWriter
  UI->>PA: answer(item, alternativa, confiança)
  PA->>PR: validar (aprovada, alternativa, confiança)
  PR->>PR: releaseFor(modo, agora)
  PR->>W: insertAttempt(dia, releaseAt, seenAt) [transação]
  PA->>PA: se visto, monta o feedback; senão feedback=null
  PA-->>UI: attemptId, feedback?, releaseAt
  PA->>TimeEngines: activity(practice)
```

```mermaid
sequenceDiagram
  participant WA as WorkspacesApi
  participant WF as WorkspaceFolders
  participant AW as AppWritableStore
  WA->>WA: normalize(nome) e chave única
  WA->>WF: criar pasta e banco com as migrações
  WA->>AW: insertWorkspace [transação]
  alt falha no banco do registro
    WA->>WF: apagar a pasta recém-criada
  end
  Note over WA,AW: apagar: remover a linha primeiro, fechar sessão e motor de tempo, depois a pasta; se a pasta resistir, fica ignorada (sem limpeza de órfãs)
```

### Decisões

| ID | Decisão | Motivo |
|---|---|---|
| D-1 | A resposta só leva o feedback quando `seen`; `practice:answer` monta o feedback pela mesma leitura que `feedback()` | igual ao `handlers.ts` |
| D-2 | `workspaces` escreve só com a pasta marcada e sem escritor vivo, a mesma guarda do `FolderGuard` das escritas por workspace; senão `VALIDATION_ERROR` de somente leitura | ADR-2 da R2 |
| D-3 | Apagar fecha a sessão aberta e o motor de tempo do workspace antes de remover a pasta | evitar escrita em arquivo apagado |
| D-4 | Renomear atualiza o nome da sessão aberta (`WorkspaceSession`) | igual ao `registry.rename` |
| D-5 | O `IdSource` gera UUID sem hífens para a pasta e UUID comum para a rodada | formato do TS |
| D-6 | Normalização NFKC por `expect/actual` (JVM e Android usam o mesmo `java.text.Normalizer`) | o `commonMain` não tem normalização Unicode; a chave precisa bater com as já gravadas |

### Assumptions & open questions

- A16 (2.6): a chave de nome do TS (`normalize("NFKC").toLowerCase()`) e a do Kotlin (`Normalizer` + `lowercase()`) dão o mesmo resultado nos nomes da fixture — confirmed: no (cobrir com acentos e maiúsculas na fixture)

## 2.7 Units Generation

```mermaid
flowchart LR
  U1[UNIT-1 Contrato e fixtures] --> U2[UNIT-2 Prática]
  U1 --> U4[UNIT-4 Tópicos]
  U1 --> U5[UNIT-5 Workspaces]
  U2 --> U3[UNIT-3 Pré-teste e caderno]
  U2 --> U6[UNIT-6 Telas de prática]
  U3 --> U6
  U3 --> U7[UNIT-7 Telas de caderno, tópicos e workspaces]
  U4 --> U7
  U5 --> U7
  U6 --> U8[UNIT-8 CI e fechamento]
  U7 --> U8
```

| Unit | O que entrega | Depende de | Dono de | Definition of Done |
|---|---|---|---|---|
| UNIT-1 | DTOs e interfaces dos 24 canais; gerador de fixtures do TS (banco de exemplo com questões, tentativas, rodadas do pré-teste, erros, tópicos e registro) e os cenários de prática, pré-teste, caderno, tópicos e workspaces; repetição no Kotlin pelo `ScenarioReplay` estendido | R4 | FR-13, FR-14 | contrato decodifica os arquivos do TS; geração determinística em duas execuções; NFR-3, NFR-6 |
| UNIT-2 | Prática: fila, contagens, facetas, responder, política de feedback, abrir e liberar feedback, ajustes, atividade de tempo na fonte `practice` | UNIT-1 | FR-1, FR-2, FR-3, FR-4, FR-5 | cenários do TS repetidos (respostas e linhas); NFR-1 (10 mil questões), NFR-2, NFR-4, NFR-7 |
| UNIT-3 | Pré-teste (elegíveis, rodada, resposta, resumo, histórico) e caderno de erros (entradas, contagens, criar card) | UNIT-2 | FR-6, FR-7 | cenários repetidos; nada do pré-teste em `attempt`; card do erro uma vez só; NFR-2 |
| UNIT-4 | Tópicos: listar, renomear, mesclar, excluir | UNIT-1 | FR-8 | cenários repetidos; exclusão deixa itens sem tópico; mesclagem em transação; NFR-10 |
| UNIT-5 | Workspaces: criar (banco com as migrações), renomear e apagar, regra de nome, dois bancos, sem limpeza de órfãs | UNIT-1 | FR-9, FR-10 | esquema igual ao do TS; cenários repetidos; falha no meio desfaz; NFR-2, NFR-10 |
| UNIT-6 | Telas Praticar, Feedback pendente e Pré-teste, com estados e dica de teclado só no desktop; registro de atividade de prática | UNIT-2, UNIT-3 | FR-11 | testes de interface; capturas desktop e emulador; **aprovação visual do autor**; NFR-8 |
| UNIT-7 | Telas Caderno, Tópicos (em Estatísticas) e criar, renomear e apagar workspace (digitando o nome); menu com seis itens | UNIT-3, UNIT-4, UNIT-5 | FR-12, US-6 | testes de interface por tela e estado; capturas; **aprovação visual do autor**; NFR-8, NFR-10 |
| UNIT-8 | CI com as novas fixtures e o `reopen.ts` estendido; matriz de paridade (áreas 1, 8 e 9) e README; manifesto sem rede; fechamento | UNIT-6, UNIT-7 | FR-15, FR-16, US-7, US-8 | `actionlint` e os comandos locais; execução verde na CI depois do push; tablet real fica pendência humana |

**Dono das histórias.** US-1: UNIT-2 (a tela em UNIT-6); US-2 e US-3: UNIT-3; US-4: UNIT-4; US-5: UNIT-5; US-6: UNIT-7; US-7 e US-8: UNIT-8.

**Bolts.** BOLT-1: UNIT-1 e UNIT-2 (o núcleo da prática provado contra o TS). BOLT-2: UNIT-3, UNIT-4 e UNIT-5 (as demais áreas do núcleo). BOLT-3: UNIT-6 e UNIT-7 (as telas, com a aprovação visual do autor em cada uma). BOLT-4: UNIT-8.

**Riscos por Unit.** UNIT-2: a regra de liberação com relógio e fuso. UNIT-5: criar e apagar com dois bancos e arquivos. UNIT-1: o banco de exemplo precisa de questões com tentativas sem dados reais [mem: M-3].

### Assumptions & open questions

- A17 (2.7): o contrato (DTOs) fica no UNIT-1, junto das fixtures, porque os testes dos demais Units dependem dele — confirmed: yes (gate 2.7, 2026-11-30)
- A18 (2.7): aprovação visual do autor como gate nos UNIT-6 e UNIT-7 — confirmed: yes (gate 2.7, 2026-11-30)

## 2.8 Contract Design

Os DTOs espelham os esquemas `zod` de `src/core/contracts/channels.ts` (mesmos nomes de campo, `strict` nas entradas, nenhum `ErrorCode` novo: seguem os 31). Os que já existem (`StudyFilter`, `MixRequest`, `Facet`, `StudyFacets`, `WorkspaceInfo`, `WorkspaceOnlyInput`, `EmptyOutput`, imagens e `pdfSource` do card) são reaproveitados.

### Interfaces no `core`

| Interface | Métodos (canal) |
|---|---|
| `PracticeApi` | `next(PracticeNextInput)` → `PracticeNextOutput`; `answer(PracticeAnswerInput)` → `PracticeAnswerOutput`; `counts(PracticeCountsInput)` → `PracticeCounts`; `facets(WorkspaceOnlyInput)` → `StudyFacets`; `settings(WorkspaceOnlyInput)` → `PracticeSettingsPair`; `saveSettings(PracticeSaveSettingsInput)` → `PracticeSettingsInfo`; `pendingCount` → `PendingCount`; `openFeedback(OpenFeedbackInput)` → `OpenFeedbackOutput`; `releaseBlock(ReleaseBlockInput)` → `ReleaseBlockOutput`; `releaseAbandoned` → `ReleasedCount` |
| `PretestApi` | `start(PretestStartInput)` → `PretestRound`; `answer(PretestAnswerInput)` → `EmptyOutput`; `summary(PretestSummaryInput)` → `PretestSummary`; `history(PretestHistoryInput)` → `PretestHistory` |
| `NotebookApi` | `list(ErrorsListInput)` → `ErrorsList` (`entries`, `counts`, `topics`); `makeCard(MakeCardInput)` → `CardCreated` |
| `TopicsApi` | `list` → `TopicList`; `rename(TopicRenameInput)` → `TopicInfo`; `merge(TopicMergeInput)` → `TopicInfo`; `delete(TopicDeleteInput)` → `EmptyOutput` |
| `CoreApi` (acréscimos) | `practice`, `pretest`, `notebook`, `topics`; `createWorkspace(WorkspaceCreateInput)`, `renameWorkspace(WorkspaceRenameInput)`, `deleteWorkspace(WorkspaceDeleteInput)` |

### DTOs principais

| DTO | Campos |
|---|---|
| `QuestionView` | `id`, `statement`, `subtype`, `topic?`, `options: [QuestionOption(key, text)]`, `images?` |
| `PracticeQuestion` | `item: QuestionView`, `attempts`, `lastCorrect?` |
| `PracticeNextOutput` | `question?`, `counts: PracticeCounts`, `mixKey?` |
| `PracticeCounts` | `unseen`, `retry`, `answeredToday`, `correctToday`, `toPractice` |
| `PracticeAnswerInput` | `workspaceId`, `itemId`, `answer` (até 8), `seconds?` (0 a 86400), `confidence?` (1 a 3) |
| `PracticeAnswerOutput` | `attemptId`, `feedback?`, `releaseAt?` |
| `Feedback` | `attemptId`, `itemId`, `statement`, `correct`, `answer`, `correctKey`, `explanation`, `options: [(key, text, why)]`, `confidence?`, `answeredAt`, `sourceTitle`, `sourcePage?`, `quote`, `pdfSource`, `images?` |
| `PracticeSettingsInfo` | `feedback` (`immediate`, `block`, `next_day`), `confidence`, `interleave` |
| `PretestStartInput` / `PretestRound` | `workspaceId`, `materialId`, `count` / `roundId`, `questions`, `available` |
| `PretestSummary` / `PretestHistory` | `total`, `correct`, `entries` / `rounds: [(roundId, answeredAt, total, correct)]` |
| `ErrorEntry` | `itemId`, `front`, `imageCount?`, `topic?`, `sourceTitle`, `sourcePage?`, `fromQuestion`, `pdfSource`, `failures`, `lastErrorAt` |
| `TopicInfo` | `id`, `name`, `cards`, `questions` |
| `WorkspaceCreateInput`, `WorkspaceRenameInput`, `WorkspaceDeleteInput` | `name` (até 500) / `id`, `name` / `id` |

### Erros

| Situação | Código | Mensagem (igual à do TS) |
|---|---|---|
| Entrada fora do esquema ou regra | `VALIDATION_ERROR` | com `fields` quando o TS devolve |
| Workspace, item, tópico, material | `WORKSPACE_NOT_FOUND`, `ITEM_NOT_FOUND`, `TOPIC_NOT_FOUND`, `MATERIAL_NOT_FOUND` | as do TS |
| Gravar em pasta não marcada ou com escritor vivo | `VALIDATION_ERROR` (somente leitura) | a da R4 |
| Falha ao gravar no disco | `OPEN_FAILED` | a da R4 |

```mermaid
sequenceDiagram
  participant UI
  participant API as PracticeApi
  participant ST as Stores
  UI->>API: next(filter, redo, exclude, mix)
  API->>ST: questões aprovadas e histórico
  API-->>UI: question, counts, mixKey
  UI->>API: answer(item, alternativa, confiança)
  API->>ST: transação: insere tentativa
  API-->>UI: attemptId, feedback? (só se visto), releaseAt?
  UI->>API: releaseBlock(attemptIds)
  API->>ST: transação: libera e marca visto
  API-->>UI: entries
```

### Assumptions & open questions

- A19 (2.8): o `pdfSource` do `Feedback` e do `ErrorEntry` usa o mesmo DTO do card, preenchido do trecho como no TS — confirmed: yes (gate 2.8, 2026-11-30)
