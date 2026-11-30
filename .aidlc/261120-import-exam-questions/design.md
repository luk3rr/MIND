# Design — import-exam-questions

## 1.6 Rough mockups

Arquivo: [`mockups/rough.html`](mockups/rough.html) (HTML autocontido com a paleta e os temas reais; abas por tela e estado; M-12). Valores fictícios.

| Tela | Mudança | Estados mostrados |
|---|---|---|
| Biblioteca | A ação **"Importar questões do documento…"** entra no menu ⋯ do material | menu aberto |
| Diálogo de importação | Explica que o texto é copiado, não reescrito; mostra quantas questões foram encontradas (por tipo), se achou o gabarito em tabela e o custo estimado | pronto, já importado, analisando, sem questões, sem provedor |
| Resumo da execução | Conta importadas, incompletas, não reconhecidas, descartadas por texto que não bate e puladas por repetição | com incompletas, importação repetida |
| Revisar | Selo **"Importada do documento"**, selo de **incompleta**, gabarito e comentário do professor; incompleta só aprova depois de o estudante informar a resposta | incompleta (sem gabarito), completa com comentário |

```mermaid
flowchart LR
  A[Menu do material: Importar questões] --> B[Diálogo: contagem e custo]
  B --> C[Importar]
  C --> D[Unidades com papel exam_question]
  D --> E[Modelo transcreve campos]
  E --> F{Texto bate com o trecho?}
  F -- não --> G[Descarta e conta]
  F -- sim --> H{Gabarito e comentário?}
  H -- sim --> I[Rascunho completo]
  H -- não --> J[Rascunho incompleto]
  I --> K[Revisar]
  J --> K
```

O fluxo mostra a importação por material, a checagem literal e a bifurcação entre rascunho completo e incompleto.

### Assumptions & open questions
- A8 (1.6): a contagem do diálogo vem da análise por papéis, sem chamar o modelo de novo — confirmed: no
- A9 (1.6): a questão incompleta fica `draft` até o estudante informar a resposta; descartar continua possível — confirmed: no
- Aberta: se o resumo mostra a contagem por tipo e o texto exato de "incompleta" — decidir em 2.5.
## 2.1 Codebase analysis

Detalhes em [`.aidlc/codekb/MIND/`](../codekb/MIND/README.md), atualizado em 2026-11-20 para o commit fe5170d (v0.9.0). Baseline: lint, formato, tipos e 1504 testes passam, 96,23% de linhas; o e2e não foi rodado. [src: codekb/MIND/quality-and-risks.md]

```mermaid
flowchart LR
  UI[Renderer: Biblioteca, Gerar, Revisar] -- IPC zod --> H[Handlers do main]
  H --> MS[MaterialService: chunks, rótulos]
  H --> GS[GenerationService: lotes, juiz]
  MS --> AN[MaterialAnalyzer: papéis e unidades]
  AN --> LLM[Llm provider: analysisModel, judgeModel, generationModel]
  GS --> LLM
  MS --> DB[(SQLite do workspace: material, chunk, item, generation_run)]
  GS --> DB
```

O diagrama mostra por onde a importação vai passar: o `MaterialService` e o analisador entregam trechos com `role`, `starts_unit` e `unit`; o serviço de geração (ou um serviço irmão) chama o provedor e grava `item` em `draft`.

**O que a importação reaproveita.**
- `chunk.role`, `starts_unit`, `unit` e a correção manual de rótulos (`material:setChunkLabel`), então o estudante pode consertar o que o classificador errou antes de importar. [src: src/core/ingestion/service.ts]
- `item` com `origin`, `chunk_id`, `quote`, `source_page`, `status` e `payload_json` versionado; `item.run_id` é obrigatório, e o codekb registra a "run sintética" como o padrão para itens sem geração. [src: src/core/db/workspace-schema.ts; codekb/data-model.md]
- Telas de revisão, "Ver no PDF", provedor offline `scriptedCardProvider`, estimativa de custo e fila de jobs com progresso (`JobQueue`). [src: src/core/llm/scripted.ts; src/core/jobs/]
- O importador de planilhas (`src/core/importing/`) já cria itens de origem `import`, com prévia e `commit`; a extração do documento é outro fluxo, mas o formato de item e a validação por linha servem de modelo.

