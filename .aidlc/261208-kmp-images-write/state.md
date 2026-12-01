# AI-DLC State — kmp-images-write

- Intent: 261208-kmp-images-write
- Status: COMPLETE
- Profile: mvp   Depth: Standard   Tests: Standard
- Verification command: o mesmo das intents anteriores
- Language: chat=pt-BR files=pt-BR
- Updated: 2026-12-02

## Decisions
- `image:put` do app recebe os bytes (o `dialog` e o `confirm` do Electron são do processo principal); a confirmação de arquivo grande é um segundo pedido com `confirmLarge`.
- As chaves de `images` seguem a ordem do pedido, e cada referência sai como hash, source, alt (a ordem do esquema).
