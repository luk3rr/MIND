# Requisitos — kmp-model-client

## Original request
Seguir até poder aposentar o TypeScript. Quarta fatia da migração restante: o cliente do modelo (OpenRouter) no app novo, com a guarda de consentimento, limite mensal e custos, e a primeira função que o usa: a ajuda do modelo com um item (`assist:improve`). Decisões do autor: provedor OpenRouter, chave como hoje (M-24, M-25). Origem: áreas 13 e 16 da matriz de paridade.

## Intenção e medidas
O app novo guarda a chave e o consentimento, mas nada ainda fala com o modelo. Esta intent entrega o cliente e a guarda que todas as funções de IA seguintes (análise, geração, chat) vão usar.

| ID | Medida | Como se verifica |
|---|---|---|
| MC-1 | `assist:improve` dá a mesma resposta, o mesmo custo e a mesma recusa que o TypeScript em 16 passos (cada tipo de item, corrigir, ajustar, textos vazios, resposta inválida, limite mensal) | cenário gravado com os handlers reais, modelo roteirizado e relógio fixo, repetido no Kotlin |
| MC-2 | As mensagens enviadas ao modelo são iguais às do TypeScript | vetores gravados de `buildAssistMessages` |
| MC-3 | O cliente do OpenRouter trata chave ausente, esquema recusado, respostas ocupadas, rede, 401/403, resposta ilegível e resposta inválida com as mesmas mensagens | testes do núcleo com um servidor falso |
| MC-4 | A tela "Novo item" pede ajuda (melhorar, corrigir, ajustar), mostra a proposta e o custo e só muda o item se a pessoa clicar em "Usar" | testes de tela e aprovação visual |

## Requisitos
- FR-1: sem chave, sem consentimento ou com o limite do mês gasto, nenhuma chamada sai (`PROVIDER_KEY_MISSING`, `CONSENT_REQUIRED`, `MONTHLY_LIMIT_REACHED`).
- FR-2: cada chamada grava o custo em `app.db` (o informado pelo provedor, senão tokens vezes o preço do modelo).
- FR-3: a ajuda só propõe; o item não muda até a pessoa usar a proposta; resposta inválida duas vezes deixa o item como está.
- NFR-1: sem biblioteca nova; a chave só é lida pelo cliente do modelo.
