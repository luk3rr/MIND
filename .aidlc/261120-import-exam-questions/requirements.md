# Requirements — import-exam-questions

## Original request

> Se eu tenho um PDF com questões gabarito e comentário do professor, eu consigo pedir ao mind que export as questoes exatamente como elas são?

Contexto da conversa: o MIND hoje gera questões novas e não copia as do documento (`SCOPE_QUESTION_RULES`); não existe exportação de questões. Esta intent parte do item BL-7 do backlog (importar as questões do próprio documento, modo de transcrever, não de criar).

## 1.1 Intent & stakeholders

**Intenção, em termos de produto.** Quando o material enviado já traz questões de prova, com gabarito e comentário do professor, o estudante quer **trazê-las para o MIND como elas são**, em vez de o app escrever questões novas inspiradas nelas. Hoje o MIND só gera (`SCOPE_QUESTION_RULES` manda não copiar questão de prova) e não existe transcrição nem exportação de questões. [src: Original request; src: src/core/generation/question-prompts.ts]

**Problema.** O estudante que tem uma lista de questões comentadas perde o gabarito e o comentário do professor, que são o valor do material, e recebe questões reescritas pelo modelo, com a resposta e a explicação do próprio modelo. [src: Original request]

**Usuários.** O estudante, único usuário do app (desktop, local). Materiais de conteúdo e questões, ou só de questões. [src: 261119-generation-relevance § 1.1]

**Partes interessadas.**

| Papel | Quem | O que quer |
|---|---|---|
| Decide | o autor do app (também estudante) | questões idênticas ao PDF, sem retrabalho |
| Afetado | o estudante | praticar com as questões e os comentários originais |
| Consultado | — | sem outras partes (app local, uso individual) |

**Decisões desta etapa.**
- **Destino: importar para o MIND.** As questões do PDF viram itens do app, praticáveis como as geradas e marcadas como importadas do documento. Exportar para arquivo (Markdown, CSV, JSON) fica fora desta intent. [src: Q1 de 1.1]
- **Fidelidade: literal, com limpeza de formatação.** Enunciado, texto motivador, alternativas, gabarito e comentário do professor são copiados sem reescrever; só se ajustam quebras de linha, hifenização e numeração para ficar legível. [src: Q2 de 1.1]
- **Lacunas: entram como rascunho.** Questão sem gabarito entra marcada como incompleta, sem o modelo inventar a resposta; o estudante informa a resposta ou descarta. O comentário do professor é opcional: questão sem comentário entra completa, com a explicação vazia (como já aceita a importação de planilha). [src: Q3 de 1.1; Q1 de 2.3]
- Toda questão importada guarda o trecho de origem verbatim, e o app confere que o texto copiado existe no PDF. [mem: M-1, M-13]
- O código é escrito em inglês e os textos de tela em pt-BR (M-8). [mem: M-8]

**Critério de sucesso.** Fixtures de trechos reais anonimizados de provas, com o resultado esperado por questão; o teste mede texto idêntico (após a limpeza), gabarito correto e nenhuma questão perdida ou inventada. A meta numérica é definida em 2.3. [src: Q4 de 1.1]

**Não objetivos.** Exportar para arquivo; o modelo pedir contexto extra de outra página (BL-8); reimportar de documentos já enviados antes desta versão sem ação do estudante; mudar a geração de questões novas. [src: backlog]

### Assumptions & open questions
- A1 (1.1): a extração roda por pedido do estudante, material a material, e não substitui a geração — confirmed: no
- A2 (1.1): questões com texto motivador compartilhado (vários itens sobre o mesmo texto) repetem o texto em cada item — confirmed: no
- A3 (1.1): o comentário do professor vira o campo de explicação do item importado — confirmed: no
- Aberta: como o app distingue um comentário do professor de um trecho de aula comum (tratar em 1.3 e 2.3).
## 1.3 Feasibility, constraints & RAID

