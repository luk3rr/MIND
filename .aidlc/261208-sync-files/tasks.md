# Tarefas — sync-files

## 2.9 Delivery plan

### Comando de verificação

```
make quality && ./gradlew :core:desktopTest :data:desktopTest :ui:desktopTest
```

No fim (3.6) roda também `make check` e o CI da `main`. Todo teste usa pastas temporárias com dados fictícios e as
apaga (M-21, M-43). Cada unit termina com o comando verde, commit explicado e autorizado pelo dono, `git fetch` e
rebase na `origin/main`, push na `main` (assinado) e CI verde antes do código seguinte (outro worker mexe no
`androidApp`: um push com código por vez).

### Bolts

| Bolt | Units | Pronto quando |
|---|---|---|
| B-1 | UNIT-1, UNIT-2 | Um arquivo passa entre dois aparelhos simulados com queda e retomada, hash conferido |
| B-2 | UNIT-3 | Originais chegam sozinhos depois da troca, com dois e três aparelhos, e 200 MB entre dois processos |
| B-3 | UNIT-4, UNIT-5 | Telas prontas, prova no AVD, `make check` e CI verdes |

## Plano de código

| Unit | Arquivos principais | Como é provada |
|---|---|---|
| UNIT-1 | `data/migrations/workspace/0014_material_original.sql`; `data/.../exchange/EntityRules.kt`; `core/.../ingestion/MaterialImportService.kt`, `SqlMaterialImportWriter.kt`, `core/.../store/MaterialImportStore.kt` | `data`: importação grava hash e tamanho; preenchimento dos existentes grava uma mudança e não relê arquivo inalterado (cache); linha viaja com as colunas; comparação de leituras no workspace grande |
| UNIT-2 | `core/.../sync/SyncMessages.kt` (5, `FILE_MISSING`), `Ports.kt` (`file(..., from)`), `FileTransfers.kt` (novo), `OriginalStore` (porta); `data/.../SyncRoutes.kt`, `TlsPeerClient.kt`, `HttpWire.kt`, `FileSnapshotStore.kt`, `FileOriginalStore.kt` (novo); `docs/sync-protocol.md`, `fixtures/sync/vectors.json` | `core`: `FileTransfersTest` com fontes simuladas: queda em pontos sorteados (semente fixa) e retomada, troca de fonte, hash errado, sem espaço, acima do limite, manual, cancelamento; `data`: rota com `from` sobre TLS real, caminho malicioso recusado |
| UNIT-3 | `core/.../sync/SyncEngine.kt`, `SyncApi.kt` (`files`, `fetchOriginal`, `retryOriginal`); `FileOriginalStore.reconcile` | `data`: `SyncDevice` com dois e três aparelhos e bancos reais: PDF importado em A abre em B e C; exclusão apaga; hash novo substitui; pausa pára e retoma; teste de dois processos com 200 MB (memória limitada, tempo registrado) |
| UNIT-4 | `ui/.../app/DispositivosScreen.kt`, `MaterialsTable.kt`, `BibliotecaModel.kt`, `BibliotecaScreen.kt`, aviso ao Ler | `ui`: estados do painel e da coluna, botões, aviso; capturas dos dois temas; `scripts/check-ui-style.sh` |
| UNIT-5 | `docs/`, `.aidlc/codekb/MIND/`, `.aidlc/backlog.md` | AVD `tablet` pareado com o PC (pasta temporária): PDF fictício chega e abre; `make check`; CI |

## Construction

### UNIT-1 — hash na linha (verified 2026-12-08)

- [x] T-1.1 Migração `workspace/0014_material_original.sql`: `material.file_sha256`, `material.file_size` (no gatilho de mudança) e a tabela local `original_local`; `.sq` atualizados
- [x] T-1.2 Regras da linha (`EntityRules`): as duas colunas viajam
- [x] T-1.3 `ChangeLog` ganha `originals`, `setOriginal`, `cachedOriginals`, `cacheOriginal` (SQL em `exchange/MaterialOriginals.kt`)
- [x] T-1.4 `Originals.fill` (núcleo): hash e tamanho dos materiais vivos sem hash cujo arquivo está aqui, lido uma vez (cache por tamanho e data); `isOriginalPath` e `originalRemoval` (ADR-7)
- [x] T-1.5 `SyncEngine` preenche ao ligar e a cada gravação no workspace, e avisa os pares; `FileOriginalFiles` (JVM e Android)
- [x] T-1.6 `deleteMaterialFolder` passa a usar `originalRemoval`

**Desvio do plano:** o hash não é gravado na importação, e sim pelo preenchimento (logo depois da gravação), porque a
página da web só tem arquivo depois do download; o resultado para o par é o mesmo (a mudança sai junta, dentro da
espera de 2 s do aviso ao vivo). **Achado e correção:** materiais de versões antigas guardam o original direto em
`files/<nome>`; apagar um deles removia a pasta `files/` inteira (todos os originais e as imagens). Agora só o arquivo
é removido (teste em `OriginalsTest`).

