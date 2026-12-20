# Requisitos — mcp-plan-board

## Original request

Pedido do dono, reescrito (M-19): um bot de acompanhamento de estudos usa o servidor MCP do app (intent
261220-mcp-server) e hoje edita o banco do planejamento direto por um script, o que é frágil. Quer abandonar o script, então
o MCP precisa cobrir o quadro de Plano (assuntos, colunas, tarefas, subtarefas, marcadores, etiquetas, ordem, arquivar e
restaurar) e ganhar qualidade nas escritas (simulação, chave de idempotência, objeto devolvido, erros úteis, tela que
atualiza, versão do servidor e documentação). Pedidos para depois: sessões de questões e estatísticas, cartões, tópicos e
revisão, e ligação do plano ao material. Princípios mantidos: nunca apagar dados de verdade, respeitar "somente leitura",
registrar as chamadas e escrever pelas mesmas regras do app (ordem, relógio, gatilhos de sincronização).
Pedido completo dividido em 3 intents (decisão delegada ao agente pelo dono em 2026-12-20): esta é a primeira
(pontos E 25–28, A 1–12 e 29 do pedido); BL-95 (C e D) e BL-96 (B) ficam no backlog.

## 1.3 Viabilidade (2026-12-20)

- O núcleo já tem `PlanningApi`/`BoardApi`/`DetailApi` com assunto (criar, renomear, mover, concluir, apagar), coluna
  (criar, renomear, estado, apagar), tarefa (criar, editar, mover para coluna, apagar), marcadores e etiquetas. Apagar já é
  `deleted_at` (nunca remove a linha). Tudo passa por `PlanningSession.changing` (uma transação, relógio do app, registro de
  mudanças para a sincronização), então o MCP escreve pelas mesmas regras do app.
- Falta no núcleo: posição pedida (início, fim, depois de uma tarefa) na criação e no movimento, reordenar uma lista em uma
  coluna, criar tarefas em lote atômico, restaurar tarefa e assunto arquivados (hoje não há como desfazer um `deleted_at`).
  `Ranks.between` e `BoardRules` já dão a ordem por texto; a posição nova se apoia neles.
- `study_plan` falha com "The tool failed.": causa a achar na construção (provável serialização do `PlanView`); o MCP
  devolve hoje o quadro inteiro numa escrita de assunto, o que é grande demais.
- Nenhuma dependência nova; nada de rede além do que o servidor MCP já tem (M-38 emendada). Sem tela nova.

## 1.4 Escopo (decisões do dono, 2026-12-20)

| ID | Decisão |
|---|---|
| D-1 | Divisão: três intents (esta = qualidade das escritas + Plano + documentação; depois sessões de questões e cartões/tópicos/revisão; por fim plano ligado a material e fila). O resto é BL-95 e BL-96 |
| D-2 | Perfil enxuto (1.1, 1.3, 1.4, 2.3, 2.9, 3.5, 3.6), Standard, `plan_approval` ligado |
| D-3 | Assuntos: renomear, arquivar (`deleted_at`), restaurar e criar coluna com nome e estado; concluir/voltar/tornar atual ficam fora |
| D-4 | `dryRun` valida e descreve sem gravar; `idempotencyKey` guarda a resposta por 10 minutos em memória do app; vale para todas as ferramentas de escrita, antigas e novas |
| D-5 | A tela do Plano conferida e testada (se não reler sozinha, corrigir) |
| D-6 | Restaurar é por cópia (decidido pelo agente, 2026-12-20, achado da construção): a regra de sincronização de assunto, coluna e tarefa é `deleteWins` (o que foi apagado fica apagado em todo aparelho), então limpar o `deleted_at` seria desfeito na troca seguinte. `restore_plan_task` e `restore_plan_subject` criam uma cópia nova (uid novo, com marcadores, etiquetas e subtarefas, no fim da coluna ou da fila) e devolvem o uid novo; o arquivado continua arquivado. Arquivar uma tarefa arquiva também as subtarefas dela |

