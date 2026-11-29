# Tarefas — kmp-practice-notebook

## 2.9 Delivery plan

### Comando de verificação (proposto; a aprovar no gate 2.9)

```bash
pnpm lint && pnpm format:check && pnpm typecheck && pnpm test --coverage \
  && (cd kmp && ./gradlew spotlessCheck detekt allTests koverVerify :androidApp:assembleDebug) \
  && pnpm exec tsx scripts/parity/reopen.ts kmp/build/reopen
```

- É o mesmo comando aprovado na R4: Electron e gerador de fixtures; Spotless, detekt, testes (desktop e host Android), Kover (80% no `core`) e APK; reabertura das cópias gravadas pelo Kotlin no núcleo TypeScript.
- O `reopen.ts` passa a conferir também as linhas das áreas novas (tentativas, pré-teste, tópicos, itens do caderno, registro de workspaces).
- Emulador (`make kmp-device-test`) e Windows (CI) ficam fora do comando; cada Unit que depende deles os roda à parte e registra o resultado. Rodo `spotlessApply` e `:data:compileAndroidDeviceTest` à parte.
- `pnpm` vive em `~/.local/share/pnpm/bin`; usar `nice -n 19`, `org.gradle.workers.max=4` e `pnpm test --maxWorkers=4`; emulador desligado nas verificações.

### Condições da entrega

- **Walking skeleton:** desligado; a base da R2 e da R4 existe. [state: walking_skeleton=off]
- **Ordem:** UNIT-1 a UNIT-8 em ordem numérica (design.md § 2.7). O risco que pode parar a intent (criar `workspace.db` com as migrações e a regra de dois bancos, K-2 e K-3) vem no UNIT-5; a regra do feedback, no UNIT-2.
- **Autonomia:** Units comuns sem checkpoint; falhas, mudanças de design e a aprovação visual dos UNIT-6 e UNIT-7 pedem o autor.
- **Commits:** atômicos, Conventional Commits em inglês; autorização do autor vale para esta intent inteira (explicar em palavras simples no chat antes de cada commit); nunca `git push` sem pedido.
- **Dados de teste:** só conteúdo fictício [mem: M-2, M-3]; testes que gravam ou apagam usam cópia temporária [mem: M-21].

### Dependências externas

| ID | Dependência | Quem | Necessária para |
|---|---|---|---|
| X-1 | Emulador `tablet` (AVD) | autor (instalado) | capturas dos UNIT-6 e UNIT-7 |
| X-2 | `git push` | autor | validar o UNIT-8 na CI |
| X-3 | Tablet real | autor (chega em alguns dias) | medir NFR-1 e NFR-8 no aparelho; pendência humana |

### Bolts

| Bolt | Units | Definition of Done | Risco |
|---|---|---|---|
| BOLT-1 | UNIT-1, UNIT-2 | Contrato e fixtures determinísticos; a prática repete os cenários do TS (respostas e linhas) e o Electron reabre as cópias | Médio: regra de liberação com relógio e fuso (K-1) |
| BOLT-2 | UNIT-3, UNIT-4, UNIT-5 | Pré-teste, caderno, tópicos e workspaces iguais ao TS; criar e apagar workspace seguros | Alto: dois bancos e arquivos, apagar (K-2, K-3, K-4) |
| BOLT-3 | UNIT-6, UNIT-7 | As telas novas no desktop e no emulador, offline, com aprovação visual do autor | Médio: layout e teclado só no desktop (K-6) |
| BOLT-4 | UNIT-8 | CI validada, matriz e README atualizados, retrospectiva | Baixo |

### Definition of Done de todo Unit

Testes do Unit verdes; Spotless e detekt sem violações e cabeçalho em todo arquivo novo (NFR-9); Kover acima do mínimo (NFR-4); dependências novas com licença compatível com AGPL-3.0 (NFR-5); fixtures e testes só com conteúdo fictício e sem rede (NFR-6); código comum sem APIs só de JVM (NFR-7); comando de verificação aprovado verde.

