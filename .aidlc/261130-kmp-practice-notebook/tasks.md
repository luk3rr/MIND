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

### UNIT-2 Prática   Status: not started

- [ ] T-2.1 Leituras `PracticeReads` e `.sq` de `Attempt`, `Item` e facetas de questão; `QuestionViews` com opções, imagens, fonte e `pdfSource` — FR-1, FR-13 — teste: a visão de cada questão da amostra igual à do TS
- [ ] T-2.2 `PracticeService.queue`, `next`, `counts` e `facets` (nunca vistas, erradas, redo, exclude, filtros, mistura) — FR-1 — teste: cenário `queue` do TS, passo a passo
- [ ] T-2.3 `PracticeSettingsRules` (leitura e gravação tudo ou nada) — FR-5 — teste: cenário `settings`, incluindo valores inválidos
- [ ] T-2.4 `FeedbackPolicy.releaseFor` e `PracticeService.answer` (validações, tentativa gravada em transação, dia de estudo no fuso) — FR-2, FR-3, NFR-2 — teste: cenário `answer` nos três modos, com virada do dia
- [ ] T-2.5 `feedback`, `openFeedback`, `pendingCount`, `releaseBlock` e `releaseAbandoned` — FR-4 — teste: cenário `feedback`, comparando respostas e linhas
- [ ] T-2.6 `PracticeApi` em `DefaultCoreApi` (somente leitura recusa gravar) e registro de atividade na fonte `practice` — FR-3, FR-2, US-1 — teste: sessão somente leitura e atividade no motor de tempo
- [ ] T-2.7 Medição com 10 mil questões (fila, próxima e responder) — NFR-1 — teste: tempos abaixo de 300 ms e 100 ms no desktop
- [ ] T-2.8 Testes de unidade para manter a cobertura do `core` — NFR-4 — teste: `koverVerify`

### UNIT-3 Pré-teste e caderno de erros   Status: not started

- [ ] T-3.1 Leituras e escritas de `pretest_attempt` (`PretestAttempt.sq`) — FR-6 — teste: tabela criada igual à do TS
- [ ] T-3.2 `PretestService`: elegíveis, `start` (com `IdSource`), `answer`, `summary`, `history` — FR-6, US-2 — teste: cenário `pretest`; nada entra em `attempt`
- [ ] T-3.3 `NotebookService`: `entries` e `counts` com as leituras novas — FR-7 — teste: cenário `notebook` (lista e contagens)
- [ ] T-3.4 `createCard`: execução sintética por material, card aprovado, uma vez só, validações — FR-7, US-3, NFR-2 — teste: cenário `notebook` (card criado, repetição, questão sem erro)
- [ ] T-3.5 `PretestApi` e `NotebookApi` em `DefaultCoreApi` — FR-6, FR-7 — teste: somente leitura recusa gravar
- [ ] T-3.6 Testes de unidade para a cobertura — NFR-4 — teste: `koverVerify`

### UNIT-4 Tópicos   Status: not started

- [ ] T-4.1 `TopicReads`, escritas (`renameTopic`, `moveItems`, `deleteTopic`) e `cleanTopic` — FR-8 — teste: nome limpo e limite de caracteres iguais ao TS
- [ ] T-4.2 `TopicService`: `list`, `rename`, `merge` em transação, `delete` com itens sem tópico — FR-8, US-4, NFR-10 — teste: cenário `topics`, inclusive nome repetido e tópico inexistente
- [ ] T-4.3 `TopicsApi` em `DefaultCoreApi` — FR-8 — teste: somente leitura recusa gravar
- [ ] T-4.4 Testes de unidade para a cobertura — NFR-4 — teste: `koverVerify`

### UNIT-5 Workspaces   Status: not started

