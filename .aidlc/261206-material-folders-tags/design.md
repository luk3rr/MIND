# Design — material-folders-tags

## 1.6 Rough mockups

`mockups/library-folders-tags.html` (sete abas, dois temas), aprovado no gate 1.6.

## 2.1 Codebase analysis

Resumo em `requirements.md` §2.1; detalhes em `.aidlc/codekb/MIND/` (`data-model.md`) e `docs/sync-protocol.md`.

## 2.5 Refined mockups

O mockup do 1.6 vale. Ajustes que o desenho de domínio trouxe, já refletidos no arquivo ou descritos aqui:
- "Marcar todos" da página fica no cabeçalho da coluna de caixas (FR-5).
- Com uma pasta escolhida, "Adicionar arquivo" e "Adicionar página da web" levam o material para ela; o botão não muda de texto (D-12).
- Pasta apagada em outro aparelho e material que apontava para ela: aparece em "Sem pasta" (sem aviso).
- A faixa do Gerar usa `SelectBox` para a pasta (não o painel lateral, que fica só na Biblioteca) e as mesmas tags da Biblioteca.

## 2.6 Domain & components

### Componentes

```mermaid
flowchart LR
  UI["ui: BibliotecaScreen, GerarScreen,\nFolderPanel, MaterialTagsDialog"] --> M["BibliotecaModel / GerarModel"]
  M --> API["core: FolderApi + LibraryApi\n(folders, move, tags, list e search com filtro)"]
  API --> SVC["LibraryService + MaterialFilter"]
  SVC --> ST["LibraryReads / LibraryWriter"]
  ST --> SQL["data: SqlLibrary\nmaterial_folder, material_tag, material.folder_id"]
  SQL --> LOG["change log (gatilhos)"]
  LOG --> EX["exchange: WORKSPACE_RULES, NameJoins"]
```

Mostra o caminho de uma ação de tela até o banco e até a troca com outros aparelhos: o que se grava passa pelos gatilhos, que alimentam o log de mudanças que a fusão lê.

### Modelo de dados

```mermaid
erDiagram
  material_folder ||--o{ material : "folder_id"
  material ||--o{ material_tag : "material_id"
  material_folder { text uid text name text deleted_at text merged_into }
  material_tag { text uid text title text created_at text deleted_at }
```

- `material_folder` (id, uid, name, deleted_at, merged_into): clone do `topic`: nome único entre as vivas, apagada por marca, juntada por `merged_into`. Índice único parcial do nome entre as vivas; leitura pela visão `live_material_folder`.
- `material.folder_id` (nulo = "Sem pasta"): coluna nova que viaja como referência (`Ref("material_folder")`). Uma pasta apagada ou inexistente é lida como "Sem pasta" (a leitura junta só com pastas vivas); a visão `live_material` não muda.
- `material_tag` (id, uid, material_id, title, created_at, deleted_at): clone do `task_tag`. `uid` = uid do material, `:` e a tag em minúsculas; a mesma tag no mesmo material é sempre a mesma linha em todo aparelho. Tirar a tag marca `deleted_at`; pôr de novo limpa a marca (a escrita mais nova vence; sem "apagado vence"). `title` guarda a grafia da primeira escrita ou da última reescrita. Visão `live_material_tag` junta só materiais vivos.

### Sincronização e fusão (classificação de toda coluna)

| Tabela | Identidade | Viaja | Local | Apagado vence |
|---|---|---|---|---|
| `material_folder` (nova, depois de `topic` e antes de `material`) | `uid` | `name`, `deleted_at`, `merged_into` | `id` | sim |
| `material` (muda) | `uid` | + `folder_id` (referência por uid) | `id`, `job_id`, `analysis_job_id` | sim |
| `material_tag` (nova, depois de `material`) | `uid` | `material_id` (referência), `title`, `created_at`, `deleted_at` | `id` | não |

