# AI-DLC State — kmp-backup

- Intent: 261210-kmp-backup
- Status: COMPLETE
- Profile: mvp   Depth: Standard   Tests: Standard
- Verification command: o mesmo das intents anteriores
- Language: chat=pt-BR files=pt-BR
- Updated: 2026-12-02

## Decisions
- O backup passa por origem e destino de bytes (não por caminho), para o Android usar os fluxos do sistema e para não carregar o arquivo inteiro na memória.
- O zip de importação é copiado para um arquivo temporário e aberto pelo diretório central.
- Um caminho inseguro dá "não é um .zip válido", como no leitor de zip do TypeScript.
