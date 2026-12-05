# Matriz de paridade: MIND em Electron contra o app multiplataforma

Status: draft · Criada em 2026-11-28 (UNIT-10 da intent `261127-kmp-foundation`) · Revisar a cada intent concluída

Responde, para cada área do app atual, **onde ela será reescrita** e **em que estado está** no app novo. A R8 só
aposenta o Electron quando todas as linhas estiverem fechadas. O mapa geral das intents está em `roadmap.md`.

Fontes: as áreas vêm do codekb (`.aidlc/codekb/MIND/`); os canais vêm de `fixtures/parity/catalog/channels.json`
(115 canais e 5 eventos de `src/core/contracts/channel-names.ts`, em ca35bd4). A soma da coluna "Canais" é 115.

> O plano da intent falava em 16 áreas. A contagem real do codekb é **17**: a prática, o pré-teste e o feedback
> postergado formam uma área, e o caderno de erros é outra. A FR-11 vale com 17.

| # | Área | Código atual | Canais | Destino | Situação no app novo |
|---|---|---|---|---|---|
| 1 | Workspaces e backup | `src/core/workspaces/` | 8 | R4 (backup e exportação na R8) | Pronto: lista, abre, cria, renomeia e apaga, com o esquema do banco criado igual ao do TypeScript, e o Electron abre o que o app novo cria (R4b); exportar e importar o backup do workspace (zip com manifesto, banco e arquivos), iguais ao TypeScript e lidos de volta pelo Electron (kmp-backup) |
| 2 | Ingestão de materiais e OCR | `src/core/ingestion/` | 5 | R6 | Pronto (kmp-library-review): lista, renomear, disciplina, trechos e apagar iguais ao TypeScript, com a tela Biblioteca, e importar arquivos de texto e Markdown em segundo plano com os trechos iguais (kmp-ingest-text); PDF (PDFBox, só no desktop) e Word com os mesmos trechos e recusas nos arquivos gravados (kmp-ingest-documents); páginas da web com os mesmos materiais e recusas (kmp-ingest-web); OCR de PDF escaneado com o Tesseract embutido (kmp-ocr); `material:openOriginal` no desktop (kmp-open-original) |
| 3 | Análise e rótulos de trechos | `src/core/analysis/` | 4 | R6 | Pronto (kmp-library-review): corrigir o papel e o início de unidade de um trecho e o estado da análise; `material:analyze` e a análise automática depois de importar, com os mesmos papéis, unidades, disciplina, tarefas e mensagens enviadas ao modelo, e tarefas interrompidas marcadas ao reabrir (kmp-analysis) |
| 4 | Busca (BM25 e embeddings) | `src/core/retrieval/` | 4 | R6 | Pronto sem embeddings (kmp-library-review): a busca BM25 (`material:search`) com a mesma ordem e a mesma pontuação do TypeScript; embeddings ficam fora do corte (M-30, BL-31) |
| 5 | Geração e verificação de fonte | `src/core/generation/`, `src/core/verification/` | 7 | R6 | Pronto (kmp-generation): `generation:estimate`, `start`, `cancel` e `get` com as mesmas respostas, linhas e mensagens ao modelo que o TypeScript (verificação da citação, revisores, contas, segunda rodada e treino por tópico), e a tela Gerar; `selection:estimate` e `generate` (kmp-selection), usados no leitor |
| 6 | Revisão e aprovação | `src/core/review/` | 14 | R6 (tópicos na R4) | Pronto: `items:list` (R2), os tópicos (R4b) e, na kmp-review, `generation:list`, `review:list`, `get`, `approve`, `discard`, `approveAll`, `edit` (sem imagens), `discardApproved`, `restore` e `items:bulk` iguais ao TypeScript, com a tela Revisão; na kmp-authoring, `items:create` e `source:resolve` com o formulário "Novo item"; imagens e importar planilhas nas áreas 13 e 14 |
| 7 | Estudo (FSRS) | `src/core/study/`, `src/core/today/` | 6 | R4 | Pronto (R4, 1ª metade): fila diária, notas e desfazer gravando na cópia dos dados, ajustes e tela Hoje, reproduzidos contra as respostas do TypeScript; falta só a medição no tablet real |
| 8 | Prática, pré-teste e feedback postergado | `src/core/practice/` | 14 | R4 | Pronto (R4b): fila, respostas, os três modos de feedback, ajustes, pré-teste e as telas, reproduzidos contra as respostas do TypeScript; a seleção de filtros na tela veio na kmp-practice-filters (BL-25); falta a medição no tablet real |
| 9 | Caderno de erros | `src/core/notebook/` | 2 | R4 | Pronto (R4b): lista por tópico e o card feito de um erro, com o JSON do card idêntico ao do TypeScript, e as telas |
| 10 | Estatísticas e calibração | `src/core/stats/` | 3 | R4 | Pronto (R4, 1ª metade): visão geral, calibração e materiais iguais ao TypeScript, tela Estatísticas |
| 11 | Tempo de estudo e metas | `src/core/time/` | 12 | R4 | Pronto (R4, 1ª metade): cronômetro, pausa por inatividade e por perda de foco, metas, sessões, tela Tempo; o evento `time:changed` virou um fluxo na API |
| 12 | Leitor de PDF e recorte | `src/core/reader/` | 9 | R5 | Pronto no desktop (kmp-reader): no núcleo, `reader:info`, `page`, `text`, `search`, `locate`, `savePosition` e `cropRegion` com PDFBox no desktop e as mesmas respostas do TypeScript; a tela do leitor (zoom, rolagem contínua, busca, última página, trecho citado) e "Ver no PDF" no Estudar, na Revisão, no Caderno, na Prática e no Chat; marcar uma área da página para criar card do trecho, copiar o texto ou recortar a imagem de um card ou questão nova; gerar cards ou questões do trecho marcado (`selection:estimate` e `generate`, iguais ao TypeScript); o leitor em janela separada (uma por material, no lugar de `reader:openWindow`); anexar o recorte a um campo de um item existente; a caneta depende do tablet e não bloqueia o corte (M-27) |
| 13 | Criação manual, ajuda do modelo e importação | `src/core/authoring/`, `src/core/importing/`, `src/core/assist/` | 8 | R6 | Pronto: criação manual (kmp-authoring) e importar planilhas CSV, XLSX e .zip com imagens, com prévia, repetidas, tópicos e templates iguais ao TypeScript (kmp-import-sheets); a ajuda do modelo `assist:improve` (kmp-model-client) |
| 14 | Imagens | `src/core/images/` | 4 | R6 (renderização na R4) | Pronto no que o app novo precisa (kmp-images e kmp-images-write): `image:get`, `put` (pelos bytes), `stats` e `sweep` iguais ao TypeScript, a leitura do cabeçalho de PNG, JPEG, GIF e WebP provada com vetores, e as imagens dos itens vistas, anexadas, tiradas e limpas nas telas; na kmp-image-edit, por imagem: recortar as bordas e girar (guardando o original), legendar, reordenar e substituir; na kmp-image-paste, colar (Ctrl+V) e arrastar arquivos para o campo no desktop |
| 15 | Chat com citações | `src/core/chat/` | 3 | R7 | Pronto com a busca BM25 (kmp-chat): `chat:history`, `ask` e `clear` com as mesmas respostas, linhas e mensagens ao modelo que o TypeScript, e a tela Chat; a busca semântica opcional (área 4) ficou fora do corte (M-30, BL-31) |
| 16 | Configurações, consentimento e custos | `src/core/settings/`, `src/core/llm/` | 7 | R6 (chave e consentimento nunca sincronizam: garantido na R3, que só troca o `workspace.db`) | Pronto (kmp-settings): `settings:get`, `save`, `clearKey`, `setConsent` e `getCost` iguais ao TypeScript, a chave lida e escrita no formato do Electron, `testConnection` e `refreshModels` com a rede, e a tela Configurações; o cliente do modelo OpenRouter com a guarda de chave, consentimento e limite e o registro de custos (kmp-model-client) |
| 17 | Atualização automática | `src/core/update/` | 5 | R8 | Pronto o aviso (kmp-update, M-31): `update:state`, `check`, `setEnabled`, `dismiss` e `openRelease` com as mesmas respostas que o TypeScript, a faixa de aviso e o cartão em Configurações no desktop; a instalação continua manual. Os instaladores .deb e .msi saem do CI, com o app empacotado verificado por `--self-test` (kmp-packaging); publicados na release v1.0.0 (BL-32, 2026-12-05) |