**Avaliação: viável, com risco moderado.** A intent anterior (generation-relevance) já entregou quase toda a base: [src: src/core/analysis/classifier.ts; src/core/db/workspace-schema.ts]
- **Papéis por trecho.** Cada trecho recebe `role` (`concept`, `example`, `exam_question`, `motivating_text`, `commentary`, `other`), `starts_unit` e `unit`. Uma questão inteira (texto motivador, enunciado, alternativas, gabarito e comentário) já é agrupada numa unidade que não se divide. O papel `commentary` cobre o comentário do professor.
- **Itens com origem.** A tabela `item` já tem `origin` (`generated`, `manual`, `reader`, `import`), `chunk_id`, `quote`, `source_page`, `status` (`draft` por padrão) e `payload_json` versionado. Um item importado do documento cabe nesse modelo; falta a origem `document` (ou reaproveitar `import`) e um marcador de rascunho incompleto.
- **Revisão e prática.** Itens `draft` já passam pela revisão da Biblioteca e, aprovados, vão para a prática; nada disso muda.
- **Provedor offline.** Todo esquema novo de saída do LLM precisa de resposta no `scriptedCardProvider` (M-18).

**O que é novo e é o centro do risco.**
- **Extração literal** é outra tarefa do modelo: transcrever em vez de criar. É preciso um esquema de saída próprio (enunciado, texto motivador, alternativas, gabarito, comentário) e prompts que proíbem reescrever.
- **Checagem literal.** Cada campo extraído precisa existir no texto do trecho depois da limpeza de formatação (quebras de linha, hifenização, numeração). Sem um normalizador confiável, a checagem gera falsos negativos; é o ponto técnico mais delicado.
- **Questões que cruzam páginas ou trechos.** Os trechos nunca atravessam página ou seção (`chunker.ts`), então uma questão pode estar em vários trechos; a unidade da análise já os reúne, mas uma questão cortada entre unidades vira rascunho incompleto (o pedido de contexto extra é o BL-8, fora de escopo).
- **Gabarito em outro lugar.** Muitas provas trazem o gabarito numa tabela no fim do documento. Se a extração só olhar a unidade da questão, o gabarito não será achado. Precisa de decisão em 2.3.
- **PDF escaneado ou com layout em colunas.** O texto extraído pode vir embaralhado (alternativas fora de ordem). A OCR e a extração de PDF já existem, mas a qualidade do texto limita a fidelidade.

**Registro de restrições.**

| ID | Restrição | Origem |
|---|---|---|
| C-1 | Sem porta de rede; renderer só fala por IPC tipado e validado com zod | M-9 |
| C-2 | Itens importados do documento guardam o trecho de origem verbatim | M-1, M-13 |
| C-3 | Migrations aditivas e geradas com `pnpm db:generate`; dados do usuário nunca apagados | M-10 |
| C-4 | Esquema novo de saída do LLM ganha resposta no provedor offline | M-18 |
| C-5 | Fluxo de tela novo ganha spec e2e no Electron real | M-14, M-15 |
| C-6 | Código, comentários e commits em inglês; textos de tela em pt-BR; cabeçalho de arquivo | M-8 |
| C-7 | Dependências novas com licença compatível com AGPL-3.0 | M-6 |

**RAID.**

| ID | Tipo | Item | Resposta |
|---|---|---|---|
| R-1 | Risco | O modelo reescreve em vez de transcrever | Checagem literal por campo; campo que não bate descarta a questão ou a marca como rascunho com aviso |
| R-2 | Risco | Normalização rígida demais rejeita transcrições corretas | Fixtures com PDFs reais; normalizador testado isoladamente |
| R-3 | Risco | Gabarito fora da unidade da questão | Decidir em 2.3 se a extração lê uma tabela de gabarito do material |
| R-4 | Risco | Custo de tokens: a extração roda sobre os trechos de questão do material inteiro | Rodar só nas unidades com papel `exam_question`; estimativa mostrada antes, como na geração |
| A-1 | Assunção | A análise por papéis já cobre bem o material do estudante | Medir nas fixtures; se falhar, melhorar o classificador dentro da intent |
| I-1 | Pendência | A medição com o modelo real da intent anterior (NFR-1) continua aberta | Fora desta intent; esta teria a sua própria medição manual |
| D-1 | Dependência | Análise dos trechos concluída antes da extração | A extração usa `unit` e `role`; material sem análise é analisado antes, como na geração (ADR-7 da intent anterior) |

