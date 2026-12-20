# Contrato interno

Status: draft · Confiança: média

Não há API pública. A fronteira é `CoreApi` (`core/CoreApi.kt`), dividida em: `study`, `time`, `timeReport`, `stats`, `practice`, `pretest`, `notebook`, `topics`, `workspaces`, `library`, `folders` (pastas e tags dos materiais), `review`, `authoring`, `images`, `imports`, `backup`, `settings`, `assist`, `materials`, `generation`, `chat`, `dataFolder`, `updates`, `selection`, `reader`.

- Entradas e saídas são DTOs serializáveis em `core/contract/`; `Contract.VERSION` marca a versão, chaves desconhecidas são recusadas. Os testes de paridade decodificam os pacotes congelados em `fixtures/parity/contract/`.
- `AcervoApi` ganhou (intent 261209-acervo-android) `add`, `ask`, `cancel`, `removeCopy`, `useFolder`, `fixedFolder` e `freeSpace`. Protocolo 6: sync id `acervo`; `files/{hash}` serve o livro (com `from`) ou a capa. [src: core/.../AcervoApi.kt, docs/sync-protocol.md]
- Partes que a plataforma não tem (`reader`, `generation` etc.) respondem com erro por padrão; a tela esconde o que não está disponível.
- Sincronização: protocolo neutro em `docs/sync-protocol.md`, com vetores em `fixtures/sync/vectors.json`. Protocolo 5 (intent 261208-sync-files): `GET /v1/workspaces/{syncId}/files/{hash}?from=N` serve imagem ou original de material vivo a partir do byte `N`; `FILE_MISSING` (404). `SyncApi.files` e `fetchOriginal` dão às telas a fila dos originais.
- Servidor MCP do desktop (intent 261220-mcp-server): `core/.../mcp/` tem as ferramentas sobre o `CoreApi` (`McpToolbox`, lista fechada: leitura e escrita segura, nada de apagar, sincronizar, backup, geração nem chaves) e o protocolo JSON-RPC (`McpServer`); `McpControl` é o que a tela de Configurações usa. `data/desktopMain` tem o transporte (`McpHttpServer`, servidor HTTP do JDK em 127.0.0.1, token, recusa `Origin` e `Host` de fora) e `McpHost` (opção, token, registro em `mind-mcp.*` ao lado de `mind-session.properties`). Guia em `docs/mcp.md`. [src: core/.../mcp, data/.../McpHost.kt]