**Pontos de atenção.**
- A análise por papéis é a base da importação: material sem análise precisa ser analisado antes (como na geração). A análise agora usa o `analysisModel` e retoma de onde parou. [src: src/core/analysis/analyzer.ts]
- Os trechos não cruzam página nem seção, e o texto passa por `chunkSegments` e pela extração do PDF: a checagem literal compara com o texto do trecho já extraído, não com o PDF original.
- Todo esquema novo de saída do LLM exige resposta no provedor offline (M-18) e um e2e para fluxo novo de tela (M-14, M-15).

### Assumptions & open questions
- A10 (2.1): o e2e (`xvfb-run -a pnpm e2e`) é rodado como baseline no início da Construção, antes do primeiro commit de código — confirmed: no
- A11 (2.1): a importação reaproveita a "run sintética" do codekb para itens sem geração, a decidir em 2.6 — confirmed: no
## 2.2 Team practices

Levantadas das evidências do repositório e das intents anteriores; as lacunas foram confirmadas com o usuário (Q1 e Q2 de 2.2).

| Área | Prática | Evidência | Situação |
|---|---|---|---|
| Ramificação | Trabalho direto na `main`, sem branch de feature | `git branch`; [mem: M-5] | Seguir |
| Commits | Convencionais, em inglês, atômicos, sem sessão ou ID; um ou mais por Unit verificada; sem `git push`, sem mexer na versão e sem tag (o `/release` fica com o autor) | [mem: M-7, M-8]; [src: Q1] | Confirmada |
| Hook de pre-commit | Prettier, ESLint e cabeçalhos nos arquivos em stage | `.githooks/pre-commit` | Seguir |
| Qualidade | `pnpm lint`, `format:check`, `typecheck`; cobertura mínima de 80% | `package.json`; `vitest.config.ts` | Seguir |
| Testes | Vitest ao lado do código, relógio injetável, LLM sempre mockado | [mem: M-5] | Seguir |
| E2E | Playwright no Electron para o fluxo novo de tela (importar e revisar), com LLM mockado | [mem: M-14, M-15] | Seguir |
| Avaliação com o modelo real | Fixtures de trechos de prova rodam no CI com LLM mockado; um script manual `pnpm eval:import`, fora do CI, mede com o modelo real, como o `eval:generation` | `scripts/eval-generation.ts`; [src: Q2] | Confirmada |
| CI | GitHub Actions: `verify` e `package` | `.github/workflows/ci.yml` | Seguir |
| Esquema do banco | Drizzle e `pnpm db:generate`; migration aditiva, colunas anuláveis | [mem: M-10] | Seguir |
| Contrato IPC | Esquema zod, canal, handler e `useInvoke`; mudança incompatível sobe `CONTRACT_VERSION` | [mem: M-9] | Seguir |
| Saídas do LLM | Validadas com zod; esquema novo ganha resposta no provedor offline | [mem: M-4, M-18] | Seguir |
| Fixtures de prompt | `fixtures/prompts.json` é congelado do Python; prompts novos (esta intent) não entram nele, e os existentes não mudam | [mem: M-11] | Seguir |
| Mockups | HTML autocontido com a paleta e os temas reais | [mem: M-12] | Seguir |
| Backlog | Ideias futuras em `.aidlc/backlog.md` (BL-10 e BL-11 criados) | [mem: M-16] | Seguir |

### Assumptions & open questions
- A12 (2.2): o script `pnpm eval:import` é manual, fora do CI e do comando de verificação — confirmed: no
## 2.5 Refined mockups

Arquivo: [`mockups/refined.html`](mockups/refined.html) (HTML autocontido, paleta e temas reais, botão de tema; 5 telas e 17 estados). Substitui o rascunho de 1.6 (`mockups/rough.html`), que fica como histórico. [mem: M-12]

### O que mudou em relação a 1.6

| Tela | Mudança | Requisito |
|---|---|---|
| Diálogo de importação | Estados novos: sem análise (a estimativa inclui a análise), falha na análise, limite mensal; o botão fica desabilitado quando não dá para importar | FR-2, FR-3, FR-17 |
| Progresso | Tela nova: barra "10 de 18 questões", botão Cancelar, estados cancelada e parou no limite mensal, com o aviso de que o que já entrou fica e de que importar de novo pula as existentes | FR-4, FR-14, FR-17 |
| Resumo da execução | Linha "importadas sem comentário do professor" (completas, explicação vazia); incompletas passam a ser só as sem gabarito | FR-11, FR-15 |
| Revisar | Estado novo "Completa, sem comentário": mostra gabarito e a fonte do gabarito (tabela, página) e a nota "o documento não traz comentário" | FR-9, FR-11, FR-16 |
| Biblioteca | Sem mudança de layout além da ação no menu | FR-1 |

