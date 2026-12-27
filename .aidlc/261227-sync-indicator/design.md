# Design — sync-indicator

## Peças
- `SyncStatus.exchanging` (memória): ligado pelo `SyncEngine` só enquanto há dados sendo trocados (achar o aparelho não
  conta). Sem mudança de protocolo nem de banco.
- `SyncIndicatorState.kt`: função pura estado → ícone e as frases de arquivos e de trocas (testável sem tela).
- `SyncIndicatorView.kt`: o botão da barra e o painel, só sobre `status`, `files` e `history()`; reaproveita
  `SyncModel` (sincronizar, pausar, ligar, parear) e os textos de `HistoryText.kt`.
- `controls/BarPanel.kt`: `BarIconButton` (ícone com dica, alvo de 48 dp; também o do tema) e `BarPanelButton` (o mesmo
  com painel ancorado, `DropdownMenu`, como o "Mais").
- `StatusBar` recebe um `SyncBar` opcional; sem sincronização no app, não há ícone.

## Ordem dos estados
Desligada → sem pareamento → sincronizando → pausada → atenção (problema num aparelho, falha ao vivo, arquivo que
falhou ou sem espaço) → concluída (3 s) → sem aparelho → em dia.

## Notas
- "Concluída" vem de `lastSyncAtMs` avançar, o que também vale quando é o outro aparelho que busca daqui.
- Limite: quando o outro aparelho busca as mudanças deste, este não mostra "sincronizando", só "concluída": atender é
  curto e o motor não acompanha o fim da transferência.
- Nada é consultado por tempo; o histórico é lido só com o painel aberto; o giro só existe no estado sincronizando e é
  lido na fase de desenho.
