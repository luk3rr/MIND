# Requisitos — kmp-selection

## Original request
Seguir até poder aposentar o TypeScript. Fatia: gerar itens a partir de um trecho marcado no leitor (`selection:*`).

## Requisitos
- FR-1: o núcleo responde `selection:estimate` e `selection:generate` com os mesmos prompts, schemas, conferências e mensagens do TypeScript, sem gravar nada.
- FR-2: no leitor, "Gerar com o modelo" pede cards ou questões do trecho marcado (tipo, quantidade, assunto e pedido opcionais, com o custo estimado) e lista rascunhos para salvar, editar ou descartar.
- FR-3: o item salvo nasce aprovado, com origem `reader` e a citação como fonte.
- NFR-1: ao modelo vão só o trecho e o pedido.

## Fora desta intent
Janela separada do leitor e caneta.