**Recomendação: GO.** Reaproveita a análise, o modelo de itens e a revisão existentes; o risco está na checagem literal e no gabarito separado, ambos resolvidos em 2.3 e tratados com fixtures.

### Assumptions & open questions
- A4 (1.3): a extração roda só nas unidades com papel `exam_question` (com `motivating_text` e `commentary` como parte da unidade) — confirmed: no
- A5 (1.3): a checagem literal compara texto normalizado (espaços, hifenização, quebras) e não bytes — confirmed: no
- Aberta: ler o gabarito de uma tabela no fim do material (R-3) — decidir em 2.3.
## 1.4 Scope

**Dentro do escopo.**
- Ação **"Importar questões do documento"** por material, na Biblioteca, com estimativa de custo antes de rodar. O resultado cai na revisão como rascunhos. [src: Q3 de 1.4]
- Extração **literal** (com a limpeza de formatação de 1.1) de enunciado, texto motivador, alternativas, gabarito e comentário do professor, só nas unidades com papel `exam_question`. [src: 1.1; A4 de 1.3]
- **Tipos reconhecidos:** os que o app já tem: múltipla escolha de 4 ou 5 alternativas e certo/errado. Questão de outro formato (discursiva, associação) não é importada e entra no resumo como "não reconhecida". [src: Q2 de 1.4]
- **Gabarito em tabela separada:** quando a questão não traz a resposta, a extração procura uma tabela de gabarito no material e liga pelo número da questão; sem achar, a questão vira rascunho incompleto. [src: Q1 de 1.4]
- **Rascunho incompleto** (sem gabarito) marcado e visível na revisão, sem o modelo inventar a resposta; comentário ausente não torna a questão incompleta. [src: 1.1; Q1 de 2.3]
- **Checagem literal** de cada campo contra o texto do trecho, e item guarda `chunk_id`, `quote` e página. [mem: M-1, M-13]
- **Sem duplicar:** repetir a importação no mesmo material pula as questões já importadas (enunciado normalizado) e informa quantas foram puladas. [src: Q4 de 1.4]
- Resumo ao fim: importadas, rascunhos incompletos, puladas por repetição, não reconhecidas. [src: derivado de 1.1]
- Provedor offline, fixtures, testes de unidade e e2e. [mem: M-5, M-14, M-15, M-18]

**Fora do escopo.**
- Exportar as questões para arquivo (Markdown, CSV, JSON, Anki). [src: Q1 de 1.1]
- Tipo novo de item discursivo. [src: Q2 de 1.4]
- O modelo pedir a página anterior ou seguinte (BL-8). [src: backlog]
- Importação automática no envio do material. [src: Q3 de 1.4]
- Gerar questões novas a partir das importadas e mudar o fluxo de geração.
- Reavaliar materiais já enviados sem ação do estudante.

**Limite do MVP.** Um material com questões e gabarito, importado por um botão, vira rascunhos fiéis na revisão; ao aprovar, são praticados como qualquer outra questão.

**Backlog.** Nenhuma ideia nova ficou de fora além da exportação para arquivo e do tipo discursivo; ambas entram em `.aidlc/backlog.md` como BL-10 e BL-11 (M-16).

### Assumptions & open questions
- A6 (1.4): o número da questão é a chave para ligar uma tabela de gabarito; material sem numeração legível não liga — confirmed: no
- A7 (1.4): "já existe" compara o enunciado normalizado; mudança pequena de texto conta como outra questão — confirmed: no
## 2.3 Requirements

### Functional

