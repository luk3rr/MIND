# Tasks — material-folders-tags

## 2.9 Delivery plan

- **Verification command:** `make quality && ./gradlew :core:desktopTest :data:desktopTest :ui:desktopTest` por unit; `make check` no fim da intent (proposto 2026-12-06, a aprovar).
- Ordem pelo DAG do `design.md`. Um commit por unit, no mínimo (mais quando a unit tem partes que se provam sozinhas), direto na `main`, com a descrição em português simples no chat (M-36, memória de commit). CI: esperar o `CI (kmp)` anterior terminar antes de outro push com código.
- Provas pedidas pela M-42 (sorteios de semente fixa e varredura larga registrada), M-44 (leituras comparadas com as do código anterior num workspace grande fictício) e M-45 (cópia antes de converter, interrupção simulada).

### BOLT-1 — Units: UNIT-1, UNIT-2 — dados e núcleo
Goal: pastas e tags existem, sincronizam, convertem e são lidas e escritas pelo núcleo. DoD: testes de dados e núcleo verdes. Risco: refatorar a junção dos tópicos sem mudar seu comportamento; mitigado pela suíte de fusão atual.

### BOLT-2 — Units: UNIT-3, UNIT-4 — telas e documentação
Goal: a pessoa organiza e filtra na Biblioteca e no Gerar. DoD: testes de interface e capturas nos dois temas; `make check`.

## Tasks

### UNIT-1 Banco, sincronização e fusão   Status: verified (2026-12-06, exit 0)
Plano de código (a aprovar): `data/migrations/workspace/0013_material_folders_tags.sql` (tabelas, índice, gatilhos, visões, `material.folder_id`, `material_sync_au` recriado); `data/src/commonMain/sqldelight/workspace/.../MaterialFolder.sq`, `MaterialTag.sq`, `Material.sq`, `Views.sq`; `data/.../exchange/EntityRules.kt`, `BatchMerge.kt`, `TopicJoins.kt` → `NameJoins.kt`; registro da migração em `DataModule`/lista de migrações; `core/.../sync/HistorySummary.kt` e texto do tipo; `docs/sync-protocol.md`; codekb `data-model.md`.
- [x] T-1.1 Migração `0013` e `.sq`: tabelas, índices, gatilhos de log e de recusa de `DELETE`, visões vivas, coluna `folder_id` — covers FR-14, FR-16, NFR-1 — test: `RowExchangeTest.everyColumnOfTheSyncedTablesIsClassified` ampliado e teste de gatilhos
- [x] T-1.2 Regras de troca: `material_folder`, `material_tag` e `folder_id` em `WORKSPACE_RULES` na ordem certa — covers FR-15 — test: classificação, ida e volta de linhas
- [x] T-1.3 `NameJoins` (generaliza `TopicJoins`) e `BatchMerge` por família de tabelas com nome; repontar `folder_id` — covers FR-15 — test: os testes de tópicos existentes sem mudança de resultado, e novos de pastas (mesmo nome em dois aparelhos, anel de junções, material movido para pasta juntada ou apagada)
- [x] T-1.4 Convergência: sorteios de semente fixa na suíte com pastas e tags, e uma varredura larga registrada em `construction/` — covers NFR-3, M-42
- [x] T-1.5 Conversão: abrir banco da revisão `0012` (cópia temporária), cópia recuperável, falha simulada, banco mais novo recusado; leituras antes e depois num workspace grande fictício — covers FR-16, NFR-2, NFR-4, M-44, M-45
- [x] T-1.6 Backup do workspace: ida e volta com pastas, vínculos e tags; importação de backup da revisão anterior — covers FR-17
- [x] T-1.7 Tipo "Pastas" no histórico da sincronização — covers FR-19 — test: `HistorySummary`
- [x] T-1.8 `docs/sync-protocol.md` §3 e codekb `data-model.md` — covers docs

