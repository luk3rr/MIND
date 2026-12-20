# Build and test — mcp-plan-board

Data: 2026-12-20. Base: origin/main 6a4f0bd.

## Resultados
- `make quality`: ok (cabeçalhos, estilo da interface, formatação, detekt 0, compilador 0 avisos).
- `./gradlew :core:desktopTest :data:desktopTest :ui:desktopTest`: 1578 testes, 0 falhas.
- `make check` (cabeçalhos, estilo, spotless, detekt, allTests, koverVerify, `:desktopApp:build`, `:androidApp:assembleDebug`): exit 0.
- Prova real: app empacotado (`createDistributable`) sob Xvfb, pasta e configuração temporárias, MCP Inspector `--cli`
  (HTTP, token): 36 ferramentas listadas; ver o resumo em `tasks.md`. A janela do Plano mostrou sozinha um assunto criado
  por MCP (capturas em /tmp, não versionadas).

## Requisito → teste
| Requisito | Teste |
|---|---|
| FR-1 leituras do Plano | `McpPlanToolsTest` (study_plan, subjects, filtros, get) |
| FR-2 criar e lote atômico | `McpPlanToolsTest`, `TaskPlacingTest` (ordem, início, depois/antes, tudo ou nada, limite 50) |
| FR-3 atualizar, mover, reordenar, concluir | `McpPlanToolsTest`, `TaskPlacingTest` |
| FR-4, FR-5 arquivar e restaurar (cópia), assuntos, coluna | `McpPlanToolsTest`, `TaskPlacingTest`, `PlanningDryRunTest` (SQLite real, reabre a pasta) |
| FR-6 `study_plan` | `McpPlanToolsTest` (falhava antes: `PlanView` não serializável) |
| FR-7 dryRun e chave | `McpServerTest`, `McpPlanToolsTest`, `TaskPlacingTest.aDryRun…`, `PlanningDryRunTest` |
| FR-8 erros úteis | `McpServerTest.aRefusedCall…`, `McpPlanToolsTest.anUnknownMarker…` |
| FR-9 server_info | `McpServerTest.serverInfo…` |
| FR-10 tela do Plano | `McpSettingsTest.thePlanBoardReadsAgain…` (o app já relia; o teste fixa isso) |
| FR-12 lista fechada, somente leitura, registro | `McpServerTest`, `McpPlanToolsTest.readOnlyMode…` |

## Riscos e pontos em aberto
- Restaurar por cópia (D-6): o bot precisa guardar o uid devolvido ao arquivar.
- Não provado: Windows real e um cliente de IA de verdade (como na intent anterior).
- A memória das chaves de idempotência zera ao reiniciar o app.
