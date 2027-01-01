# Design: medição do tempo de estudo

## Modelo de sessão

Uma sessão é uma lista de **intervalos** gravados; cada intervalo tem início, fim, segundos, origem (`cards`, `practice`, `reading`, `manual`), dia de estudo e o alvo (tópico, material ou livro). Os totais são somas de intervalos; nada é derivado de eventos.

```mermaid
stateDiagram-v2
    IDLE --> RUNNING: activity / start
    RUNNING --> PAUSED_IDLE: sem atividade além do limite (conta até o limite)
    RUNNING --> PAUSED_BLUR: janela sem foco
    RUNNING --> PAUSED_LEFT: saiu do leitor
    PAUSED_IDLE --> RUNNING: activity (oferece somar o resto)
    PAUSED_BLUR --> RUNNING: activity / volta do foco no leitor
    PAUSED_LEFT --> RUNNING: activity
    PAUSED_IDLE --> IDLE: 10 min parado
```

## Regras do motor (`TimeEngine`)

- O limite de inatividade depende da origem: leitura usa o limite do aparelho, o resto o do workspace.
- Fim por inatividade = `min(agora, última atividade + limite)`. Se o app ficou sem rodar (intervalo entre `tick`s acima de 60 s, como na suspensão), o fim não passa da última vez em que rodou.
- Toda operação (`stop`, `pause`, `resume`, `blur`, `flush`, `shutdown`) aplica o limite antes de gravar (B-6, B-7).
- Trecho não contado: guardado em memória como oferta (início, segundos, alvo); aceitar insere um intervalo, recusar apaga. Fechar o app descarta a oferta.

## Coordenação (`TimeEngines`)

- Um motor por workspace e um para o Acervo (chave 0). Ao começar ou continuar um, os automáticos dos outros fecham; com um manual contando, a atividade automática é absorvida (B-9).
- `tick` e `blur` valem para todos os motores e são chamados no nível do app, também na lista de workspaces (B-8, B-11). A gravação periódica continua a cada 30 s: fechar o app perde no máximo isso.
- `state(workspace)` mostra o cronômetro da pessoa: o que está contando, seja do workspace ou do Acervo.

## Captura na interface

- Um modificador na raiz do leitor observa ponteiro e teclado (passagem inicial, sem consumir) e informa atividade no máximo a cada 5 s.
- Foco do app: janela principal ou qualquer janela de leitor (material ou livro).
- Sair de composição do leitor ou da tela de estudo chama `leave` com o alvo.

## ADR-1: onde gravar o tempo de livro

Um livro pode ser lido sem workspace aberto, então `workspace.db` não serve; `app.db` não sincroniza. **Tabela `book_session` no `acervo.db`** (migração `data/migrations/acervo/0006`), sincronizada com o catálogo, exclusão vence, **protocolo 11 → 12**. O limite de leitura fica em `app.db` (por aparelho, como o limite atual).

## Unidades

| Unidade | Entrega |
|---|---|
| U1 | Motor: limite, suspensão, oferta, `leave`, um cronômetro só, testes |
| U2 | Interface: atividade, foco, janelas, prévia, motivo da pausa, oferta, ajuste do limite |
| U3 | Tempo de livro: tabela, migração, protocolo 12, totais e relatórios |
| U4 | Sessões: todas, editar duração, apagar |
