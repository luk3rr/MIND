# AI-DLC State — kmp-library-review

- Intent: 261204-kmp-library-review
- Status: IN_PROGRESS
- Profile: mvp   Depth: Standard   Tests: Standard
- Project type: brownfield   Repos: ~/Projects/MIND
- Switches: collaborators=off reviewers=off plan_approval=off walking_skeleton=off autonomy=autonomous iteration=unit-major
- Verification command: `pnpm lint && pnpm format:check && pnpm typecheck && pnpm test --coverage && (cd kmp && ./gradlew spotlessCheck detekt allTests koverVerify :androidApp:assembleDebug) && pnpm exec tsx scripts/parity/reopen.ts kmp/build/reopen` (o mesmo das intents anteriores)
- Language: chat=pt-BR files=pt-BR
- Current: phase=inception, plano aguardando o autor   Updated: 2026-11-30

## Decisions of the start (2026-11-30)
- Origem: R6, fatia R6a escolhida pelo autor (biblioteca e criação manual, offline, sem IA). O autor mandou avançar com tudo que não depende do tablet; commits e pushes autorizados.
- Fixtures de paridade novas exigem cenários em `scripts/parity/` (ferramenta de teste, não o app); o autor decide no gate se isso vale.

## Units
(definidas no plano)
