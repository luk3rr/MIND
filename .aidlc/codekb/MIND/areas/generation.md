# Área: análise de trechos e geração

Status: draft · Confiança: média

```mermaid
flowchart LR
  I[importar] --> C[trechos de ~1200 caracteres]
  C --> AN[analise: janelas de 12, 3 em paralelo]
  C --> P[plano de lotes]
  AN --> P
  P --> G[uma chamada por lote]
  G --> S[triagem e juiz]
  S --> D[(itens em rascunho)]
  S -. faltaram itens .-> P2[segunda rodada com outros lotes]
```

- Análise: janelas de 12 trechos com sobreposição de 2, até 3 ao mesmo tempo, 3 tentativas por janela. [src: core/analysis/Classifier.kt, AnalysisService.kt]
- Lotes: cerca de 6000 caracteres sem análise; por unidade, até 9000, com análise. 5 cards ou 3 questões por lote. [src: core/generation/Planning.kt]
- Citação num trecho de contexto é descartada como `source_is_context`. [src: core/generation/BatchGenerator.kt]
- Modelos padrão: geração e análise `anthropic/claude-haiku-5.5`, juiz `anthropic/claude-sonnet-5.5`; limite mensal padrão de US$ 5. [src: core/settings/SettingsService.kt]
- Prompts e esquemas de resposta: `core/generation/*Texts.kt`, `*Prompts.kt`, `AnswerSchemas.kt`; os testes repetem respostas gravadas em `fixtures/parity/generation/`, então mudar um prompt exige regravar a referência de propósito.