Fora do escopo: sessões de questões, estatísticas, edição de cartões, tópicos, listagem com filtros de itens, referências
a material (BL-95, BL-96); apagar de verdade; concluir assunto.

## 2.3 Requisitos

- FR-1 (Must): leitura do Plano: `list_plan_subjects` (só assuntos ativos: uid, título, colunas com uid, nome, estado e
  contagem de tarefas), `list_plan_tasks` (filtros opcionais: assunto, coluna, estado, marcador, etiqueta, vencimento de e
  até, incluir subtarefas; devolve uid, título, descrição completa, coluna, assunto, marcadores, etiquetas, vencimento,
  pai, ordem) e `get_plan_task` (uma tarefa com as subtarefas).
- FR-2 (Must): `create_plan_task` (assunto, coluna padrão a de estado "a fazer", título, descrição de várias linhas,
  vencimento, marcadores, etiquetas, pai, posição: início, fim ou depois de uma tarefa) e `create_plan_tasks` em lote
  atômico (tudo ou nada, ordem preservada, até 50). Devolvem o objeto criado com uid.
- FR-3 (Must): `update_plan_task` (parcial: título, descrição, vencimento, marcadores, etiquetas), `move_plan_task` (coluna
  por nome ou estado e/ou posição: antes/depois de outra, início, fim), `reorder_plan_tasks` (nova ordem de uma lista de
  uids numa coluna) e `complete_plan_task` (vai à coluna de estado "feito").
- FR-4 (Must): `archive_plan_task` (`deleted_at`, com as subtarefas; sem apagar de verdade) e `restore_plan_task` (cópia
  nova da tarefa arquivada e de suas subtarefas arquivadas, ver D-6; devolve o uid novo).
- FR-5 (Must): `rename_plan_subject`, `archive_plan_subject`, `restore_plan_subject` (cópia, D-6) e `create_plan_lane`; o
  `create_plan_subject` existente devolve o assunto criado (não o quadro todo).
- FR-6 (Must): `study_plan` deixa de falhar e devolve os assuntos em ordem e o atual, em forma compacta.
- FR-7 (Must): toda ferramenta de escrita aceita `dryRun: true` (valida e devolve o que mudaria, sem gravar nem avisar a
  tela) e `idempotencyKey` (mesma chave e mesmos argumentos na janela de 10 minutos devolvem a resposta guardada sem
  gravar de novo; mesma chave com argumentos diferentes é erro).
- FR-8 (Must): escritas devolvem o objeto criado ou alterado (uid, coluna, ordem); erros trazem mensagem útil com o campo
  e o motivo; uma exceção interna nunca vira só "The tool failed." (a mensagem do erro, sem dados longos, vai ao cliente e
  ao registro).
- FR-9 (Must): `server_info`: versão do app e do esquema do planejamento, protocolo, modo somente leitura, quais ferramentas
  de escrita estão ligadas.
- FR-10 (Must): a tela do Plano aberta reflete as escritas do MCP sem toque.
- FR-11 (Must): documentação em `docs/mcp.md`: lista das ferramentas (nome, argumentos) e exemplos de chamada de cada
  grupo; codekb e backlog atualizados.
- FR-12 (Must): todas as regras antigas valem: somente leitura esconde e recusa as novas escritas; cada chamada vai ao
  registro (sem conteúdo longo); a lista de ferramentas continua fechada e coberta por teste; nada apaga (FR-5 do MCP).
- NFR-1: nenhuma dependência nova (M-37); sincronização e `writer.now_ms`/ordem pelas mesmas funções do app.
- NFR-2: testes que falham sem a mudança (batida contra o código anterior); prova com o MCP Inspector contra o app
  empacotado (M-36, M-21, M-43); `make quality` e `make check`.
- NFR-3: leituras e escritas do Plano comparadas com o código anterior num planejamento grande fictício (M-44) onde o
  formato ou a consulta mudar; backup antes de mudar dados do usuário já é o do app (M-45), sem conversão nova.
- NFR-4: textos de erro das ferramentas ficam em português quando já vêm do núcleo; nomes, argumentos e código em inglês.
