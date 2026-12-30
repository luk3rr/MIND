# Requirements — natural-sort

## Original request
Ordenar por nome deve funcionar com nomes que começam com número: hoje "10." aparece junto de "1."; a ordem esperada é
1., 2., …, 10., 11. Vale em todas as listas ordenadas por nome. (Reescrito conforme M-19.)

## Requisitos
- FR-1: um único comparador de ordem natural no `core`, multiplataforma, sem dependência nova.
- FR-2: blocos de dígitos se comparam pelo valor, sem limite de tamanho; números vêm antes de letras.
- FR-3: maiúsculas e acentos são ignorados (`plain`, o que o Acervo já faz).
- FR-4: desempate total e determinístico ("1" antes de "01"; depois o texto original).
- FR-5: toda ordenação por nome usa o comparador; ordens manuais, por data e por id não mudam.
- NFR-1: sem mudança de formato do banco nem do protocolo de sync (9).
- NFR-2: as consultas SQL continuam iguais quando possível; a ordem por nome é aplicada em Kotlin.

## Fora do escopo
Bump, tag e release.