### Interação e acessibilidade

- O diálogo é modal e fecha com Esc; o foco entra em "Importar" quando ele está habilitado e em "Cancelar" quando não está.
- Selos ("Importada do documento", "Incompleta") têm texto, não só cor; o botão Aprovar desabilitado explica o motivo por texto visível ("Escolha a resposta").
- Todo texto de tela em pt-BR em `strings.ts`; rótulos de leitor de tela nos botões e na barra de progresso (`role="progressbar"`).

### Assumptions & open questions
- A17 (2.5): o resumo mostra a contagem total por categoria, sem detalhar por lote — confirmed: no
- A18 (2.5): o texto do selo é "Incompleta: sem gabarito" — confirmed: no
## 2.6 Domain & components

### Components

```mermaid
flowchart LR
  UI[Renderer: Biblioteca, diálogo, Gerar, Revisar] -- exam:estimate / exam:start --> H[Handlers IPC]
  H --> EX[ExamImportService]
  EX --> UN[unitsOf: unidades exam_question]
  EX --> KT[AnswerKeyTable: tabela de gabarito]
  EX --> LLM[Llm provider: generationModel]
  EX --> VF[FieldVerifier: SourceChecker + cleanup]
  EX --> ST[(item origin=document, generation_run kind=exam_import)]
  AN[MaterialAnalyzer] --> UN
  RV[ReviewService] --> ST
```

O diagrama mostra o novo serviço entre os handlers e o banco: ele lê as unidades já analisadas, procura a tabela de gabarito, chama o modelo, verifica cada campo contra o texto dos trechos e grava os itens. Revisar e a prática continuam como estão.

| Componente | Responsabilidade | Interfaces | Dados que possui |
|---|---|---|---|
| `ExamImportService` (`src/core/examimport/service.ts`) | Estimar, iniciar o job, montar lotes, gravar itens, atualizar o resumo | `estimate(materialId)`, `start(materialId)` | `generation_run` de tipo `exam_import` e os itens `document` |
| `examUnits` (`units.ts`) | Ler do banco as unidades com papel `exam_question` e seus trechos de contexto | `examUnits(materialId): ExamUnit[]` | nenhum (leitura de `chunk`) |
| `AnswerKeyTable` (`answer-key.ts`) | Achar e ler uma tabela de gabarito nos trechos, de forma determinística, por número da questão | `parseKeys(chunks): Map<number, string>` | nenhum |
| Esquema e prompt (`schemas.ts`, `prompts.ts`) | Saída do modelo (zod) e o prompt de transcrição | `extractBatchSchema`, `buildExtractMessages` | nenhum |
| `FieldVerifier` (`verify.ts`) | Localizar cada campo no texto da unidade e devolver o trecho original limpo | `locateField(unitText, field)` usando `locateQuote` | nenhum |
| `cleanup` (`cleanup.ts`) | Limpeza só de formatação do trecho achado | `cleanSpan(text)` | nenhum |
| Handlers `exam:estimate`, `exam:start` | Contratos zod e ligação com o serviço | canais IPC | nenhum |
| `ReviewService` (alteração) | Bloquear Aprovar de item `document` sem resposta; devolver o selo de origem e incompleta | já existe | `item` |

### Decisões

#### ADR-1 Reusar `generation_run` e `item` — Status: accepted
Context: itens precisam de `run_id`, e as telas de execução, revisão e estatística já leem `generation_run`. Decision: cada importação é uma run de `kind = "exam_import"` e cada questão é um `item` com `origin = "document"`, `chunk_id`, `quote`, `source_page` e `status = draft`. Alternatives: tabelas novas (mais código e telas novas); run sintética como a das notas de erro (esconde o resumo). Consequences: a lista "Execuções" mostra a importação; o resumo de FR-15 precisa de uma coluna aditiva `generation_run.import_summary` (JSON, nula) na migration 0008. Related: FR-13, FR-15, M-10.

