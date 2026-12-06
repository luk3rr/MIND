# Tarefas — sync-live

## 2.9 Delivery plan

### Comando de verificação

```
make quality && ./gradlew :core:desktopTest :data:desktopTest :ui:desktopTest
```

No fim (3.6) roda também `make check` e o CI da `main`. Todo teste usa pastas temporárias com dados fictícios e as
apaga (M-21, M-43). Cada unit termina com o comando verde, commit explicado e autorizado pelo dono, `git fetch` e
rebase na `origin/main`, push na `main` (assinado) e CI verde antes do código seguinte.

### Bolts

| Bolt | Units | Pronto quando |
|---|---|---|
| B-1 | UNIT-1 | Três aparelhos simulados trocam ao vivo, sem eco e sem tráfego parado |
| B-2 | UNIT-2 a UNIT-4 | Telas abertas se atualizam sem perder estado; controles de Dispositivos e histórico juntado |
| B-3 | UNIT-5, UNIT-6 | Coleções trocam e aparecem na tela; contrato e vetores atualizados |
| B-4 | UNIT-7 a UNIT-9 | Lista e restauração prontas; convergência ao vivo provada; `make check` e CI verdes |

## Plano de código (aprovado junto com este plano)

| Unit | Arquivos principais | Como é provada |
|---|---|---|
| UNIT-1 | `data/.../SqlStores.kt`, `SqlPlanningStore.kt`, `SqlCollectionsStore.kt` (`ChangeWriter.onWritten`); `core/.../sync/LiveSync.kt` (novo), `SyncState.kt` (`paused`), `SyncEngine.kt` (liga `LiveSync`, repasse depois de PULLED, `found` e `pullRequested` respeitam a pausa), `SyncApi.kt` (`SyncStatus.live`, `pause`, `resume`) | `LiveSyncTest` em `core` com relógio virtual e pares simulados: uma e várias gravações, par offline e espera crescente, pausa, três aparelhos sem eco, sem tráfego sem gravação |
| UNIT-2 | `core/.../sync/SyncApi.kt` (`dataChanged`), `SyncEngine.kt`; `ui/.../app/AppModel.kt` (`dataRevision`), `HojeScreen`, `EstudarScreen`, `PraticarScreen`, `BibliotecaScreen`, `ItemsScreen`, `TopicsModel` e seus modelos | `ui` com troca simulada no meio de rolagem, filtro, seleção e resposta em curso; um teste que falhava antes quando `load()` reiniciava algo |
| UNIT-3 | `PlanningModel`/quadro, `EstatisticasScreen`, `CadernoScreen`, `ChatScreen`, `RevisaoScreen`, `GerarScreen`, `TempoScreen`; editores `NovoItemModel` e `ItemFix` (aviso, Ver a versão nova, Manter a minha) | `ui`: digitar no editor, chegar mudança do mesmo item, texto intacto e aviso; do item de outro, sem aviso; capturas nos dois temas |
| UNIT-4 | `DispositivosScreen.kt`, `SyncModel.kt` (estado ao vivo, Pausar ou Retomar, Sincronizar agora), `core/.../sync/ExchangeHistory.kt` (juntar) | `ui`: os quatro estados e a janela estreita; `HistoryTest`: juntar, falha separada, limite de 200 |
| UNIT-5 | `data/migrations/collections/0001_sync_exchange.sql`; `data/.../exchange/EntityRules.kt` (`COLLECTIONS_RULES`), `NameJoins.kt`; `core/.../sync/` (`CollectionsLog`, `CollectionsTarget`, protocolo 3 em `SyncMessages.kt`, `SyncHost.kt`, `SyncRunner.kt`); `CollectionsSession`/`CollectionsBackup` esquecem a identidade; `docs/sync-protocol.md` e `fixtures/sync/vectors.json` | `data`: regras comparadas com o esquema, apagar vence, junção de mesmo nome, repetir não muda; `core`: troca de coleções; contrato; M-44 se mexer em leitura |
| UNIT-6 | `CollectionsModel.kt`, painel e menu de troca em `ui/.../app/`; textos do histórico e dos resultados | `ui`: coleção que chega aparece, junção visível, painel mantém o estado |
| UNIT-7 | `data/.../exchange/RowExchange.kt` (`lost`), `ChangeLog.kt`, `core` (`LostVersions`), tela `VersoesScreen.kt` e modelo | `data`: lista dos três bancos e limite de 100 por tipo; `ui`: lista, vazio, erro |
| UNIT-8 | `RowExchange.restore`, regras de recusa, diálogos de confirmar e recusa | `data`: restaura, recusa por pai e por nome, atômico, cópia antes, repetir não muda, converge com o par |
| UNIT-9 | `data/.../ConvergenceTest.kt` (ao vivo, dois e três aparelhos), `ExchangeTimeTest.kt` (medidas), docs, `backlog.md` | Sementes fixas na suíte e varredura larga registrada; NFR-1 medido; `make check` e CI |

