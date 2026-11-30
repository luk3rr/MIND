# Build e testes — kmp-sync-hardening

Comando aprovado (o mesmo da R3), rodado de ponta a ponta em 2026-11-30: `pnpm lint`, `format:check`, `typecheck`, `test --coverage` (156 arquivos, 1743 testes, sem mudança), Gradle (`spotlessCheck`, `detekt`, `allTests`, `koverVerify`, APK) e `reopen.ts` (8 pastas abrem no Electron). Verde.

## Requisito → teste

| Requisito | Teste |
|---|---|
| FR-1, SM-1 (motivo da falha por aparelho) | `SyncEngineTest`: falha ao aplicar deixa o motivo até uma troca dar certo; falha da troca pedida pelo outro aparelho; aparelho fora da rede; `FileSyncStateTest` (persistência) |
| FR-2 (telas) | `SyncScreensTest.aFailedExchangeIsShownOnTheDeviceAndOnToday`, capturas `sync-6` |
| FR-3, SM-2 (5 cópias) | `SnapshotStoreTest.onlyTheNewestSafetyCopiesAreKept` |
| FR-4 (resumo opcional) | `SnapshotStoreTest.theSummaryCountsWhatTheWorkspaceHolds`, `SyncEngineTest` (conflito guarda os dois lados), campo opcional com `ignoreUnknownKeys` |
| FR-5, SM-3 (contagens no conflito) | `SyncScreensTest.theConflictShowsWhatEachSideHolds`, `FileSyncStateTest`, capturas `sync-7` |
| FR-6, SM-4 (esperar a troca) | `SwapWaitTest` (abrir espera a troca; o workspace volta aberto) |
| NFR-2 (protocolo compatível) | `SyncVectorsTest` e os vetores existentes seguem passando; `docs/sync-protocol.md` atualizado |
| NFR-3 (48 dp, botão para toda ação) | revisão das telas e aprovação do autor |
