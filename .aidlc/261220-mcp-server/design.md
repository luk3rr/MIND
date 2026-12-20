# Design — mcp-server

## Decisões de projeto

- ADR-1: **sem o SDK Kotlin de MCP.** O app já embarca o módulo `jdk.httpserver`. O protocolo usado aqui é pequeno
  (`initialize`, `ping`, `tools/list`, `tools/call`, em JSON-RPC sobre `POST`), então ele foi escrito sobre o servidor HTTP
  do JDK e o `kotlinx.serialization` que o app já tem. Isso evita Ktor (várias dependências, módulos extras no `jlink` e
  alinhamento de versões com Kotlin 2.4 e coroutines 1.11) e qualquer dúvida de licença (M-37): nenhuma dependência nova.
  O SDK (MIT/Apache-2.0, compatível com a AGPL) continua uma saída se o protocolo crescer (recursos, prompts, SSE).
- ADR-2: **camadas.** `core/mcp` (sem rede): `McpToolbox` (lista fechada de ferramentas), `McpServer` (protocolo),
  `McpControl`/`McpState` (o que a tela usa). `data/desktopMain`: `McpHttpServer` (transporte) e `McpHost` (opção, token,
  registro). `ui`: `McpCard` nas Configurações. `desktopApp`: liga tudo.
- ADR-3: **mesmo `CoreApi` do app.** `McpHost.attach(core)` recebe o núcleo da pasta aberta (a tela chama a cada troca de
  pasta); sem pasta aberta nada escuta. As escritas avisam a janela (`McpControl.changes` → `AppModel.dataChangedOutside`),
  que lê de novo o que mostra.
- ADR-4: **defesas do transporte.** Só `127.0.0.1`, `Host` de loopback, `Origin` recusado, token em
  `Authorization: Bearer` comparado em tempo constante, corpo de até 4 MiB, só `POST /mcp`. Configurações em
  `mind-mcp.properties` (0600), fora da pasta de dados.
- ADR-5: **ferramentas.** Cada ferramenta usa o DTO do contrato (chaves desconhecidas são recusadas) e abre o workspace
  pedido antes (`openWorkspace` é idempotente). `create_item` impõe a origem `manual` (M-13) e recusa `origin`/`source` do
  cliente.

## Diferenças em relação ao pedido aprovado
- "Anotar no caderno": o caderno do app é o de erros (questões erradas), não texto livre. A ferramenta de escrita virou
  `notebook_make_card` (faz o card de uma questão errada) e `notebook_errors` lê a lista.
- Importar material é por URL ou por texto; abrir arquivo por caminho ficou proibido (FR-5).
