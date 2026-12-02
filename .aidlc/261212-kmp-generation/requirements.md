# Requisitos — kmp-generation

## Original request
Seguir até poder aposentar o TypeScript. Décima fatia: geração de cards e questões com verificação de fonte, e a tela Gerar.

## Intenção e medidas
| ID | Medida | Como se verifica |
|---|---|---|
| IT-1 | `generation:estimate`, `start`, `cancel` e `get` dão as mesmas respostas, linhas e mensagens ao modelo que o TypeScript | cenário gravado em `fixtures/parity/generation/`, com as chamadas ao modelo repetidas mensagem a mensagem |
| IT-2 | As regras sem rede (lotes, contas, números, tópicos, autonomia do enunciado) são as do TypeScript | vetores em `rules.json` |
| IT-3 | A pessoa gera, acompanha, cancela e vai revisar pela tela | testes de interface e capturas |

## Requisitos
- FR-1: tela Gerar com material ou treino de um tópico, disciplina e análise, páginas, tipo, quantidade, tópico, instruções, variações e custo estimado.
- FR-2: gerações recentes com progresso, descartes e motivos, custo, cancelar e revisar.
- NFR-1: pasta somente leitura não gera nem pede análise.
