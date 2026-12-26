# Desenho — largura das raias do quadro

- A largura sai de `(largura do quadro - espaços) / raias`, em pixels inteiros arredondados para baixo, limitada a
  260–440dp; as raias vão numa `Row` com `horizontalScroll`.
- O gesto de arrastar fica por dentro da rolagem horizontal: por fora, a rolagem tomaria o dedo antes do card.
- `AutoScroll` passa a receber a orientação e é usado nos dois eixos.
- `HorizontalScrollbar` em `ui/controls`: barra no desktop, nada no Android.