## UNIT-1 — aviso ao par (esqueleto)   Status: verified (aguardando commit)

- [x] T-1.1 `ChangeWriter.onWritten` nas três portas de escrita, chamado depois de confirmar — FR-1 — files: `SqlStores.kt`, `SqlPlanningStore.kt`, `SqlCollectionsStore.kt` — test: gravar chama uma vez; transação desfeita não chama
- [x] T-1.2 `SyncState.paused` gravado e lido — FR-5 — files: `SyncState.kt` e seu armazenamento — test: sobrevive a reabrir
- [x] T-1.3 `LiveSync`: espera de 2 s (teto 10 s), `pending`, um aviso por par e assunto, repasse aos outros pares, espera crescente — FR-1 a FR-4 — test: `LiveSyncTest`
- [x] T-1.4 `SyncEngine`: liga `LiveSync`; pausa vale em `found`, `pullRequested` e nos avisos; desligar ou esquecer cancela — FR-5, FR-19 — test: pausa e cancelamento
- [x] T-1.5 `SyncStatus` com o estado ao vivo — FR-6 — test: ao vivo, pausada, sem par, com falha
- [x] T-1.6 Três aparelhos simulados: B grava, A repassa a C, ninguém devolve — FR-3, FR-20 — test: sem eco, relógio errado recusado

Resultado (2026-12-06): `make quality` sem achados; testes de `:core`, `:data` e `:ui` no desktop verdes (ver o relatório
em `construction/` ao fim). 15 testes novos em `LiveSyncTest` (relógio virtual, três aparelhos simulados), 2 em
`WriteSignalTest` (bancos reais) e 1 em `FileSyncStateTest`. Arquivos: `core/.../sync/LiveSync.kt`, `WriteSignal.kt`,
`SyncEngine.kt`, `SyncHost.kt`, `SyncRunner.kt`, `SyncApi.kt`, `SyncState.kt`; `data/.../BundledStoreFactory.kt`,
`SqlStores.kt`, `SqlPlanningStore.kt`, `SqlCollectionsStore.kt`, `FileSyncState.kt`, `MindSync.kt`.
Desvios: (1) retomar a pausa faz uma troca imediata com os aparelhos visíveis, porque os avisos recebidos pausados são
ignorados e ninguém os repetiria; (2) o aviso ao vivo não volta ao aparelho de onde a mudança veio, mas a troca em si
ainda pede ao par uma volta quando tem algo a dar, o que entre três aparelhos gera uma volta sem novidade e depois
tudo se aquieta (teste `a change goes on to the third device and settles without bouncing`); (3) o anfitrião passa a
guardar o log que o par mostrou ao pedir mudanças, para o aviso saber o que o par já tem.

## UNIT-2 — dados novos e telas do estudo   Status: verified (aguardando commit)

- [x] T-2.1 `SyncApi.dataChanged` com o que mudou e os ids de cards e questões — FR-7 — test: sinal depois de aplicar e de restaurar
- [x] T-2.2 `AppModel.dataRevision` e a chave nos efeitos de leitura, no máximo uma releitura por segundo por tela — FR-8, FR-11 — test: contagem de leituras
- [x] T-2.3 Hoje, Estudar, Praticar, Biblioteca, Itens e Tópicos relêem sem perder rolagem, página, filtro e seleção — FR-8, NFR-4 — test: UI por tela
- [x] T-2.4 O item em resposta não muda; a fila é relida ao terminar — FR-10 — test: troca no meio de uma resposta

Resultado (2026-12-06): `make quality` sem achados; testes de `:core`, `:data` e `:ui` no desktop verdes. Novos:
`DataChangedTest` (3, núcleo) e `LiveRefreshTest` (4, interface: Hoje relê, outro workspace não relê, rajada vira no
máximo uma leitura por segundo, o card em resposta fica). Arquivos: `core/.../sync/DataChanged.kt`, `SyncApi.kt`,
`SyncEngine.kt`, `WorkspaceExchange.kt`, `SyncRunner.kt`; `ui/.../app/DataRevision.kt`, `AppModel.kt`, `MindShell.kt`,
`HojeScreen.kt`, `EstudarScreen.kt`, `BibliotecaScreen.kt`, `ItemsScreen.kt`.
Desvios: (1) Praticar e Tópicos não foram ligados nesta unit: Praticar lê por bloco (o bloco em resposta não pode
mudar) e os tópicos aparecem dentro de Itens e do Caderno; entram na UNIT-3 junto com as demais telas, com a leitura
de Praticar só quando não há bloco aberto; (2) `DataChanged` carrega `workspaceId` (id local) em vez de só o `syncId`, para
a tela não precisar criar um identificador de sincronização; (3) as leituras já eram seguras de repetir em Hoje,
Estudar (`open` só pede um card novo se não há um em resposta), Biblioteca e Itens (mantêm seleção e página), então
nenhuma delas precisou mudar de comportamento.

