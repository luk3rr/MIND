# Design — kmp-practice-filters

## Telas
Na tela Praticar, abaixo das contagens, uma linha de seletores: **Tópico**, **Material**, **Tipo** e **Misturar**. Cada um é um botão que abre um menu com "Todos" e as opções com suas quantidades (`Tópico: Química (12)`); o botão mostra a escolha atual. As capturas do UNIT-1 (desktop escuro e tablet claro) são a evidência visual.

## Código
- `PraticarModel`: `filter: StudyFilter`, `mixBy: MixChoice` (`SETTING`, `NONE`, `TOPIC`, `MATERIAL`), `facets: StudyFacets?` carregado em `start()`; `setFilter(...)`, `setMix(...)` recomeçam a fila; `fetch` e `refreshCounts` usam o filtro; a mistura efetiva é a escolha explícita ou, em `SETTING`, o ajuste `interleave` por tópico.
- `PraticarScreen`: `FilterRow` com `DropdownMenu`.
- Fakes de teste: `ScriptedPractice.facets` e o filtro recebido registrado.

## Unit
| Unit | Entrega | FR |
|---|---|---|
| UNIT-1 | modelo, tela, testes, capturas e aprovação do autor, documentos | FR-1 a FR-4 |
