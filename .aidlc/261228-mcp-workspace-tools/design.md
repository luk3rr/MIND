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
