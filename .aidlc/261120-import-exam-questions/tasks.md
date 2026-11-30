# Tasks — import-exam-questions

## 2.9 Delivery plan

- **Verification command:** `pnpm lint && pnpm format:check && pnpm typecheck && pnpm test --coverage` (approved 2026-11-20 by human; pnpm em `~/.local/share/pnpm/bin`). A UNIT-4, a UNIT-5 e a UNIT-6 somam `xvfb-run -a pnpm e2e` ao fechar (M-15). O `pnpm eval:import` (modelo real) é manual e fica fora do comando. Baseline de 2026-11-20: 139 arquivos, 1504 testes, 96,23% de linhas; o e2e não foi medido.
- **Order:** segue o grafo de `design.md § 2.7`: UNIT-1, UNIT-2, UNIT-3, UNIT-4, UNIT-5, UNIT-6 (UNIT-2, UNIT-3 e UNIT-4 podem trocar de ordem).
- **Walking skeleton:** UNIT-1 (a importação de ponta a ponta com LLM mockado), com aprovação do esqueleto antes de seguir. [state: walking_skeleton=on]
- **Condução:** autônoma depois do esqueleto; para na aprovação do esqueleto, em falhas e em ações irreversíveis. Commits atômicos, um ou mais por Unit verificada, na `main`, sem `git push`, sem mexer na versão e sem tag. [mem: M-7; src: Q1 de 2.2, Q2 de 2.9]
- **Regras para toda tarefa:** código, comentários e commits em inglês; textos ao usuário em pt-BR em `strings.ts`; cabeçalho `Filename/Created on/Author` em arquivo de código novo (M-8); testes ao lado do código, relógio injetável e LLM mockado (M-5); migrations aditivas e geradas com `pnpm db:generate` (M-10); canais com esquema zod, `channel-names.ts`, handler, teste de roteador e `fake-mind.ts` alinhados (M-9); esquema novo do LLM ganha resposta em `scripted.ts` (M-18); fluxo novo de tela ganha spec e2e (M-14, M-15).

### BOLT-1 — Units: UNIT-1 — Owner: Construção

- **Goal:** a primeira importação de ponta a ponta: o menu do material inicia o job e os rascunhos literais aparecem em Revisar.
- **Definition of Done:** o comando de verificação passa; fixtures sintéticas provam texto idêntico ao documento e o descarte de campo alterado; o provedor offline importa a fixture; a migration 0008 abre um banco 0007 populado sem perda; `CONTRACT_VERSION` em 2.
- **Confidence hypothesis:** média; a literalidade depende da normalização do `SourceChecker` e da limpeza (R-2).
- **Risks and sequencing:** validar o esqueleto antes das demais; se a limpeza rejeitar texto correto, ajustar antes de seguir.

### BOLT-2 — Units: UNIT-2, UNIT-3, UNIT-4 — Owner: Construção

- **Goal:** gabarito em tabela, questões incompletas, tipos, repetição e o diálogo com estimativa.
- **Definition of Done:** o comando de verificação e o e2e passam; a tabela de gabarito liga certo e nunca liga errado nas fixtures; item sem resposta não é aprovado; importar duas vezes não duplica; o diálogo mostra os estados do `mockups/refined.html`.
- **Confidence hypothesis:** média; os formatos de tabela de gabarito variam (R-3).
- **Risks and sequencing:** UNIT-2, UNIT-3 e UNIT-4 em qualquer ordem depois da UNIT-1; o `import_summary` é preenchido na UNIT-3.

### BOLT-3 — Units: UNIT-5 — Owner: Construção

- **Goal:** acompanhar a importação e entender o resultado na tela.
- **Definition of Done:** o comando de verificação e o e2e passam; o e2e importa a fixture e revisa um item completo e um incompleto; todos os estados do `mockups/refined.html` estão implementados.
- **Confidence hypothesis:** alta; reaproveita a tela de execuções e Revisar.
- **Risks and sequencing:** depende de UNIT-2, UNIT-3 e UNIT-4.

### BOLT-4 — Units: UNIT-6 — Owner: Construção

