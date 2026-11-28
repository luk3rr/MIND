# Tasks — kmp-study-core-ui

## 2.9 Delivery plan

### Comando de verificação (aprovado pelo autor em 2026-11-29)

```bash
pnpm lint && pnpm format:check && pnpm typecheck && pnpm test --coverage \
  && (cd kmp && ./gradlew spotlessCheck detekt allTests koverVerify :androidApp:assembleDebug) \
  && pnpm exec tsx scripts/parity/reopen.ts kmp/build/reopen
```

- A primeira parte é a verificação do Electron e do gerador de fixtures (o teste `tests/parity-fixtures.test.ts` confere que as fixtures estão frescas e determinísticas).
- A segunda parte é a do `kmp/`: Spotless, detekt, todos os testes (desktop e host Android), Kover (80% de linhas no `core`) e o APK de depuração.
- A terceira (`scripts/parity/reopen.ts`) faz o núcleo TypeScript abrir as cópias que o Kotlin gravou durante os testes (`kmp/build/reopen`) e comparar o conteúdo. Ela só passa a valer depois do UNIT-1.
- Testes instrumentados no emulador (`make kmp-device-test`) e o Windows (pela CI) ficam fora do comando; cada Unit que depende deles os roda à parte e registra o resultado.
- `pnpm` vive em `~/.local/share/pnpm/bin`.

### Condições da entrega

- **Walking skeleton:** desligado; a fundação da R2 existe. [state: walking_skeleton=off]
- **Ordem:** UNIT-1 a UNIT-9 em ordem numérica (design.md § 2.7). O risco que pode parar a intent (o banco gravado abrir no Electron, K-1) vem no UNIT-1.
- **Se um risco reprovar** (A5): para o Unit, registra o motivo na ADR-1 e pergunta ao autor antes de seguir.
- **Commits** atômicos, sem `git push` até o fim, salvo pedido [mem: M-7]; Conventional Commits em inglês [mem: M-8]; cada commit só com a autorização do autor.
- **Dados de teste:** só conteúdo fictício (M-2); testes que gravam usam cópia temporária.
- **Dados reais:** nenhum teste nem fixture usa dados reais do autor; eles ficam numa cópia fora do repositório, só em execução manual (A3).

### Dependências externas

| ID | Dependência | Quem | Necessária para |
|---|---|---|---|
| X-1 | Emulador `tablet` (AVD) com Android 15 | autor (já instalado) | capturas e testes instrumentados dos UNIT-7 e UNIT-8 |
| X-2 | `git push` para a primeira execução da CI | autor | validar o UNIT-9 no GitHub |
| X-3 | Tablet real | autor (chega em alguns dias) | medir NFR-1 e NFR-8 no aparelho; fica como pendência humana |

### Bolts

| Bolt | Units | Definition of Done | Risco |
|---|---|---|---|
| BOLT-1 | UNIT-1, UNIT-2 | O Kotlin grava numa cópia e o núcleo TypeScript a abre; o contrato e as fixtures de paridade existem e são determinísticas | Alto: decide a intent (K-1, K-2) |
| BOLT-2 | UNIT-3, UNIT-4 | Estudar uma sessão por testes: avaliar, desfazer, fila e contagens iguais ao TypeScript; medição de 10 mil itens | Médio: paridade da fila e do fuso (K-3) |
| BOLT-3 | UNIT-5, UNIT-6 | Tempo e estatísticas iguais ao TypeScript | Médio: máquina de estados e ponto flutuante (K-4, K-5) |
| BOLT-4 | UNIT-7, UNIT-8 | As quatro telas no desktop e no emulador, offline, com aprovação visual do autor | Médio: layout adaptável e rede nas bibliotecas (K-6) |
| BOLT-5 | UNIT-9 | CI validada, matriz de paridade atualizada, retrospectiva | Baixo |

### Definition of Done de todo Unit

Testes do Unit verdes; Spotless e detekt sem violações e cabeçalho em todo arquivo novo (NFR-9); Kover acima do mínimo (NFR-4); dependências novas com licença compatível com AGPL-3.0 (NFR-5); fixtures e testes só com conteúdo fictício e sem rede (NFR-6); comando de verificação aprovado com saída 0; resumo do Unit escrito neste arquivo.

## Units e tarefas

### UNIT-1 Escrita segura e proteção da pasta   Status: verified (2026-11-30, exit 0)

