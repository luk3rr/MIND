# Design — virar o card

## 1.6 Mockups
`mockups/card-flip.html` (eixo, duração, verso, próximo card e tema alternáveis).

## 2.9 Approach
- `ui/app/CardFlip.kt`: o giro (um `Animatable` de 0 a 180; até 90° desenha a frente, depois o verso girado em `ângulo - 180`, sem espelhar) e a entrada do próximo card.
- `EstudarScreen.kt`: `Question` e `Answer` passam a usar o mesmo ponto de composição, para o estado do giro sobreviver à revelação.
- `StudyRunModel`: contador de aparições do card, para distinguir "outro card" (desliza) de "o mesmo card editado" (não desliza). O estado muda na hora; nada espera a animação.
- `Appearance.kt`: preferência `card-animation`.
- O card usa o painel de `ui/controls`, que acrescenta a borda fina do guia e marca a aresta durante o giro.
