# Build and test — card-ids

Verificação: `make quality` e `make check`.

## Provado

- Numeração, prefixo, mover, arquivar e restaurar: `CardIdsTest` (planejamento em memória).
- Dois aparelhos com bancos reais trocando mudanças: mesmo número e mesmo prefixo dados em separado convergem
  (`CardIdsSyncTest`); banco no formato anterior é convertido e numerado por idade.
- MCP por ID: `McpPlanToolsTest`.
- Diálogo de prefixo e ID no cartão: `BoardScreensTest`; capturas nos dois temas conferidas (`CardIdScreenshots`).

## Não provado

- Tablet real e S Pen; sincronização entre dois aparelhos físicos; app empacotado aberto à mão; cliente de IA real.