## UNIT-3 — demais telas e editor   Status: verified (commit a autorizar)

- [x] T-3.1 Plano (faixa), Estatísticas, Caderno, Chat, Pendente, Tópicos, Revisão/Itens e Tempo relêem com o sinal; Gerar e Praticar não, para não interromper o que está em andamento — FR-8 — test: `LiveRefreshTest`
- [x] T-3.2 Aviso no editor de card e de questão com rascunho — FR-9 — test: rascunho intacto, aviso, "Ver a versão nova" pergunta antes
- [x] T-3.3 Capturas dos dois temas — NFR-8 — test: `EditElsewhereScreenshots`

## UNIT-4 — controles e histórico   Status: verified (commit a autorizar)

- [x] T-4.1 Dispositivos: estado, Pausar ou Retomar, Sincronizar agora, falha com o motivo (o aviso do aparelho já existente) — FR-6, FR-20 — test: `LiveControlsTest` (quatro estados, janela estreita)
- [x] T-4.2 Histórico juntado (`joined()`, `fromMs`, faixa de horas na tela) — FR-17 — test: `HistoryTest`, `HistoryScreenTest`
- [x] T-4.3 Capturas dos dois temas — NFR-8 — `SyncScreenshots` (sync-11 a 13)

## UNIT-5 — coleções na troca   Status: verified (commit a autorizar)

- [x] T-5.1 Migração `collections/0001` e regras (`COLLECTIONS_RULES` com `merged_into`) — FR-12, FR-13 — test: `CollectionsExchangeTest` (toda coluna classificada), `CollectionsDatabaseTest`
- [x] T-5.2 Fusão das coleções e junção de nome (`NamedTable` das coleções; vínculos lidos por `merged_into`, nada reescrito) — FR-13 — test: apagar vence, vínculo mais recente, mesmo nome, convergência de 3 aparelhos (24 sementes na suíte; 300×250 na varredura larga)
- [x] T-5.3 Alvo compartilhado (`SharedTarget`/`SharedDatabases`) e protocolo 3 — FR-12, FR-18 — test: `CollectionsSyncTest`, `LiveSyncTest`
- [x] T-5.4 Backup de coleções esquece identidade e cursores — FR-14 — test: `CollectionsBackupTest`
- [x] T-5.5 `docs/sync-protocol.md` e vetores — FR-18 — test: `SyncVectorsTest`

## UNIT-6 — coleções na tela   Status: verified (commit a autorizar)

- [x] T-6.1 Painel de Workspaces relê as coleções com o sinal (`AppModel.watch`); o menu de troca já relê ao abrir — FR-8 — test: `CollectionsScreenTest` (coleção nova chega com a tela aberta)
- [x] T-6.2 Nomes do assunto "Coleções" nos resultados e no histórico (`HistoryKind.COLLECTION`, "coleção/coleções") — FR-17 — test: `HistoryTest`, `CollectionsSyncTest`

## UNIT-7 — lista de versões substituídas   Status: verified (commit a autorizar)

- [x] T-7.1 `lost()` dos três bancos (`RowExchange.lost`, poda de 100 por tipo em `BatchMerge.setAside`, `lostVersionsOf`, `SyncApi.lostVersions`) — FR-15 — test: `CollectionsExchangeTest` (lista, ordem, limite), `LostVersionsTest`
- [x] T-7.2 Tela "Versões substituídas" (`LostScreen`, botão em Dispositivos) — FR-15, NFR-8 — test: `LostScreenTest` (lista, vazio, erro, detalhe da janela estreita); capturas sync-14 e 15

## UNIT-8 — restaurar   Status: code done, verifying

- [x] T-8.1 `restore()` — FR-16 — test: restaura, vira mudança nova, guarda a vigente
- [x] T-8.2 Recusas por pai e por nome, atômico, cópia antes — FR-16 — test: nada muda em recusa e em interrupção
- [x] T-8.3 Diálogos de confirmar e de recusa — FR-16 — test: UI

## UNIT-9 — convergência ao vivo e fechamento   Status: not started

- [ ] T-9.1 Sorteios de semente fixa com troca ao vivo, períodos offline, dois e três aparelhos — NFR-3 — test: `ConvergenceTest`
- [ ] T-9.2 Varredura larga fora da suíte, registrada — NFR-3 [mem: M-42]
- [ ] T-9.3 Medidas no workspace grande — NFR-1, NFR-2, NFR-6
- [ ] T-9.4 Documentação, `backlog.md` (BL-42 e itens novos), retrospectiva — fechamento
- [ ] T-9.5 `make check` e CI da `main` verdes
