# Design — kmp-image-paste

- `PictureEditor` passa a envolver o texto do campo (`text`), para que soltar e colar valham no campo inteiro.
- `PictureTransfer` (`expect`/`actual`): no desktop, a área de transferência é a do AWT e o arrastar é `dragAndDropTarget` com `DragData.FilesList`; no Android, nada.
- De um arquivo solto se lê no máximo o limite do núcleo mais um byte: o suficiente para saber que é grande demais.
- As imagens de uma colagem são gravadas de uma vez no campo, porque a lista da tela só acompanha depois de redesenhada.
