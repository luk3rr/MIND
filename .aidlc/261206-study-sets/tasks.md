# Tasks — study-sets

## 2.9 Delivery plan

- **Verification command:** `make quality && ./gradlew :core:desktopTest :data:desktopTest :ui:desktopTest` por unit; `make check` no fim da intent (proposto 2026-12-06, a aprovar).
- Ordem pelo DAG do `design.md`. Um commit por unit, no mínimo, direto na `main`, cada um só depois da autorização do dono; explicação em português simples no chat. CI: esperar o `CI (kmp)` anterior terminar antes de outro push com código.
- Provas pedidas: M-21/M-43 (bancos temporários apagados), M-44 (`PlanView` sem coleção igual ao anterior, num workspace grande fictício) e M-45 (cópia antes de substituir, interrupção simulada). A migração de banco tem teste (T-1.2).

### BOLT-1 — Units: UNIT-1, UNIT-2, UNIT-3 — dados, núcleo e backup
Goal: coleções existem, persistem, filtram o Plano e têm backup. DoD: testes de dados e núcleo verdes. Risco: a segunda infraestrutura de arquivos do banco; mitigado por copiar o padrão do planejamento e os mesmos testes de interrupção.

### BOLT-2 — Units: UNIT-4, UNIT-5 — telas e fechamento
Goal: a pessoa organiza, troca e filtra por coleção e faz backup. DoD: testes de interface e capturas nos dois temas; `make check`.

## Tasks

### UNIT-1 Banco `collections.db`   Status: verified (2026-12-06, exit 0)
Plano de código (a aprovar): `data/migrations/collections/0000_init.sql`; `data/build.gradle.kts` (gerar `GeneratedMigrations.collections`); `core/.../store/CollectionsStore.kt` (porta, linhas, `CollectionsFiles`) e `StoreFactory`; `data/.../SqlCollectionsStore.kt`; `data/.../BundledStoreFactory.kt`; `core/.../store/KnownMigrations` (revisões do `collections`) e `MindCore`.
- [x] T-1.1 Migração `0000`: tabelas, `change`, `writer`, gatilhos (`DELETE` recusado) — covers FR-14, NFR-1 — test: `CollectionsDatabaseTest` (gatilhos, `writer`, `change`)
- [x] T-1.2 Registro e migração: criar na primeira gravação, abrir, recusar revisão desconhecida, atualizar banco mais antigo com cópia — covers FR-16 — test: migração de banco (nova e desconhecida), leitura sem criar arquivo
- [x] T-1.3 `SqlCollectionsStore` (linhas e escritas numa transação) — covers FR-1..FR-5 (dados) — test: leitura depois de escrita, vínculo repetido limpa a marca
- [x] T-1.4 Classificação de colunas: toda coluna viaja ou é local, listada num único lugar — covers FR-14, NFR-1 — test: `everyColumnIsClassified`

### UNIT-2 Núcleo: coleções, vínculos e Plano   Status: verified (2026-12-06, exit 0)
Plano de código (a aprovar): `core/.../collections/` (`CollectionName`, `CollectionsSession`, `CollectionsService`, `CollectionsDirectory`, DTOs), `core/.../CollectionsApi.kt`, `CoreApi.kt` (fiação e `deleteWorkspace` → `forgetWorkspace`), `core/.../planning/PlanModel.kt`, `PlanFilters.kt`, `PlanningSession.kt`, `QueueRules.kt`, `PlanningDevice.kt` (interface `WorkspaceIdentity`).
- [x] T-2.1 Regras de nome e serviço: criar, renomear, apagar (conta quem fica sem coleção) — covers FR-1..FR-3 — test: tabela de casos e cenário com banco temporário
- [x] T-2.2 Vínculos: `setMembership`, `createAndAssign`, identidade dada sob demanda, coleção apagada no meio — covers FR-4, FR-5, FR-15 — test: serviço
- [x] T-2.3 `list` com ids locais, contagem de ausentes e "Sem coleção", só leitura — covers FR-6, FR-11, FR-12, NFR-3 — test: serviço e desempenho fictício
- [x] T-2.4 Apagar workspace tira dos vínculos — covers FR-10 — test: serviço
- [x] T-2.5 Plano: `PlanView.collections`, `PlanFilter.collectionUid`, `PlanView` sem coleção igual ao anterior — covers FR-9, M-44 — test: filtro e comparação antes e depois
- [x] T-2.6 Contrato: a API de coleções usa tipos próprios, como o planejamento (nenhum canal novo no contrato); as fixtures de paridade ficam intactas — covers contratos — test: `ContractTest`, `ParityFixturesTest` sem mudança
- [x] T-2.7 Nada do `collections.db` entra na troca — covers FR-17 — test: o snapshot de um workspace, feito com `collections.db` na pasta, não traz as tabelas de coleção (`CollectionsTest`)

