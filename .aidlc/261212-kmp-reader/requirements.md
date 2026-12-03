# Requisitos — kmp-reader

## Original request
Seguir até poder aposentar o TypeScript. Fatia: o leitor de PDF (R5), sem caneta.

## Requisitos
- FR-1: o núcleo responde `reader:info`, `page`, `text`, `search`, `locate`, `savePosition` e `cropRegion` com as mesmas regras e mensagens do TypeScript.
- FR-2: a tela do leitor no desktop mostra as páginas, com zoom, modo contínuo, busca, última página lida e o trecho citado em destaque.
- FR-3: "Ver no PDF" abre o leitor a partir de um card, de uma questão ou de uma citação; um trecho selecionado vira card e um retângulo vira imagem.
- NFR-1: a tela nunca informa um caminho, só o material.
- NFR-2: só no desktop (M-27); no Android o leitor fica indisponível.

## Fora desta intent
Caneta e anotações (R5, ajuste fino com o tablet), EPUB, janela separada do leitor e geração a partir de seleção (`selection:*`, fatia própria).
