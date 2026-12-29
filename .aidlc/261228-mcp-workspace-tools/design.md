# Desenho — mcp-workspace-tools

## Etapa 1

### Nome e arquivamento sincronizados

A fonte que viaja é o `meta` do `workspace.db`; o `app.db` guarda a cópia local que as listas leem.

```mermaid
flowchart LR
  UI["Tela / MCP"] -->|"renomear, arquivar"| REG["WorkspaceRegistry"]
  REG --> APP[("app.db: name, setting")]
  REG --> META[("workspace.db meta: workspace.name, workspace.archivedAt")]
  META <-->|"troca (protocolo 9)"| PEER["outro aparelho"]
  PEER -->|"depois da troca: reconciliar"| APP
```

- `app.db`: uma linha de `setting` por workspace arquivado (sem migração).
- `meta`: `workspace.name` e `workspace.archivedAt` (vazio = ativo) entram na lista de chaves que viajam. `meta` não apaga
  linha, então restaurar é uma escrita comum e vence pelo carimbo mais novo.
- Workspace nunca renomeado não tem a chave: cada aparelho mantém o nome que tem até a primeira renomeação.
- Reconciliação: depois de cada troca (e da cópia inteira), o catálogo lê o `meta` e atualiza o `app.db`; colisão de nome
  vira "Nome (2)" só no `app.db`.
- Importar backup como workspace novo regrava as chaves com o nome escolhido e ativo.
- `SYNC_PROTOCOL` 9; `docs/sync-protocol.md` e vetores atualizados.
- `listWorkspaces()` devolve `workspaces` (ativos) e `archived`; sincronização e identidade usam todos.

### Etiquetas em maiúsculas

Uma função só normaliza (espaços e maiúsculas), usada por `MaterialTagService`, pela importação de pasta e pelas tarefas
do Plano. O identificador da linha já é em minúsculas, então a escrita de novo apenas troca o texto.

### Ferramentas

Novas em `core/mcp`, sobre os serviços do app. `dryRun`: workspaces validam sem criar pasta; etiquetas calculam o
resultado sem gravar; o vínculo do Plano roda na transação desfeita sem criar o identificador do workspace.

### Achado da construção

Os gatilhos do `workspace.db` só registram como mudança as chaves de `meta` listadas neles; a migração
`0017_sync_workspace_name.sql` inclui as duas novas. O arquivamento no `app.db` ficou numa linha de `setting` por
workspace, sem mudar o formato do `app.db`.

## Etapa 2

### Importar arquivos pelo caminho (item 13)

- Sem lista de pastas permitidas (D-8, substitui D-4): o caminho informado vale em qualquer lugar do computador. O dono
  foi avisado de que o app não distingue um pedido dele de um induzido por texto malicioso.
- Porta no `core` para ler o disco, implementada no desktop.
- O caminho tem de ser absoluto e é resolvido para o real; só arquivo regular PDF, DOCX, Markdown ou texto, até 200 MB.

| Ferramenta | Parâmetros | Retorno |
|---|---|---|
| `import_material_file` | `workspaceId`, `path`, `title?`, `tags?` | `{material, duplicate}`; `material.status` segue a leitura |
| `import_materials_dir` | `workspaceId`, `dir`, `tags?`, `recursive?` (padrão false) | `{materials, duplicates, errors}`; no máximo 100 arquivos por chamada |

- Duplicata: mesmo conteúdo (tamanho e SHA-256) de um material ativo do workspace não entra de novo; a resposta aponta o
  material que já existe e não muda as etiquetas dele. Vale também entre arquivos da mesma chamada.
- `dryRun` diz o que entraria, o que é duplicata e o que seria recusado, sem copiar nada.

### Plano (itens 4 a 7)

| Ferramenta | Parâmetros | Retorno |
|---|---|---|
| `reorder_plan_subjects` | `subjectUids` | a fila; os listados ocupam, na ordem dada, os lugares que já ocupavam |
| `move_plan_task` (ampliada) | também `subjectUid` ou `subject` | o card, com o mesmo `uid`, o `id` novo do quadro |
| `list_plan_subjects`, `list_plan_tasks` | `includeArchived?` | também os arquivados, com `archivedAt` |
| `set_current_plan_subject` | `subjectUid` | a fila; não marca o anterior como visto |
| `advance_plan_queue` | — | marca o atual como visto e passa ao próximo |
| `complete_plan_subject`, `return_plan_subject` | `subjectUid` | conclui (sai da fila) ou devolve à fila |

- Mover entre quadros: coluna pedida no quadro de destino; sem pedido, a de mesmo estado da atual (ou a primeira). O ID
  antigo continua achando o card e as menções `mind://card/<uid>` não mudam. Subtarefas vão junto; uma subtarefa movida
  sozinha deixa de ter mãe.
- `archivedAt`: as linhas do Plano passam a ler o instante de `deleted_at`; sem migração.
- Sem mudança de modelo de dados nem de protocolo de sincronização (continua 9).

## Etapa 3

| Ferramenta | Parâmetros | O que faz |
|---|---|---|
| `update_plan_tasks` | `taskUids` ou `filter`; `tags`, `addTags`, `removeTags`, `markers`, `addMarkers`, `removeMarkers` | Lote numa transação: tudo ou nada |
| `archive_plan_tasks` | `taskUids` ou `filter` | Arquiva com as subtarefas, numa transação |
| `list_plan_tags` | — | Etiquetas em uso e quantos cards |
| `rename_plan_tag` | `from`, `to` | Em todos os cards, em maiúsculas; se o card já tem a nova, junta |
| `rename_plan_lane` | `laneUid`, `title` | Renomeia a coluna |
| `archive_plan_lane` | `laneUid`, `destinationLaneUid?` | Como "apagar coluna" da tela: os cards vão para o destino; não há restaurar |
| `reorder_plan_lanes` | `laneUids` | Nova ordem das colunas de um quadro |
| `rename_material` | `workspaceId`, `materialId`, `title` | Renomeia |
| `move_material` | `workspaceId`, `materialId`, `toWorkspaceId` | Copia para o destino e apaga na origem (irreversível) |
| `list_materials` | também `limit`, `offset`, `tags` | Pagina e filtra; responde `total` |
| `create_topic`, `rename_topic` | `workspaceId`, `name` / `topicId`, `name` | Tópicos |
| `set_items_topic` | `workspaceId`, `itemIds`, `topic` | Move itens de tópico |
| `update_item` | `workspaceId`, `itemId`, campos a mudar | Edita cartão ou questão; o agendamento não muda |
| `archive_item`, `restore_item` | `workspaceId`, `itemId` | Descartar e restaurar, como na tela |

- `filter` usa os filtros de `list_plan_tasks` e exige ao menos um; no máximo 200 cards por chamada.
- Sem mudança de modelo de dados nem de protocolo de sincronização.
- A ligação tarefa–material com página (`add_plan_task_links` com `page`) já existe: só conferir com teste e documentar.
- `move_material` (decisão do dono, ciente de que não se desfaz): copia arquivo, título, etiquetas e assunto; só apaga a
  origem depois de conferir que o arquivo gravado no destino tem o mesmo conteúdo. Recusa páginas da web, arquivo ausente
  neste aparelho e destino que já tem o conteúdo. Grifos, cards e tempo de estudo não vão; o `dryRun` conta o que fica.
- Itens (decisão do dono): qualquer cartão ou questão pode ser editado e arquivado.
