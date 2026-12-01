# AI-DLC State — kmp-review

- Intent: 261205-kmp-review
- Status: IN_PROGRESS
- Profile: mvp   Depth: Standard   Tests: Standard
- Project type: brownfield   Repos: ~/Projects/MIND
- Switches: collaborators=off reviewers=off plan_approval=off walking_skeleton=off autonomy=autonomous iteration=unit-major
- Verification command: `pnpm lint && pnpm format:check && pnpm typecheck && pnpm test --coverage && (cd kmp && ./gradlew spotlessCheck detekt allTests koverVerify :androidApp:assembleDebug) && pnpm exec tsx scripts/parity/reopen.ts kmp/build/reopen` (o mesmo das intents anteriores)
- Language: chat=pt-BR files=pt-BR
- Current: phase=construction (plano compacto; escopo definido com o autor: texto agora, imagens depois)   Updated: 2026-11-30

## Decisions of the start (2026-11-30)
- Origem: segunda fatia da R6a. O autor escolheu "texto agora, imagens depois": a revisão edita texto, opções, resposta e tópico e mantém as imagens que o item já tem; editar imagens fica para a fatia das imagens (R6c). Commits e pushes autorizados; cenários novos só em `scripts/parity/`.
- A origem no PDF (`pdfSource`) entra: é uma consulta simples.

## Units
| Unit | Depende de | Status |
|---|---|---|
| UNIT-1 | kmp-library-review | pending |
| UNIT-2 | UNIT-1 | pending |
| UNIT-3 | UNIT-2 | pending |
| UNIT-4 | UNIT-3 | pending |