- [x] T-1.1 Fábrica de armazenamento com abertura em leitura e escrita (`foreign_keys` ligado, WAL, `busy_timeout`), mantendo a leitura com `READONLY` por padrão — FR-2, ADR-1 — teste: abre uma cópia do banco de exemplo e confere os pragmas
- [x] T-1.2 Transação `BEGIN IMMEDIATE` por operação no driver, com desfazer em falha, e `Mutex` por workspace — FR-2, NFR-2, ADR-1, A17 — teste: duas escritas seguidas; uma falha no meio não deixa gravação parcial
- [x] T-1.3 `FolderGuard` no `core` (marcador `.mind-kmp-data`, estados "gravável" e "precisa de confirmação") e `claim`, com as funções de arquivo por plataforma — FR-1, US-5, ADR-2 — teste: pasta sem marcador, com marcador e depois de `claim`
- [x] T-1.4 Sessão do workspace com `readOnly` e o aviso `FOLDER_NOT_CLAIMED`; gravar numa sessão somente leitura falha com `VALIDATION_ERROR` e mensagem em pt-BR; `claimDataFolder` reabre com escrita — FR-1, US-5, A13 — teste: fluxo completo com lojas falsas
- [x] T-1.5 Teste de hash: nenhum byte do banco de exemplo original muda quando o app grava na cópia, incluindo `-wal` e `-shm` — NFR-2, US-5 — teste: hash antes e depois
- [x] T-1.6 Script `scripts/parity/reopen.ts`: abre cada cópia de `kmp/build/reopen` com o núcleo TypeScript e confere migrações, `PRAGMA integrity_check` e as linhas gravadas — FR-2, A5, A12 — teste: roda sobre uma cópia gravada pelo teste do T-1.1
- [x] T-1.7 Fixar nos testes do Kotlin a gravação das cópias em `kmp/build/reopen` (uma gravação de `card_state` e `review_log` de exemplo) — FR-2 — teste: o `reopen.ts` passa depois do Gradle
- [x] T-1.8 Registrar o resultado na ADR-1 (a reabertura funcionou ou não) e decidir seguir ou parar a intent — FR-2, A5, K-1 — teste: decisão registrada no resumo do Unit

**Resumo do UNIT-1 (2026-11-30).** Comando aprovado completo, saída 0: Electron (lint com cabeçalhos em 488 arquivos, formato, tipos, 156 arquivos de teste e 1690 testes) e `kmp/` (`spotlessCheck detekt allTests koverVerify :androidApp:assembleDebug`), mais `reopen.ts` com "ok" na cópia gravada. Testes instrumentados no emulador: 7 de 7 verdes, incluindo o novo de escrita.

- **Prova principal (A5, K-1): o núcleo TypeScript abre o banco gravado pelo Kotlin.** O Kotlin grava `card_state` e `review_log` numa cópia do banco de exemplo; `scripts/parity/reopen.ts` a abre com `openAppDatabase` e `openWorkspaceDatabase` (as funções do Electron, que reaplicam as migrações), confere `integrity_check`, `foreign_key_check` e que as linhas são as gravadas. A cópia ficou com WAL não consolidado e o Electron a leu sem erro.
- **Código novo em `core`:** `WritableWorkspaceStore` (`write` em transação), `WorkspaceWriter` (`saveCardState`, `addReview`), `ReviewLogRow`; `StoreFactory` ganha `openWritableWorkspace`, `folderMarkerText` e `writeFolderMarker`; `FolderGuard` com o marcador `.mind-kmp-data`; `OpenWorkspaces` (sessões abertas, extraído para o detekt); `CoreApi.claimDataFolder`; `DefaultCoreApi.writing`; o aviso `FOLDER_NOT_CLAIMED`.
- **Código novo em `data`:** `writableDriver` (`SQLITE_OPEN_READWRITE`, `busy_timeout`, `foreign_keys = ON`, `journal_mode = WAL`, `BEGIN IMMEDIATE`), `SqlWritableWorkspaceStore`, `Mutex` em todas as chamadas da loja, `ReviewLog.sq` e o `upsert` de `card_state`, `writeTextAtomically` por plataforma, dependência de `kotlinx-coroutines`.
- **Regra de segurança decidida:** gravável = pasta marcada **e** sem trava ativa de outro app. Uma pasta marcada com trava viva fica somente leitura com `WRITER_ACTIVE`.
- **Testes novos:** 9 em `DefaultCoreApiTest`, 7 em `WritableStoreTest` (sem marcador nada muda e não há `-wal` com conteúdo; transação desfeita em falha; chaves estrangeiras ligadas; WAL; quatro corrotinas gravando 100 linhas sem interferir; o original nunca é o gravado) e 1 no emulador; 4 testes do `reopen.ts` no Vitest (passa, falta estado, valor diferente, chave estrangeira quebrada).
- **Desvios:** (1) `ReviewLog.sq` e o `upsert` entraram aqui (para o T-1.7), não no T-3.3; (2) `OpenWorkspaces` foi extraída para o detekt (o 2.6 já a previa como componente); (3) `writing` é pública (os serviços dos próximos Units e os testes do `data` a usam); (4) a regra da trava viva acima não estava no plano.
- **Achados para os próximos Units:** abrir um banco WAL em leitura cria `-wal` e `-shm` vazios (já sabido); o `INSERT OR REPLACE` serve para `card_state` sem o `ON CONFLICT`; `reopen.ts` só olha as cópias de `kmp/build/reopen`, então cada Unit que grava ganha um caso lá.