#### ADR-2 O modelo localiza, o app copia — Status: accepted
Context: pedir ao modelo que "copie" não garante literalidade (R-1). Decision: o modelo devolve cada campo (enunciado, alternativas, texto motivador) como citação; o app a localiza no texto da unidade com a normalização do `SourceChecker` (espaços, aspas, hífens, hifenização) e **grava o trecho original achado**, depois de `cleanSpan` (junta quebra de linha dentro do parágrafo e hifenização de fim de linha, tira cabeçalho e rodapé repetidos). Campo que não for achado descarta a questão ("texto não bate"). Alternatives: gravar a saída do modelo após checar (um erro pequeno passaria, ex.: pontuação trocada). Consequences: literalidade garantida pelo código, não pelo modelo; NFR-1 vira propriedade testável. Related: FR-5, FR-6, FR-7, NFR-1.

#### ADR-3 Gabarito verificável — Status: accepted
Decision: a resposta só vale se vier (a) de uma tabela de gabarito lida de forma determinística (`AnswerKeyTable`, padrões "7 – B", "07) C", "7: E", linha ou coluna, com ao menos 5 pares seguidos) e ligada pelo número da questão, ou (b) de uma citação de gabarito que o modelo devolve (`answer_quote`, ex.: "Gabarito: B"), localizada na unidade e lida por regra. O modelo nunca devolve a letra sozinha. Sem (a) nem (b), a questão é incompleta. Alternatives: aceitar a letra do modelo (viola NFR-3). Consequences: 100% dos gabaritos ligados são do documento; PDFs com tabela fora do padrão geram mais incompletas, que o estudante resolve na revisão. Related: FR-9, FR-10, NFR-3.

#### ADR-4 Questão incompleta é derivada, sem coluna — Status: accepted
Decision: um item `document` com `payload.answer = ""` é incompleto. `ReviewService` expõe `incomplete` e recusa aprovar sem resposta; editar a resposta o completa. Alternatives: coluna `incomplete` (dado duplicado). Related: FR-10, FR-16.

#### ADR-5 Número da questão e repetição — Status: accepted
Decision: o número vem do começo do enunciado (`^\s*(?:quest[aã]o\s*)?(\d+)`); a chave de repetição é o enunciado normalizado (sem espaços extras, caixa e acentos) dentro das runs `exam_import` do mesmo material. Alternatives: hash do trecho (quebra se a paginação mudar). Consequences: questão sem número não liga a tabela (A6 de 1.4). Related: FR-9, FR-14.

#### ADR-6 Job, custo e modelo — Status: accepted
Decision: o job `exam_import` usa a `JobQueue` com progresso por unidade, cancelamento e a checagem do limite mensal de `generation` (para no limite, mantendo o que gravou). Modelo: `generationModel` (tarefa mecânica), uma chamada por lote de unidades até o teto de 9000 caracteres, reaproveitando o formato de lote de `planning.ts`. A estimativa não chama o modelo: soma o tamanho das unidades `exam_question` e usa o preço do modelo. Related: FR-4, FR-17, NFR-4, NFR-6.

#### ADR-7 Contagem do diálogo é aproximada — Status: accepted
Decision: "cerca de N questões" vem do número de unidades `exam_question`; a divisão por tipo usa regras simples (alternativas A a E, "Certo/Errado") e é marcada como aproximada. Alternatives: chamar o modelo no diálogo (custo sem o estudante pedir). Related: FR-2, A8 de 1.6.

#### ADR-8 Fora do fluxo de geração — Status: accepted
Decision: nenhum prompt, juiz ou lote de geração muda; o `SCOPE_QUESTION_RULES` continua mandando não copiar questão de prova. Itens `document` não passam pelo juiz de relevância (são fiéis ao documento). Related: FR-20.

### Modelo de dados

```mermaid
erDiagram
  MATERIAL ||--o{ CHUNK : has
  MATERIAL ||--o{ GENERATION_RUN : "runs of"
  GENERATION_RUN ||--o{ ITEM : holds
  CHUNK ||--o{ ITEM : "source of"
  GENERATION_RUN {
    text kind "exam_import"
    text import_summary "JSON, new, nullable"
  }
  ITEM {
    text origin "document"
    text quote
    int source_page
    text payload_json "answer empty = incomplete"
  }
```

