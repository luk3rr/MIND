# AI-DLC State — kmp-settings

- Intent: 261211-kmp-settings
- Status: COMPLETE
- Profile: mvp   Depth: Standard   Tests: Standard
- Verification command: o mesmo das intents anteriores
- Language: chat=pt-BR files=pt-BR
- Updated: 2026-12-02

## Decisions
- Provedor OpenRouter e chave como hoje (M-24 e M-25).
- O mês dos custos e o "gasto no mês" usam o relógio do núcleo; o TypeScript usa `new Date()`, então o script congela `Date` ao gravar.
- `testConnection` e `refreshModels` não têm cenário gravado (usam a rede); os testes usam um servidor local.