### UNIT-2 Contrato e fixtures de paridade   Status: verified (2026-11-30, exit 0)

- [x] T-2.1 DTOs `@Serializable` dos 21 canais e as interfaces `StudyApi`, `TimeApi` e `StatsApi` no `core` — FR-13, ADR-5 — teste: decodificação de payloads válidos e `VALIDATION_ERROR` para inválidos
- [x] T-2.2 Cenários de fixtures em `scripts/parity` para avaliar e desfazer (`rate-undo.json`) com relógio e fuso fixos — FR-14, NFR-6, ADR-6 — teste: duas execuções do gerador dão arquivos idênticos, só com conteúdo fictício
- [x] T-2.3 Cenários de fila (`queue.json`): datas fixas, fusos, viradas às 4 h, `early`, `extraNew`, filtros e intercalação — FR-14 — teste: determinismo e frescor
- [x] T-2.4 Cenários de ajustes (`settings.json`) e de resumo — FR-14 — teste: idem
- [x] T-2.5 Cenários de tempo (`time.json`): sequências de eventos com o estado e as sessões depois de cada passo — FR-14 — teste: idem
- [x] T-2.6 Cenários de estatísticas (`stats.json`) com a tolerância declarada por campo — FR-14, NFR-3 — teste: idem
- [x] T-2.7 Payloads de entrada e saída por canal em `fixtures/parity/study/contract/` e o teste de decodificação de todos os campos no Kotlin — FR-13 — teste: `ParityFixturesTest` estendido
- [x] T-2.8 Teste de frescor das fixtures no Vitest estendido e o `fixtures/README.md` atualizado com como regenerar — FR-14, M-11 — teste: `tests/parity-fixtures.test.ts`

**Resumo do UNIT-2 (2026-11-30).** Comando aprovado completo, saída 0: Electron (lint com cabeçalhos em 491 arquivos, formato, tipos, 156 arquivos de teste e 1715 testes) e `kmp/` (`spotlessCheck detekt allTests koverVerify :androidApp:assembleDebug`), mais `reopen.ts` com "ok".

- **Fixtures novas (geradas pelo núcleo TypeScript, determinísticas: duas execuções dão os mesmos 21 arquivos):**
  - `db/study/`: workspace inventado feito com os handlers reais (36 cards em dois materiais e tópicos, 30 cards novos, 40 dias de revisões, 57 sessões de tempo, 78 respostas com confiança); o dia termina com cards aprendendo, vencidos, por vir e um aprendendo.
  - `study/`: 133 chamadas gravadas em 5 arquivos (`rate-undo`, `queue`, `settings`, `time`, `stats`), cada uma com instante, fuso, entrada e a resposta ou o erro reais, mais as linhas gravadas nos casos de escrita. Cobrem as viradas de dia às 4 h, três fusos, filtros, mistura, limite de novos, ajustes recusados e as transições do cronômetro.
  - `contract/`: 20 arquivos novos de canais e o `study-next` ampliado com os filtros e a mistura. As saídas válidas são respostas reais; os casos inválidos são confirmados contra os esquemas zod na geração.
- **Kotlin:** 27 DTOs em `StudyDtos.kt`, `TimeDtos.kt` e `StatsDtos.kt` (entradas validadas, enums para fonte, estado, motivo de pausa e foco), `StudyFilter` e `MixRequest` no `StudyNextInput`, e as interfaces `StudyApi`, `TimeApi`, `TimeReportApi` e `StatsApi`. O `ParityFixturesTest` decodifica todos os campos dos 21 canais: válidos aceitos, inválidos recusados com `VALIDATION_ERROR`.
- **Vitest:** `tests/parity-fixtures.test.ts` ganhou 5 testes (respostas aceitas pelos esquemas, todos os 21 canais exercitados, erros conhecidos, fila com todos os estados e contagens diferentes por fuso, hashes e esquema do banco de estudo); o teste de frescor já cobre a pasta nova.
- **Desvios:** (1) quatro interfaces em vez de três: o `TimeApi` teria 12 funções e o detekt limita a 11, então os relatórios saíram para o `TimeReportApi`; (2) `WorkspaceOnlyInput` e `EmptyOutput` genéricos para os canais que só levam o `workspaceId` ou não devolvem nada; (3) `core` expõe `kotlinx-coroutines` com `api` por causa do `Flow` de `time:changed`; (4) `finalize` do gerador da amostra passou a ser exportado; (5) o dia do workspace de estudo é montado com SQL em `card_state.due` para garantir cards vencidos e por vir no instante dos cenários.
- **Achados:** o workspace de exemplo da R2 só tinha 3 estados de card, fraco para fila e tempo, por isso o novo; `time:activity` é o registro de atividade, não o mapa das estatísticas; o `TimeService` tem um temporizador real de 5 s que só dispara se um cenário durar mais que isso (os cenários levam milissegundos); o `calibration.test.tsx` e outros testes de interface do Electron ficam instáveis quando o emulador está ligado (carga alta), por isso o comando aprovado é rodado com o emulador desligado.

