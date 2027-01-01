# Desenho: largura ajustável do painel do leitor

## Análise

`controls/SidePanel.kt` (`SidePanelLayout`) dá ao painel 230 dp fixos; é usado pelo leitor e pela tela Workspaces. A aba
"Páginas" é uma lista de números, sem miniaturas.

## Decisões

- D-1 `SidePanelLayout` ganha um parâmetro opcional de redimensionamento; sem ele nada muda.
- D-2 Guarda-se a largura escolhida; a mostrada é ela limitada pela janela, então uma janela estreita não apaga a
  escolha.
- D-3 `PanelWidth` em `ReadingMode`, como `FlowingSettings`: preferência `reader-panel-width` em `SessionMemory`,
  gravada ao soltar.
- D-4 Ao lado, a alça ocupa o vão entre painel e páginas; na gaveta, fica logo fora do painel.
- D-5 O conteúdo acompanha o arraste; o livro de texto corrido já se rearranja só quando o tamanho para de mudar.

- D-6 Miniaturas: `LazyVerticalGrid` com células de no mínimo 150 dp. Desenhadas só as que estão à vista, uma por vez,
  depois de um instante parado; a largura desenhada anda em degraus. Falha ao desenhar uma miniatura não vira erro do
  leitor.
- D-7 O núcleo guarda as imagens pequenas num cache à parte, para as miniaturas não expulsarem as páginas.
- D-8 `FastScroller` (controls) em todas as plataformas, com a página no rótulo enquanto arrasta.

## Componentes

```mermaid
flowchart LR
  Memory[SessionMemory] <--> Width[PanelWidth em ReadingMode]
  Width --> Screen[ReaderScreen] --> Layout[SidePanelLayout] --> Handle[controls/ResizeHandle]
```
