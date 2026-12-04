# Conferência da Inception — study-planning

## Artefatos

| Artefato | Situação |
|---|---|
| requirements.md (1.1, 1.4, 2.3, 2.4) | ✓ aprovado |
| design.md (1.6, 2.1, 2.5) e mockups | ✓ aprovado, com o estado Marcadores acrescentado na retomada |
| design.md (2.6, 2.7) | ✓ aprovado |
| tasks.md (2.9) e comando de verificação | ✓ aprovado |

## Rastreabilidade

| Unit | Requisitos | Histórias | Tarefas |
|---|---|---|---|
| UNIT-1 | FR-1, FR-4, FR-5, FR-7, FR-9, NFR-1, NFR-2, NFR-6 | US-1 a US-3 | T-1.1 a T-1.5 |
| UNIT-2 | FR-2, FR-3, FR-6, FR-8 | US-4, US-10 | T-2.1 a T-2.4 |
| UNIT-3 | FR-10 a FR-12 | US-5 | T-3.1 a T-3.3 |
| UNIT-4 | FR-13 a FR-17 | US-6 a US-8 | T-4.1 a T-4.4 |
| UNIT-5 | FR-18 a FR-20, NFR-3 a NFR-5 | US-9 | T-5.1 a T-5.5 |

Cada requisito tem uma unit dona; o grafo é uma cadeia, sem ciclos. FR-2 tem a criação adiantada na UNIT-1 e o resto
na UNIT-2.

## Linha de base

`make quality && ./gradlew :core:desktopTest :data:desktopTest :ui:desktopTest` verde em `cab7cb2`, antes de código.

## Veredito

PASS.
