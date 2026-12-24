# Design — board-card-drag

## 2.5 Refined mockups
`mockups/board-drag.html` (aprovado em 2026-12-23): dois temas, tela larga e estreita.

### Assumptions & open questions
- Nenhuma.

## 3.1 Functional design
- `BoardDrag` guarda o card carregado, o ponteiro e o lugar (`raia`, índice); as raias, os cards e o espaço registram a
  própria posição sem recorte, para valer também fora da área visível.
- Um só detector de gestos no contêiner das raias (dentro da rolagem, para vencê-la): o card arrastado sai da raia e
  o gesto não se perde. Mouse e caneta esperam a folga de toque; o dedo espera o toque longo parado.
- O card solto é desenhado por cima do quadro, anima até o espaço e só então a mudança é gravada com
  `placeTask` (`Start` ou `After`), já existente no núcleo.
- Rolagem automática: enquanto o ponteiro está na faixa da borda, o quadro rola a cada quadro e o lugar é recalculado.

### Assumptions & open questions
- Nenhuma.