### UNIT-3 Estudar: avaliar, desfazer e ajustes   Status: verified (2026-11-30, exit 0)

- [x] T-3.1 `Clock` e `TzOffset` no `core`, com adaptadores de desktop e Android — NFR-7, ADR-3 — teste: relógio fixo nos testes; adaptador devolve o fuso do aparelho
- [x] T-3.2 `StudyDay` (`studyDay` e `dayEnd` com rollover às 4 h) — FR-5, FR-8, ADR-3 — teste: vetores com datas, fusos e viradas
- [x] T-3.3 Leituras e escritas do armazenamento para `card_state` e `review_log` (consultas SQLDelight, tabela `review_log` nos `.sq`) — FR-3, FR-4 — teste: conferido com o esquema real
- [x] T-3.4 `ReviewService.rate`: validações do TypeScript, agendador FSRS da R2, `recordReview` em transação — FR-3 — teste: vetores `rate-undo.json`; item inexistente; item que não é card aprovado; falha no meio não grava
- [x] T-3.5 `ReviewService.undo`: restaura o estado anterior ou remove o estado do card novo, apaga a linha do registro; sem avaliações devolve nulo — FR-4 — teste: vetores do TypeScript
- [x] T-3.6 `StudySettings`: leitura da `meta` com padrões e validação dos limites; gravação — FR-6 — teste: casos dentro e fora dos limites; `ParityFixtures` de `settings.json`
- [x] T-3.7 `StudyApi.rate`, `undo` e `saveSettings` ligados ao `CoreApi`, com `Result` e mapeamento de erros — FR-3, FR-4, FR-6, FR-13 — teste: `DefaultCoreApiTest` estendido
- [x] T-3.8 Reabertura no Electron das cópias depois de `rate` e `undo` — FR-2 — teste: `reopen.ts` com as novas cópias

**Resumo do UNIT-3 (2026-11-30).** Comando aprovado completo, saída 0 (Electron: 156 arquivos e 1715 testes; `kmp/`: Spotless, detekt, todos os testes, Kover em 97,1% no agregado e 84,1% no `core`, APK; `reopen.ts` com "ok" nas duas cópias). Os testes instrumentais só foram compilados (o emulador está desligado para a verificação).

- **Prova principal: o Kotlin dá a mesma resposta e grava as mesmas linhas que o núcleo TypeScript.** O `StudyScenarioTest` reexecuta, sobre uma cópia do banco de estudo, os passos gravados em `rate-undo.json` (11 de histórico, 3 de virada do dia em UTC−3 e 1 de desfazer vazio) e os de `settings.study`: compara cada resposta, cada código e mensagem de erro e cada linha de `card_state` e `review_log` (inclusive o texto do `fsrs_json`, o `previous_state_json` e o `day`). Uma mutação (virada às 5 h em vez de 4 h) reprova o teste certo.
- **Código novo em `core`:** `Clock` e `TzOffset` (portas), `StudyDay` (`of` e `end`, virada às 4 h), `ReviewService` (`rate` e `undo` com as validações e as mensagens do TypeScript, uma transação cada), `StudySettingsRules` (padrões, leitura e gravação com os limites e os campos nomeados nos erros), `StudyApiImpl` (`rate`, `undo`, `saveSettings`; `today`, `next` e `summary` respondem "Ainda não disponível" até o UNIT-4), `CoreApi.study`, `DefaultCoreApi` com `tzOffset`.
- **Código novo em `data`:** consultas `selectLast`, `deleteById`, `restore`, `deleteByItem` e `upsert` de `meta`; o escritor ganhou `lastReview`, `restoreCardState`, `deleteCardState`, `deleteReview` e `saveMeta`; `systemTzOffset` por plataforma e `MindCore.open` com o fuso do aparelho.
- **Testes novos:** 5 em `StudyDayTest`, 11 em `ReviewServiceTest` (com um armazenamento em memória que desfaz a escrita em falha), 4 no `StudyScenarioTest`, 2 em `SystemTzTest`. A cópia do cenário da virada do dia fica em `kmp/build/reopen/rate-undo-boundary` e o núcleo TypeScript a abre (T-3.8).
- **Desvios:** (1) `ReviewLogRow` ganhou o `id` opcional; (2) `lastReview` está no escritor (a leitura e a remoção ficam na mesma transação); (3) `writing` foi movido para `OpenWorkspaces` e a `DefaultCoreApi` o repassa; (4) `CoreApi.study` é uma propriedade em vez de a `DefaultCoreApi` implementar `StudyApi` (a delegação por `by` não alcança o `OpenWorkspaces` criado no corpo); (5) o campo `itemIds` foi acrescentado às linhas gravadas nas fixtures para o teste saber quais itens consultar.
- **Achados:** `/*` dentro de um comentário KDoc (`study/*.json`) abre outro comentário em Kotlin e quebrou o ktlint; o Kover do `core` está em 84%, perto do mínimo de 80%, então cada Unit seguinte traz seus testes no `core`.

