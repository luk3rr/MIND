# Requisitos — kmp-analysis

## Original request
Seguir até poder aposentar o TypeScript ("volte aos trabalhos"). Sexta fatia: a análise dos trechos com o modelo. Origem: área 3 da matriz de paridade.

## Intenção e medidas
Os materiais importados no app novo ficavam sem papéis, unidades nem disciplina, que a geração usa.

| ID | Medida | Como se verifica |
|---|---|---|
| IT-1 | `material:analyze` e a análise depois de importar gravam os mesmos papéis, unidades, disciplina, tarefas e erros que o TypeScript | cenário gravado com os handlers reais (26 passos) e repetido no Kotlin |
| IT-2 | As mensagens enviadas ao modelo são as mesmas | vetores de `analysis/prompts.json` |
| IT-3 | A Biblioteca permite analisar e analisar de novo e acompanha o andamento | testes de tela e aprovação visual |

## Requisitos
- FR-1: a análise roda em segundo plano; uma falha não perde o que as janelas anteriores já disseram, e a nova tentativa pede só o que falta.
- FR-2: a análise automática não incomoda quando falta chave, consentimento ou limite; a pedida explica o motivo.
- FR-3: tarefas deixadas na fila ou rodando por uma execução anterior são marcadas como `INTERRUPTED` ao abrir o workspace.
- NFR-1: sem biblioteca nova; o núcleo não usa APIs da JVM.