| ID | Requirement | Rationale | Acceptance criteria | Priority | Source |
|---|---|---|---|---|---|
| FR-1 | The system shall offer the action "Importar questões do documento…" in the menu of each material in the Library. | The student starts the import per material. | Given an indexed material, when the student opens its menu, then the action is listed; for a material not indexed it is disabled. | Must | [src: Q3 de 1.4] |
| FR-2 | The system shall show, before running, a dialog with how many questions were found by type, whether an answer-key table was found, and the estimated cost. | The student decides knowing the cost and what will come. | Given an analyzed material with 18 exam questions, when the dialog opens, then it shows 18 questions by type, the key table state and a cost estimate, with no call to the model. | Must | [src: A8 de 1.6; mockups] |
| FR-3 | The system shall use the analysis of the material (roles and units); if the material was never analyzed, it shall analyze it first. | The units tell where each question starts and ends. | Given a material without analysis, when the student confirms, then the analysis runs before the extraction and its progress shows; if it fails, the import stops with the reason. | Must | [src: D-1 de 1.3] |
| FR-4 | The system shall run the extraction as a background job over the units with role `exam_question` (with their `motivating_text` and `commentary` chunks), with progress and cancellation. | Long jobs must not block the app. | Given a running import, when the student cancels, then the job stops, items already stored are kept and the summary says it was cancelled. | Must | [src: A4 de 1.3] |
| FR-5 | The system shall transcribe, for each question, the statement (with its motivating text), the alternatives, the answer key and the teacher's comment, without rewriting. | The core of the request. | Given a unit with a question, motivating text, four alternatives, key and comment, when imported, then each field equals the document text after the cleanup of FR-6. | Must | [src: 1.1] |
| FR-6 | The system shall clean only formatting: line breaks inside paragraphs, hyphenation at line ends, repeated spaces and page headers and footers; it shall not change words, punctuation, numbers or order. | The text must stay legible and identical. | Given "acen-\ntuação" split by a line break, when cleaned, then the result is "acentuação"; given any other difference, then it is not accepted. | Must | [src: Q2 de 1.1] |
| FR-7 | The system shall check each transcribed field against the text of its chunks (normalized for spaces and hyphenation) and shall discard a question whose field does not match, counting it in the summary. | A rewritten question must never enter as if literal. | Given a field the model changed, when checked, then the question is discarded and counted as "texto não bate"; given an exact copy, then it is kept. | Must | [src: R-1 de 1.3] |
| FR-8 | The system shall recognize multiple choice with 4 or 5 alternatives and certo/errado; a question of another format shall not be imported and shall be counted as "não reconhecida". | Types the app already has. | Given a discursive question, when imported, then no item is created and the summary counts it as not recognized. | Must | [src: Q2 de 1.4] |
| FR-9 | When the question does not carry its answer, the system shall look for an answer-key table in the material and link it by the question number; if none is found or the number does not match, the question shall be an incomplete draft. | Many exams put the key at the end. | Given a key table "7 – B" and a question numbered 7 without answer, when imported, then the answer is B and the source of the key is recorded; given no table, then the question is incomplete. | Must | [src: Q1 de 1.4] |
| FR-10 | The system shall import a question without an answer as a draft marked incomplete and shall not let it be approved until the student informs the answer; discarding stays possible. | The model must not invent the key. | Given an incomplete draft, when the student opens it in Revisar, then Aprovar is disabled until an answer is chosen. | Must | [src: Q3 de 1.1] |
| FR-11 | The teacher's comment shall be optional: a question without a comment shall be complete, with an empty explanation and alternatives without "porquê". | Not every document has comments. | Given a question with key and no comment, when imported, then it is a complete draft with an empty explanation and can be approved. | Must | [src: Q1 de 2.3] |
| FR-12 | When several questions share a motivating text, the system shall repeat that text, copied literally, in the statement of each one. | Each item is self-contained. | Given two questions on one text, when imported, then both statements start with the same text. | Should | [src: Q2 de 2.3] |
| FR-13 | The system shall store each imported question as an item with origin "document", the chunk of origin, the verbatim quote, the page and the status `draft`, under a run of the import. | Traceability and review. | Given an imported question, when stored, then `origin`, `chunk_id`, `quote`, `source_page` and `status` are filled; "Ver no PDF" opens the page. | Must | [mem: M-1, M-13] |
| FR-14 | The system shall skip a question whose normalized statement already exists among the items imported from the same material, and report how many were skipped. | Repeating the import must not duplicate. | Given a material imported twice, when the second import ends, then no new item exists and the summary says "N já existiam". | Must | [src: Q4 de 1.4] |
| FR-15 | The system shall show a summary at the end: found, imported, incomplete, without comment, not recognized, discarded for a text that does not match, and skipped. | The student sees what happened. | Given an import with each case, when it ends, then each count is shown and the sum matches the found total. | Must | [src: 1.4; mockups] |
| FR-16 | Revisar shall show, on an imported item, the badge "Importada do documento", the badge "Incompleta" when there is no answer, and the teacher's comment when it exists. | The student tells imported from generated. | Given an imported item, when listed in Revisar, then the badges and the comment show. | Must | [src: mockups] |
| FR-17 | The system shall block the import with a clear message when there is no provider key, no consent or the monthly limit is reached, and shall stop a running import at the limit, keeping what was stored. | Same rules as generation. | Given no key, when the student opens the dialog, then the action is disabled with a link to Configurações. | Must | [mem: M-9] |
| FR-18 | The system shall have a response for the new output schema in the offline provider. | Offline runs and e2e. | Given the offline provider, when importing the fixture, then the run ends with items. | Must | [mem: M-18] |
| FR-19 | The student shall be able to correct the role and unit of a chunk (existing feature) before importing, and the import shall use the corrected labels. | The classifier can err. | Given a chunk relabeled as `exam_question`, when imported, then its unit is read. | Should | [src: codekb areas/generation.md] |
| FR-20 | Importing shall not change how cards and questions are generated. | Scope. | The existing generation tests keep passing with no change in the prompts. | Must | [src: 1.4] |