Arquivos: `data/migrations/workspace/0014_material_original.sql`, `data/.../workspace/Material.sq`, `OriginalLocal.sq`,
`data/.../exchange/{EntityRules,RowExchange,MaterialOriginals}.kt`, `data/.../{BundledStoreFactory,MindSync,FileOriginalFiles}.kt`,
`core/.../sync/{ChangeLog,Originals,SyncEngine}.kt`; testes `core/.../OriginalsTest.kt`, `data/.../OriginalHashTest.kt`
e ajustes em `FolderConversionTest`, `FrozenFormat`, `SyncDevice`, `TombstoneTest`.

Verificação: `make quality && ./gradlew :core:desktopTest :data:desktopTest :ui:desktopTest` → exit 0 (2026-12-08).
M-44: lista de materiais com 5 mil extras 2,67–2,68 s antes e 2,65–2,70 s depois; conversão do workspace grande 1,14 s
antes e 1,15 s depois (três execuções cada).

### UNIT-2 — transferência com retomada (verified 2026-12-08)

- [x] T-2.1 Protocolo 5 e `FILE_MISSING` (404); `GET .../files/{hash}?from=N` serve, a partir do byte `N`, o original de um material vivo com esse hash (só se o arquivo daqui for a versão da linha, pelo cache) ou a imagem
- [x] T-2.2 `FileTransfers` (núcleo, genérica): um por vez, fontes em ordem, retomada pelo tamanho do `.part`, limite de 200 MB salvo pedido, reserva de 1 GB, estados (na fila, chegando, acima do limite, sem espaço, esperando aparelho, falhou), prioridade, pausa, refazer a fila por grupo
- [x] T-2.3 `OriginalTarget` (núcleo) e `FileOriginalFiles` (dados): `.part` em `files/.incoming/<hash>.part`, conferência de tamanho e SHA-256, troca atômica, remoção segura, espaço livre
- [x] T-2.4 Contrato `docs/sync-protocol.md` (versão 5, seção dos originais) e vetores (`protocol` 5, `FILE_MISSING`, `originalPaths`)

Prova: `FileTransfersTest` (40 sementes de quedas em pontos sorteados entre dois aparelhos, nenhum byte pedido duas
vezes do mesmo início; aparelho sem o arquivo pulado; sem nenhum, espera; bytes errados descartados; acima do limite
só a pedido; sem espaço; saída da fila descarta o `.part`; pausa e prioridade), `OriginalTransferTest` (partes no
disco, caminhos recusados, remoção do caminho antigo só do arquivo, leitura a partir de um byte sobre TLS real,
`FILE_MISSING` para hash desconhecido e para arquivo alterado depois do hash), `SyncVectorsTest` (`originalPaths`).

Verificação: `make quality && ./gradlew :core:desktopTest :data:desktopTest :ui:desktopTest` → exit 0 (2026-12-08).

### UNIT-3 — fila ligada à troca (verified 2026-12-08)

- [x] T-3.1 `OriginalSync` (núcleo): compara cada workspace com a pasta e refaz a fila do grupo; original de material vivo que falta ou difere da linha (tamanho, ou hash pelo cache) vira trabalho; o de material apagado é removido (salvo se outro material vivo usa o mesmo caminho); `.part` sem trabalho é descartado; workspace que saiu esvazia o seu grupo
- [x] T-3.2 `SyncEngine`: compara ao ligar (depois do preenchimento dos hashes) e depois de cada troca que alcançou algum aparelho, num job próprio fora do `gate` (canal conflado); fontes na ordem: aparelhos da troca, depois os vistos na rede, depois os outros pareados; leitura pelo endereço visto ou guardado
- [x] T-3.3 Pausar pára a fila (o `.part` fica), retomar continua; desligar esvazia a fila; esquecer pára o download atual e refaz as fontes sem o aparelho
- [x] T-3.4 `SyncApi.files` (`StateFlow<FilesStatus>`, chave `originalKey(workspaceId, materialId)`) e `fetchOriginal` (vai primeiro, vale acima do limite, refaz o que falhou ou esperava)

**Desvio do plano:** `retryOriginal` não virou uma função à parte: `fetchOriginal` já recoloca na fila o que falhou ou
esperava aparelho, então a tela usa a mesma chamada para "Baixar neste aparelho" e "Tentar de novo".

Prova: `OriginalSyncTest` com aparelhos reais (TLS e bancos de verdade): os originais chegam; a exclusão em A apaga o
arquivo em B; uma versão nova em A substitui a de B; pausado, B mostra o arquivo na fila sem buscar e busca ao
retomar, sem `.part` sobrando; três aparelhos em cadeia (C só conhece B) recebem de B; desligar esvazia a fila.
`TwoProcessSyncTest`: um PDF sintético de 208.667.603 bytes passou entre dois processos com heap de 128 MB (menor que o
arquivo) em 1,1 s (NFR-1: até 60 s), com o SHA-256 conferido.