- **Goal:** medir a qualidade com o modelo real e fechar a intent.
- **Definition of Done:** o comando de verificação e o `pnpm e2e` completos passam; cobertura global ≥ 80%; `pnpm eval:import` roda e imprime fidelidade, recall e gabaritos (ou a medição fica como pendência humana); guia e codekb atualizados.
- **Confidence hypothesis:** média; a meta depende do modelo real.
- **Risks and sequencing:** última; depende das demais.

## Tasks

### UNIT-1 Núcleo da extração (esqueleto)   Status: not started

- [ ] T-1.1 Rodar `xvfb-run -a pnpm e2e` como baseline e registrar as falhas anteriores — covers A10 — files: `.aidlc/261120-import-exam-questions/construction/build-and-test.md` — test: saída registrada
- [ ] T-1.2 Acrescentar a coluna nula `import_summary` a `generation_run` no esquema Drizzle e gerar a migration 0008 — covers FR-13, NFR-7 — files: `src/core/db/workspace-schema.ts`, `src/core/db/migrations/workspace/0008_*.sql` — test: teste de migração abre um banco 0007 populado
- [ ] T-1.3 Criar `examUnits(materialId)`: lê do banco as unidades com papel `exam_question` e os trechos de contexto (`motivating_text`, `commentary`), usando os rótulos já corrigidos pelo estudante — covers FR-19, FR-4 — files: `src/core/examimport/units.ts` — test: `units.test.ts` (unidade, contexto, rótulo corrigido, material sem análise)
- [ ] T-1.4 Criar o esquema `extractBatchSchema` e o prompt de transcrição (citações, nunca reescrever) — covers FR-5 — files: `src/core/examimport/schemas.ts`, `prompts.ts` — test: `prompts.test.ts` (conteúdo: "verbatim", tipos, sem inventar gabarito)
- [ ] T-1.5 Criar `cleanSpan`: junta quebra de linha dentro do parágrafo e a hifenização de fim de linha, e tira cabeçalho e rodapé repetidos (linha idêntica em 3 ou mais páginas); não muda palavras, pontuação nem números — covers FR-6 — files: `src/core/examimport/cleanup.ts` — test: `cleanup.test.ts` (hifenização, quebras, cabeçalho, nada mais muda)
- [ ] T-1.6 Criar `FieldVerifier.locateField(unitText, quote)` sobre `locateQuote` e devolver o trecho original limpo; campo não achado vira "texto não bate" — covers FR-7, NFR-1 — files: `src/core/examimport/verify.ts` — test: `verify.test.ts` (cópia exata, aspas e hífens, campo alterado)
- [ ] T-1.7 Criar `ExamImportService.start`: cria a run `exam_import`, enfileira o job cancelável com progresso por unidade, monta lotes (teto de 9000 caracteres), chama o modelo (até 3 tentativas por lote em `PROVIDER_ERROR`) e grava `item` `document` em `draft` com `chunk_id`, `quote`, página; a resposta só entra por `answer_quote` verificada — covers FR-4, FR-5, FR-13, NFR-6 — files: `src/core/examimport/service.ts`, `src/core/core.ts` — test: `service.test.ts` com LLM scriptado (itens gravados, descarte, cancelamento, repetição)
- [ ] T-1.8 Acrescentar `origin = "document"` à lista de origens e ao `QuestionPayload` os campos opcionais `answerSource` e `answerPage` — covers FR-13 — files: `src/core/generation/schemas.ts`, `src/core/review/service.ts` — test: `review` e `schemas` testes existentes seguem passando
- [ ] T-1.9 Contrato e IPC: canal `exam:start` em `channel-names.ts` e `channels.ts`, handler, teste de roteador e `fake-mind.ts` — covers FR-1, NFR-5 — files: `src/core/contracts/channel-names.ts`, `channels.ts`, `src/main/ipc/handlers.ts`, `src/main/ipc/router.test.ts`, `src/renderer/test/fake-mind.ts` — test: `channels.test.ts` e `router.test.ts`
- [ ] T-1.10 Resposta do provedor offline para `ExtractBatch` — covers FR-18 — files: `src/core/llm/scripted.ts` — test: teste do provedor com a fixture
- [ ] T-1.11 Ação "Importar questões do documento…" no menu do material, iniciando direto; string pt-BR em `strings.ts` — covers FR-1 — files: `src/renderer/src/pages/LibraryPage.tsx`, `strings.ts` — test: `library.test.tsx`
- [ ] T-1.12 Teste do esqueleto: o serviço importa uma fixture de unidades com LLM scriptado, e os itens têm texto idêntico ao documento — covers FR-5, FR-6, FR-7, NFR-1 — files: `src/core/examimport/service.test.ts`, `fixtures/exam/` — test: o próprio teste
- [ ] T-1.13 Rodar o comando de verificação e pedir a aprovação do esqueleto — covers DoD — files: `tasks.md`, `state.md` — test: exit 0

