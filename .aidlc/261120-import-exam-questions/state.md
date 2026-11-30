# AI-DLC State — import-exam-questions

- Intent: 261120-import-exam-questions
- Status: IN_PROGRESS
- Profile: mvp   Depth: Standard   Tests: Standard
- Project type: brownfield   Repos: ~/Projects/MIND
- Switches: collaborators=off reviewers=off plan_approval=off walking_skeleton=on autonomy=autonomous (esqueleto UNIT-1 aprovado antes de seguir; falhas e ações irreversíveis ainda param) iteration=unit-major
- Verification command: `pnpm lint && pnpm format:check && pnpm typecheck && pnpm test --coverage` (approved 2026-11-20; UNIT-4, UNIT-5 e UNIT-6 somam `xvfb-run -a pnpm e2e`; pnpm em ~/.local/share/pnpm/bin)
- Language: chat=pt-BR files=pt-BR
- Current: phase=inception COMPLETE (verificação PASS); próxima fase: construction   Updated: 2026-11-20T23:52:32-03:00

## Route
Legend: [x] done · [>] current · [ ] pending · [S] skipped (reason) · [!] needs redo
### Inception
- [x] 0.1–0.3 Initialization
- [x] 1.1 Intent Capture & Framing
- [x] 1.3 Feasibility & Constraints (GO)
- [x] 1.4 Scope Definition
- [x] 1.6 Rough Mockups (mockups/rough.html)
- [x] 2.1 Reverse Engineering (codekb atualizado para fe5170d)
- [x] 2.2 Practices Discovery
- [x] 2.3 Requirements Analysis (FR-1..20, NFR-1..9)
- [x] 2.4 User Stories (US-1..7)
- [x] 2.5 Refined Mockups (mockups/refined.html)
- [x] 2.6 Domain Design (ADR-1..8)
- [x] 2.7 Units Generation (6 Units)
- [>] 2.8 Contract Design
- [ ] 2.9 Delivery Planning
### Construction
- [ ] 3.1 Functional Design
- [ ] 3.2 NFR Requirements
- [ ] 3.3 NFR Design
- [ ] 3.4 Infrastructure Design
- [ ] 3.5 Code Generation
- [ ] 3.6 Build & Test
- [ ] 3.7 CI Pipeline
### Operations
- [S] 4.1–4.7 (perfil mvp não inclui Operations)

## Units (filled by 2.7)
| Unit | Depends on | Status | Verified |
|---|---|---|---|
| UNIT-1 Núcleo da extração (esqueleto) | — | pending | |
| UNIT-2 Gabarito em tabela e incompletas | UNIT-1 | pending | |
| UNIT-3 Tipos, texto motivador e repetição | UNIT-1 | pending | |
| UNIT-4 Estimativa e diálogo | UNIT-1 | pending | |
| UNIT-5 Progresso, resumo e Revisar | UNIT-2, UNIT-3, UNIT-4 | pending | |
| UNIT-6 Avaliação e verificação final | UNIT-5 | pending | |

## Open assumptions
- A1 (1.1): a extração roda por pedido do estudante, material a material, e não substitui a geração — confirmed: no
- A2 (1.1): questões com texto motivador compartilhado repetem o texto em cada item — confirmed: no
- A3 (1.1): o comentário do professor vira o campo de explicação do item importado — confirmed: no
- A4 (1.3): a extração roda só nas unidades com papel exam_question (com motivating_text e commentary como parte da unidade) — confirmed: no
- A5 (1.3): a checagem literal compara texto normalizado, não bytes — confirmed: no
- A6 (1.4): o número da questão é a chave para ligar uma tabela de gabarito — confirmed: no
- A7 (1.4): "já existe" compara o enunciado normalizado — confirmed: no
- A8 (1.6): a contagem do diálogo vem da análise por papéis, sem chamar o modelo de novo — confirmed: no
- A9 (1.6): a questão incompleta fica draft até o estudante informar a resposta — confirmed: no
- A10 (2.1): o e2e roda como baseline no início da Construção — confirmed: no
- A11 (2.1): a importação reaproveita a run sintética para itens sem geração, a decidir em 2.6 — confirmed: no
- A12 (2.2): pnpm eval:import é manual, fora do CI e do comando de verificação — confirmed: no
- A13 (2.3): a limpeza remove cabeçalhos e rodapés repetidos; regra exata em 2.6 — confirmed: no
- A14 (2.3): explicação vazia é aceita pela prática (a importação de planilha já cria itens assim) — confirmed: no
- A15 (2.3): fixtures de algumas dezenas de questões reais anonimizadas; tamanho final em 2.9 — confirmed: no
- A16 (2.4): uma única persona basta — confirmed: no
- A17 (2.5): o resumo mostra a contagem total por categoria — confirmed: no
- A18 (2.5): selo "Incompleta: sem gabarito" — confirmed: no
- A19 (2.6): a migration 0008 só acrescenta generation_run.import_summary — confirmed: no
- A20 (2.6): o job usa o generationModel e o limite mensal de hoje — confirmed: no
- A21 (2.6): itens document não passam pelos juízes — confirmed: no
- A22 (2.6): cabeçalho e rodapé repetidos = linha idêntica em 3 ou mais páginas — confirmed: no
- A23 (2.7): a ação do menu inicia direto na UNIT-1 e abre o diálogo na UNIT-4 — confirmed: no
- A24 (2.7): UNIT-2, UNIT-3 e UNIT-4 podem trocar de ordem — confirmed: no
- A25 (2.7): job e cancelamento na UNIT-1, tela de progresso na UNIT-5 — confirmed: no

## Memory candidates  (proposed, not yet approved — see protocols.md §Memory)
