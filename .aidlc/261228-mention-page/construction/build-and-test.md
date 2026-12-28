# Build e teste — mention-page

`make quality && make check` no PC em 2026-12-28.

## Cobertura
- Formato, busca com `:12`, limite de páginas e leitura pela versão anterior: `MentionPageTest`.
- Visita a uma página sem contar como progresso e página além do fim: `ReaderVisitTest`.
- Tela (citar com `:999`, "Definir página…", abrir na página): `MentionScreensTest`.
- MCP com um PDF real (buscar, ligar, recusas, ler): `McpMentionTest`.

## Visto no app
- PC, em tela virtual: citar livro e material, abrir livro na p. 12 (também já aberto e em rolagem contínua), abrir
  material em nova janela na última página, posição salva só depois de folhear.
- Emulador de celular (1080x2340) e a mesma imagem em tamanho de tablet (1600x2560): lista acima do teclado, abrir na
  página, diálogo de página e aviso de página além do documento.

## Limites
- Livro cujas páginas ainda não foram contadas aceita qualquer número; o leitor avisa e abre a última.
- Enquanto se olha a página aberta pela menção, zoom e modo de rolagem não são gravados.
- Levar para uma janela nova a aba de um PDF aberto pela menção grava aquela página.
- Tablet real não conferido.