### Non-functional

| ID | Category | Measurable target | Verification | Source |
|---|---|---|---|---|
| NFR-1 | Fidelity | 0 accepted fields differ from the document text after the cleanup of FR-6, on the fixtures | Unit test of the check and `pnpm eval:import` with the real model | [src: Q3 de 2.3] |
| NFR-2 | Recall | At least 95% of the questions of the fixtures are found | `pnpm eval:import` (manual, outside CI) | [src: Q3 de 2.3] |
| NFR-3 | Answer accuracy | 100% of the answers the app links equal the document key; an answer it cannot link makes the question incomplete | Fixtures, unit tests and `pnpm eval:import` | [src: Q3 de 2.3] |
| NFR-4 | Cost | The estimate is shown before the import; the cost counts in the monthly limit | Unit test; e2e of the dialog | [mem: M-9] |
| NFR-5 | Privacy and security | No network port; the renderer talks only through typed zod IPC; chunk text goes only to the configured provider, as in generation | Router and contract tests | [mem: M-9] |
| NFR-6 | Responsiveness | The import runs as a job; the screen stays usable; progress updates at least once per processed unit | Job test; e2e | [src: FR-4] |
| NFR-7 | Data safety | Migration additive with nullable columns; no data of the user is lost | Migration test | [mem: M-10] |
| NFR-8 | Tests | Coverage stays at 80% or more; one e2e of the import flow in the real Electron; the verification command passes | Verification command and `xvfb-run -a pnpm e2e` | [mem: M-14, M-15] |
| NFR-9 | Language | Code, comments and commits in English; screen texts in pt-BR in `strings.ts` | Lint and review | [mem: M-8] |

### Constraints · Out of scope · Glossary

- **Constraints:** C-1 to C-7 of § 1.3.
- **Out of scope:** § 1.4.
- **Glossary:** *unidade*: grupo de trechos que forma uma questão inteira; *incompleta*: questão importada sem gabarito; *gabarito*: a resposta certa da questão; *tabela de gabarito*: lista de números de questão e respostas, em geral no fim do documento; *literal*: igual ao documento depois da limpeza de formatação.

### Assumptions & open questions
- A13 (2.3): a limpeza remove cabeçalhos e rodapés repetidos de página; a regra exata é decidida em 2.6 e testada com fixtures — confirmed: no
- A14 (2.3): a explicação de uma questão importada sem comentário fica vazia e a tela de prática lida com isso (a importação de planilha já cria itens assim) — confirmed: no
- A15 (2.3): as fixtures são algumas dezenas de questões de provas reais anonimizadas, em um ou dois PDFs; o tamanho final é decidido em 2.9 — confirmed: no
## 2.4 User stories

Persona única: **Estudante** (usa o MIND no desktop, com PDFs de provas e listas de exercícios comentadas).

