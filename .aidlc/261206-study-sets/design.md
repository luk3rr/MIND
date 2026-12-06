# Design — study-sets

## 1.6 Rough mockups

`mockups/collections.html` (sete abas, dois temas), aprovado no gate 1.6 em 2026-12-06.

## 2.1 Codebase analysis

Resumo em `requirements.md` §2.1; detalhes em `.aidlc/codekb/MIND/` (`data-model.md`) e `docs/sync-protocol.md`.

## 2.5 Refined mockups

O mockup do 1.6 vale. O desenho acrescenta: o "Coleções…" do cartão é um botão (M-22, sem atalho novo); "Backup das coleções…" abre um diálogo com Exportar e Importar; o filtro do Plano é um `Chooser` como os demais da `PlanFilterBar`.

## 2.6 Domain & components

### Componentes

```mermaid
flowchart LR
  UI["ui: WorkspacesScreen, CollectionPanel,\nCollectionDialogs, WorkspaceMenu, PlanFilterBar"] --> M["AppModel / PlanningModel"]
  M --> API["core: CollectionsApi (+ CollectionsBackupApi)"]
  API --> SVC["CollectionsService, CollectionsBackup"]
  SVC --> SES["CollectionsSession (trava, banco, só leitura)"]
  SVC --> ID["WorkspaceIdentity (PlanningDevice: identify, linked)"]
  SES --> ST["CollectionsStore (porta)"]
  ST --> SQL["data: SqlCollectionsStore -> collections.db"]
  PS["PlanningSession.view"] --> DIR["CollectionsDirectory (só leitura)"]
  DIR --> SES
```

Mostra que a coleção é um banco à parte, lido pelo Plano só para filtrar, e que o vínculo com o workspace passa pela identidade de sincronização que o planejamento já usa.

### Modelo de dados (`collections.db`)

```mermaid
erDiagram
  collection ||--o{ collection_workspace : "collection_uid"
  collection { text uid text name text created_at text deleted_at }
  collection_workspace { text uid text collection_uid text workspace_uid text created_at text deleted_at }
```

- `collection(uid, name, created_at, deleted_at)`. Nome único entre as vivas, sem diferenciar maiúsculas, garantido pelo serviço sob a trava (sem índice único no banco, para a futura aplicação de mudanças de outro aparelho nunca falhar por ele; a junção por nome é do BL-42, A-3).
- `collection_workspace(uid, collection_uid, workspace_uid, created_at, deleted_at)`: `uid` = uid da coleção, `:`, uuid do workspace (clone do `task_tag`); `workspace_uid` é o `sync.workspace_id`, não o id local. Tirar marca `deleted_at`; pôr de novo limpa a marca. Sem chave estrangeira.
- `change(entity, uid, seq, stamp, device)`, `writer(device, now_ms, last_stamp, last_seq)` e gatilhos `*_ai`, `*_au`, `*_bd` (recusa `DELETE`), idênticos aos do `planning.db`. Nada de `sync_log`, `sync_peer`, `sync_discarded` (BL-42).
- Leituras: coleções vivas; vínculos vivos de coleções vivas; um vínculo cujo uuid não está entre os workspaces deste aparelho é "ausente".

### Preparação para o BL-42 (nada é trocado agora)

| Tabela | Identidade | Viaja | Local | Quem vence |
|---|---|---|---|---|
| `collection` | `uid` | `name`, `created_at`, `deleted_at` | — | apagada vence (como `material_folder`) |
| `collection_workspace` | `uid` do par | `collection_uid`, `workspace_uid`, `created_at`, `deleted_at` | — | maior `stamp` (como `task_tag`) |

O BL-42 terá de somar: o `sync_*` do `collections.db`, a entrada `collections` no protocolo (como `planning`, "para todo aparelho pareado"), a junção de coleções de mesmo nome (`merged_into`, migração nova) e o lugar do arquivo no snapshot. Os testes de classificação de colunas desta intent deixam a tabela de regras pronta para ele.

### Regras de domínio (core)

- Nome: aparado, 1 a 80, único entre as vivas sem diferenciar maiúsculas (função pura `CollectionName`).
- `setMembership(workspaceId, collectionUids)`: numa transação, dá ao workspace o uuid de sincronização se faltar (`identify`) e põe ou tira vínculos para ficar igual ao conjunto pedido; coleção apagada nesse meio-tempo falha sem gravar nada.
- `createAndAssign(workspaceId, name)`: cria e marca na mesma gravação.
- `delete(collectionUid)`: marca a coleção e todos os vínculos dela numa transação; devolve quantos workspaces ficaram sem coleção.
- `forgetWorkspace(workspaceUid)`: marca os vínculos desse uuid (ao apagar o workspace).
- `list()`: `CollectionsView(collections: [CollectionInfo(uid, name, workspaceIds, absent)], none: [workspaceId])`, resolvendo uuid para id local por `linked`; ordem alfabética; só lê (não cria o banco).
- Plano: `PlanView.collections: List<CollectionRef(uid, name, workspaceUids)>` e `SubjectView.workspaceUid`; `PlanFilter.collectionUid` passa se o `workspaceUid` do assunto está no conjunto. Sem coleção escolhida nada muda (comparado com o `PlanView` de antes).
- Só leitura: toda escrita recusa com a mensagem padrão do app.

### Backup das coleções