- Gatilhos: `material_folder_sync_ai/au/bd` e `material_tag_sync_ai/au/bd` como os de `topic` e `task_tag`; `material_sync_au` recriado com `folder_id` na lista de colunas.
- A junção de pastas de mesmo nome reutiliza as regras dos tópicos (ADR-1).
- `docs/sync-protocol.md` §3 ganha as tabelas, a ordem e a regra de junção de pastas. A revisão do esquema passa a ser `0013_...`: aparelhos de revisões diferentes não trocam (`SCHEMA_DIFFERENT`), como em toda migração.

### Regras de domínio (core)

- Nome de pasta: aparado, 1 a 80, único entre as vivas sem diferenciar maiúsculas; tag: aparada, 1 a 40, até 30 por material, única por material sem diferenciar maiúsculas.
- `MaterialFilter(folder: FolderChoice, tags: Set<String>)`, `FolderChoice = All | None | Folder(id)`: função pura em core que aplica pasta E todas as tags (sem diferenciar maiúsculas); usada pela Biblioteca, pelo Gerar e pela busca.
- Apagar pasta: numa transação, cada material da pasta vai a `folder_id = NULL` (mudança registrada) e a pasta é marcada; a contagem vem no diálogo.
- Mover: uma transação para vários materiais; "Nova pasta e mover" cria e move na mesma transação.
- Tags de vários: `setTags(ids, add, remove)` numa transação, aplicando regras de unicidade e do limite de 30 (a que passaria do limite faz o pedido inteiro falhar com mensagem, sem gravar nada).

### Decisões

#### ADR-1 Pasta como tabela própria, junção como a dos tópicos — Status: accepted
Contexto: pastas de mesmo nome criadas em aparelhos diferentes devem virar uma (D-9). Decisão: `material_folder` com `merged_into`, e o código de junção de `TopicJoins` vira `NameJoins`, parametrizado pela tabela e pelas colunas que apontam para ela (`topic_id` em três tabelas; `folder_id` em `material`). A ordem de aplicação do lote passa a ser: tabelas com nome (tópico, pasta), junções, depois o resto. Alternativas: uid derivado do nome (renomear e recriar colidem); aceitar duplicadas (rejeitado pelo dono). Consequências: refatorar `BatchMerge` e `TopicJoins` sem mudar o comportamento dos tópicos (a suíte de fusão existente é a prova); risco médio, mitigado pelos sorteios de semente fixa.

#### ADR-2 Tags como linhas por par, não coluna de texto — Status: accepted
Contexto: duas pessoas, ou dois aparelhos, mudam as tags do mesmo material. Decisão: uma linha por par material e tag (como `task_tag`). Alternativa: coluna JSON no material (a última escrita apaga a outra). Consequências: uma tabela a mais; fusão por tag sem perda.

#### ADR-3 "Sem pasta" não é linha — Status: accepted
Decisão: `folder_id` nulo. Evita uma pasta especial que dois aparelhos criariam duas vezes.

#### ADR-4 Filtro em memória, busca no servidor — Status: accepted
A lista de materiais já vem inteira e é filtrada no modelo (`MaterialFilter`); a busca por texto do `LibraryApi.search` ganha `folder` e `tags` e o serviço resolve os materiais antes de buscar (o FTS não conhece pasta).

#### ADR-5 Conversão pela migração comum — Status: accepted
A migração `0013` roda no abrir do workspace pelo `MigrationRunner` já existente; a cópia recuperável do banco antes de migrar (M-45) é a do código atual, e a prova nova é abrir um banco de `0012` (cópia de teste), conferir a cópia, as leituras antes e depois (M-44) e a recusa de banco mais novo.

## 2.7 Units of work

### UNIT-1 Banco, sincronização e fusão
- Purpose: `0013_material_folders_tags.sql`, `.sq` (esquema e consultas), `WORKSPACE_RULES`, gatilhos, `NameJoins`, tipo "Pastas" do histórico, `docs/sync-protocol.md`, codekb.
- Covers: FR-14..FR-19 (dados), NFR-1..4, NFR-6. Scope in: data, exchange, sync history (core/sync); out: telas.
- Interfaces: `LibraryReads`/`LibraryWriter` ainda não mudam.
- Depends on: -
- DoD: verificação passa; testes de classificação, de gatilhos, de junção de pastas, de convergência com sorteios de semente fixa, de conversão com cópia (e falha simulada), de backup (ida e volta), de leituras antes e depois num workspace grande fictício.

