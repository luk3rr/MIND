# Requisitos — kmp-chat

## Original request
Seguir até poder aposentar o TypeScript. R7: chat com citações.

## Requisitos
- FR-1: `chat:history`, `ask` e `clear` com as mesmas respostas, linhas e mensagens ao modelo que o TypeScript.
- FR-2: tela Chat com a pergunta, as respostas com as fontes (que abrem o trecho na Biblioteca) e limpar o histórico.
- NFR-1: sem trecho encontrado o modelo não é chamado; pasta somente leitura é recusada antes de gastar.

## Fora
Busca semântica (embeddings), que é opcional e desligada por padrão: a busca é a BM25. "Ver no PDF", que depende do leitor (R5).
