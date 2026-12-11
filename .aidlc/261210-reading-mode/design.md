# Desenho — reading-mode

Tudo em `ui` (mais a janela do `desktopApp`); sem mudança em `core` ou `data`.

```mermaid
stateDiagram-v2
  [*] --> Normal
  Normal --> Leitura: botão ou F
  Leitura --> Foco: chave da barra ou Shift+F
  Normal --> Foco: Shift+F
  Foco --> Leitura: chave da barra ou Shift+F
  Leitura --> Normal: F, Esc, voltar, Sair
  Foco --> Normal: F, Esc, voltar, Sair
```

- `ReadingView` (estado: modo, foco, barra): um no `OpenPdfs`, zerado quando o leitor sai da vista; cada janela
  própria tem o seu.
- `ReaderScreen` esconde cabeçalho, ferramentas, painel e faixa como irmãos condicionais, sem mudar a posição de
  `ReaderPages` na árvore (rolagem e página são mantidas). `MindShell`/`ShellFrame`/`ShellContent` fazem o mesmo com
  menu, barra de status, avisos e margens.
- Toque, caneta e clique sem arrastar avisam o leitor (`ReaderTouch`, ponteiro do mouse).
- `ScreenFocus(on)` (expect/actual): Android esconde as barras do sistema; no PC usa o `LocalWindowFullscreen` que cada
  janela fornece. `MainWindowState` não grava o estado de tela cheia.
- O aviso de página sem texto selecionável não aparece no modo leitura, onde todo toque na página o traria.
- `BackKey` vira uma pilha de passos, para o Esc fora do leitor sair do modo antes de fechar o leitor.
