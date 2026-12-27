# Requirements — search-hit-focus

Objetivo: de um resultado de busca, ou de outra citação, chegar ao trecho certo. Origem: defeito relatado pelo dono em
2026-12-27: "Ver no material" abria a lista de trechos, e a lista ficava no início em vez do trecho encontrado.

Causa: a lista era carregada na página do trecho, mas nada rolava até ele nem o marcava; o botão nunca abria o PDF.

## Requisitos
- RF-1 "Ver trecho" abre a lista de trechos rolada até o trecho, que fica destacado (decisão do dono).
- RF-2 "Ver no PDF" abre o leitor na página do trecho, com o texto marcado; só com PDF cujo arquivo está no aparelho.
- RF-3 O mesmo par, com os mesmos rótulos, na busca, no Chat, no Estudar, no Praticar, na Revisão e no Caderno.
- RF-4 Sem mudar o contrato do core: o trecho de um item é achado pela página e pela citação.

## Limites
- Itens cuja fonte não é PDF continuam sem atalho: o contrato não leva o material deles até a tela.
- O leitor marca a citação inteira; se o texto do PDF diferir, marca o começo dela (12, 6 ou 3 palavras).
