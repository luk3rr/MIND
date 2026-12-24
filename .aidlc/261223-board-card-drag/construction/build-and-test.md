# Build and test — board-card-drag (2026-12-23)

- `make quality`: limpo. `make check`: passou.
- `BoardScreensTest`: casos novos para o card seguindo o ponteiro, reordenar, soltar fora, toque longo, rolagem na
  borda e quadro sem escrita. Sobre o código anterior falham quatro (ponteiro, reordenar, toque longo, rolagem).
- O `cancel()` dos testes de interface não chega ao app no desktop; o cancelamento foi provado no emulador.
- App empacotado no Linux (Xvfb, dados temporários): arrastar entre raias no Dracula, reordenar no Alucard, soltar
  fora volta ao lugar.
- Emulador Android (tablet): deslizar rápido não arrasta; toque longo arrasta e grava; caneta arrasta ao mover;
  `ACTION_CANCEL` devolve o card; com a tela apertada o dedo rola o quadro começando num card e a borda rola sozinha.
- Falta no tablet real: dedo e S Pen de verdade, a vibração e a sensação do toque longo.