## Units e tarefas

### UNIT-1 Contrato e fixtures de paridade   Status: verified (2026-12-01, exit 0)

- [x] T-1.1 Banco de exemplo estendido no gerador (`scripts/parity/sample.ts` e `practice.ts`): questões aprovadas com tentativas certas e erradas, em três tópicos e dois materiais, rodadas de pré-teste, erros no `review_log` e um card de origem de erro, tudo fictício — FR-14, NFR-6 — teste: o gerador roda duas vezes com saída idêntica
- [x] T-1.2 Cenários de prática gravados dos handlers do TS (`fixtures/parity/practice/{queue,answer,feedback,settings}.json`): fila com filtros, redo, exclude e mistura; respostas nos três modos com relógio e fuso movidos; abrir e liberar feedback; ajustes inválidos — FR-14, FR-1 a FR-5 — teste: `tests/parity-fixtures.test.ts` confere frescor e determinismo
- [x] T-1.3 Cenários de pré-teste e caderno (`pretest.json`, `notebook.json`) com o UUID fixado pelo gerador — FR-14, FR-6, FR-7 — teste: idem
- [x] T-1.4 Cenários de tópicos e workspaces (`topics.json`, `workspaces.json`), incluindo nomes com acento e maiúsculas, nome repetido, apagar, e o esquema do `workspace.db` criado (`sqlite_master`) — FR-14, FR-8, FR-9 — teste: idem
- [x] T-1.5 DTOs e interfaces dos 24 canais no `core` (`PracticeApi`, `PretestApi`, `NotebookApi`, `TopicsApi`, métodos de workspace em `CoreApi`), com validação das entradas e sem `ErrorCode` novo — FR-13 — teste: decodificação de cada arquivo das fixtures e das entradas inválidas
- [x] T-1.6 `ScenarioReplay` e `ReplayRows` estendidos para os canais novos e as tabelas novas (inteiros e textos iguais, reais com tolerância 1e-9) — FR-14, NFR-3 — teste: o replay de um cenário vazio e a leitura das linhas das novas tabelas
- [x] T-1.7 `reopen.ts` estendido para conferir as tabelas novas das cópias gravadas — FR-15, US-8 — teste: roda sobre uma cópia com tentativa gravada

**Resumo do UNIT-1 (2026-12-01).** Comando aprovado completo, saída 0: Electron (lint com cabeçalhos em 557 arquivos, formato, tipos, 156 arquivos e 1743 testes) e `kmp/` (`spotlessCheck detekt allTests koverVerify :androidApp:assembleDebug` e `:data:compileAndroidDeviceTest`), mais `reopen.ts` com as duas cópias.

- **Fixtures novas** (`fixtures/parity/practice/{practice,pretest,notebook,topics,workspaces}.json` e o banco `fixtures/parity/db/practice`): gravadas pelos handlers reais do TS com relógio e fuso movidos, 150 passos entre respostas e recusas, cada um com as linhas que mudaram (`rows`). O banco de prática parte do de estudo e acrescenta 12 questões em 3 tópicos, um tópico vazio, um material sem questões, histórico de tentativas (certas, erradas, feedback pendente, liberado e futuro) e uma rodada de pré-teste. Os UUIDs aleatórios (rodada do pré-teste) são trocados por identificadores fixos depois da gravação, então duas execuções dão arquivos idênticos.
- **Contrato Kotlin:** `PracticeDtos.kt` e `ManageDtos.kt` com os DTOs dos 24 canais e as interfaces `PracticeApi`, `PretestApi`, `NotebookApi` e `TopicsApi` (`PracticeApi.kt`); nenhum `ErrorCode` novo. `ParityFixturesTest` decodifica os 23 arquivos novos de `contract/` (os válidos passam, os inválidos dão `VALIDATION_ERROR`).
- **Replay:** `ReplayRows` e `PracticeRows` leem as linhas dos tipos novos (e passam a ler números reais); `PracticeFixturesTest` confere o banco e os arquivos de cenário. Os canais novos só entram em `IMPLEMENTED` nos Units seguintes.
- **Reabertura:** `reopen.ts` confere também tentativas, respostas do pré-teste, tópicos, cards do caderno e o registro de workspaces, quando o `expected.json` os lista.
- **Desvios:** (1) as interfaces ainda não estão no `CoreApi`; cada Unit as liga quando implementa (evita stubs); (2) o `ScenarioReplay.rows` passou a receber a pasta de dados inteira (o registro de workspaces fica em `app.db`).
- **Achado para o UNIT-2:** `practice:next` omite `images` quando não há; `Feedback.pdfSource` vem com `null` explícito. Se o replay acusar diferença de chaves, tratar `null` e ausente como iguais só nos campos opcionais.