Arquivo `.zip` com `manifest.json` (`format: mind-collections`, `format_version: 1`, `schema_revision`, `app_version`, `exported_at`) e `collections.db` (cópia consistente por `VACUUM INTO`). Importar: examina (zip válido, formato certo, revisão conhecida, só os dois membros, tamanho, `integrity_check`, banco que abre), conta coleções e vínculos, guarda cópia das atuais em `collections-backups/` (`.zip` ao lado e renome; se a cópia falhar, não troca) e instala por renome num passo; o banco instalado escreve sob um `writer.device` novo. Recusa backup de planejamento, de workspace e de versão mais nova. Copias de antes da importação: 5 mais novas.

### Decisões

#### ADR-1 Banco novo e local, no formato do planejamento — Status: accepted
Contexto: o dono escolheu `collections.db` local (D-4) e pediu preparo para o BL-42 (D-5). Decisão: mesmo formato de linha, gatilhos e `writer` do `planning.db`, sem tabelas de troca. Alternativas: tabelas no `planning.db` (recomendada, recusada pelo dono: o backup e a troca do planejamento ficariam acoplados às coleções), `app.db` (não sincroniza). Consequências: o BL-42 trata mais um banco; a infraestrutura de arquivos (criar, abrir, migrar, copiar) é uma segunda cópia enxuta da do planejamento.

#### ADR-2 Vínculo pelo uuid de sincronização — Status: accepted
O vínculo cita o `sync.workspace_id`, dado sob demanda por `PlanningDevice.identify`. O id local (`app.db`) nunca sai do aparelho. Consequência: workspace importado de backup ao lado do original recebe uuid novo (`renewIfShared`) e não herda coleções.

#### ADR-3 "Sem coleção" não é linha — Status: accepted
Um workspace sem vínculo vivo está em "Sem coleção"; evita uma coleção especial que dois aparelhos criariam duas vezes.

#### ADR-4 Banco criado só na primeira gravação — Status: accepted
Como o planejamento: ler sem banco devolve vazio e não cria arquivo; quem nunca usa coleções não ganha arquivo (M-10).

#### ADR-5 Filtro do Plano calculado no core — Status: accepted
O Plano já é montado no core; a pertença à coleção entra no `PlanView` e no `PlanFilter` (função pura testável), e a tela só mostra.

## 2.7 Units of work

### UNIT-1 Banco `collections.db`
- Purpose: `data/migrations/collections/0000_init.sql`, geração das migrações, `SqlCollectionsStore`, `BundledStoreFactory` (existe, cria, abre, migra), porta `CollectionsStore`/`CollectionsFiles` no core.
- Covers: FR-14, FR-16, FR-17 (dados), NFR-1, NFR-5. Depends on: -
- DoD: verificação; testes de migração (banco novo e revisão desconhecida recusada), de classificação de colunas, de gatilhos (`change`, `writer`, `DELETE` recusado), de leitura sem criar arquivo.

### UNIT-2 Núcleo: coleções, vínculos e Plano
- Purpose: regras de nome, `CollectionsSession`, `CollectionsService`, `CollectionsApi`, DTOs, `forgetWorkspace` ao apagar workspace, `CollectionsDirectory` para o Plano, `PlanView.collections`, `PlanFilter.collectionUid`, fiação no `CoreApi`.
- Covers: FR-1..FR-5, FR-9..FR-12, FR-15, NFR-3, NFR-5. Depends on: UNIT-1.
- DoD: verificação; testes de serviço (armazém falso e banco temporário), de contrato, do filtro do Plano (e `PlanView` sem coleção igual ao anterior) e de desempenho com dados fictícios.

### UNIT-3 Backup das coleções
- Purpose: `CollectionsCopies` (porta) e `JvmCollectionCopies`, `CollectionsBackup`, `CollectionsImporter`, `CollectionsBackupApi`, formato e manifesto.
- Covers: FR-13, FR-16, NFR-2. Depends on: UNIT-2.
- DoD: verificação; ida e volta, recusa de planejamento/workspace/mais novo/danificado/grande, cópia antes de importar, interrupção simulada (renome e cópia), testes na JVM do desktop.

### UNIT-4 Tela Workspaces, menu de troca e filtro do Plano
- Purpose: `CollectionPanel` (em `SidePanelLayout`), cartões com coleções e "Coleções…", diálogos (nova, renomear, apagar, marcar), `WorkspaceMenu` agrupado, `Chooser` "Coleção" na `PlanFilterBar`, modelos, só leitura.
- Covers: FR-1..FR-12 (telas), NFR-4. Depends on: UNIT-2.
- DoD: verificação; testes de interface e capturas nos dois temas e abaixo de 840 dp; `check-ui-style.sh`.

### UNIT-5 Backup na tela, guia, documentação e fechamento
- Purpose: diálogo "Backup das coleções" (exportar e importar), guia de estilo, codekb (`data-model`, `interactions`), backlog, retrospectiva, `make check`.
- Covers: FR-13 (telas), docs. Depends on: UNIT-3, UNIT-4.
- DoD: verificação e `make check`.

### Dependency order

```mermaid
flowchart LR
  U1["UNIT-1 banco"] --> U2["UNIT-2 núcleo e Plano"]
  U2 --> U3["UNIT-3 backup"]
  U2 --> U4["UNIT-4 telas"]
  U3 --> U5["UNIT-5 backup na tela, docs"]
  U4 --> U5
```

### Story → Unit map

| Requisito | Unit |
|---|---|
| FR-1..FR-5, FR-10..FR-12, FR-15 | UNIT-2, UNIT-4 |
| FR-6..FR-8 | UNIT-4 |
| FR-9 | UNIT-2, UNIT-4 |
| FR-13 | UNIT-3, UNIT-5 |
| FR-14, FR-16, FR-17 | UNIT-1 (UNIT-3 para o backup) |
