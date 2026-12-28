# Design — mention-page

## Formato
`[@Nome](mind://book/<uid>)[](mind://page/12)`: o link de sempre seguido de um link vazio. O app anterior não reconhece
o tipo `page`, então resolve a menção e mantém a marca; na tela renderizada o link vazio não aparece. Página zero,
negativa ou não numérica é ignorada. Só livro e material guardam página.

## Componentes
- `core/mentions`: `Mention.page`; `MentionSyntax` lê, escreve e preserva a marca; `MentionTarget.paged`, `pages` e
  `pageFor`; `MentionEditing.paged` separa o `:12` da busca.
- UI: lista com "p. N" e a dica do `:12`; menu com "Definir página…" e um diálogo de um campo.
- Leitor: `ReaderModel.visit(page)` salta sem recarregar o PDF. Enquanto a pessoa não sair da página aberta, a posição
  não é gravada.
- MCP: `page` nas duas ferramentas; página inválida, além do total ou num alvo sem páginas é erro.