### UNIT-4 Fila e hoje   Status: verified (2026-11-30, exit 0)

- [x] T-4.1 Consultas da fila (aprendendo, revisões até o fim do dia, novos não vistos, novos já estudados no dia) e facetas — FR-5 — teste: bancos de exemplo
- [x] T-4.2 `QueueBuilder` com os limites de novos por dia, `early`, `extraNew` e filtros — FR-5 — teste: `queue.json`
- [x] T-4.3 `Interleave` (intercalação por tópico ou material, `afterKey`) — FR-5 — teste: `queue.json`
- [x] T-4.4 `StudyApi.today` e `next` (cartão, contagens, `waiting`, `mixKey`) reaproveitando `CardView` da R2 — FR-5, FR-13 — teste: os quatro cards de referência e `queue.json`
- [x] T-4.5 `TodaySummary` (`today:summary`, com `pendingFeedback` lido de `attempt`) — FR-7, A20 — teste: contagens do banco de exemplo
- [x] T-4.6 Medição de desempenho com 10 mil itens no desktop (fila e próximo card em 300 ms, avaliar em 100 ms) — NFR-1 — teste: banco montado no teste; resultado no resumo
- [x] T-4.7 Índices ou ajustes de consulta só se a medição reprovar, sem mudar o esquema (A7) — NFR-1 — teste: nova medição

**Resumo do UNIT-4 (2026-11-30).** Comando aprovado completo, saída 0 (Electron: 156 arquivos e 1715 testes; `kmp/`: Spotless, detekt, todos os testes, Kover em 98,3% no agregado e 88,8% no `core`, APK; `reopen.ts` com "ok" nas duas cópias; os testes instrumentais só foram compilados).

- **Prova principal:** o `StudyScenarioTest` reexecuta no Kotlin os 49 passos de `queue.json` (fila, contagens, "por vir", filtros por tópico e material, mistura por tópico e por material com `afterKey`, antecipar, mais 5 novos, um card dado, em UTC, UTC−3, UTC+8, um dia e uma semana depois, e o limite de novos por dia) e os de `settings.study` com `study:today` e `today:summary`: as respostas são idênticas, inclusive o card com Markdown e as quatro prévias, as contagens e as facetas.
- **Código novo em `core`:** `StudyReads` (8 leituras: fila, contagens, "por vir", revisões do dia, facetas, biblioteca) e `CardFilter`; `Interleave` (rotação por tópico ou material); `QueueBuilder` (fila, contagens, `waiting`); `StudyApiImpl.today`, `next` e `summary`; `OpenWorkspaces.reading`.
- **Código novo em `data`:** `Queue.sq` (14 consultas, com filtros opcionais por parâmetro nulo), `Attempt.sq` (tabela `attempt` e as respostas com feedback por ver) e `SqlStudyReads`; o teste de colunas agora confere `review_log` e `attempt`.
- **Desempenho (NFR-1), com 10 mil cards no desktop:** `study:today` 18 ms, `study:next` 7 ms (também misturado), avaliar abaixo de 1 ms, contra os limites de 300 ms e 100 ms. Não foi preciso criar índices (T-4.7).
- **Testes novos:** 6 em `InterleaveTest`, 7 em `QueueBuilderTest` (com leituras roteirizadas), 8 em `StudyApiTest`, 2 cenários de fila e 1 de desempenho no `data`.
- **Achados:** (1) o TypeScript aceita uma `afterKey` malformada (`Number("")` é 0 e texto que não é número nunca vem "depois"), e o Kotlin reproduz isso; (2) o TypeScript envia `pdfSource: null` explícito e o Kotlin só o emite com `encodeDefaults`, então o replay codifica com ele ligado; (3) a ordem de empate na fila foi fixada pelo `item_id`, e coincidiu com a do TypeScript nos cenários.
- **Desvios:** (1) `StudyReads` é uma interface à parte e `WorkspaceStore` a estende (o detekt limita a 11 funções); (2) `SqlStudyReads` separada da loja SQL pelo mesmo motivo; (3) a fila saiu em duas classes (`QueueBuilder` e `Pass`) para caber na complexidade permitida.

