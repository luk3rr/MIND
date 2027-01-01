# Desenho: busca e seções recolhíveis no Índice

## Análise

`ReaderSidePanel.kt` desenha o Índice de todos os leitores a partir de `ReaderModel.outline`, uma lista plana
`OutlineEntry(title, page, level)`. A árvore se deduz dos níveis: tem subtópicos a entrada cuja seguinte é mais funda.

## Decisões

- D-1 Estado inicial: **tudo aberto**, como hoje; nada some sem a pessoa pedir. "Recolher tudo" dá a visão só dos
  capítulos.
- D-2 A página atual não reabre o que a pessoa recolheu: o destaque sobe para o ancestral visível. Quando a entrada atual
  muda e está fora da vista, a lista rola até ela (sem busca ativa).
- D-3 Durante a busca aparecem os resultados e seus ancestrais, sem setas de recolher (o recolhimento fica guardado).
  Subtópicos de um resultado que não casam ficam de fora: a busca filtra.
- D-4 Busca e recolhimento em `ReaderSide` (memória, por leitor aberto). Recolhimento guardado pela posição da entrada.
- D-5 Comparação com `plain` do núcleo, letra a letra, para saber que trecho destacar no título original.
- D-6 Componentes do guia: `OutlinedTextField` só com `placeholder`, `FoldButton`, `TextButton`, `PanelRow`.

## Componentes

```mermaid
flowchart LR
  Model[ReaderModel.outline] --> Rows[OutlineRows: árvore, filtro, trechos]
  Side[ReaderSide: busca e recolhidos] --> Rows
  Rows --> Panel[ReaderSidePanel] --> Row[controls/PanelRow]
```

- `ui/app/OutlineRow.kt` (novo): funções puras.
- `ui/app/ReaderOutlinePanel.kt` (novo): o conteúdo da aba Índice.
- `controls/SidePanel.kt`: `PanelRow` ganha o controle à esquerda e os trechos destacados.
- `docs/guides/style-guide.md`: uma linha sobre o Índice.