### Assumptions & open questions
- A19 (2.6): a migration 0008 só acrescenta `generation_run.import_summary` — confirmed: no
- A20 (2.6): o job `exam_import` usa o `generationModel` e o limite mensal de hoje — confirmed: no
- A21 (2.6): itens `document` não passam pelo juiz de relevância nem pelo de sustentação — confirmed: no
- A22 (2.6): a regra de cabeçalho e rodapé repetidos é: linha idêntica em 3 ou mais páginas do material — confirmed: no
## 2.7 Units of work

### UNIT-1 Núcleo da extração (esqueleto)
- Purpose: a fatia mínima de ponta a ponta: o estudante aciona "Importar questões do documento…" no menu do material e, ao fim do job, os rascunhos literais aparecem em Revisar.
- Covers: US-2, US-7; FR-1, FR-4, FR-5, FR-6, FR-7, FR-13, FR-18, FR-19; NFR-1, NFR-5, NFR-7.
- Scope in: migration 0008 (`import_summary`); `examUnits`; esquema e prompt de transcrição; `cleanSpan` e `FieldVerifier` (ADR-2); `ExamImportService.start` com job cancelável e progresso; gravação de `item` `document` com resposta só por `answer_quote` verificada; canal `exam:start`; resposta do provedor offline; ação no menu que inicia direto, sem diálogo.
- Scope out: tabela de gabarito, diálogo, resumo na tela, deduplicação, selos.
- Interfaces: canal `exam:start {workspaceId, materialId}`; `generation_run` `exam_import`.
- Depends on: —
- Definition of Done: o comando de verificação passa; fixtures sintéticas de unidades provam texto literal e descarte de texto alterado; o provedor offline importa a fixture; NFR-1 vale nos testes.

### UNIT-2 Gabarito em tabela e questão incompleta
- Purpose: ligar o gabarito do fim do documento e tratar a falta dele.
- Covers: US-3, US-4; FR-9, FR-10, FR-11; NFR-3.
- Scope in: `AnswerKeyTable`; extração do número da questão (ADR-5); ligação por número; item incompleto (`answer = ""`); `ReviewService` recusa aprovar sem resposta; comentário opcional.
- Scope out: selos e telas.
- Depends on: UNIT-1
- Definition of Done: verificação passa; fixtures com tabela em formatos variados ligam certo e nunca ligam errado; sem tabela a questão fica incompleta; aprovar sem resposta é recusado.

### UNIT-3 Tipos, texto motivador e repetição
- Purpose: reconhecer só os tipos do app, repetir o texto motivador e não duplicar.
- Covers: US-5; FR-8, FR-12, FR-14.
- Scope in: reconhecimento de múltipla escolha 4 ou 5 e certo/errado; contagem de "não reconhecida"; texto motivador repetido; chave de repetição (ADR-5); preenchimento do `import_summary`.
- Depends on: UNIT-1
- Definition of Done: verificação passa; importar duas vezes não cria itens novos; discursiva não entra e é contada; a soma das categorias bate com o total encontrado.

### UNIT-4 Estimativa e diálogo de importação
- Purpose: o estudante decide sabendo o que vem e quanto custa.
- Covers: US-1; FR-2, FR-3, FR-17; NFR-4.
- Scope in: canal `exam:estimate` (sem chamada ao modelo, ADR-7); análise antes da importação quando faltar; bloqueios por chave, consentimento e limite mensal; diálogo com todos os estados do mockup; o menu passa a abrir o diálogo.
- Depends on: UNIT-1
- Definition of Done: verificação passa; testes de componente dos 8 estados do diálogo; o menu abre o diálogo em vez de iniciar direto.

### UNIT-5 Progresso, resumo e Revisar
- Purpose: acompanhar a importação e entender o resultado.
- Covers: US-6; FR-15, FR-16; NFR-6.
- Scope in: linha da execução com progresso e Cancelar; estados cancelada e limite mensal; resumo com as categorias; selos "Importada do documento" e "Incompleta", comentário do professor e "Ver no PDF" em Revisar; e2e do fluxo no Electron real.
- Depends on: UNIT-2, UNIT-3, UNIT-4
- Definition of Done: verificação e `xvfb-run -a pnpm e2e` passam; o e2e importa a fixture e revisa um item completo e um incompleto.