### UNIT-5 Tempo de estudo   Status: verified (2026-11-30, exit 0)

- [x] T-5.1 `TimeEngine`: estados idle, running e paused; modos manual e automático; fontes; ociosidade; `blur`; relógio injetado — FR-8, FR-10, ADR-4 — teste: `time.json`
- [x] T-5.2 Armazenamento de `study_session` (tabela nos `.sq`) e dos ajustes de tempo na `meta` — FR-8, FR-9 — teste: conferido com o esquema real
- [x] T-5.3 `TimeService`: `start`, `pause`, `resume`, `stop`, `state`, `activity`, `blur`, `flush` (a cada 30 s) e divisão na virada do dia — FR-8, NFR-10 — teste: `time.json`; interromper o cronômetro perde no máximo 30 s
- [x] T-5.4 `sessions`, `deleteSession` (`SESSION_NOT_FOUND`), `stats(7|30)` e ajustes com validação — FR-9 — teste: `time.json` e `settings.json`
- [x] T-5.5 Laço de `tick` a cada 5 s por coroutine do app e `AppFocus` como porta — FR-10, ADR-4 — teste: com relógio e foco simulados
- [x] T-5.6 `TimeApi` ligado ao `CoreApi`, com `changes: Flow<TimeState>` — FR-13, A21 — teste: o fluxo emite a cada mudança
- [x] T-5.7 Encerramento limpo (`shutdown`) que grava o intervalo aberto — NFR-10 — teste: fechar a sessão grava tudo
- [x] T-5.8 Reabertura no Electron das cópias depois de sessões — FR-2 — teste: `reopen.ts`

**Resumo do UNIT-5 (2026-11-30).** Comando aprovado completo, saída 0 (Electron: 156 arquivos e 1715 testes; `kmp/`: Spotless, detekt, todos os testes, Kover em 97,9% no agregado e 94,4% no `core`, APK; `reopen.ts` com "ok"; testes instrumentais só compilados).

- **Prova principal:** o `StudyScenarioTest` reexecuta no Kotlin os cenários de tempo gravados pelo TypeScript (cronômetro manual, contagem automática com pausa por foco e por ociosidade, sessão que termina depois de pausa longa, intervalo que atravessa a virada do dia, recusas, `time:stats`, `time:sessions` e os ajustes de tempo): estado, segundos por fonte, linhas de `study_session`, estatísticas e erros saem idênticos.
- **Código novo em `core`:** `TimeEngine` (a máquina de estados, sem banco nem temporizador: relógio e fuso injetados, cada chamada é uma transação), `TimeSettingsRules`, `TimeEngines` (um motor por workspace, o estado da tela e o fluxo `changes`), `TimeApiImpl`, `TimeReportApiImpl`, `AppFocus` e `runTicker`/`followFocus` (o laço de 5 s e a ligação do foco ao `blur`), `TimeReads` e três operações novas no escritor.
- **Código novo em `data`:** `StudySession.sq` (tabela e 14 consultas) e `SqlTimeReads`.
- **Testes novos:** 11 em `TimeEngineTest`, 10 em `TimeApiTest` (eventos, tópico inexistente, tópico do card e material lido, contagem automática desligada, estatísticas, sessões, apagar), 2 em `TimeDriverTest` (o `runTicker` com tempo virtual e o foco), 5 cenários de tempo e os de ajustes no `data`.
- **Desvios:** (1) `TimeApi` ganhou `tick` e `shutdown`, que não são canais mas o app precisa; (2) uma `TimeApi` só funciona numa pasta marcada, porque até `time:state` pode gravar (expira ociosidade); (3) `TimeEngine` usa `@Suppress("TooManyFunctions")`, pois espelha uma operação por função do `TimeService`; (4) `CoreApi` ganhou `time` e `timeReport`; (5) o Gradle passou a limitar 4 trabalhadores e 2 GB do daemon do Kotlin para não travar a máquina.
- **Achado:** em Kotlin, uma função de teste chamada `run` perde para a `run` da biblioteca padrão e o `this` vira outro objeto; o helper passou a se chamar `write`.

### UNIT-6 Estatísticas   Status: verified (2026-11-30, exit 0)

