# Contrato interno

Status: draft · Confiança: média

Não há API pública. A fronteira é `CoreApi` (`core/CoreApi.kt`), dividida em: `study`, `time`, `timeReport`, `stats`, `practice`, `pretest`, `notebook`, `topics`, `workspaces`, `library`, `folders` (pastas e tags dos materiais), `review`, `authoring`, `images`, `imports`, `backup`, `settings`, `assist`, `materials`, `generation`, `chat`, `dataFolder`, `updates`, `selection`, `reader`.

- Entradas e saídas são DTOs serializáveis em `core/contract/`; `Contract.VERSION` marca a versão, chaves desconhecidas são recusadas. Os testes de paridade decodificam os pacotes congelados em `fixtures/parity/contract/`.
- Partes que a plataforma não tem (`reader`, `generation` etc.) respondem com erro por padrão; a tela esconde o que não está disponível.
- Sincronização: protocolo neutro em `docs/sync-protocol.md`, com vetores em `fixtures/sync/vectors.json`. Protocolo 5 (intent 261208-sync-files): `GET /v1/workspaces/{syncId}/files/{hash}?from=N` serve imagem ou original de material vivo a partir do byte `N`; `FILE_MISSING` (404). `SyncApi.files` e `fetchOriginal` dão às telas a fila dos originais.
