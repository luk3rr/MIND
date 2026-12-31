# Verificação da Inception

## Artefatos

| Artefato | Situação |
|---|---|
| `requirements.md` (1.1, 1.4, 2.3) | ✓ |
| `design.md` (1.6, 2.1, 2.6, 2.7, 2.8) e `mockups/acervo-formats.html` | ✓ |
| `tasks.md` (2.9) | ✓ |

## Rastreio

| Requisito | Unit | Tarefas |
|---|---|---|
| FR-1, FR-2, FR-3, FR-4, FR-6 | UNIT-1 | T-1.1 a T-1.3, T-1.7 |
| FR-5 | UNIT-3 | T-3.5 |
| FR-7 | UNIT-1, UNIT-3 | T-1.4, T-3.6 |
| FR-8 a FR-14 | UNIT-2, UNIT-3, UNIT-4 | T-2.3, T-2.4, T-3.1 a T-3.4, T-4.1 |
| FR-15 | UNIT-5 | T-5.1 |
| FR-16 | UNIT-1, UNIT-5 | T-1.4, T-5.2 |
| FR-17 | UNIT-1, UNIT-4 | T-1.5, T-4.2 |
| FR-18 | UNIT-1, UNIT-3 | T-1.6, T-3.4 |
| NFR-1, NFR-2, NFR-3, NFR-5 | UNIT-2, UNIT-4 | T-2.1 a T-2.6, T-4.3 |
| NFR-4, NFR-6, NFR-7 | UNIT-1 | T-1.1, T-1.2, T-1.6 |
| NFR-8 | todas | todas |

## Consistência

FR-15 foi restringida a MOBI no desenho (ADR-1), aprovado no gate 2.6/2.7. MOBI pode ficar sem sumário (exceção à
FR-9, mesma ADR).

## Veredito

PASS. Riscos abertos: A-4 a A-7 (ligação Java, cores por tema, natives no Windows, metas de tempo).
