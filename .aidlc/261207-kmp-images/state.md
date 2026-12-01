# AI-DLC State — kmp-images

- Intent: 261207-kmp-images
- Status: COMPLETE
- Profile: mvp   Depth: Standard   Tests: Standard
- Verification command: o mesmo das intents anteriores
- Language: chat=pt-BR files=pt-BR
- Updated: 2026-12-01

## Decisions
- Esta fatia é só a leitura (`image:get` e as telas). `image:put`, `image:stats`, `image:sweep` e a edição das imagens do item ficam para a próxima.
- A fixture de revisão ganhou um arquivo de imagem; `copyFixtureDataDir` copia os arquivos que o manifesto lista.
