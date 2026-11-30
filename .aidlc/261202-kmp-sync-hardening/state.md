# AI-DLC State — kmp-sync-hardening

- Intent: 261202-kmp-sync-hardening
- Status: IN_PROGRESS
- Profile: mvp   Depth: Standard   Tests: Standard
- Project type: brownfield   Repos: ~/Projects/MIND
- Switches: collaborators=off reviewers=off plan_approval=off walking_skeleton=off autonomy=autonomous (Units comuns sem checkpoint; falhas, mudanças de design e aprovação visual seguem pedindo o autor) iteration=unit-major
- Verification command: `pnpm lint && pnpm format:check && pnpm typecheck && pnpm test --coverage && (cd kmp && ./gradlew spotlessCheck detekt allTests koverVerify :androidApp:assembleDebug) && pnpm exec tsx scripts/parity/reopen.ts kmp/build/reopen` (o mesmo da R3; a aprovar no gate do plano)
- Language: chat=pt-BR files=pt-BR
- Current: phase=construction; UNIT-1 verificado e commitado; UNIT-2 implementado e verificado (comando verde) mas SEM commit, esperando a aprovação visual do autor (capturas em screenshots/sync-6 e sync-7). O autor pausou em 2026-11-29 e retoma outro dia.   Updated: 2026-11-29

## Route
- [x] 0.1–0.3 Initialization
- [>] 1.1 a 2.9 Inception (consolidada em um gate: a intent é pequena e herda o desenho da R3)
- [ ] 3.1 a 3.7 Construction

## Decisions of the start (2026-11-29)
- Perfil: mvp/Standard. Escopo: BL-30, BL-27, BL-26 e a reabertura durante a troca (os quatro).
- Commits e pushes: autorizados para a intent inteira (explicar no chat; parar em falhas, mudanças de design e gates visuais).
- Sem TypeScript novo (Electron congelado).

## Units
| Unit | Depende de | Status |
|---|---|---|
| UNIT-1 | R3 | verified (2026-11-29) |
| UNIT-2 | UNIT-1 | implementado e verificado; aguardando aprovação visual (código no working tree, sem commit) |
| UNIT-3 | UNIT-2 | pending |

## Assumptions
- A1: guardar as 5 cópias de segurança mais novas por workspace (ajustável por constante).
- A2: o resumo do snapshot é opcional no protocolo (campo novo, versão 1 compatível).

## Memory candidates
(nenhuma)
