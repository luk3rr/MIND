# Tarefas — kmp-sync-hardening

## 2.9 Plano de entrega

Comando de verificação (o mesmo da R3; Windows pela CI; `pnpm` em `~/.local/share/pnpm/bin`; `nice -n 19`, `org.gradle.workers.max=4`):

```bash
pnpm lint && pnpm format:check && pnpm typecheck && pnpm test --coverage \
  && (cd kmp && ./gradlew spotlessCheck detekt allTests koverVerify :androidApp:assembleDebug) \
  && pnpm exec tsx scripts/parity/reopen.ts kmp/build/reopen
```

Condições: walking skeleton desligado; autonomia (falhas, mudanças de design e a aprovação visual do UNIT-2 pedem o autor); commits e pushes autorizados para a intent; nada de TypeScript novo; nunca incluir `.aidlc/261120-import-exam-questions/`.

## UNIT-1 — Núcleo e dados (FR-1, FR-3, FR-4, FR-6)

- [x] T-1.1 `PairedDevice.problem` (mensagem e hora) em `SyncState`/`FileSyncState`; o motor grava em toda falha (manual, automática, por workspace) e apaga em sucesso. Teste: `SyncEngineTest`, `FileSyncState`. [FR-1]
- [x] T-1.2 `DeviceView.problem` no status. Teste: `SyncEngineTest`. [FR-1]
- [x] T-1.3 Limpeza de `sync-backups/` (as 5 mais novas) depois de aplicar (`keepLocal` não cria cópia: quem a cria é o outro lado ao aplicar). Teste: `SnapshotStoreTest`. [FR-3]
- [x] T-1.4 `SyncSummary {cards, questions, attempts}` calculado do banco, em `LocalSyncState`, em `WorkspaceEntry` (opcional) e em `PendingConflict` (dois lados). Teste: `SnapshotStoreTest`, `SyncEngineTest`, medida de NFR-1. [FR-4, FR-5]
- [x] T-1.5 Espera pela troca: `Mutex` por workspace em `OpenWorkspaces`, preso por `CoreWorkspaceCatalog.closed`; abrir espera. Teste: abrir durante a troca. [FR-6]

**Resumo do UNIT-1 (2026-11-29).** Arquivos: `core/.../sync/{SyncMessages,SyncState,SnapshotStore,SyncApi,SyncEngine,SyncHost,SyncRunner,CoreWorkspaceCatalog}.kt`, `OpenWorkspaces.kt`; `data/.../{SyncMeta,jvmShared/FileSnapshotStore,SnapshotApplier,FileSyncState}.kt`; testes novos em `SyncEngineTest` (4), `SwapWaitTest` (2), `SnapshotStoreTest` (2) e `FileSyncStateTest` (2). Verificação (comando aprovado, parte Kotlin e `reopen.ts`) verde. Desvio: `keepLocal` não gera cópia de segurança, então a limpeza roda só depois de aplicar.

## UNIT-2 — Telas (FR-2, FR-5, NFR-3)

- [x] T-2.1 Faixa de problema no cartão do aparelho e aviso na Hoje. Teste: `SyncScreensTest`. [FR-2]
- [x] T-2.2 Contagens dos dois lados na tela de conflito. Teste: `SyncScreensTest`. [FR-5]
- [x] T-2.3 Capturas (desktop escuro, tablet claro) e aprovação visual do autor. [NFR-3]

**Resumo do UNIT-2 (2026-11-30).** Arquivos: `ui/.../app/{DispositivosScreen,HojeScreen,ConflictScreen,MindShell}.kt`; testes `SyncScreensTest` (+2) e capturas `SyncScreenshots` (+2). Aprovado visualmente pelo autor em 2026-11-30 (`screenshots/sync-6` e `sync-7`, desktop escuro e tablet claro). Verificação verde.

## UNIT-3 — Documentos, verificação e CI (NFR-2)

- [x] T-3.1 `docs/sync-protocol.md` (campo `summary`), README, matriz e retrospectiva; vetores existentes seguem passando. [NFR-2]
- [x] T-3.2 Verificação completa, `build-and-test.md`, CI verde, fechamento.

**Resumo do UNIT-3 (2026-11-30).** `docs/sync-protocol.md` (campo `summary` opcional e a limpeza das cópias), `kmp/README.md`, backlog (BL-26, BL-27 e BL-30 feitas), retrospectiva no roadmap, `construction/build-and-test.md` e `verification/phase-check-construction.md`. Verificação verde.