### UNIT-6 Avaliação e verificação final
- Purpose: medir a qualidade com o modelo real e fechar a intent.
- Covers: FR-20; NFR-2, NFR-8.
- Scope in: fixtures de provas reais anonimizadas; script `pnpm eval:import` (manual); teste de que os prompts e a geração não mudaram; guia do estudante em `docs/guides/study-guide.md`; baseline de cobertura e e2e.
- Depends on: UNIT-5
- Definition of Done: verificação e e2e passam; a medição real (NFR-1, NFR-2, NFR-3) fica registrada ou marcada como pendência humana.

### Dependency order

```mermaid
flowchart LR
  U1[UNIT-1 Núcleo] --> U2[UNIT-2 Gabarito e incompletas]
  U1 --> U3[UNIT-3 Tipos e repetição]
  U1 --> U4[UNIT-4 Estimativa e diálogo]
  U2 --> U5[UNIT-5 Progresso e Revisar]
  U3 --> U5
  U4 --> U5
  U5 --> U6[UNIT-6 Avaliação]
```

Ordem topológica: UNIT-1, UNIT-2, UNIT-3, UNIT-4, UNIT-5, UNIT-6 (UNIT-2, UNIT-3 e UNIT-4 podem trocar de ordem).

### Story → Unit map

| Story | Unit dono | Requisitos |
|---|---|---|
| US-1 Importar as questões de um material | UNIT-4 (UNIT-1 entrega a ação) | FR-2, FR-3, FR-17 |
| US-2 Questões idênticas ao PDF | UNIT-1 | FR-5, FR-6, FR-7, FR-13 |
| US-3 Gabarito e comentário | UNIT-2 | FR-9, FR-11 |
| US-4 Rascunho incompleto | UNIT-2 | FR-10 (FR-16 em UNIT-5) |
| US-5 Não duplicar | UNIT-3 | FR-14 |
| US-6 Entender o resultado | UNIT-5 | FR-15, FR-16 (FR-8 em UNIT-3, FR-20 em UNIT-6) |
| US-7 Corrigir rótulos antes | UNIT-1 | FR-19 |

### Cobertura dos requisitos

| Unit | FR | NFR (Definition of Done) |
|---|---|---|
| UNIT-1 | FR-1, FR-4, FR-5, FR-6, FR-7, FR-13, FR-18, FR-19 | NFR-1, NFR-5, NFR-7 |
| UNIT-2 | FR-9, FR-10, FR-11 | NFR-3 |
| UNIT-3 | FR-8, FR-12, FR-14 | — |
| UNIT-4 | FR-2, FR-3, FR-17 | NFR-4 |
| UNIT-5 | FR-15, FR-16 | NFR-6 |
| UNIT-6 | FR-20 | NFR-2, NFR-8 |

NFR-9 (idioma e cabeçalhos) vale para todas as Units, verificado pelo `pnpm lint`.

### Assumptions & open questions
- A23 (2.7): a ação do menu inicia direto na UNIT-1 e passa a abrir o diálogo na UNIT-4 — confirmed: no
- A24 (2.7): UNIT-2, UNIT-3 e UNIT-4 podem trocar de ordem — confirmed: no
- A25 (2.7): o job e o cancelamento (FR-4) ficam na UNIT-1 e a tela de progresso na UNIT-5 — confirmed: no
## 2.8 Contracts

Mudança **aditiva**: `CONTRACT_VERSION` continua em 2. Nenhum código de erro novo. [mem: M-9; src: src/core/contracts/channels.ts]

### Canais IPC novos

| Canal | Entrada (zod, `.strict()`) | Saída | Erros |
|---|---|---|---|
| `exam:estimate` | `{ workspaceId, materialId }` | `{ analyzed: boolean, questions: number, byType: { multipleChoice, certoErrado, other }, keyTable: boolean \| null, alreadyImported: number, estimatedUsd: number \| null, analysisUsd: number \| null, blocked: "PROVIDER_KEY_MISSING" \| "CONSENT_REQUIRED" \| "MONTHLY_LIMIT_REACHED" \| null }` | `MATERIAL_NOT_FOUND`, `VALIDATION_ERROR` |
| `exam:start` | `{ workspaceId, materialId }` | `runInfo` (a run `exam_import` já em fila) | `MATERIAL_NOT_FOUND`, `VALIDATION_ERROR` (material não indexado ou sem unidades de questão), `PROVIDER_KEY_MISSING`, `CONSENT_REQUIRED`, `MONTHLY_LIMIT_REACHED` |