### US-1 Importar as questões de um material  (FR-1, FR-2, FR-3, FR-4, FR-17, FR-18)  Persona: Estudante
Como estudante, quero pedir ao MIND que importe as questões de um material, vendo antes quantas são e quanto custa, para trazê-las sem escrevê-las à mão.
- AC1: Dado um material indexado, quando abro o menu dele na Biblioteca, então vejo "Importar questões do documento…".
- AC2: Dado um material analisado, quando abro o diálogo, então vejo a contagem por tipo, se há tabela de gabarito e o custo estimado, sem chamada ao modelo.
- AC3: Dado um material sem análise, quando confirmo, então ele é analisado antes e o progresso aparece.
- AC4: Dado que não há chave, consentimento ou limite mensal, então o botão fica desabilitado com o motivo e o atalho às Configurações.
- AC5: Dada uma importação em andamento, quando cancelo, então ela para e o que já foi guardado fica.

### US-2 Questões idênticas ao PDF  (FR-5, FR-6, FR-7, FR-12, FR-13)  Persona: Estudante
Como estudante, quero que enunciado, texto motivador e alternativas sejam copiados como estão no documento, para estudar exatamente a questão da prova.
- AC1: Dada uma questão no PDF, quando importada, então enunciado, alternativas e texto motivador são iguais ao documento depois de ajustar só quebras de linha, hifenização, espaços e cabeçalhos.
- AC2: Dado um campo que o modelo alterou, então a questão é descartada e contada como "texto não bate".
- AC3: Dadas duas questões sobre o mesmo texto motivador, então o texto aparece, igual, no enunciado das duas.
- AC4: Dado um item importado, então ele guarda a página e o trecho de origem, e "Ver no PDF" abre o lugar.

### US-3 Gabarito e comentário do professor  (FR-9, FR-11)  Persona: Estudante
Como estudante, quero manter o gabarito e o comentário do professor, para conferir a resposta e entender o porquê.
- AC1: Dada uma questão com gabarito junto dela, então a resposta é a do documento.
- AC2: Dado um gabarito numa tabela no fim do documento, então é ligado pelo número da questão.
- AC3: Dada uma questão com comentário do professor, então o texto vai inteiro para a explicação.
- AC4: Dada uma questão sem comentário e com gabarito, então ela entra completa, com a explicação vazia.

### US-4 Rascunho incompleto sem gabarito  (FR-10, FR-16)  Persona: Estudante
Como estudante, quero que uma questão sem gabarito entre marcada, sem resposta inventada, para decidir o que fazer.
- AC1: Dada uma questão sem gabarito e sem tabela que a cubra, então ela entra como rascunho "Incompleta".
- AC2: Dado um rascunho incompleto, então Aprovar fica desabilitado até eu escolher a resposta; Descartar continua possível.
- AC3: Dado qualquer item importado, então Revisar mostra o selo "Importada do documento" e o comentário do professor, quando existe.

### US-5 Importar de novo sem duplicar  (FR-14)  Persona: Estudante
Como estudante, quero repetir a importação sem criar duplicatas, para completar um material sem retrabalho.
- AC1: Dado um material já importado, quando importo de novo, então nada novo é criado e o resumo diz quantas já existiam.
- AC2: Dado um material com questões novas depois da primeira importação, então só as novas entram.

### US-6 Entender o resultado  (FR-8, FR-15, FR-20)  Persona: Estudante
Como estudante, quero um resumo claro do que entrou e do que ficou de fora, sem mudar o que a geração faz.
- AC1: Dada uma importação concluída, então o resumo mostra encontradas, importadas, incompletas, sem comentário, não reconhecidas, descartadas por texto que não bate e puladas, e a soma bate.
- AC2: Dada uma questão discursiva, então ela não é importada e conta como "não reconhecida".
- AC3: Dada a geração de cards e questões, então ela segue como antes, com os mesmos prompts e testes.

### US-7 Corrigir os rótulos antes de importar  (FR-19)  Persona: Estudante
Como estudante, quero corrigir o papel e a unidade de um trecho, para que uma questão mal classificada seja importada.
- AC1: Dado um trecho que o classificador marcou como outro papel, quando o corrijo para questão de prova, então a importação seguinte lê a sua unidade.

### Assumptions & open questions
- A16 (2.4): uma única persona basta (app local, uso individual) — confirmed: no