### UNIT-2 Prática   Status: verified (2026-12-01, exit 0)

- [x] T-2.1 Leituras `PracticeReads` e `.sq` de `Attempt`, `Item` e facetas de questão; `QuestionViews` com opções, imagens, fonte e `pdfSource` — FR-1, FR-13 — teste: a visão de cada questão da amostra igual à do TS
- [x] T-2.2 `PracticeService.queue`, `next`, `counts` e `facets` (nunca vistas, erradas, redo, exclude, filtros, mistura) — FR-1 — teste: cenário `queue` do TS, passo a passo
- [x] T-2.3 `PracticeSettingsRules` (leitura e gravação tudo ou nada) — FR-5 — teste: cenário `settings`, incluindo valores inválidos
- [x] T-2.4 `FeedbackPolicy.releaseFor` e `PracticeService.answer` (validações, tentativa gravada em transação, dia de estudo no fuso) — FR-2, FR-3, NFR-2 — teste: cenário `answer` nos três modos, com virada do dia
- [x] T-2.5 `feedback`, `openFeedback`, `pendingCount`, `releaseBlock` e `releaseAbandoned` — FR-4 — teste: cenário `feedback`, comparando respostas e linhas
- [x] T-2.6 `PracticeApi` em `DefaultCoreApi` (somente leitura recusa gravar) e registro de atividade na fonte `practice` — FR-3, FR-2, US-1 — teste: sessão somente leitura e atividade no motor de tempo
- [x] T-2.7 Medição com 10 mil questões (fila, próxima e responder) — NFR-1 — teste: tempos abaixo de 300 ms e 100 ms no desktop
- [x] T-2.8 Testes de unidade para manter a cobertura do `core` — NFR-4 — teste: `koverVerify`

**Resumo do UNIT-2 (2026-12-01).** Comando aprovado completo, saída 0 (Electron: lint com cabeçalhos em 566 arquivos, formato, tipos, 1743 testes; `kmp/`: Spotless, detekt, `allTests`, Kover, APK, testes instrumentados compilados; `reopen.ts` com três cópias, uma delas gravada pela prática).

- **O Kotlin repete o TypeScript:** os três cenários de prática (`queue`: 28 passos com filtros, redo, exclusão e mistura por tópico e por material; `answer`: 31 passos nos três modos de feedback, com virada do dia no fuso 180; `settings`) saem iguais, nas respostas e nas linhas gravadas em `attempt` e `meta`. O Electron abre a cópia gravada (`practice-answer`) e confere as tentativas.
- **Código novo em `core`:** `PracticeReads` e `AttemptWriter` (portas), `FeedbackRelease.kt` (`releaseFor`), `PracticeSettingsRules`, `QuestionViews` (pergunta sem gabarito, feedback com fonte, imagens só do enunciado e das alternativas antes de responder), `PracticeService` e `PracticeApiImpl`; `CoreApi.practice`.
- **Código novo em `data`:** consultas SQL (`practiceQuestions`, `history`, `itemDetail`, `byIds`, `pendingIds`, liberar e marcar visto), `SqlPracticeReads` e `SqlAttemptWriter`; as facetas passaram a aceitar o tipo (`card` ou `question`).
- **Medição (NFR-1), 10 mil questões, 6 mil respondidas:** próxima 23 ms, com redo 19 ms, misturada 20 ms, contagens 9 ms, responder menos de 1 ms (limites 300 e 100 ms).
- **Testes novos:** 14 em `PracticeApiTest` (fila, mistura, filtros, contagens do dia, recusas, confiança, três modos, fonte do PDF, atividade na fonte `practice`), 3 de replay, 1 de desempenho, mais as fakes em memória.
- **Desvios:** (1) `JsonCompare` e a comparação de linhas passaram a tratar `null` e campo ausente como iguais e a comparar reais com tolerância (o TS omite `images` quando não há, e `seconds` real vira inteiro no JSON); (2) a porta `AttemptWriter` foi separada de `WorkspaceWriter` para respeitar o limite de funções do detekt; (3) `CoreApi.practice` obrigou as fakes de UI a ganhar um `NoPractice`.
- **Achado para o UNIT-6:** o registro de atividade da prática é chamado pela tela (`time.activity` na fonte `practice`), como no Electron; o núcleo já aceita a fonte.

