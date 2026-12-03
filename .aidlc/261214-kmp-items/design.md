# Design — kmp-items

- Filtro (`ItemFilter`) e busca com paginação (`sliceOf`) no `core`, para valerem nas outras listas (U2) e serem medidos pela cobertura.
- `ListPosition`, `ListSearch` e `Pager` na UI são genéricos.
- Lista em cartões, uma linha de descrição por item, em vez da tabela do Electron, que não cabe no tablet.
- Diferença do Electron: o filtro de tópico vale enquanto o app está aberto, não entre execuções.
- Menu lateral próprio (nomes de 48 dp em coluna rolável): com 13 seções o `NavigationRailItem` cortava as últimas.