- [x] T-6.1 Consultas agregadas (revisões por dia, distribuição de notas, tentativas por confiança, contagens por material e tópico) — FR-11 — teste: bancos de exemplo
- [x] T-6.2 `StatsService`: sequências, retenção de 30 dias, atividade de 30 dias e resumo — FR-11 — teste: `stats.json`
- [x] T-6.3 Calibração por nível de confiança e tópicos com excesso de confiança — FR-11 — teste: `stats.json`
- [x] T-6.4 Estatísticas por material (progresso, foco sugerido, prioridade, amostra pequena) — FR-11 — teste: `stats.json`
- [x] T-6.5 `StatsApi` (`overview`, `calibration`, `materials`) ligado ao `CoreApi` — FR-13 — teste: `DefaultCoreApiTest` estendido
- [x] T-6.6 Comparação com tolerância declarada (inteiros exatos, reais até 1e-9) — NFR-3 — teste: ajudante de comparação com casos que falham

**Resumo do UNIT-6 (2026-11-30).** Comando aprovado completo, saída 0 (Electron: 156 arquivos e 1715 testes; `kmp/`: Spotless, detekt, todos os testes, Kover em 97,2% no agregado e 97,7% no `core`, APK; `reopen.ts` com "ok").

- **Prova principal:** o `StudyScenarioTest` reexecuta os 15 passos de `stats.json` (visão geral, calibração em 7, 30 e 365 dias e progresso por material, em UTC, UTC−3 e dez dias depois, com a sequência quebrada). Inteiros, textos, ordens e booleanos saem iguais, e os números reais diferem em no máximo 1e-9 (NFR-3), com um comparador de JSON próprio que aponta o primeiro campo diferente.
- **Código novo em `core`:** `StatsReads` (7 leituras que só contam), `StatsService` (toda a conta: precisão por tópico, mais fracos, retenção de 30 dias, calibração por nível de confiança, atividade, sequências, resumo e progresso por material com o foco sugerido e a prioridade) e `StatsApiImpl`; `CoreApi.stats`.
- **Código novo em `data`:** `Stats.sq` (19 consultas), `SqlStatsReads`.
- **Testes novos:** 11 em `StatsServiceTest` (calendário, sequências, resumo, tópicos, retenção, atividade, calibração, materiais), mais o cenário de estatísticas.
- **Desvios:** (1) a conta em ponto flutuante foi escrita na mesma ordem do TypeScript (soma da prioridade, desempate por título em minúsculas) para dar os mesmos bits; (2) `StudyScenarioTest` foi dividido em dois (`TimeScenarioTest`) por causa do limite de funções do detekt.
- **Achado:** os valores reais que o SQLite devolve em `SUM(booleano)` chegam como `Double` no código gerado, então a leitura aceita `Number`.

### UNIT-7 Telas de Hoje e Estudar   Status: verified (2026-11-30, exit 0); aprovação visual do autor em 2026-11-30

- [x] T-7.1 `AppShell` adaptável: navegação lateral no desktop e inferior no tablet pela largura, alvos de 44 px — FR-12, US-6, NFR-8, ADR-7 — teste: `compose.ui.test` nas duas larguras
- [x] T-7.2 Modelo e tela de Hoje (contagens, metas, resumo, "Estudar agora", estados carregando, vazio e erro) — FR-12, US-2 — teste: `compose.ui.test` com o banco de exemplo
- [x] T-7.3 Aviso de pasta sem marcador e a confirmação "Usar esta pasta como minha cópia?" — FR-1, FR-12, ADR-2 — teste: fluxo de interface com lojas falsas
- [x] T-7.4 Modelo e tela de Estudar (pergunta, resposta, quatro notas com o intervalo, desfazer, atalhos, sessão concluída, "Estudar mais 10 novos") — FR-12, US-1 — teste: sessão simulada
- [x] T-7.5 Erro de escrita sem perder o card e "Tentar de novo" — FR-3, FR-12 — teste: loja que falha na primeira gravação
- [x] T-7.6 Diálogo de ajustes de estudo com validação — FR-6, FR-12 — teste: valor fora do limite é recusado com aviso
- [x] T-7.7 `time:activity` enviado a cada interação de estudo — FR-8 — teste: a tela registra atividade de `cards`
- [x] T-7.8 Markdown sem rede: imagens remotas viram marcador; manifesto do Android sem `INTERNET` — FR-15, US-7, NFR-6, ADR-8, A16 — teste: card com imagem remota não faz requisição
- [x] T-7.9 Evidência visual: desktop (Xvfb) e emulador, tema claro e escuro; aprovação do autor — NFR-8, SM-5 — teste: capturas em `screenshots/` e aprovação registrada

**Resumo do UNIT-7 (2026-11-30).** Comando aprovado completo, saída 0 (Electron: 156 arquivos e 1715 testes; `kmp/`: Spotless, detekt, todos os testes, Kover em 97,0% no agregado e 97,6% no `core`, APK; `reopen.ts` com "ok"). Aprovação visual do autor.