### UNIT-2 Núcleo: pastas, tags e filtro
- Purpose: `LibraryStore` (leituras e escritas), `LibraryService`, `MaterialFilter`, DTOs, `FolderApi` e `FolderService` (criar, renomear, apagar, mover, tags), `list` com pastas e tags, `search` com filtro, `SqlLibrary`.
- Covers: FR-1..FR-9 (regras), FR-11, FR-16, FR-18. Depends on: UNIT-1.
- DoD: verificação; testes de serviço e de contrato (as fixtures de paridade lidas, intactas e sem diferença); cenário SQL com banco real temporário.

### UNIT-3 Biblioteca: painel de pastas, tabela, mover e tags
- Purpose: `FolderPanel` (com `SidePanelLayout`), faixa de tags, colunas Pasta e Tags, seleção e barra, diálogos (nova pasta, renomear, apagar, mover, tags com `TagPicker`), estados, resumo, importação em pasta, só leitura.
- Covers: FR-1..FR-10, FR-13, FR-14. Depends on: UNIT-2.
- DoD: verificação; testes de interface e capturas nos dois temas e abaixo de 840 dp; `check-ui-style.sh`.

### UNIT-4 Gerar itens, busca, guia e documentação
- Purpose: faixa de filtro no Gerar, busca com filtro na Biblioteca, linha(s) do guia de estilo, docs (`sync-protocol`, codekb `data-model`/`interactions`), backlog.
- Covers: FR-11, FR-12; docs. Depends on: UNIT-3.
- DoD: verificação e `make check` no fim.

### Dependency order

```mermaid
flowchart LR
  U1["UNIT-1 banco, sync e fusão"] --> U2["UNIT-2 núcleo"] --> U3["UNIT-3 Biblioteca"] --> U4["UNIT-4 Gerar, busca, docs"]
```

### Story → Unit map

| Requisito | Unit |
|---|---|
| FR-1..FR-5, FR-7, FR-8 (regras) | UNIT-2 (telas em UNIT-3) |
| FR-6, FR-9, FR-10, FR-13, FR-14 | UNIT-3 |
| FR-11, FR-12 | UNIT-2 e UNIT-4 |
| FR-15..FR-19, NFR-1..4 | UNIT-1 |

## 2.8 Contracts

Acréscimos ao contrato do núcleo (todos com valor padrão para não mudar o que já existe e as fixtures de paridade):

- `MaterialView` + `folderId: Int? = null`, `tags: List<String> = emptyList()`.
- `MaterialList` + `folders: List<FolderView> = emptyList()`, `tags: List<String> = emptyList()` (as tags em uso, sem repetição, em ordem).
- `FolderView(id, name, materialCount)`.
- `FolderCreateInput(workspaceId, name)`, `FolderRenameInput(workspaceId, id, name)`, `FolderDeleteInput(workspaceId, id)`: devolvem `FolderView` (apagar devolve `EmptyOutput`).
- `MaterialMoveInput(workspaceId, ids, folderId: Int?, newFolderName: String?)`: um dos dois de destino, ou nenhum (Sem pasta).
- `MaterialTagsInput(workspaceId, ids, add, remove)`.
- `SearchInput` + `folder: FolderChoice? = null`, `tags: List<String> = emptyList()`.
- Erros: sem `ErrorCode` novo (congelado pelas fixtures de paridade); nome repetido, limites e pasta ou material inexistente voltam como `VALIDATION_ERROR` com `FieldError`. As pastas ficam em `FolderApi` (`core.folders`), não em canais de `LibraryApi`.
- Importação na pasta escolhida: a UI faz um "mover" com os materiais que o import devolve; o pipeline de importação não mudou.
- Troca entre aparelhos: tabelas e colunas da seção "Sincronização e fusão"; revisão do esquema `0013_...`.