### UNIT-3 Pré-teste e caderno de erros   Status: verified (2026-12-01, exit 0)

- [x] T-3.1 Leituras e escritas de `pretest_attempt` (`PretestAttempt.sq`) — FR-6 — teste: tabela criada igual à do TS
- [x] T-3.2 `PretestService`: elegíveis, `start` (com `IdSource`), `answer`, `summary`, `history` — FR-6, US-2 — teste: cenário `pretest`; nada entra em `attempt`
- [x] T-3.3 `NotebookService`: `entries` e `counts` com as leituras novas — FR-7 — teste: cenário `notebook` (lista e contagens)
- [x] T-3.4 `createCard`: execução sintética por material, card aprovado, uma vez só, validações — FR-7, US-3, NFR-2 — teste: cenário `notebook` (card criado, repetição, questão sem erro)
- [x] T-3.5 `PretestApi` e `NotebookApi` em `DefaultCoreApi` — FR-6, FR-7 — teste: somente leitura recusa gravar
- [x] T-3.6 Testes de unidade para a cobertura — NFR-4 — teste: `koverVerify`

**Resumo do UNIT-3 (2026-12-01).** Comando aprovado completo, saída 0 (Electron: lint com cabeçalhos em 573 arquivos, formato, tipos, 1743 testes; `kmp/`: Spotless, detekt, `allTests`, Kover, APK, testes instrumentados compilados; `reopen.ts` com quatro cópias, duas das áreas novas).

- **O Kotlin repete o TypeScript:** os cenários `pretest` (16 passos: limites, rodada, respostas, resumo, histórico, ordem das perguntadas por último) e `notebook` (lista por tópico, recusas, card de questão errada, repetição, três materiais e uma questão `certo_errado`) saem iguais, nas respostas e nas linhas, inclusive o JSON do card byte a byte (`payload_json`) e a execução sintética do caderno. Nada do pré-teste entra em `attempt`. O Electron abre a cópia com os cards do caderno (`notebook-cards`).
- **Código novo em `core`:** `PretestService`, `NotebookService` e `NotebookCards` (texto e imagens do card), portas `PretestReads`, `NotebookReads`, `TopicReads`, `PretestWriter`, `NotebookWriter`, a porta `IdSource` (`RandomIds` com `kotlin.uuid`) e `CoreApi.pretest` e `CoreApi.notebook`.
- **Código novo em `data`:** `PretestAttempt.sq` (tabela e consultas), `Notebook.sq`, listagem de tópicos em `Topic.sq` e as implementações `SqlPretestReads`, `SqlNotebookReads`, `SqlTopicReads` e os escritores.
- **Testes novos:** 7 em `PretestAndNotebookTest` (rodada, recusas, respostas, resumo e histórico, card com imagens, `certo_errado`, lista ordenada e contagens) e 2 de replay.
- **Desvios:** (1) o fixture ganhou uma questão `certo_errado` (id 87) e imagens na questão 4, para cobrir os ramos do card; os cenários do UNIT-2 foram regravados junto; (2) o `errors:list` já usa a lista de tópicos (`TopicReads.topicList`), então ela nasceu aqui e o UNIT-4 só soma renomear, mesclar e excluir; (3) o UUID da rodada que vem no banco de exemplo (`1111…`) não é trocado pelo `stabilize`, só os gerados na hora; (4) `ScenarioReplay` ganhou `@Suppress("TooManyFunctions")`, como o `TimeEngine`.
- **Achado para o UNIT-6:** `pretest:start` só funciona com um `materialId`; a tela do pré-teste parte do progresso de um material em Estatísticas, que o `stats:materials` já devolve.

