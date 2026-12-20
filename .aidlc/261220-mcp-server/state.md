# AI-DLC State — mcp-server

- Intent: 261220-mcp-server
- Status: COMPLETE (código pronto e provado; commit de código a728555 feito; falta push e CI)
- Profile: custom (a propor)   Depth: Standard   Tests: Standard
- Project type: brownfield   Repos: MIND
- Switches: collaborators=off reviewers=off plan_approval=on walking_skeleton=off autonomy=gated iteration=unit-major
- Verification command: `make quality && ./gradlew :core:desktopTest :data:desktopTest :ui:desktopTest`; prova com cliente MCP real contra o app empacotado; `make check` no fim
- Language: chat=pt-BR files=pt-BR
- Current: construção e provas feitas em 2026-12-20; aguardando commit autorizado, push e CI   Updated: 2026-12-20
- Base: origin/main c433ed3

## Route
- [x] 1.1 Intent capture
- [x] 1.3 Feasibility
- [x] 1.4 Scope
- [x] 2.3 Requirements
- [x] 2.9 Delivery planning
- [x] 3.5 Code generation
- [x] 3.6 Build and test

## Provas (2026-12-20)
- Testes novos: `McpServerTest` (9, núcleo), `McpHostTest` (12, servidor real com cliente HTTP, token, Origin, Host, somente
  leitura, registro, reinício) e `McpSettingsTest` (8, interface). Usam APIs novas, então não compilam sem a mudança.
- App empacotado do desktop (`createDistributable`, Xvfb, dados temporários): o MCP Inspector oficial (`--cli`, transporte
  HTTP) listou as 20 ferramentas, criou cards (`create_item`), leu (`list_items`, `study_next`), deu nota (`study_rate`);
  token errado recusado; com "somente leitura" a lista caiu para 14 ferramentas e `delete_item` não existe. A janela foi de
  "Novos 2" para "Novos 3" sozinha, sem toque, depois de um `create_item` por MCP. A tela de Configurações mostrou
  endereço, token, interruptores e o registro; os arquivos `mind-mcp.properties` e `mind-mcp.log` foram gravados.
- Não provado: Windows real; um cliente de IA de verdade (Claude) configurado com o comando do guia.
