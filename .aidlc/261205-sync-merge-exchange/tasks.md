# Tarefas — sync-merge-exchange

## Comando de verificação

```
make quality && ./gradlew :core:desktopTest :data:desktopTest :ui:desktopTest
```

No fim (3.6) roda também `make check` e o CI da `main`. Todo teste usa pastas temporárias com dados fictícios e as
apaga (M-21, M-43).

## Bolts

| Bolt | Units | Pronto quando |
|---|---|---|
| B-1 | UNIT-1, UNIT-2 | Dois e três bancos fictícios alterados em separado convergem, em sementes fixas |
| B-2 | UNIT-3 | Dois processos pela rede local juntam os dois lados pelo botão |
| B-3 | UNIT-4 a UNIT-6 | Histórico na tela, limpeza e planejamento provados; `make check` e CI verdes |

Cada unit termina com o comando de verificação verde, commit explicado, push na `main` e CI verde antes do seguinte.

## UNIT-1 — motor de fusão (esqueleto)

- [x] T-1.1 Migração `workspace/0012`: `merged_into`, `sync_log`, `sync_peer`, `sync_discarded` — ADR-4, 5, 8; testes: conversão sem perda
- [x] T-1.2 Regras por entidade e exportação (estado inteiro e desde um `seq`), com referências por `uid` — FR-6, FR-8; testes: toda coluna do esquema está classificada, citações e questão de origem
- [x] T-1.3 Fusão em uma transação, ordem total, apagar vence, perdedoras, relógio, revisão sem aparelho — FR-1 a FR-4, FR-7; testes: criar, editar, apagar e revisar nos dois lados, repetir não muda, interrupção
- [x] T-1.4 Cursores por par e identidade do registro — FR-7, FR-8; testes: sem eco, três bancos em cadeia

Resultado (2026-12-05): `make quality` sem achados; testes de `:core`, `:data` e `:ui` no desktop verdes, com 16 testes
novos em `RowExchangeTest`. Leituras do workspace grande iguais antes e depois da `0012` (itens 42 ms, tópicos 5 ms)
[mem: M-44]. Arquivos: `data/migrations/workspace/0012_sync_exchange.sql`, `data/.../exchange/`,
`core/.../sync/ExchangeMessages.kt`. Desvio: a versão perdedora é guardada no aparelho que junta as duas (ADR-4);
guardá-la só em quem a escreveu falhava na ordem normal de uma troca.

## UNIT-2 — tópicos e convergência

- [x] T-2.1 Tópicos de mesmo nome, renomear e juntar — FR-5; testes: dois e três aparelhos
- [x] T-2.2 Sequências aleatórias de semente fixa e varredura larga fora da suíte — NFR-2
- [x] T-2.3 Medidas no workspace grande e comparação das leituras com o código anterior — NFR-1, NFR-5

Resultado (2026-12-05): `make quality` sem achados; testes de `:core`, `:data` e `:ui` no desktop verdes.
- Convergência [mem: M-42]: 24 sementes de 120 passos na suíte e varredura larga de 1000 sementes de 200 passos, com
  dois e com três aparelhos, sem nenhuma divergência (`MIND_SWEEP_SEEDS=1000 MIND_SWEEP_STEPS=200`, `ConvergenceTest`).
  Cobre criar, editar, aprovar, descartar, revisar, desfazer, apagar, renomear e juntar tópicos, tempo, conversa,
  ajuste, imagem e relógios adiantados ou atrasados até duas horas. Não cobre o planejamento (UNIT-6).
- Achado corrigido: o mesmo tópico juntado em destinos diferentes prendia quem já tinha reapontado ao destino
  perdedor; o destino perdedor passa a ser juntado no vencedor (ADR-5).
- Depois de uma troca, tempo de estudo e histórico de geração de um tópico juntado na tela passam ao que ficou, como
  os cards; antes da primeira troca o aparelho que juntou ainda os mostra sem tópico.
- Medidas no workspace grande (NFR-1, `ExchangeTimeTest`), com a cópia: primeira junção do estado inteiro 5,3 s; uma
  noite de estudo 0,2 s; sem novidade 11 ms. Sem mudança de formato nesta unit; leituras já comparadas na UNIT-1.

## UNIT-3 — troca no app