Total de canais: 115.

**Conferência de 2026-12-03.** 108 dos 115 canais aparecem pelo nome no código ou nos testes Kotlin. Os outros 7 estão resolvidos de outro jeito ou fora do corte: `window:getState` e `window:setLastRoute` (ver Janela), `embeddings:status`, `enable` e `disable` (M-30, BL-31), `reader:openWindow` (janela própria do leitor) e `material:openOriginal` (abre o original pelo sistema, kmp-open-original). A conferência é por nome; no corte, os dados reais foram abertos numa cópia restaurada com as mesmas contagens do banco.

**Revisão tela por tela (kmp-cutover, 2026-12-03).** Depois de removido o Electron, a comparação com as telas antigas (commit `546ad9c`) achou e fechou: filtro, mistura, estudo antecipado, Ctrl+Z e ajustes do algoritmo em Estudar; cronômetro, tópicos fracos e questões a praticar em Hoje; ordem e pré-teste na Biblioteca; cronômetro visível nas outras telas; atualização de bancos de versões anteriores; e informações menores na importação, nas Estatísticas e na Biblioteca.

**Janela.** `window:getState` e `window:setLastRoute` não têm canal no app novo: o desktop lembra a janela, a pasta, o workspace e a seção em um arquivo próprio (kmp-remember).

