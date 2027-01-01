# Desenho

## ADR-1: eventos gravados pela sessão do planejamento, por comparação

`PlanningSession.changing` lê o planejamento antes e depois da ação, na mesma transação, e grava um evento por card que mudou. Um só ponto cobre a tela e o MCP; a sincronização (que escreve por outro caminho) não duplica eventos; `dryRun` desfaz tudo. Alternativa rejeitada: gatilhos no banco, que disparariam também ao aplicar o que vem de outro aparelho.

## Dados (`planning.db`, migração `0004_task_history.sql`)

Tabela `task_event`, só de inserção: `uid`, `task_uid`, `at`, `kind`, `origin`, `client`, `from_subject_uid`, `to_subject_uid`, `from_lane_uid`, `to_lane_uid`, `from_lane`, `to_lane` (nome na hora), `from_state`, `to_state`, `fields` (campos alterados), `previous_uid`.

| `kind` | Quando |
|---|---|
| `created` | card novo (`to_*`) |
| `moved` | mudou de raia ou de assunto (`from_*`, `to_*`) |
| `edited` | título, descrição, prazo, card pai, marcadores ou tags; `fields` diz quais |
| `archived` | card arquivado, ou o assunto dele arquivado (`from_*`) |
| `restored` | cópia criada ao restaurar (`to_*`, `previous_uid` = card arquivado) |

Renomear raia, mudar o significado de uma raia e reordenar não geram eventos.

## Origem

Sem marca no contexto: `manual`. O servidor MCP roda as escritas dentro de um elemento de contexto com `mcp` e o cliente, tirado do `User-Agent` do pedido (só o nome do produto, até 40 caracteres).

## Tempo por raia

Um intervalo começa em `created`, `moved` ou `restored` (raia = `to_lane_uid`) e termina no próximo desses ou em `archived`; o último corre até agora se a raia é a atual do card. Intervalos negativos (relógios) valem zero.

Cards anteriores a esta versão: não se cria evento retroativo. O histórico diz "Sem registros anteriores; o tempo por raia começa a contar no próximo movimento", mostrando a data de criação do card. O trecho antes do primeiro movimento registrado não é contado.

Restaurar é por cópia: a leitura segue `previous_uid` e mostra o histórico do card antigo junto; o tempo arquivado não conta.

## Sincronização (protocolo 13)

`task_event` entra no fim de `PLANNING_RULES`: linha imutável com uid aleatório, então não há conflito. Um aparelho com protocolo 12 é recusado até atualizar. O número é conferido contra `origin/main` antes de cada push.

## MCP (somente leitura)

| Ferramenta | Entrega |
|---|---|
| `get_plan_task_history` | eventos de um card, tempo por raia, raia atual há quanto tempo, criação, conclusão, lead time |
| `list_plan_history` | eventos de todos os cards, filtros `from`, `to`, assunto, raia, `origin`, `kind` |
| `list_plan_flow` | por card: tempo em cada raia no período, início (primeira vez em `doing`), conclusão, lead time; totais por raia |

## Tela

"Histórico" abre uma janela com o tempo por raia e a linha do tempo (mais recente primeiro). Acesso: definido no gate. Mockup em `mockups/historico.html`.

## Unidades

- UNIT-1: registro, banco, origem e sincronização.
- UNIT-2: cálculo de tempo e ferramentas MCP.
- UNIT-3: tela.