### UNIT-4 Tópicos   Status: verified (2026-12-01, exit 0)

- [x] T-4.1 `TopicReads`, escritas (`renameTopic`, `moveItems`, `deleteTopic`) e `cleanTopic` — FR-8 — teste: nome limpo e limite de caracteres iguais ao TS
- [x] T-4.2 `TopicService`: `list`, `rename`, `merge` em transação, `delete` com itens sem tópico — FR-8, US-4, NFR-10 — teste: cenário `topics`, inclusive nome repetido e tópico inexistente
- [x] T-4.3 `TopicsApi` em `DefaultCoreApi` — FR-8 — teste: somente leitura recusa gravar
- [x] T-4.4 Testes de unidade para a cobertura — NFR-4 — teste: `koverVerify`

**Resumo do UNIT-4 (2026-12-01).** Comando aprovado completo, saída 0 (Electron: lint com cabeçalhos em 577 arquivos, formato, tipos, 1743 testes; `kmp/`: Spotless, detekt, `allTests`, Kover, APK, testes instrumentados compilados; `reopen.ts` com cinco cópias, uma com os tópicos).

- **O Kotlin repete o TypeScript:** o cenário `topics` (15 passos: nome vazio, nome em uso com outras letras, tópico inexistente, espaços colapsados, nome longo cortado em 80, mesclar em si mesmo, mesclar com tópico inexistente, mesclar, excluir com itens e excluir vazio) sai igual, nas respostas e nas linhas (`topic` e itens por tópico). Excluir deixa `topic_id` nulo pelo `ON DELETE SET NULL` do arquivo do banco (chaves estrangeiras ligadas pelo driver); o Electron reabre a cópia (`topics-run`).
- **Código novo:** `TopicService` e `TopicsApiImpl` (`CoreApi.topics`), `TopicWriter` e `topicNameTaken` nas portas, `JsText.collapseSpaces` (o `\s` do JavaScript, que o UNIT-5 reaproveita nos nomes de workspace), consultas em `Topic.sq` e `SqlTopicWriter`.
- **Testes novos:** 5 em `TopicsApiTest` e 1 de replay.
- **Desvios:** a lista de tópicos já existia desde o UNIT-3; este Unit só soma renomear, mesclar e excluir. A comparação do nome usa `lowercase()` no valor e `lower()` do SQLite na coluna, como o TypeScript (`toLowerCase` no valor).

### UNIT-5 Workspaces   Status: verified (2026-12-01, exit 0)

- [x] T-5.1 `WorkspaceNames.normalize` com a chave NFKC (`expect/actual`) — FR-9, D-6, A16 — teste: nomes com acento, maiúsculas, espaços e 80 caracteres iguais ao TS
- [x] T-5.2 `AppWritableStore` (`insertWorkspace`, `renameWorkspace`, `deleteWorkspace`, chave única) com `BEGIN IMMEDIATE` — FR-9, NFR-2 — teste: transação desfeita em falha; hash do `app.db` original intacto
- [x] T-5.3 `WorkspaceFolders`: criar `workspaces/<uuid>/{workspace.db,files}` aplicando as migrações do TS e apagar a pasta, por plataforma, e `IdSource` — FR-9, K-2, A5 — teste: o `sqlite_master` criado é igual ao do TS; o Electron abre o banco criado
- [x] T-5.4 `WorkspacesApi`: criar (desfaz a pasta se o registro falha), renomear (atualiza a sessão aberta) e apagar (fecha sessão e motor de tempo, depois remove) — FR-9, US-5, D-2 a D-4 — teste: cenário `workspaces`, falha no meio, somente leitura
- [x] T-5.5 Sem limpeza de órfãs — FR-10, K-5 — teste: pasta fora do registro continua depois de abrir
- [x] T-5.6 Testes de unidade para a cobertura — NFR-4 — teste: `koverVerify`