- `exam:estimate` não chama o modelo (ADR-7): `questions`, `byType` e `keyTable` saem das unidades e dos trechos; `keyTable` é `null` quando o material não foi analisado; `alreadyImported` conta itens `document` do material (aprox. do que será pulado).
- O cancelamento reaproveita `generation:cancel {runId}`; a lista e a leitura da run reaproveitam `generation:list` e `generation:get`.

### Alterações em contratos existentes (aditivas)

| Contrato | Campo novo | Significado |
|---|---|---|
| `runInfo` | `importSummary: { found, imported, incomplete, withoutComment, notRecognized, textMismatch, skipped, cancelled } \| null` | Resumo de uma run `exam_import`; `null` nas demais (`generation_run.import_summary`, JSON) |
| `itemInfo` | `incomplete: boolean` | Verdadeiro para item `document` sem resposta (ADR-4) |
| `itemInfo` | `answerSource: "unit" \| "table" \| null`, `answerPage: number \| null` | De onde veio o gabarito, para mostrar "tabela de gabarito, pág. 35" |
| `QuestionPayload` (`item.payload_json`) | `answerSource?`, `answerPage?` (opcionais); `answer` pode ser `""` | Itens `document`; `payload_version` continua 1 |
| `review:approve`, `review:approveAll` | — | Item incompleto conta em `skipped`, nunca em `approved` (FR-10) |
| Lista de origens do item | `origin = "document"` | Junto com `generated`, `manual`, `reader`, `import`, `error_note` |

Eventos: `job:*` já existentes com `type = "exam_import"` e progresso de 0 a 1 por unidade.

### Esquema de saída do modelo (`ExtractBatch`)

Cada texto devolvido é uma **citação** que o app localiza no texto da unidade (ADR-2).

```ts
extractBatchSchema = z.object({
  questions: z.array(z.object({
    unit: z.number().int(),                       // posição da unidade no lote, de 0
    number: z.number().int().nullable(),          // número impresso da questão
    subtype: z.enum(["multiple_choice", "certo_errado", "other"]),
    context_quote: z.string().nullable(),         // texto motivador, copiado
    statement_quote: z.string(),                  // enunciado, copiado
    options: z.array(z.object({ key: z.string(), text_quote: z.string() })),
    answer_quote: z.string().nullable(),          // trecho com o gabarito, ex.: "Gabarito: B"
    comment_quote: z.string().nullable(),         // comentário do professor, copiado
  })),
});
```

- `other` conta como "não reconhecida". `answer_quote` é lido por regra (letra de A a E, ou C/E), nunca confiado como letra solta (ADR-3).
- O provedor offline (`scriptedCardProvider`) ganha a resposta para `schemaName: "ExtractBatch"` (M-18).

### Sequência

```mermaid
sequenceDiagram
  participant UI as Renderer
  participant H as Handlers IPC
  participant S as ExamImportService
  participant Q as JobQueue
  participant M as Modelo
  participant DB as SQLite
  UI->>H: exam:estimate
  H->>S: estimate(materialId)
  S-->>UI: contagem, custo, bloqueios
  UI->>H: exam:start
  H->>S: start(materialId)
  S->>DB: cria run exam_import
  S->>Q: enfileira job
  S-->>UI: runInfo (queued)
  loop por lote de unidades
    Q->>M: ExtractBatch
    M-->>Q: citações
    Q->>S: localiza campos, liga gabarito, limpa
    S->>DB: grava itens document
    Q-->>UI: job:progress
  end
  S->>DB: grava import_summary e fecha a run
  UI->>H: generation:get
  H-->>UI: runInfo com importSummary
```

O diagrama mostra a ordem: estimar, iniciar, processar por lote com a verificação no app e o resumo gravado ao fim.

### Modelo de erro e versão

- Erros de provedor no lote repetem até 3 vezes, como na análise; limite mensal, falta de chave e cancelamento não repetem. A run termina `failed`, `cancelled` ou `paused` (limite), mantendo os itens já gravados.
- `src/core/contracts/channel-names.ts`, `channels.ts`, o handler, `src/renderer/test/fake-mind.ts` e o teste de roteador mudam juntos (M-9).

### Assumptions & open questions
- A26 (2.8): `exam:estimate` devolve `alreadyImported` como contagem de itens `document` do material, sem comparar texto — confirmed: no
- A27 (2.8): uma run `exam_import` termina `paused` ao atingir o limite mensal, como a geração — confirmed: no
