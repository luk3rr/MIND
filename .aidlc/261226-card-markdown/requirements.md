# Requisitos — card-markdown

## Original request

(Reescrito, M-19.) A descrição do card do quadro do Plano passa a ser escrita em markdown e exibida renderizada, com um
botão para ver o texto cru e outro para ver o renderizado.

## Escopo

Só a descrição do card do quadro, no diálogo da tarefa (PC e tablet). Fora: outros textos, caixas de tarefa clicáveis,
mudança de banco, de sync ou de protocolo.

## Requisitos funcionais

- FR-1: O diálogo da tarefa tem a alternância "Renderizado" e "Raw" na descrição.
- FR-2: Card com descrição abre em "Renderizado"; card novo ou sem descrição abre em "Raw". A escolha não é lembrada.
- FR-3: "Raw" edita o texto como está gravado; "Renderizado" mostra o que foi digitado, mesmo antes de salvar.
- FR-4: O renderizado mostra títulos, negrito e itálico, listas, listas de tarefas (só leitura), código, links e tabelas.
- FR-5: Cada quebra de linha do texto é uma linha na tela (descrições já escritas continuam iguais).
- FR-6: Links abrem no navegador do sistema; só endereços `http`, `https` e `mailto`.
- FR-7: Imagens não são buscadas; aparecem como texto (mesma regra dos cards de estudo).

## Não funcionais

- NFR-1: Sem dependência nova: usa o `markdown-renderer` (MIT) que o app já leva.
- NFR-2: Segue o guia de estilo (M-35), nos temas Dracula e Alucard.
- NFR-3: O servidor MCP já declara a descrição como markdown (`McpPlanArgs.kt`); nada a mudar nele.