### UNIT-2 Gabarito em tabela e questão incompleta   Status: not started

- [ ] T-2.1 Criar `AnswerKeyTable.parseKeys`: acha pares número–resposta ("7 – B", "07) C", "7: E", em linha ou coluna, com ao menos 5 pares seguidos) de forma determinística — covers FR-9, NFR-3 — files: `src/core/examimport/answer-key.ts` — test: `answer-key.test.ts` (formatos, tabela falsa, resposta ambígua não liga)
- [ ] T-2.2 Ler o número da questão do enunciado e ligar a resposta da tabela; registrar `answerSource` e `answerPage` — covers FR-9 — files: `src/core/examimport/service.ts` — test: `service.test.ts` (liga por número, sem número não liga)
- [ ] T-2.3 Ler a resposta de `answer_quote` por regra (letra A a E, C ou E) e rejeitar o que não bate — covers FR-9, NFR-3 — files: `src/core/examimport/verify.ts` — test: `verify.test.ts`
- [ ] T-2.4 Gravar item sem resposta como incompleto (`answer = ""`); comentário ausente grava explicação vazia e alternativas sem "porquê" — covers FR-10, FR-11 — files: `src/core/examimport/service.ts` — test: `service.test.ts` (sem gabarito, sem comentário)
- [ ] T-2.5 `ReviewService`: item `document` sem resposta conta em `skipped` ao aprovar e `itemInfo` ganha `incomplete`, `answerSource` e `answerPage`; editar a resposta o completa — covers FR-10, FR-16 (dado) — files: `src/core/review/service.ts`, `src/core/contracts/channels.ts`, `fake-mind.ts` — test: `review.test.ts`, `channels.test.ts`
- [ ] T-2.6 Verificar que a prática e as estatísticas aceitam item com explicação vazia — covers FR-11 (A14) — files: `src/core/study/`, `src/renderer/src/pages/PracticePage.tsx` — test: teste de prática com explicação vazia
- [ ] T-2.7 Rodar o comando de verificação — covers DoD — files: `tasks.md`, `state.md` — test: exit 0

### UNIT-3 Tipos, texto motivador e repetição   Status: not started

- [ ] T-3.1 Reconhecer múltipla escolha de 4 ou 5 alternativas e certo/errado; `other` e alternativas fora do esperado não são importadas e contam como "não reconhecidas" — covers FR-8 — files: `src/core/examimport/service.ts` — test: `service.test.ts` (discursiva, 3 alternativas, certo/errado)
- [ ] T-3.2 Repetir o texto motivador, copiado, no enunciado de cada questão do mesmo texto — covers FR-12 — files: `src/core/examimport/service.ts` — test: `service.test.ts` (duas questões sobre o mesmo texto)
- [ ] T-3.3 Chave de repetição: enunciado normalizado (espaços, caixa, acentos) entre as runs `exam_import` do mesmo material; pular e contar — covers FR-14 — files: `src/core/examimport/dedupe.ts`, `service.ts` — test: `dedupe.test.ts`, importação em duas rodadas
- [ ] T-3.4 Preencher e gravar `import_summary` (encontradas, importadas, incompletas, sem comentário, não reconhecidas, texto que não bate, puladas, cancelada); a soma bate com o total — covers FR-15 (dado) — files: `src/core/examimport/service.ts`, `src/core/contracts/channels.ts`, `fake-mind.ts` — test: `service.test.ts` (soma das categorias)
- [ ] T-3.5 Rodar o comando de verificação — covers DoD — files: `tasks.md`, `state.md` — test: exit 0

### UNIT-4 Estimativa e diálogo de importação   Status: not started