**Resumo do UNIT-5 (2026-12-01).** Comando aprovado completo, saída 0 (Electron: lint com cabeçalhos em 582 arquivos, formato, tipos, 1743 testes; `kmp/`: Spotless, detekt, `allTests`, Kover, APK, testes instrumentados compilados; `reopen.ts` com seis cópias, uma com o registro e os bancos criados pelo Kotlin). Uma rodada do Vitest teve 1 teste de interface falho sob carga; a repetição passou (1743 de 1743), como já acontecia com esses testes em máquina ocupada.

- **A prova principal (K-2, A5):** o Kotlin cria um `workspace.db` novo a partir das migrações do TypeScript e o esquema sai igual ao que o núcleo TS cria (`sqlite_master`, ids em `_migrations`, pasta `files`); o Electron abre os bancos que o Kotlin criou (`workspaces-run`, com verificação de integridade de cada workspace do registro).
- **O Kotlin repete o TypeScript:** o cenário `workspaces` (17 passos: nome com espaços, mesmo nome em maiúsculas, sem acento, vazio, 81, 501 e 80 caracteres, largura total contra letras comuns, renomear para nome de outro e para o mesmo com outras letras, id inexistente, apagar) sai igual nas respostas e no registro (`name_key` por NFKC, ordem da lista por chave).
- **Segurança:** só grava com a pasta marcada e sem escritor vivo; criar desfaz a pasta se o registro falha e o banco, se a pasta falha; apagar tira a linha, fecha a sessão e o cronômetro e só então remove a pasta (se ela resistir, a exclusão vale mesmo assim); pastas fora do registro nunca são apagadas (A6).
- **Código novo:** `core`: `WorkspacesApi` (`CoreApi.workspaces`), `WorkspaceRegistry`, `WorkspaceNames` (`TextNormalizer`), `AppWritableStore`/`AppWriter`/`RegistryFiles` nas portas, `IdSource` na pasta do workspace, `JsText.collapseSpaces`; `data`: `SqlWritableAppStore`, criação do banco com `MigrationRunner` e `GeneratedMigrations`, funções por plataforma (`createDirectories`, `deleteRecursively`, `nfkc` com `java.text.Normalizer`). A lista de workspaces passou a sair por `name_key` (como o TS), não por id.
- **Testes novos:** 7 em `WorkspacesApiTest`, 5 em `WorkspaceFilesTest` (arquivos reais: pasta, banco, órfã, falha de pasta, transação do registro) e 1 de replay.
- **Desvios:** (1) as operações ficaram em `CoreApi.workspaces` (interface `WorkspacesApi`) e não como três métodos soltos de `CoreApi`, por causa do limite de funções do detekt; (2) o `reopen.ts` confere que cada workspace do registro abre e está íntegro, sem exigir a pasta `files` (a cópia do banco de exemplo não a tem); (3) `ScenarioReplay` ganhou um terceiro bloco de canais (`manageChannel`).

### UNIT-6 Telas de prática   Status: verified, aprovação visual do autor (2026-12-02)

