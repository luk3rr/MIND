# Requisitos — kmp-cutover (R8, BL-22)

## Pedido

Matar o código legado em TypeScript e ficar apenas com o Kotlin, mesmo sem o tablet (uso só no PC), reaproveitando a
mesma pasta de dados depois de uma cópia compactada dela. Cortar já. [reescrito, M-19]

## Requisitos funcionais

- FR-1: o app novo usa a pasta de dados do MIND e o nome de pacote `mind`; os dados reais continuam legíveis.
- FR-2: o repositório fica sem o app em Electron; build, testes, CI, release e documentação são os do app em Kotlin.
- FR-3: o que as telas antigas faziam e as novas não faziam é implementado.
- FR-4: um banco de uma versão anterior é atualizado quando a pasta está liberada para gravação.

## Fora de escopo

Publicar releases (BL-32), caneta no tablet (BL-19), busca semântica (BL-31).
