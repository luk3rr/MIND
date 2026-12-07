# Tarefas — kmp-review

Comando de verificação: o mesmo da R3 (`state.md`). Commits e pushes autorizados.

## UNIT-1 — Fixtures de paridade (SM-1)
- [x] T-1.1 `scripts/parity/review.ts`: banco `db/review` (duas gerações com rascunhos de cards e questões) e cenários de lista, leitura, aprovar, descartar, editar, restaurar e lote.
- [x] T-1.2 Contratos dos 9 canais e `tests/parity-fixtures.test.ts`.

## UNIT-2 — Núcleo Kotlin (SM-1, SM-2)
- [x] T-2.1 DTOs, `ReviewApi`, leituras e escritas (SQL direto), `ReviewService` com as regras de edição.
- [x] T-2.2 Replay dos cenários, `reopen.ts`.

## UNIT-3 — Tela Revisão (SM-3)
- [x] T-3.1 Tela Revisão (lista de itens, edição, lote), capturas e aprovação do autor.

## UNIT-4 — Fechamento
- [x] T-4.1 Matriz, README, retrospectiva.

## Resultado (2026-11-30)
- Comando de verificação completo verde: lint, formato, tipos, 1766 testes TypeScript, spotless, detekt, allTests, kover, APK debug, `compileAndroidDeviceTest` e `reopen.ts` (13 cópias abrem no núcleo do Electron).
- Desvio: `generation:list` entrou na intent (a tela precisa dele); fixtures e contrato gravados no TypeScript.
- A tela foi aprovada pelo autor nas capturas de desktop escuro e tablet claro.