- [x] T-6.1 `PraticarModel` e tela Praticar (questão, alternativas, confiança, anterior, pular, responder, respondida, registrada, fim do bloco) — FR-11, US-1 — teste: `compose.ui.test` por passo
- [x] T-6.2 Ajustes das práticas e tela Feedback pendente — FR-11, US-1 — teste: salvar válido e inválido; liberar o pendente
- [x] T-6.3 Pré-teste: diálogo de começo, rodada, resumo e histórico, a partir do material em Estatísticas — FR-11, US-2 — teste: fluxo completo com núcleo falso
- [x] T-6.4 Atividade de prática no cronômetro ao responder e navegar — FR-11 — teste: o núcleo falso recebe a atividade da fonte `practice`
- [x] T-6.5 Estados vazio, carregando, erro e somente leitura; dica de teclado só no desktop; atalhos A a D, Enter e 1 a 3 no desktop — FR-11, NFR-8 — teste: cada estado e a ausência da dica no tablet
- [x] T-6.6 Evidência visual: desktop e emulador, tema escuro e claro; aprovação do autor — NFR-8 — teste: capturas e aprovação registrada

**Resumo do UNIT-6 (2026-12-02), aguardando a aprovação visual (T-6.6).** Comando aprovado completo, saída 0 (Electron: lint com cabeçalhos em 594 arquivos, formato, tipos, 1743 testes; `kmp/`: Spotless, detekt, `allTests` com 57 testes de interface, Kover, APK, testes instrumentados compilados; `reopen.ts` com seis cópias).

- **Telas novas:** Praticar (questão, alternativas, confiança, anterior, pular, responder, correção, aviso de feedback registrado, fim do bloco, "Voltar às puladas", "Refazer certas", ajustes das práticas), Feedback pendente, Pré-teste (escolher quantas, rodada, resumo, histórico) a partir do progresso de cada material em Estatísticas, e o aviso de feedback pendente em Hoje; o menu tem a seção Praticar.
- **Atividade:** cada questão mostrada e cada resposta registram atividade de prática no cronômetro.
- **Teclado só no desktop (M-22):** A a D escolhem, Enter responde, 1 a 3 marcam a confiança, setas passam; a dica só aparece no desktop e no tablet todo botão existe.
- **Código novo (`ui`):** `PraticarModel`, `PendenteModel`, `PretestModel`, `ShellModels` (modelos e sub-telas fora do layout), `PraticarScreen`, `PendenteScreen`, `PretestScreen`, `PracticeSettingsDialog`, `QuestionCard` (corpo da questão, confiança e correção).
- **Testes:** 17 de interface novos (praticar nos três modos, confiança, ajustes, pular e voltar, falha ao gravar, teclado, tablet sem dica, somente leitura, atividade, pendente, pré-teste completo).
- **Capturas:** `screenshots/unit6-*.png` (desktop escuro: pergunta, respondida, ajustes, registrada, fim do bloco, pendente, pré-teste em três passos) e `unit6-android-*.png` (tablet claro).
- **Desvios:** (1) sem seleção de filtro de tópico ou material na tela (o núcleo aceita); entra como BL-25; (2) imagens da questão aparecem só como aviso, como no resto do app novo; (3) o botão de imagem da questão e o histórico do pré-teste a partir de Hoje não existem; (4) `PraticarModel` tem `@Suppress("TooManyFunctions")` por ser um estado com uma função por ação.

### UNIT-7 Telas de caderno, tópicos e workspaces   Status: verified, aprovação visual do autor (2026-12-02)

- [x] T-7.1 Tela Caderno (filtro por tópico, virar card, refazer questões, estudar os cards) — FR-12, US-3 — teste: `compose.ui.test`
- [x] T-7.2 Tópicos dentro de Estatísticas com os diálogos de renomear, mesclar e excluir — FR-12, US-4 — teste: confirmação e erro
- [x] T-7.3 Gestão de workspaces: novo, renomear e excluir digitando o nome; menu com seis itens — FR-12, US-5, US-6, NFR-10 — teste: o botão só habilita com o nome certo; nome repetido mostra o erro
- [x] T-7.4 Estados vazio, carregando, erro e somente leitura das telas — FR-12, NFR-8 — teste: cada estado
- [x] T-7.5 Evidência visual: desktop e emulador, tema escuro e claro; aprovação do autor — NFR-8 — teste: capturas e aprovação registrada

