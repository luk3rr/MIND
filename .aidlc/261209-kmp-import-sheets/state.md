# AI-DLC State — kmp-import-sheets

- Intent: 261209-kmp-import-sheets
- Status: COMPLETE
- Profile: mvp   Depth: Standard   Tests: Standard
- Verification command: o mesmo das intents anteriores
- Language: chat=pt-BR files=pt-BR
- Updated: 2026-12-02

## Decisions
- A importação recebe o nome e os bytes do arquivo (o seletor é do sistema), sem caminho.
- XLSX lido e escrito à mão (zip + XML), sem Apache POI: funciona no Android e não pesa no instalador.
- Um `.zip` com caminho inseguro dá "não é um .zip válido", como no leitor de zip do TypeScript.