### UNIT-3 Backup das coleções   Status: verified
Plano de código (a aprovar): `core/.../collections/CollectionsBackup.kt`, `CollectionsImporter.kt`, `CollectionsArchiver.kt`, `CollectionsCopies.kt` (porta), `core/.../CollectionsBackupApi.kt`; `data/src/jvmShared/.../JvmCollectionCopies.kt`; fiação em `BundledStoreFactory`/`MindCore`.
- [x] T-3.1 Exportar: manifesto e cópia consistente — covers FR-13 — test: ida e volta
- [x] T-3.2 Importar: examinar (formato, revisão, membros, tamanho, integridade), recusas — covers FR-13 — test: tabela de arquivos inválidos, incluindo planejamento e workspace
- [x] T-3.3 Confirmar: cópia antes, instalar por renome, escrever sob `writer` novo, podar para 5 — covers FR-13, FR-16, NFR-2, M-45 — test: cópia que falha não troca; interrupção simulada deixa um banco inteiro

### UNIT-4 Tela Workspaces, menu de troca e filtro do Plano   Status: verified
Plano de código (a aprovar): `ui/.../app/WorkspacesScreen.kt`, novos `CollectionPanel.kt`, `CollectionDialogs.kt`, `CollectionsModel.kt`; `AppModel.kt`, `WorkspaceMenu.kt`, `PlanFilterBar.kt`, `PlanningModel.kt`; capturas em novo `CollectionsScreenshots.kt`.
- [x] T-4.1 Modelo: lista, filtro, ações, só leitura — covers FR-1..FR-6, FR-12
- [x] T-4.2 Painel em `SidePanelLayout` e gaveta abaixo de 700 dp — covers FR-6, FR-7
- [x] T-4.3 Cartões com as coleções e "Coleções…"; diálogos de nova, renomear, apagar e marcar — covers FR-1..FR-5
- [x] T-4.4 Menu de troca agrupado — covers FR-8
- [x] T-4.5 Filtro "Coleção" no Plano — covers FR-9
- [x] T-4.6 Testes de interface e capturas dos dois temas e da largura estreita — covers NFR-4

### UNIT-5 Backup na tela, guia, documentação e fechamento   Status: verified
Plano de código (a aprovar): `ui/.../app/CollectionsBackupDialog.kt` (ou parte de `CollectionDialogs.kt`), `docs/guides/style-guide.md`, codekb `data-model.md` e `interactions.md`, `.aidlc/backlog.md`.
- [x] T-5.1 Diálogo "Backup das coleções": exportar, importar com exame e confirmação — covers FR-13
- [x] T-5.2 Guia de estilo, codekb, backlog (BL-58 desta intent; nota no BL-42 sobre o `collections.db`) — covers docs
- [x] T-5.3 `make check` completo e retrospectiva

## Registro de verificação

- UNIT-1 (2026-12-06): `make quality` ok; `./gradlew :core:desktopTest :data:desktopTest :ui:desktopTest` exit 0 (inclui `CollectionsDatabaseTest`, 8 testes).
- UNIT-2 (2026-12-06): `make quality` ok; `./gradlew :core:desktopTest :data:desktopTest :ui:desktopTest` sem falhas (1189 testes). Novos: `CollectionsServiceTest` (15), `CollectionsTest` (6, banco real), caso de coleção em `PlanFiltersTest`. NFR-3 provado com 60 workspaces reais, 200 coleções e 2.000 vínculos (menos de 1 s, teto do teste); os 500 workspaces do requisito não foram medidos.
- UNIT-3 (2026-12-06): `make quality` ok; `./gradlew :core:desktopTest :data:desktopTest :ui:desktopTest` exit 0 (1201 testes, 0 falhas). Novo: `CollectionsBackupTest` (12): ida e volta, recusas (planejamento, workspace, mais nova, danificado, membro extra), cópia antes de trocar, interrupção em cada passo deixa banco inteiro (M-45).
- UNIT-4 (2026-12-06): `make quality` ok; `./gradlew :core:desktopTest :data:desktopTest :ui:desktopTest` exit 0. Novos: `CollectionsScreenTest` (10: lista, filtro, criar/renomear/apagar, marcar, só leitura, ausentes, menu agrupado, filtro do Plano, gaveta estreita) e `CollectionsScreenshots` (dois temas, largura 420). O filtro do Plano também vale para a lista do Ciclo.
- UNIT-5 (2026-12-06): `make quality` ok; suíte de `core`, `data` e `ui` sem falhas; `make check` ok (exit 0, com o APK de depuração). Novos: 4 testes de backup em `CollectionsScreenTest` (exportar, importar com exame e confirmação, cancelar, recusa com o motivo). Guia de estilo, codekb e backlog atualizados; retrospectiva em `construction/build-and-test.md`.