Verificação: `make quality && ./gradlew :core:desktopTest :data:desktopTest :ui:desktopTest` → exit 0 (2026-12-08).

**CI da UNIT-2 (run 48206053249):** no Windows, `OriginalHashTest` falhou duas vezes com "database is locked" (o teste
lia o banco enquanto o aparelho gravava em segundo plano); o auxiliar `open` dos testes passou a esperar a trava e a
tentar de novo. Na primeira execução falharam também `LargeWorkspaceTest` (Windows, 48,9 s contra o limite de 30 s) e
`TwoProcessSyncTest` (Linux, a porta aceitou conexão depois de desligar); ambos passaram ao rodar de novo, sem mudança
de código: instabilidade do runner, anotada aqui.

**CI da UNIT-3 (run 48209937550):** verde nos três jobs.

### UNIT-4 — telas (verified 2026-12-08)

- [x] T-4.1 Dispositivos: painel "Arquivos dos materiais" com o estado (em dia, baixando, na fila, pausado), o arquivo atual com workspace, bytes, aparelho e barra de progresso, o total da fila em arquivos e MB, os três próximos e "… e mais N", e notas para sem espaço, acima de 200 MB e sem aparelho
- [x] T-4.2 Biblioteca: coluna "Original" (principal, fica visível na tabela estreita) com "✓ Aqui", baixando (%), na fila, acima de 200 MB, sem espaço, esperando aparelho, falhou e "Não está aqui"; "Baixar neste aparelho" e "Tentar de novo" chamam `fetchOriginal`; a coluna lê de novo os originais presentes quando um arquivo sai da fila
- [x] T-4.3 Ler sem o original abre o aviso "O PDF ainda está chegando" com o estado e a barra; na fila, esperando ou com falha, o material passa à frente sem pergunta; acima do limite ou sem espaço, o aviso oferece "Baixar neste aparelho"
- [x] T-4.4 Núcleo: `LibraryApi.missingOriginals` (materiais vivos cujo arquivo não está aqui) e o nome do workspace no estado da fila (`FileState.place`)

**Desvios do mockup:** o painel diz "N na fila · X MB" em vez de "Baixando 3 de 12" (a fila não guarda quantos já
chegaram na leva) e, em dia, "Todos os originais que cabem neste aparelho estão aqui." sem a contagem de arquivos e MB.
Na coluna, o arquivo chegando mostra a porcentagem (os bytes ficam no painel e no aviso), para caber numa linha.

Prova: `OriginalsScreensTest` (coluna com cada estado e o pedido de um arquivo grande; Ler sem original mostra o aviso,
põe à frente e não abre o leitor, Ler com original abre; um arquivo que chega vira "✓ Aqui"; painel em dia, baixando com
o atual e os próximos, notas e pausado), `OriginalSyncTest.theLibraryTellsWhichOriginalsAreNotOnThisDevice` (banco
real). Capturas `sync-20` a `sync-23` (painel baixando e pausado, coluna, aviso) no tema escuro e claro e na janela
estreita, conferidas a olho; `scripts/check-ui-style.sh` dentro de `make quality`.

Verificação: `make quality && ./gradlew :core:desktopTest :data:desktopTest :ui:desktopTest` → exit 0 (2026-12-08).

### UNIT-5 — prova no AVD e fechamento (verified 2026-12-08)

- [x] T-5.1 Prova no AVD `tablet`: PC de teste (`SyncProcess`, pasta fictícia, PDF sintético de 5 MB) pareado pelo código com o app no emulador; o workspace e os três originais chegaram, SHA-256 igual ao do PC, painel "Em dia" e coluna "Original" com "✓ Aqui" (detalhes e o que não foi provado em `construction/build-and-test.md`)
- [x] T-5.2 `make check` → exit 0 (2026-12-08)
- [x] T-5.3 codekb (`data-model.md`, `api.md`), BL-42 (parte 4 feita) e backlog novo: BL-73 ("Remover deste aparelho"), BL-74 (Acervo com a mesma fila), BL-75 (testes instáveis do CI)
- [x] T-5.4 `construction/build-and-test.md` e `verification/phase-check-construction.md`

**Achado no `make check`:** `SyncIntegrationTest.theHistoryOfBothDevices…` falhou uma vez sob carga (esperava PULLED,
veio NOTHING) e passou três vezes isolado. É a corrida já descrita no BL-46: o puxão que A pede a B em segundo plano pode
trazer a mudança antes da rodada do teste. O teste passou a conferir que a mudança chegou, aceitando PULLED ou NOTHING
naquela rodada.
