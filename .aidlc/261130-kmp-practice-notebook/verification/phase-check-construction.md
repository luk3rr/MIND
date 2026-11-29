# Verificação de fase — Construction — kmp-practice-notebook

Data: 2026-12-02 · Veredito: **PASS com pendências humanas**

## 1. Cadeia Unit → código → testes → resultado

| Unit | Resultado |
| --- | --- |
| UNIT-1 (contrato e fixtures) | verified |
| UNIT-2 (prática) | verified |
| UNIT-3 (pré-teste e caderno) | verified |
| UNIT-4 (tópicos) | verified |
| UNIT-5 (workspaces) | verified |
| UNIT-6 (telas de prática) | verified, aprovação visual do autor |
| UNIT-7 (telas de caderno, tópicos e workspaces) | verified, aprovação visual do autor |
| UNIT-8 (CI e fechamento) | pronto; T-8.4 e T-8.5 dependem do autor |

Verificação completa em `construction/build-and-test.md` (saída 0).

## 2. Cobertura de requisitos

Todos os FR e NFR têm evidência em `construction/build-and-test.md` § 2. Exceções declaradas: NFR-1 e NFR-8 no tablet real.

## 3. Pendências humanas

| Item | Quem |
| --- | --- |
| `git push` para a execução da CI com as áreas novas (T-8.5) | autor |
| Medições e caneta no tablet real (T-8.4) | autor, quando o aparelho chegar |
| Memórias C2, C3 e C5 da R2 ainda não aprovadas | autor |

## 4. Desvios

- As operações de workspace ficaram em `CoreApi.workspaces` (interface própria), não como três métodos soltos.
- O botão "Virar card" ficou na correção de Praticar, não na lista do caderno (aprovado no gate do UNIT-7).
- Sem seleção de filtro de tópico e material em Praticar (BL-25).
