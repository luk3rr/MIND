# Histórico dos cards do Plano

## Original request (reescrito, M-19)

Cada card (tarefa) do Plano ganha um histórico: quando foi movido e para onde, quando foi alterado (sem dizer o que mudou), tempo em cada raia e quem fez (na tela ou pelo MCP). O histórico também serve de insumo para IAs via MCP, para medir o fluxo de estudo. Card aqui é a tarefa do quadro, não o flashcard.

## Requisitos funcionais

- FR-1: toda criação, mudança de raia ou de assunto, alteração, arquivamento e restauração de um card grava um evento com data/hora e origem (`manual` ou `mcp`, com o nome do cliente quando o pedido o informa).
- FR-2: a alteração registra quais campos mudaram (título, descrição, prazo, card pai, marcadores, tags), sem guardar o conteúdo antigo ou novo; mudar a ordem dentro da raia não grava nada.
- FR-3: conclusão é derivada: movimento (ou criação) para uma raia de estado `done`.
- FR-4: tempo acumulado por raia e tempo na raia atual, calculados dos eventos; o que não foi registrado não é estimado.
- FR-5: opção "Histórico" em todo card (quadro, Ciclo, Tarefas), no PC, tablet e celular.
- FR-6: ferramentas MCP somente leitura, paginadas, até 60000 caracteres por resposta, com filtros de período, assunto, raia e origem.
- FR-7: o histórico sincroniza entre aparelhos e vai no backup do planejamento.

## Não funcionais

- NFR-1: eventos são só acrescentados; a fusão nunca perde nem duplica um evento.
- NFR-2: nenhum dado além do que o card já tem (nomes de raias como eram no momento).
- NFR-3: a simulação (`dryRun`) não grava eventos.

## Fora do escopo

Conteúdo anterior das alterações; histórico de assuntos e raias; gráficos de fluxo; apagar histórico.
