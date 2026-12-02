# AI-DLC State — kmp-model-client

- Intent: 261212-kmp-model-client
- Status: COMPLETE
- Profile: mvp   Depth: Standard   Tests: Standard
- Verification command: o mesmo das intents anteriores
- Language: chat=pt-BR files=pt-BR
- Updated: 2026-12-02

## Decisions
- Provedor OpenRouter e chave como hoje (M-24 e M-25).
- O custo gravado é o informado pelo provedor; sem ele, tokens vezes o preço do catálogo (`model_price`).
- O modelo roteirizado do TypeScript (`scriptedCardProvider`) é repetido no Kotlin só nos testes.