**Resumo do UNIT-7 (2026-12-02), aguardando a aprovação visual (T-7.5).** Comando aprovado completo, saída 0 (Electron: lint com cabeçalhos em 601 arquivos, formato, tipos, 1743 testes; `kmp/`: Spotless, detekt, `allTests` com 72 testes de interface, Kover, APK, testes instrumentados compilados; `reopen.ts` com seis cópias).

- **Telas novas:** Caderno de erros (contagens, filtro por tópico, lista com tópico, erros e origem, "Refazer questões que errei (N)" que abre Praticar já com "Refazer certas" ligado, e "Estudar os cards do caderno"); Tópicos dentro de Estatísticas (renomear, mesclar e excluir com diálogos, nome em uso explica que é para mesclar); gestão de workspaces (lista com Abrir, Renomear e Excluir, "Novo workspace", excluir só habilita depois de digitar o nome, erros do núcleo no diálogo); botão "‹ Workspaces" dentro do workspace para voltar à lista; menu com seis itens.
- **Virar card:** o botão fica na correção de uma resposta errada em Praticar (é onde a questão está), não na lista do caderno; o caderno lista os cards que já existem. Diferença do mockup de 2.5, a confirmar na aprovação.
- **Código novo (`ui`):** `CadernoModel`, `CadernoScreen`, `TopicsModel`, `TopicosCard`, `WorkspacesScreen`, ligações em `ShellModels`, `MindShell`, `AppModel` (criar, renomear, excluir, voltar à lista), `PraticarModel.makeCard` e `enableRedo`.
- **Testes:** 12 de interface novos em `NotebookAndTopicsScreensTest` e `WorkspacesScreenTest` (lista e filtro, vazio, refazer, estudar, virar card uma vez, renomear, mesclar e excluir tópico, nome em uso, somente leitura, criar, nome repetido, renomear, excluir com nome digitado, pasta sem marca, vazio, voltar à lista); a abertura do workspace nos testes passou a usar o botão "Abrir".
- **Capturas:** `screenshots/unit7-*.png` (desktop escuro: novo workspace, excluir workspace, caderno, tópicos, mesclar) e `unit7-android-*.png` (tablet claro: workspaces e caderno).
- **Desvios:** (1) "Virar card" na correção, não no caderno; (2) em pasta ainda não marcada, os botões de criar, renomear e excluir workspace ficam ativos e o núcleo recusa com o aviso de sempre dentro do diálogo (a tela de workspaces não sabe se a pasta é gravável antes de abrir um workspace); (3) `AppModel` com `@Suppress("TooManyFunctions")`.

### UNIT-8 CI e fechamento   Status: partial, T-8.4 e T-8.5 pendentes do autor (tablet e `git push`)

- [x] T-8.1 `kmp-ci.yml` cobrindo as novas fixtures e testes e o `reopen.ts` estendido — FR-15 — teste: `actionlint` e os mesmos comandos localmente
- [x] T-8.2 Matriz de paridade (áreas 1, 8, 9 e tópicos da 6) e `kmp/README.md` atualizados — US-8 — teste: revisão do autor
- [x] T-8.3 Manifesto do Android sem `INTERNET` e teste de que nenhuma tela nova usa rede — FR-16, US-7 — teste: o teste do manifesto da R4 segue verde
- [ ] T-8.4 Medições no tablet real quando chegar (NFR-1 e NFR-8) ou pendência humana registrada — X-3 — teste: números do autor ou pendência registrada
- [ ] T-8.5 Execução da CI depois do `git push` do autor — FR-15, X-2 — teste: execução verde ou ajustes registrados

**Resumo do UNIT-8 (2026-12-02).** A `kmp-ci.yml` não precisou mudar: os testes novos, as fixtures novas (filtro de caminhos) e o `reopen.ts` estendido já rodam nos jobs existentes. Matriz de paridade (áreas 1, 6, 8 e 9) e README atualizados; manifesto do Android segue sem `INTERNET`. Falta a CI rodar depois do push (T-8.5) e a medição no tablet (T-8.4).