- [ ] T-5.1 `WorkspaceNames.normalize` com a chave NFKC (`expect/actual`) — FR-9, D-6, A16 — teste: nomes com acento, maiúsculas, espaços e 80 caracteres iguais ao TS
- [ ] T-5.2 `AppWritableStore` (`insertWorkspace`, `renameWorkspace`, `deleteWorkspace`, chave única) com `BEGIN IMMEDIATE` — FR-9, NFR-2 — teste: transação desfeita em falha; hash do `app.db` original intacto
- [ ] T-5.3 `WorkspaceFolders`: criar `workspaces/<uuid>/{workspace.db,files}` aplicando as migrações do TS e apagar a pasta, por plataforma, e `IdSource` — FR-9, K-2, A5 — teste: o `sqlite_master` criado é igual ao do TS; o Electron abre o banco criado
- [ ] T-5.4 `WorkspacesApi`: criar (desfaz a pasta se o registro falha), renomear (atualiza a sessão aberta) e apagar (fecha sessão e motor de tempo, depois remove) — FR-9, US-5, D-2 a D-4 — teste: cenário `workspaces`, falha no meio, somente leitura
- [ ] T-5.5 Sem limpeza de órfãs — FR-10, K-5 — teste: pasta fora do registro continua depois de abrir
- [ ] T-5.6 Testes de unidade para a cobertura — NFR-4 — teste: `koverVerify`

### UNIT-6 Telas de prática   Status: not started

- [ ] T-6.1 `PraticarModel` e tela Praticar (questão, alternativas, confiança, anterior, pular, responder, respondida, registrada, fim do bloco) — FR-11, US-1 — teste: `compose.ui.test` por passo
- [ ] T-6.2 Ajustes das práticas e tela Feedback pendente — FR-11, US-1 — teste: salvar válido e inválido; liberar o pendente
- [ ] T-6.3 Pré-teste: diálogo de começo, rodada, resumo e histórico, a partir do material em Estatísticas — FR-11, US-2 — teste: fluxo completo com núcleo falso
- [ ] T-6.4 Atividade de prática no cronômetro ao responder e navegar — FR-11 — teste: o núcleo falso recebe a atividade da fonte `practice`
- [ ] T-6.5 Estados vazio, carregando, erro e somente leitura; dica de teclado só no desktop; atalhos A a D, Enter e 1 a 3 no desktop — FR-11, NFR-8 — teste: cada estado e a ausência da dica no tablet
- [ ] T-6.6 Evidência visual: desktop e emulador, tema escuro e claro; aprovação do autor — NFR-8 — teste: capturas e aprovação registrada

### UNIT-7 Telas de caderno, tópicos e workspaces   Status: not started

- [ ] T-7.1 Tela Caderno (filtro por tópico, virar card, refazer questões, estudar os cards) — FR-12, US-3 — teste: `compose.ui.test`
- [ ] T-7.2 Tópicos dentro de Estatísticas com os diálogos de renomear, mesclar e excluir — FR-12, US-4 — teste: confirmação e erro
- [ ] T-7.3 Gestão de workspaces: novo, renomear e excluir digitando o nome; menu com seis itens — FR-12, US-5, US-6, NFR-10 — teste: o botão só habilita com o nome certo; nome repetido mostra o erro
- [ ] T-7.4 Estados vazio, carregando, erro e somente leitura das telas — FR-12, NFR-8 — teste: cada estado
- [ ] T-7.5 Evidência visual: desktop e emulador, tema escuro e claro; aprovação do autor — NFR-8 — teste: capturas e aprovação registrada

### UNIT-8 CI e fechamento   Status: not started

- [ ] T-8.1 `kmp-ci.yml` cobrindo as novas fixtures e testes e o `reopen.ts` estendido — FR-15 — teste: `actionlint` e os mesmos comandos localmente
- [ ] T-8.2 Matriz de paridade (áreas 1, 8, 9 e tópicos da 6) e `kmp/README.md` atualizados — US-8 — teste: revisão do autor
- [ ] T-8.3 Manifesto do Android sem `INTERNET` e teste de que nenhuma tela nova usa rede — FR-16, US-7 — teste: o teste do manifesto da R4 segue verde
- [ ] T-8.4 Medições no tablet real quando chegar (NFR-1 e NFR-8) ou pendência humana registrada — X-3 — teste: números do autor ou pendência registrada
- [ ] T-8.5 Execução da CI depois do `git push` do autor — FR-15, X-2 — teste: execução verde ou ajustes registrados
