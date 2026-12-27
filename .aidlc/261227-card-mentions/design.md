# Design — card-mentions

## Formato
`[@Nome](mind://<tipo>/<ids>)`, Markdown comum (outro leitor mostra um link com o último nome conhecido).

| Tipo | Destino | Identidade |
|---|---|---|
| Material | `mind://material/<workspaceSyncId>/<materialUid>` | `sync.workspace_id` e `material.uid`, iguais entre aparelhos |
| Livro | `mind://book/<uid>` | `book.uid` |
| Card | `mind://card/<taskUid>` | `task.uid` (mudar de quadro não troca) |
| Assunto | `mind://subject/<uid>` | `subject.uid` |

Partes codificadas em percent-encoding; colchetes do nome escapados. Ao salvar o card, o nome de reserva é atualizado.

## Componentes
```mermaid
flowchart LR
  F[DescriptionField] --> M[MentionCatalog: listar e resolver]
  MCP[McpToolbox] --> M
  M --> P[Plano: cards e assuntos]
  M --> W[Workspaces: materiais]
  M --> A[Acervo: livros]
  F --> S[core/mentions: parse e escrita]
```
- `core/mentions`: `MentionSyntax` (parse, escrita, remoção, troca de nomes) e `MentionCatalog` (alvos e resolução:
  `Found`, `Missing`, `Unreadable`), exposto em `CoreApi.mentions`.
- UI: campo com `TextFieldValue` e `VisualTransformation` (modo Texto), lista em `Popup` junto ao cursor, chip no modo
  Renderizado por componente inline do renderizador de Markdown, menu com `MenuList`.
- Abrir: material PDF em aba do leitor; material de outro tipo na lista de trechos; livro no leitor; card no editor;
  assunto no quadro. Entra no workspace do alvo quando preciso.
- MCP: `search_link_targets` (leitura), `add_plan_task_links` (escrita, acrescenta ao fim da descrição), respostas de
  tarefa com `links` (tipo, nome atual, situação) e nomes atualizados na descrição; `docs/mcp.md`.
- D-5: abrir uma menção com o card não salvo deixa o card em espera, sem salvar; ele reabre ao voltar.