### UNIT-2 Núcleo: pastas, tags e filtro   Status: verified
Plano de código (a aprovar): `core/.../store/LibraryStore.kt` (+ `FolderRow`, leituras de pastas e tags, escritas de pasta, mover e tags), `core/.../library/LibraryService.kt`, `MaterialViews.kt`, novo `core/.../library/MaterialFilter.kt`, `core/.../contract/LibraryDtos.kt` e `ErrorCode.kt`, `core/.../LibraryApi.kt`, `MaterialImportApi`/serviço de importação (pasta de destino), `data/.../SqlLibrary.kt`, `SqlMaterialImportWriter.kt`.
- [x] T-2.1 DTOs e canais novos com padrão (fixtures de paridade lidas sem diferença) — covers contratos — test: `ContractTest`, `ParityFixturesTest`
- [x] T-2.2 Serviço de pastas: criar, renomear, apagar (devolve materiais) com as regras de nome — covers FR-1..FR-3 — test: serviço com armazém falso e cenário com banco temporário
- [x] T-2.3 Mover e "nova pasta e mover" em uma transação — covers FR-4, FR-5
- [x] T-2.4 Tags: `setTags`, unicidade sem diferenciar maiúsculas, limites, remover e tags em uso — covers FR-7, FR-8, FR-18
- [x] T-2.5 `list` devolve pastas, contagens e tags; leitura de pasta apagada como "Sem pasta" — covers FR-9, FR-15
- [x] T-2.6 `MaterialFilter` e `search` com filtro — covers FR-9, FR-11 — test: tabela de casos
- [ ] T-2.7 Importação com pasta de destino — covers FR-6  (decisão: a importação na pasta é um "mover" feito pela UI depois de importar, na UNIT-3)
### UNIT-3 Biblioteca: painel de pastas, tabela, mover e tags   Status: not started
Plano de código (a aprovar): `ui/.../app/BibliotecaModel.kt`, `BibliotecaScreen.kt`, `MaterialsTable.kt`, novos `FolderPanel.kt`, `MaterialTagsDialog.kt`, `FolderDialogs.kt`, `LibraryFilterBar.kt`; `LibraryExtras.kt` se preciso; capturas em `LibraryScreenshots.kt`.
- [ ] T-3.1 Modelo: filtro, seleção, pastas, tags, ações (criar, renomear, apagar, mover, marcar tags) — covers FR-1..FR-9
- [ ] T-3.2 `FolderPanel` com `SidePanelLayout`, contagens, menu da pasta, "Nova pasta" — covers FR-9, FR-13
- [ ] T-3.3 Faixa de tags, resumo, "Limpar filtro", estados vazios — covers FR-9
- [ ] T-3.4 Colunas Pasta e Tags, caixas de seleção, barra de seleção, "Mais" da linha — covers FR-5, FR-10
- [ ] T-3.5 Diálogos: nova pasta, renomear, apagar, mover (com "nova pasta e mover"), tags com `TagPicker` — covers FR-1..FR-8
- [ ] T-3.6 Importar na pasta escolhida; só leitura — covers FR-6, FR-14
- [ ] T-3.7 Testes de interface e capturas dos dois temas e da largura estreita — covers NFR-5

### UNIT-4 Gerar itens, busca, guia e documentação   Status: not started
Plano de código (a aprovar): `ui/.../app/GerarScreen.kt`, `GerarModel.kt`, `LibraryFilterBar.kt` (reuso), busca em `BibliotecaScreen.kt`/`BibliotecaModel.kt`, `docs/guides/style-guide.md`, codekb `interactions.md`, `.aidlc/backlog.md`.
- [ ] T-4.1 Faixa de filtro no Gerar itens com `SelectBox` de pasta e tags — covers FR-12
- [ ] T-4.2 Busca da Biblioteca com o filtro ativo e resumo — covers FR-11
- [ ] T-4.3 Guia de estilo (painel de pastas, faixa de filtro), codekb, backlog (BL-52 desta intent, BL-53 teclas vim na Biblioteca) — covers docs
- [ ] T-4.4 `make check` completo e retrospectiva

## Registro de verificação
(preenchido na Construction)
