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

Dois aparelhos pareados comparam vetores de versão por workspace e trocam o banco inteiro (e as imagens por hash); em conflito o usuário escolhe, e a versão trocada vai para `sync-backups/`. [src: core/sync/; docs/sync-protocol.md]

## Geração

Ver [areas/generation.md](areas/generation.md).
