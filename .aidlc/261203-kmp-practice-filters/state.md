# AI-DLC State — kmp-practice-filters

- Intent: 261203-kmp-practice-filters
- Status: IN_PROGRESS
- Profile: mvp   Depth: Standard   Tests: Standard
- Project type: brownfield   Repos: ~/Projects/MIND
- Switches: collaborators=off reviewers=off plan_approval=off walking_skeleton=off autonomy=autonomous iteration=unit-major
- Verification command: `pnpm lint && pnpm format:check && pnpm typecheck && pnpm test --coverage && (cd kmp && ./gradlew spotlessCheck detekt allTests koverVerify :androidApp:assembleDebug) && pnpm exec tsx scripts/parity/reopen.ts kmp/build/reopen` (o mesmo das intents anteriores; aprovado pelo autor para o estilo mvp/Standard)
- Language: chat=pt-BR files=pt-BR
- Current: phase=construction (plano compacto; o autor pediu seguir com tudo que não depende do tablet)   Updated: 2026-11-30

## Decisions of the start (2026-11-30)
- Origem: BL-25. O autor mandou avançar com todas as intents possíveis sem o tablet; commits e pushes autorizados (pushes pelo próprio assistente). O gate de aprovação do plano e o gate visual são um só, no fim do UNIT-1, porque a intent é uma tela só.
- Sem TypeScript novo.

## Units
| Unit | Depende de | Status |
|---|---|---|
| UNIT-1 | R4b | pending |

## Assumptions
- A1: filtros por tópico, material e tipo; mistura por nenhum, tópico ou material; a escolha vale para a sessão (não é gravada).
