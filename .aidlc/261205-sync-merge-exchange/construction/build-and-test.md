# 3.6 Build and test — sync-merge-exchange (BL-42, parte 2)

## Conclusão sobre a sincronização ao vivo

**A sincronização ao vivo ainda não é utilizável pelo app.** O que passa a ser utilizável é a troca por fusão: pelo
botão, e quando um aparelho pareado é encontrado na rede, os dois lados se juntam sem escolher versão. Falta:

| O que falta | Efeito hoje |
|---|---|
| Avisar o par depois de gravar (e pausar, juntar gravações seguidas) | O outro aparelho só recebe no próximo botão ou na próxima descoberta |
| Telas abertas atualizadas com o que chegou, sem trocar o que está no meio de uma resposta | A tela mostra o novo só ao ser reaberta |
| Arquivos originais dos materiais | O material chega com o texto; o arquivo (PDF, Word) não |
| Prova num aparelho Android (troca, tela de histórico, aparência) | Compila e passa no CI; não foi executado em aparelho |
| Lista e restauração das versões substituídas | Ficam guardadas no banco, sem tela |

## O apagamento por marca resolve as divergências do estudo

Provado por amostragem, não por demonstração formal: sequências aleatórias de semente fixa, na suíte e em varredura
larga, com cada troca aplicada inteira e em ordem, terminaram iguais em todos os aparelhos. A prova vale com as regras
desta intent (apagar vence, junção de tópicos, ordem total por linha) e com os relógios dentro da proteção da FR-18.

| Varredura (fora da suíte) | Sementes × passos | Bancos | Divergências |
|---|---|---|---|
| Workspace (`ConvergenceTest`) | 1000 × 200 | 2 e 3 | 0 |
| Planejamento (`PlanningExchangeTest`) | 1000 × 200 | 3 | 0 |

Como repetir: `MIND_SWEEP_SEEDS=1000 MIND_SWEEP_STEPS=200 ./gradlew :data:desktopTest --tests '*Convergence*'
--tests '*PlanningExchangeTest*' --rerun-tasks`.

## Verificação

| Comando | Resultado |
|---|---|
| `make quality && ./gradlew :core:desktopTest :data:desktopTest :ui:desktopTest` | verde em 2026-12-05; desktop: `:core` 415, `:data` 260 e `:ui` 356 testes sem falha; qualidade sem achados |
| `make check` (todos os testes, cobertura, builds de desktop e Android) | BUILD SUCCESSFUL, 2026-12-05 |
| CI da `main` | verde em `5258abb` (UNIT-5, execução 47537054066); a do commit da UNIT-6 é registrada no fechamento |

## Requisito → prova

| Requisito | Prova |
|---|---|
| FR-1, FR-8 | `RowExchangeTest` (o que cada lado cria chega ao outro; depois da primeira só o que mudou; três bancos em cadeia), `SyncIntegrationTest` (TLS, três aparelhos), `TwoProcessSyncTest` |
| FR-2, FR-3, FR-4 | `RowExchangeTest` (vence a mais recente e a outra é guardada; apagar vence; revisões dos dois lados; revisão sem aparelho) |
| FR-5 | `TopicExchangeTest` e `ConvergenceTest` |
| FR-6 | `RowExchangeTest` (toda coluna classificada; referências, citações e questão de origem) |
| FR-7, NFR-3 | `RowExchangeTest` (nada aplicado quando falta referência ou há falha no meio; repetir não muda), `ExchangeStateTest` (sem cópia, nada muda) |
| FR-9, FR-10 | `ExchangeStateTest`, `SnapshotStoreTest`, `SyncIntegrationTest` (aparelho novo recebe cópia inteira; banco de backup é outro registro), `SyncEngineTest` |
| FR-11 | `ExchangeStateTest`, `PlanningExchangeTest` (cópia só quando algo existente muda) |
| FR-12 | `SyncIntegrationTest` (gravação durante a troca), `SyncScreensTest` (sem tela de conflito) |
| FR-13 | `DeletedTextTest`, `SyncEngineTest` |
| FR-14 | `PlanningExchangeTest` (regras cobrem o esquema, três bancos, formato anterior convertido), `PlanningSyncTest`, `SyncIntegrationTest` (planejamento nos dois sentidos e depois de restaurar um backup) |
| FR-15, FR-16 | `HistoryTest`, `HistoryScreenTest`, capturas nos dois temas e em janela estreita (`SyncScreenshots`) |
| FR-17, FR-18 | `SyncEngineTest`, `ExchangeStateTest`, `PlanningSyncTest` |
| NFR-1 | `ExchangeTimeTest`: primeira junção 5,3 s (limite 60 s), noite de estudo 0,2 s (5 s), sem novidade 11 ms (1 s) |
| NFR-2 | tabela de varreduras acima; 24 sementes na suíte |
| NFR-4 | nenhum arquivo de build ou de dependências mudou |
| NFR-5 | leituras do workspace grande iguais antes e depois da `workspace/0012` (UNIT-1); a `planning/0002` só cria tabelas locais |
| NFR-6 | testes novos em pastas temporárias com dados inventados; `fixtures/parity/` sem diferença |
| NFR-7 | `make quality` (guia de estilo) e CI nos três sistemas |

## O que ficou sem provar ou é limite conhecido

- Android: nada foi executado em aparelho; o teste de aparelho de `:data` só compila.
- Windows: só o CI.
- Duas máquinas de verdade numa rede: a prova é entre dois processos e entre aparelhos no mesmo processo, por TLS.
- Importar um backup (workspace ou planejamento) não desfaz o que os pares já têm: a versão mais nova deles volta.
- Restaurar à mão uma cópia antiga do arquivo do banco, depois de ele ter crescido de novo, não é detectado (ADR-8).
- Antes da primeira troca, o aparelho que juntou tópicos mostra o tempo de estudo do tópico juntado sem tópico.
- Enquanto um lado já esvaziou um texto apagado e o outro não, uma comparação do estado inteiro pode devolvê-lo; a
  troca seguinte esvazia de novo. As cópias de segurança guardam o texto até saírem das 5 mais recentes.
- Um backup de workspace importado como workspace novo no mesmo aparelho continua com o mesmo identificador de
  sincronização do original (anterior a esta intent; vai ao backlog).
- Várias classes de teste anteriores a esta intent deixam pastas em `/tmp` (contra a M-43; vai ao backlog).
