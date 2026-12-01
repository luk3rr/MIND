# Tarefas — kmp-library-review (biblioteca)

Comando de verificação: o mesmo da R3 (`state.md`). Commits e pushes autorizados.

## UNIT-1 — Fixtures de paridade (SM-1, SM-3)

- [x] T-1.1 `scripts/parity/library.ts`: banco `db/library` (materiais analisado, em texto, com falha, em análise, pausado e cancelado; 12 + 6 + 1 trechos com FTS) e quatro cenários gravados pelos handlers reais (materiais, trechos, rótulos, busca).
- [x] T-1.2 Fixtures de contrato dos 7 canais e `tests/parity-fixtures.test.ts` estendido. Teste: Vitest.

## UNIT-2 — Núcleo Kotlin (SM-1, SM-3)

- [x] T-2.1 DTOs, interface `LibraryApi` e leituras/escritas (`MaterialReads`, `MaterialWriter`) em `core`; consultas SQLDelight em `data`.
- [x] T-2.2 `MaterialService` (lista, renomear com os títulos dos itens, disciplina, apagar, trechos paginados, rótulos com renumeração das unidades) e a busca BM25 sobre `chunk_fts`.
- [x] T-2.3 Replay dos quatro cenários contra a resposta e as linhas do TypeScript; `reopen.ts` estendido.

**Resumo do UNIT-2 (2026-11-30).** Núcleo: `contract/LibraryDtos.kt`, `store/LibraryStore.kt`, `library/{LibraryService,MaterialViews}.kt`, `LibraryApi.kt`, `CoreApi.library`; dados: `SqlLibrary.kt` (SQL direto sobre o FTS5), `deleteMaterialFolder`; testes: `LibraryScenarioTest` (4 cenários do TypeScript, saída e linhas iguais, a busca com a mesma ordem e a mesma pontuação), `ParityFixturesTest` (7 canais), `MaterialViewsTest`, `MaterialFilesTest`; `reopen.ts` abre `library-materials` e `library-labels`. Verificação do comando aprovado verde.

## UNIT-3 — Tela Biblioteca (SM-4)

- [x] T-3.1 Tela Biblioteca (materiais, trechos, busca, rótulos), capturas e aprovação do autor.

## UNIT-4 — Fechamento

- [x] T-4.1 Matriz, README, CI, retrospectiva.

**Resumo do UNIT-3 (2026-11-30).** `ui/.../app/{BibliotecaModel,BibliotecaScreen,TrechosScreen}.kt`, seção Biblioteca no menu, `LibraryScreensTest` (11) e `LibraryScreenshots`. Aprovada visualmente pelo autor em 2026-11-30. **UNIT-4:** matriz de paridade, README, retrospectiva e este fechamento. Comando de verificação aprovado verde.