- **Telas novas em `ui/app`:** `MindApp` (pasta de dados e workspaces), `MindShell` (menu lateral a partir de 840 dp e inferior abaixo disso), `HojeScreen`, `EstudarScreen` (pergunta, resposta, quatro notas com intervalo, desfazer, ajustes, sessão concluída, fila vazia com a hora local da volta, atalhos do teclado), diálogo de confirmação da pasta e o tema com a paleta do Electron (claro e escuro) e as cores fixas das notas.
- **Modelos de estado:** `AppModel`, `TodayModel`, `StudyRunModel` (cada interação conta como atividade de estudo; uma falha ao gravar mantém o card e permite tentar de novo).
- **Proteções:** o app desktop abre por padrão `~/.config/mind-kmp`, nunca a pasta do Electron, e recusa "usar como cópia" na pasta do MIND em uso; o Android usa `files/mind`. As imagens dos cards viram "[imagem: …]" antes da renderização (inline, em bloco, por referência e HTML), sem rede, e o manifesto continua sem `INTERNET`.
- **Evidência:** capturas do desktop (Xvfb) e do emulador em `screenshots/unit7-*.png`; nos dois, uma nota dada foi gravada na cópia dos dados (170 revisões contra 169) e o marcador `.mind-kmp-data` foi criado.
- **Testes novos:** 5 em `MindAppTest`, 6 em `StudySessionTest` (sessão, erro de gravação com nova tentativa, desfazer e mais novos, hora local, ajustes recusados, redimensionar sem perder a sessão, atalhos), 5 em `OfflineImagesTest`.
- **Defeito achado e corrigido pela captura:** os modelos de tela ficavam dentro do layout, e redimensionar a janela entre largo e estreito reiniciava a sessão; foram levados para fora do layout.
- **Desvios:** (1) o app antigo de diagnóstico continua acessível por `-Pmind.tab`; (2) `MindCore.deviceTzOffset` expõe o fuso do aparelho; (3) o `StudyTab` antigo ainda usa a pasta do Electron em modo somente leitura, só para diagnóstico.
- **Limite conhecido:** os atalhos de teclado foram comprovados só por teste (o `xdotool` não os alcança no Xvfb sem gerenciador de janelas).

### UNIT-8 Telas de Tempo e Estatísticas   Status: verified, aprovação visual do autor (2026-11-30)

- [x] T-8.1 Modelo e tela de Tempo (cronômetro, pausar, retomar, encerrar, tópico, meta, origem, sessões, últimos 7 dias) — FR-12, US-3 — teste: `compose.ui.test`
- [x] T-8.2 Diálogos de ajustes de tempo e de apagar sessão — FR-9, FR-12 — teste: validação e confirmação
- [x] T-8.3 Adaptador de foco do desktop (foco da janela) — FR-10 — teste: perder o foco pausa a contagem automática
- [x] T-8.4 Adaptador de foco do Android (ciclo de vida do app; decidir entre `ON_STOP` e `ON_PAUSE`) — decisão: um só adaptador comum, `LocalWindowInfo.isWindowFocused`, que no Android também cai ao ir para segundo plano ou abrir outra janela; sem teste automatizado de segundo plano no emulador (fica para a verificação manual no tablet) — FR-10 — teste: no emulador, ir para segundo plano pausa e interagir retoma
- [x] T-8.5 Modelo e tela de Estatísticas (sequências, retenção, atividade, calibração, progresso por material com sugestão) — FR-12, US-4, US-6 — teste: `compose.ui.test` com o banco de exemplo
- [x] T-8.6 Estados vazio, carregando e erro das duas telas — FR-12 — teste: cada estado
- [x] T-8.7 Evidência visual: desktop e emulador, tablet e desktop, temas claro e escuro; aprovação do autor — NFR-8 — teste: capturas e aprovação registrada

### UNIT-9 CI e fechamento   Status: partial, T-9.4 e T-9.5 pendentes do autor (tablet e `git push`)

- [x] T-9.1 `kmp-ci.yml` cobrindo as novas fixtures e os testes; Node e `pnpm` no job do Linux para o `reopen.ts` — FR-16 — teste: `actionlint` e os mesmos comandos rodando localmente
- [x] T-9.2 Job ou passo que roda o teste de reabertura no Electron na CI — FR-16, FR-2 — teste: o passo roda localmente do início ao fim
- [x] T-9.3 Atualizar `.aidlc/parity-matrix.md` (áreas 7, 10 e 11 como prontas) e o `kmp/README.md` — US-8 — teste: revisão do autor
- [ ] T-9.4 Medições no tablet real quando o aparelho chegar (NFR-1 e NFR-8) ou pendência humana registrada — NFR-1, NFR-8, X-3 — teste: números do autor ou pendência registrada
- [ ] T-9.5 Primeira execução real da CI depois do `git push` do autor — FR-16, X-2 — teste: execução verde ou ajustes registrados
