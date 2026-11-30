# Verificação da fase — Inception (import-exam-questions)

Data: 2026-11-20T23:52:32-03:00

## 1. Inventário de artefatos

| Artefato | Caminho | Presente |
|---|---|---|
| requirements.md § Original request, 1.1, 1.3, 1.4, 2.3, 2.4 | `requirements.md` | ✓ |
| design.md § 1.6, 2.1, 2.2, 2.5, 2.6, 2.7, 2.8 | `design.md` | ✓ |
| tasks.md § 2.9 (verificação, bolts, tarefas) | `tasks.md` | ✓ |
| mockups rough.html e refined.html | `mockups/` | ✓ |
| state.md e audit.md | `.` | ✓ |
| codekb atualizado (fe5170d) | `../codekb/MIND/` | ✓ |
| backlog BL-7 (em intent), BL-10 e BL-11 | `../backlog.md` | ✓ |

## 2. Rastreabilidade (requisito → história → Unit → tarefa)

20 FR, 7 histórias, 9 NFR, 6 Units, 4 bolts, 42 tarefas.

| FR | Histórias | Unit dona | Tarefas |
|---|---|---|---|
| FR-1 | US-1 | UNIT-1 | T-1.9, T-1.11, T-4.5 |
| FR-2 | US-1 | UNIT-4 | T-4.1, T-4.2, T-4.4, T-4.5 |
| FR-3 | US-1 | UNIT-4 | T-4.3, T-4.4 |
| FR-4 | US-1 | UNIT-1 | T-1.3, T-1.7, T-5.1 |
| FR-5 | US-2 | UNIT-1 | T-1.4, T-1.7, T-1.12 |
| FR-6 | US-2 | UNIT-1 | T-1.5, T-1.12 |
| FR-7 | US-2 | UNIT-1 | T-1.6, T-1.12 |
| FR-8 | US-6 | UNIT-3 | T-3.1 |
| FR-9 | US-3 | UNIT-2 | T-2.1, T-2.2, T-2.3 |
| FR-10 | US-4 | UNIT-2 | T-2.4, T-2.5, T-5.3 |
| FR-11 | US-3 | UNIT-2 | T-2.4, T-2.6 |
| FR-12 | US-2 | UNIT-3 | T-3.2 |
| FR-13 | US-2 | UNIT-1 | T-1.2, T-1.7, T-1.8 |
| FR-14 | US-5 | UNIT-3 | T-3.3 |
| FR-15 | US-6 | UNIT-5 | T-3.4, T-5.2 |
| FR-16 | US-4 | UNIT-5 | T-2.5, T-5.3 |
| FR-17 | US-1 | UNIT-4 | T-4.2, T-4.4 |
| FR-18 | US-1 | UNIT-1 | T-1.10 |
| FR-19 | US-7 | UNIT-1 | T-1.3 |
| FR-20 | US-6 | UNIT-6 | T-6.3 |

| NFR | Tarefas |
|---|---|
| NFR-1 | T-1.6, T-1.12, T-6.1, T-6.2 |
| NFR-2 | T-6.1, T-6.2 |
| NFR-3 | T-2.1, T-2.3, T-6.1, T-6.2 |
| NFR-4 | T-4.1 |
| NFR-5 | T-1.9 |
| NFR-6 | T-1.7, T-5.1 |
| NFR-7 | T-1.2 |
| NFR-8 | T-6.6 |
| NFR-9 | regra para toda tarefa |

Órfãos: nenhum. O grafo de Units é acíclico (UNIT-1 → UNIT-2, 3, 4 → UNIT-5 → UNIT-6). NFR-9 (idioma e cabeçalhos) vale como regra para toda tarefa e é verificado por `pnpm lint`.

## 3. Consistência

- Os IDs de FR, US, UNIT e ADR concordam entre `requirements.md`, `design.md` e `tasks.md`.
- A decisão de 2.3 (comentário do professor opcional, só a falta de gabarito deixa a questão incompleta) está em 1.1, 1.4, 2.3, 2.4, 2.5, 2.8 e nas tarefas; o mockup `rough.html` foi corrigido.
- A contagem do diálogo é aproximada (ADR-7) e o mockup diz "cerca de N questões".
- Nenhuma contradição encontrada.

## 4. Veredito

**PASS.** Pendência para a Construção: o e2e não foi medido no baseline (T-1.1).
