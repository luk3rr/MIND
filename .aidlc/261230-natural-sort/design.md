# Design — natural-sort

## Análise
A ordem por nome era feita de formas diferentes: `lowercase()`, `plain()`, `sorted()` e `ORDER BY` no SQL. Nenhuma
comparava números pelo valor.

## Decisão (ADR-1)
`core/listing/NaturalKey.kt`: `NaturalKey`, `NaturalOrder` e `sortedByName`, sobre o `plain` já usado pelo Acervo.
A ordem é aplicada em Kotlin, depois da leitura; o texto das consultas não muda, e não há chave de ordenação gravada.
Nos workspaces o nome passa antes por NFKC, como a `name_key`. No "erros com certeza" o limite é aplicado em Kotlin,
para o empate seguir a mesma ordem.

## Onde se aplica
Materiais, Acervo, seletor de PDF, menções, tópicos, filtros da fila, estatísticas, workspaces, coleções, filtro de
material em Itens, etiquetas, aparelhos de um livro, importação de pasta, pasta arrastada e seleção de vários arquivos.
