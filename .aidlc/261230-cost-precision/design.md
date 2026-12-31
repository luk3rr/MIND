# Design

## Análise
- Armazenamento (`cost_ledger.cost_usd`, `generation_run.cost_usd`, `chat_message.cost_usd`) é REAL e guarda o valor exato; as somas usam `Double`. Nada arredonda antes da tela.
- MCP não expõe custos.
- Arredondam só na exibição: `dollars` (2 casas), `fineDollars` (4 casas), `twoDecimals` (mensagem do limite mensal), `ProposalView` ("menos de US$ 0,01").

## Decisão
Um formatador único no `core`, usado por todos os pontos acima.
