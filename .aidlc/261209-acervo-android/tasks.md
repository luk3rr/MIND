# Tasks — acervo-android

Verification command: `make quality && ./gradlew :core:desktopTest :data:desktopTest :ui:desktopTest` por unit; testes
no AVD `tablet`; `make check` no fim. Um commit atômico por unit, cada um autorizado pelo dono.

## UNIT-1 — banco e troca
- [x] T-1.1 Migração `acervo/0002_sync.sql` e linhas/DAO novas (NFR-4)
- [x] T-1.2 `ACERVO_RULES`, `ExchangingStore` no `SqlAcervoStore`, cópia antes da troca
- [x] T-1.3 Testes: migração com dados, classificação de colunas, fusão aleatória, leitura num catálogo grande

## UNIT-2 — regras do catálogo
- [x] T-2.1 `BookFiles` em `jvmShared`: importar em partes, `.incoming`, nome livre, apagar cópia do app
- [x] T-2.2 Varredura e abertura pelo caminho local; cópias; anexar por hash
- [x] T-2.3 Adicionar, pedir/cancelar, remover deste aparelho, remover do catálogo, hashes e capas em segundo plano
- [x] T-2.4 Testes com PDFs e pastas fictícios

## UNIT-3 — sincronização e fila
- [x] T-3.1 Banco compartilhado `acervo`, aviso ao vivo, protocolo 6, vetores e `docs/sync-protocol.md`
- [x] T-3.2 `files/{hash}` de livro e capa; `AcervoSync.reconcile`; fila
- [x] T-3.3 Testes com dois e três aparelhos: pedido com o outro desligado, queda e retomada, remoções, junção

## UNIT-4 — telas e Android
- [ ] T-4.1 Cartões, estados, menu, diálogos, filtro, PC e tablet; Dispositivos
- [ ] T-4.2 Android: entrada no menu, "Adicionar PDF", tela acesa, leitor do livro
- [ ] T-4.3 Testes de interface e capturas nos dois temas; `check-ui-style`

## UNIT-5 — provas e fechamento
- [ ] T-5.1 AVD `tablet` contra o PC (dados fictícios), com um livro grande sintético
- [ ] T-5.2 codekb, backlog, `make check`, CI, proposta de release