- [x] T-3.1 Mensagens do protocolo 2 (`workspaces`, `changes`, `result`) e `docs/sync-protocol.md` — FR-17
- [x] T-3.2 Motor: cursor, cópia inteira para aparelho novo, estado inteiro sem cursor, imagens, pedido de volta sem laço — FR-9, FR-10, FR-17
- [x] T-3.3 Aplicação no workspace aberto com cópia antes — FR-11, FR-12, NFR-3; testes: falha da cópia não aplica, gravação durante a troca
- [x] T-3.5 Relógio: recusa por diferença ou carimbo adiantado e reparo dos carimbos próprios — FR-18; testes: aparelho adiantado, data corrigida, carimbo de terceiro
- [x] T-3.4 `ui`: conflito sai e textos da troca — FR-12; teste com dois processos por TLS e três aparelhos

Resultado (2026-12-05): `make quality` sem achados; desktop verde (`:core` 398, `:data` 248, `:ui` 350 testes); o teste
de aparelho de `:data` compila e não foi executado.
- O app troca pelo protocolo 2: botão e descoberta juntam os dois lados; conflito e vetor de versões saíram.
- Provado em processo e entre dois processos por TLS: junção nos dois sentidos, cópia antes de alterar, falha da cópia
  não aplica, gravação durante a troca, aparelho novo (cópia inteira e depois só mudanças), três aparelhos em cadeia,
  recusa por relógio e reparo depois de corrigida a data.
- Achados corrigidos: duas leituras simultâneas do mesmo aparelho podiam encontrar o banco ocupado e falhar uma vez
  (conexões agora esperam a trava); um teste de rede dependia da ordem entre duas trocas.
- Sem tela nova nesta unit: saíram a tela e o aviso de conflito; recusa por relógio ou versão aparece com o motivo.
- Falta: telas abertas não se atualizam quando algo chega; troca só pelo botão e pela descoberta.


## UNIT-4 — histórico

- [x] T-4.1 Resumo da troca (contagens, nomes, resultado) e arquivo do histórico — FR-15, FR-16
- [x] T-4.2 Tela conforme o mockup, capturas nos dois temas e janela estreita — FR-15, NFR-7

Resultado (2026-12-05): `make quality` sem achados; testes de `:core`, `:data` e `:ui` no desktop verdes.
- O histórico mostra o que o outro lado de fato aplicou: o `result` leva o resumo, e quem enviou o usa.
- Troca sem mudança não aparece; falha sempre, com o motivo e se algo chegou antes dela. Histórico ilegível não
  impede a troca e recomeça na seguinte.
- Capturas nos dois temas e em janela estreita conferidas contra o mockup; o cabeçalho de Dispositivos passa a quebrar
  linha na janela estreita.
- Não conferido: aparência em aparelho Android.


## UNIT-5 — limpeza

- [x] T-5.1 Esvaziar texto de material e conversa apagados, vistos por todos os pares — FR-13; testes: par atrasado segura, busca íntegra

Resultado (2026-12-05): `make quality` sem achados; testes de `:core`, `:data` e `:ui` no desktop verdes.
- O texto sai depois que todo aparelho ligado ao workspace mostrou ter o apagamento; um aparelho atrasado, ou que
  nunca mostrou a sua cópia, segura. A limpeza não é registrada como mudança; a busca fica íntegra.
- Limite: enquanto um lado limpou e o outro ainda não, uma comparação do estado inteiro pode devolver o texto a quem
  limpou; a troca seguinte limpa de novo. As cópias de segurança em disco guardam o texto até saírem das 5 mais novas.


## UNIT-6 — planejamento

- [x] T-6.1 Migração `planning/0002` e regras do planejamento — FR-14; testes: convergência com três bancos, conversão com cópia
- [x] T-6.2 Planejamento na troca com todo par, histórico e aviso na tela — FR-14, FR-15; backup importado volta a trocar tudo
- [x] T-6.3 `docs/development.md`, codekb, backlog, `make check`, CI e relatório

Resultado (2026-12-05): `make quality` sem achados; desktop verde (`:core` 415, `:data` 260, `:ui` 356 testes);
`make check` BUILD SUCCESSFUL.
- O planejamento é trocado com todo aparelho pareado, com cópia antes de alterar e linhas no histórico (assuntos,
  raias, tarefas e categorias).
- Convergência [mem: M-42]: 24 sementes de 100 passos com três bancos na suíte e varredura larga de 1000 sementes de
  200 passos, sem divergência (`PlanningExchangeTest`, 508 s).
- Backup importado (planejamento ou workspace) é outro registro e volta a comparar tudo; o que os pares têm de mais
  novo volta [A-4].
- Leituras: a `planning/0002` só cria tabelas locais; nenhuma consulta mudou [mem: M-44].
