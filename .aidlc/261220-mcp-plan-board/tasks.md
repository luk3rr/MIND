# Tasks — mcp-plan-board

Verification command: `make quality && ./gradlew :core:desktopTest :data:desktopTest :ui:desktopTest`; prova com o MCP
Inspector (`--cli`, HTTP) contra o app empacotado (`createDistributable`, Xvfb, dados temporários); `make check` no fim.
Um commit de código e um de documentos, cada um autorizado pelo dono; push só com autorização e um por vez, CI verde.
Teste novo de cada tarefa precisa falhar sem a mudança.

## 2.9 Delivery plan

BOLT-1 — UNITs 1 a 4 em série, uma entrega só (um commit de código). Ao fim, handoff ao bot com as ferramentas novas.

```mermaid
flowchart LR
  U1[UNIT-1 protocolo: dryRun, chave, erros, server_info] --> U3[UNIT-3 ferramentas do Plano]
  U2[UNIT-2 núcleo do Plano: posição, lote, restaurar] --> U3
  U3 --> U4[UNIT-4 tela, prova real, docs]
```

## Tasks

### UNIT-1 — qualidade das escritas (FR-7, FR-8, FR-9, FR-12)   Status: verified (2026-12-20)
- [x] T-1.1 `dryRun`: `McpTool` recebe o modo; as ferramentas de escrita validam e descrevem sem gravar nem chamar `onWrite`
  nem o registro de mudanças; o esquema de cada escrita ganha `dryRun` e `idempotencyKey`
- [x] T-1.2 `idempotencyKey`: cache em memória (10 min, tamanho limitado), chave + ferramenta + argumentos; mesma chave com
  argumentos diferentes é erro
- [x] T-1.3 Erros úteis: exceção vira mensagem curta com o tipo e o motivo (sem dados longos), no cliente e no registro;
  decodificação de argumentos diz o campo errado
- [x] T-1.4 `server_info` (leitura): versão do app, do esquema do planejamento, protocolo, somente leitura, escritas ligadas
- [x] T-1.5 Testes em `McpServerTest`/`McpHostTest` (falham sem a mudança)

### UNIT-2 — núcleo do Plano (FR-2 a FR-5)   Status: verified (2026-12-20)
- [x] T-2.1 Posição ao criar e mover tarefa (início, fim, depois/antes de uma tarefa) sobre `Ranks.between` e `BoardRules`
- [x] T-2.2 `reorder` de uma lista de uids numa coluna; `createTasks` em lote atômico (uma transação, ordem dada, até 50)
- [x] T-2.3 Restaurar tarefa (com subtarefas) e assunto arquivados (limpa `deleted_at` pela mesma via de escrita, com registro
  de mudanças); armazenamentos SQLite e de teste
- [x] T-2.4 Coluna por nome ou estado; criar coluna com estado; marcadores por nome; etiquetas
- [x] T-2.5 Testes do núcleo (ordem, atomicidade, restauração, sincronização do registro de mudanças), com banco temporário
  (M-21, M-43) e comparação com o código anterior em planejamento grande fictício (M-44)

### UNIT-3 — ferramentas do Plano (FR-1 a FR-6)   Status: verified (2026-12-20)
- [x] T-3.1 Leituras: `list_plan_subjects`, `list_plan_tasks`, `get_plan_task`; achar e corrigir a falha de `study_plan`
- [x] T-3.2 Escritas: `create_plan_task`, `create_plan_tasks`, `update_plan_task`, `move_plan_task`, `reorder_plan_tasks`,
  `complete_plan_task`, `archive_plan_task`, `restore_plan_task`
- [x] T-3.3 Assuntos: `rename_plan_subject`, `archive_plan_subject`, `restore_plan_subject`, `create_plan_lane`;
  `create_plan_subject` devolve o assunto
- [x] T-3.4 Lista fechada de ferramentas atualizada no teste; somente leitura esconde as novas escritas; registro
- [x] T-3.5 Testes de ferramenta (`McpServerTest`) e de transporte (`McpHostTest`)

### UNIT-4 — tela, prova real e documentação (FR-10, FR-11, NFR-2)   Status: verified (2026-12-20)
- [x] T-4.1 Teste de interface: quadro do Plano aberto reflete uma escrita por MCP (corrigir se não reler)
- [x] T-4.2 Prova com o MCP Inspector contra o app empacotado: listar, criar em lote, mover, reordenar, arquivar, restaurar,
  dryRun, chave repetida, somente leitura; a janela atualiza sozinha
- [x] T-4.3 (make check pendente no momento desta marca) `docs/mcp.md` (ferramentas, argumentos, exemplos), codekb, backlog (BL-94 Feito), `make quality`, `make check`
- [ ] T-4.4 Commit de código e de documentos (autorizados), merge local na `main` e push (perguntar), esperar CI, apagar a branch
- [ ] T-4.5 Handoff ao bot (`orchestration send --to bot:bacen-buddy --type handoff`) com nomes e argumentos

## Resumo da construção (2026-12-20)

- Arquivos novos: `McpIdempotency.kt`, `McpWire.kt`, `McpPlan{Tools,Args,Actions,Json,Support}.kt`, `planning/TaskPlace.kt`;
  testes `McpPlanToolsTest`, `TaskPlacingTest`, `PlanningDryRunTest` (data, SQLite real), mais casos em `McpServerTest` e
  `McpSettingsTest`. Alterados: `McpServer`, `McpTool`, `McpToolKit`, `BoardApi`, `PlanningApi`, `BoardService`,
  `PlanningService`, `PlanningSession` (elemento `PlanningDryRun`), `CoreApi.schemaVersions`, `docs/mcp.md`.
- Desvios do pedido: (1) `study_plan` e `create_plan_subject` falhavam porque `PlanView` não é serializável; agora têm JSON
  próprio. (2) Restaurar é por cópia, com uid novo (D-6). (3) `created_at` da tarefa não é exposto (o modelo do núcleo não o
  carrega). (4) O arquivado não aparece nas listas; quem restaura usa o uid devolvido ao arquivar.
- Prova real: app empacotado sob Xvfb com pasta temporária e MCP Inspector (`--cli`, HTTP): 36 ferramentas; lote de 12
  tarefas em ordem, lote repetido com a mesma chave sem duplicar, dryRun sem efeito, mover, completar, reordenar, atualizar
  parcial, arquivar, restaurar (uid novo), erro de marcador, chave reusada com outra chamada; a janela do Plano mostrou o
  assunto criado por MCP sozinha.
