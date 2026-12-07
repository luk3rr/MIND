# Requisitos — kmp-reader

## Original request
Seguir até poder aposentar o TypeScript. Fatia: o leitor de PDF (R5), sem caneta.

## Requisitos
- FR-1: o núcleo responde `reader:info`, `page`, `text`, `search`, `locate`, `savePosition` e `cropRegion` com as mesmas regras e mensagens do TypeScript.
- FR-2: a tela do leitor no desktop mostra as páginas, com zoom, modo contínuo, busca, última página lida e o trecho citado em destaque.
- FR-3: "Ver no PDF" abre o leitor a partir de um card, de uma questão ou de uma citação; um trecho selecionado vira card e um retângulo vira imagem.
- FR-4: o PDF abre também numa janela própria, no máximo uma por material; pedir de novo traz a janela à frente, na página pedida (M-32).
- FR-5: a imagem recortada também vai para o fim de um campo (frente, verso, enunciado, alternativa ou comentário) de um item não descartado, gravada por `review:edit`.
- NFR-1: a tela nunca informa um caminho, só o material.
- NFR-2: só no desktop (M-27); no Android o leitor fica indisponível.

## Fora desta intent
Caneta e anotações (R5, ajuste fino com o tablet), EPUB e geração a partir de seleção (`selection:*`, intent kmp-selection). A janela separada entrou depois (M-32).
