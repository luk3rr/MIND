# Fluxos principais

Status: draft · Confiança: média

## Estudar

```mermaid
sequenceDiagram
  participant T as Tela
  participant S as StudyApi
  participant B as Banco
  T->>S: proximo card
  S->>B: fila (aprendendo vencidos, revisoes do dia, novos ate o limite)
  S-->>T: frente, verso e previas
  T->>S: avaliar (1 a 4)
  S->>B: card_state e review_log, numa transacao
  T->>S: desfazer, se pedido
```

O dia de estudo vira às 4 h no fuso local. [src: core/clock/StudyDay.kt; core/study/QueueBuilder.kt]

## Sincronizar

Dois aparelhos pareados trocam, por workspace ligado e para o planejamento (com todo par), as linhas mudadas desde a posição que cada um guarda do registro do outro, e juntam linha a linha: não há conflito a escolher (apagar vence; senão a mudança mais nova). Quem não tem o workspace recebe uma cópia inteira; sem posição, compara o conteúdo todo. Antes de substituir algo, fica uma cópia em `sync-backups/`. Acontece pelo botão ou quando um par aparece na rede, não ao vivo; o histórico fica em `sync/history.json`. [src: core/sync/, data/.../exchange/; docs/sync-protocol.md]

## Geração

Ver [areas/generation.md](areas/generation.md).
