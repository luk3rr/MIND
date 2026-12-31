# Requisitos — mcp-collections

## Original request

Pedido de um bot que organiza o plano de estudos pelo servidor MCP, encaminhado a pedido do dono (reescrito, M-19):
ferramentas MCP para as coleções de workspaces (listar, pôr e tirar um workspace, criar e renomear), o campo
`collections` em `list_workspaces`, o parâmetro `collection` em `create_workspace`, resposta de `list_plan_tasks`
que nunca sai cortada, e `get_plan_task` também pelo ID do card.

## Requisitos

- R-1 `list_collections` (opcional `includeArchived`): coleções com os workspaces (id, nome, uid) e quantos não estão neste aparelho.
- R-2 `list_workspaces`: cada workspace traz `collections` (uid, nome).
- R-3 `add_workspace_to_collection` / `remove_workspace_from_collection`: coleção por `collectionUid` ou `collection` (nome);
  idempotentes, dizem se mudou; a saída é marca, a volta reaproveita a mesma linha.
- R-4 `create_collection` e `rename_collection`.
- R-5 `create_workspace` aceita `collection` (nome ou uid), que precisa existir; recusa antes de criar o workspace.
- R-6 `list_plan_tasks`: `summary` (sem descrição); a resposta cabe no limite de 60000 caracteres, com `truncated` e `nextOffset`.
- R-7 `get_plan_task`: também `id`, com `subject`/`subjectUid` opcionais; erro claro quando não dá para decidir.
- NFR: somente leitura, `dryRun`, `idempotencyKey` e registro como nas outras ferramentas; sem migração nem protocolo novo
  (continua 10); só dados fictícios; `docs/mcp.md` atualizado.