**Sincronização (R3, sem canal no Electron).** O Electron não sincroniza e continua sem abrir porta. O app novo ganhou a sincronização por rede local (`docs/sync-protocol.md`), que não tem equivalente em canais; ela fica fora da contagem de 115.

## Interface (conferida em 2026-12-03)

A contagem de canais não vê o que é só de tela. Comparando os componentes do Electron com o app novo (por busca no
código, ainda sem uso lado a lado), faltam:

| # | O que falta | No Electron |
| --- | --- | --- |
| U1 | ~~Editar e descartar o item durante o estudo e a prática~~ feito (kmp-item-fix) | `ItemActions` |
| U2 | ~~Busca e paginação nas listas~~ feito (kmp-items e kmp-lists) | `ListControls` |
| U3 | ~~Ver a imagem em tamanho cheio~~ feito (kmp-lightbox) | `Lightbox` |
| U4 | ~~Gráficos nas estatísticas e no tempo; tempo por tópico e material, meta diária e tópicos fracos~~ feito (kmp-charts) | `ChartBlock` |
| U5 | ~~Ir a uma seção pelo teclado (Ctrl+S)~~ feito (kmp-switcher) | `QuickSwitcher` |
| U6 | ~~Escolher tema claro ou escuro~~ feito (kmp-theme) | `theme.ts` |
| U7 | ~~Comparar palavra a palavra a proposta do modelo~~ feito (kmp-proposal) | `wordDiff.ts` |
| U8 | ~~Escolher tópico digitando para filtrar~~ feito (kmp-topic-search) | `SearchCombobox` |
| U9 | ~~Passo a passo da primeira abertura (chave e consentimento)~~ feito (kmp-setup) | `SetupPage` |
| U10 | ~~Seção "Itens": todos os itens, com filtros, busca, páginas e ações em lote~~ feito (kmp-items); o filtro de tópico não é lembrado entre execuções | `ItemsPage` |
| U11 | ~~Acerto por tópico e "Ver itens" nas estatísticas~~ feito (kmp-lists) | `StatsPage` |
| U12 | ~~"Ajuda do modelo" ao editar um item~~ feito (kmp-proposal) | `EditItemDialog` |

## Eventos (5)

| Evento | Destino |
|---|---|
| `window:focus-requested`, `time:changed` | R4: `time:changed` virou `TimeApi.changes`; o foco da janela vira `AppFocus` |
| `job:progress`, `job:finished` | R6 |
| `update:available` | Sem evento: a tela lê o estado depois de cada verificação (kmp-update) |

## Como ler e manter

- **Destino** é a intent do `roadmap.md` que assume a área. Quando uma área se divide, o texto diz qual parte vai
  para qual intent (por exemplo, tópicos na R4 e o resto da revisão na R6).
- **Situação** diz só o que existe hoje no `kmp/`. "Parcial" nunca significa pronto: o critério de fechar a linha é
  o mesmo comportamento do Electron, provado por fixtures de paridade (como as do FSRS e do `cardView`).
- Cada intent, ao terminar, atualiza as linhas que tocou e confere se a soma dos canais ainda é 115 (ou a nova
  contagem, se o Electron ganhar canais antes do corte; o `channel-catalog.md` é regenerado por
  `pnpm fixtures:parity`).
- Mudanças que entram no Electron durante a migração (por exemplo, a importação de provas) devem ganhar uma linha
  nova ou um canal novo aqui, para a R8 não perdê-las.