- [ ] T-4.1 `ExamImportService.estimate`: contagem aproximada de unidades `exam_question`, divisão por tipo por regras simples, presença de tabela de gabarito, `alreadyImported`, custo e custo da análise; sem chamar o modelo — covers FR-2, NFR-4 — files: `src/core/examimport/service.ts` — test: `service.test.ts` (sem chamada ao provedor)
- [ ] T-4.2 Canal `exam:estimate` com `blocked` por chave, consentimento e limite mensal — covers FR-2, FR-17 — files: `src/core/contracts/channel-names.ts`, `channels.ts`, `handlers.ts`, `router.test.ts`, `fake-mind.ts` — test: `channels.test.ts`, `router.test.ts`
- [ ] T-4.3 Em `exam:start`, analisar o material primeiro quando faltar e parar com o motivo se a análise falhar — covers FR-3 — files: `src/core/examimport/service.ts` — test: `service.test.ts` (sem análise, falha)
- [ ] T-4.4 Diálogo de importação com os 8 estados do mockup; o menu passa a abrir o diálogo; strings pt-BR — covers FR-2, FR-3, FR-17 — files: `src/renderer/src/components/ExamImportDialog.tsx`, `LibraryPage.tsx`, `strings.ts` — test: `exam-import-dialog.test.tsx`
- [ ] T-4.5 Spec e2e do diálogo: abrir pelo menu, ver a contagem e iniciar, com LLM mockado — covers FR-1, FR-2 — files: `tests/e2e/exam-import.spec.ts` — test: `xvfb-run -a pnpm e2e`
- [ ] T-4.6 Rodar o comando de verificação e o e2e — covers DoD — files: `tasks.md`, `state.md` — test: exit 0

### UNIT-5 Progresso, resumo e Revisar   Status: not started

- [ ] T-5.1 Linha da run `exam_import` em Gerar com barra, Cancelar (via `generation:cancel`) e os estados cancelada e limite mensal — covers FR-4 (tela), NFR-6 — files: `src/renderer/src/pages/GeneratePage.tsx`, `strings.ts` — test: `generate.test.tsx`
- [ ] T-5.2 Resumo da execução com as categorias de `import_summary` e a nota do que ficou para importar de novo — covers FR-15 — files: `src/renderer/src/pages/GeneratePage.tsx`, `strings.ts` — test: `generate.test.tsx` (as categorias e a soma)
- [ ] T-5.3 Revisar: selos "Importada do documento" e "Incompleta: sem gabarito", gabarito com a fonte, comentário do professor, Aprovar desabilitado com motivo visível, "Ver no PDF" — covers FR-16, FR-10 — files: `src/renderer/src/pages/ReviewPage.tsx`, `strings.ts` — test: `items.test.tsx` ou `review.test.tsx`
- [ ] T-5.4 Spec e2e: importar a fixture, revisar um item completo e um incompleto (escolher a resposta e aprovar) — covers US-1 a US-6 — files: `tests/e2e/exam-import.spec.ts` — test: `xvfb-run -a pnpm e2e`
- [ ] T-5.5 Rodar o comando de verificação e o e2e — covers DoD — files: `tasks.md`, `state.md` — test: exit 0

### UNIT-6 Avaliação e verificação final   Status: not started

- [ ] T-6.1 Fixtures de provas reais anonimizadas (texto de trechos e resultado esperado por questão) — covers NFR-1, NFR-2, NFR-3 — files: `src/core/examimport/test/fixtures/` — test: carregadas por `eval`
- [ ] T-6.2 Script `pnpm eval:import`: roda com o modelo real e imprime fidelidade, recall e gabaritos corretos — covers NFR-1, NFR-2, NFR-3 — files: `scripts/eval-import.ts`, `package.json` — test: execução manual
- [ ] T-6.3 Teste de que os prompts e a geração não mudaram — covers FR-20 — files: `src/core/generation/prompts.test.ts`, `questions.test.ts` — test: passam sem alteração
- [ ] T-6.4 Guia do estudante: importar questões do documento — covers US-1 — files: `docs/guides/study-guide.md` — test: revisão
- [ ] T-6.5 Atualizar o codekb (`areas/` e `api.md`) e registrar a retrospectiva — covers DoD — files: `.aidlc/codekb/MIND/` — test: revisão
- [ ] T-6.6 Rodar o comando de verificação, o `xvfb-run -a pnpm e2e` completo e registrar a cobertura (≥ 80%) — covers NFR-8 — files: `construction/build-and-test.md` — test: exit 0
