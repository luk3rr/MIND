# Design

- `ui/controls/NameTip.kt`: `CutText` (lê o `TextLayoutResult`) e `NameTip` (envolve a região; espera o ponteiro parar; no toque longo, abre a dica). `Popup` sem foco, posicionado por `CursorRoom`. Não usa o `TooltipBox` do Material: ele não tem atraso no ponteiro e a dica persistente toma o foco.
- Dentro de um `ContextMenuArea`, o `NameTip` entrega o nome cortado ao menu, que o mostra no topo quando aberto por toque longo.
- Guia de estilo: nova linha em Componentes e regra de uso.
