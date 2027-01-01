# Requirements: métricas de leitura por MCP

## Original request

Um sistema de métricas de leitura disponível por MCP, para que clientes de IA meçam o progresso dos estudos e façam projeções a partir dos tempos de leitura. Perguntas a responder: (1) a teoria de cada disciplina termina até uma data no ritmo atual (páginas restantes por workspace e por card de Teoria, ritmo recente, páginas por dia necessárias); (2) ritmo real de leitura em páginas por hora; (3) horas por semana contra a meta, leitura contra prática; (4) cards de revisão vencidos por disciplina; (5) acerto por assunto e evolução. A medição do tempo já foi corrigida (intent 270101-study-time-accuracy) e não é refeita aqui.

## Decisões do dono (gate 1.4, 2027-01-01)

| ID | Decisão |
|---|---|
| D-1 | "Páginas lidas no dia" é o avanço do dia: cada página passada lendo conta; salto de mais de 5 páginas não conta; no mesmo dia a página conta uma vez, em outro dia conta de novo. |
| D-2 | A fonte de verdade de "lido" é o campo `read`. A tag `LIDO` é só uma etiqueta. Nada é convertido. |
| D-3 | Autorizada uma conferência só de leitura numa cópia temporária dos dados, só com contagens; a cópia foi apagada. |
| D-4 | Não estimar trechos a partir da descrição do card (ela muda); o documento citado é lido inteiro. |

## O que a conferência mostrou

A maioria dos cards de Teoria cita materiais; parte cita um livro do Acervo com a página inicial (`p. N`), sem página final. Há materiais na fila de importação sem total de páginas. Não há meta diária configurada nem tentativas de prática registradas.

## Requisitos funcionais

| ID | Requisito | Unidade |
|---|---|---|
| FR-1 | Registrar por dia de estudo as páginas passadas em PDFs e livros, sincronizadas entre aparelhos. Vale daqui em diante; nada é inventado para o passado. | U1 |
| FR-2 | Série diária bruta: dia, workspace, material ou livro, páginas, primeira e última página, segundos; filtros `from`/`to`, últimos N dias, workspace, material, livro e card. | U2 |
| FR-3 | `list_materials` mostra `readAt` e filtra por `status` e `read`. | U2 |
| FR-4 | Ritmo em 7, 14 e 28 dias (páginas/h, páginas/dia, minutos/dia), páginas restantes por workspace e por card de Teoria e, com data-alvo, o ritmo necessário contra o atual. | U3 |
| FR-5 | Tempo por dia, semana e mês, separado em leitura, prática e manual; sequência de dias e aderência à meta. | U3 |
| FR-6 | Revisões vencidas por workspace (contagem e a mais antiga). | U4 |
| FR-7 | Acerto por tópico e por semana, de questões e revisões. | U4 |

## Não funcionais

- NFR-1: ferramentas MCP somente leitura; resposta de no máximo 60000 caracteres, com paginação.
- NFR-2: ritmos e projeções provados com relógio simulado.
- NFR-3: nenhum dado existente é alterado pela migração.

## Fora do escopo

Conjunto exato de páginas lidas por consulta; registro de sessões de questões (BL-95); telas novas.
