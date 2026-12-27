# Build e teste — card-mentions

`make check` e `make quality` passaram no PC em 2026-12-27 (sem problemas apontados).

## Cobertura
- Formato e edição em bloco: `MentionSyntaxTest`, `MentionEditingTest`.
- Renomeado e apagado sobre uma pasta real: `MentionCatalogTest`.
- MCP (buscar, inserir, `dryRun`, ler com o nome atual): `McpMentionTest`.
- Tela (lista, Enter, Esc, Backspace, remover quebrada, abrir card, assunto e material): `MentionScreensTest`.
- Aparência nos dois temas: `MentionScreenshots` (com `MIND_SCREENSHOTS`).

## Não provado
- Tablet ou emulador Android (só compilou).
- Abrir livro, PDF de material e janela separada: sem teste automático.
- Tempo de abrir a lista numa pasta com muitos workspaces e materiais.

## Riscos conhecidos
- Um backup importado como workspace novo ganha outra identidade: menções antigas continuam apontando para o original.
- Uma versão anterior do app mostra a menção como link com o último nome salvo (no modo Texto, o Markdown cru).
