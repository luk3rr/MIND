# Requisitos: ordenar os cards por nome

## Pedido original (reescrito)

Poder ordenar os cards do quadro por nome, com a mesma lógica dos materiais, que considera o valor dos números no
início do nome. (Reescrito conforme M-19.)

## Requisitos

- FR-1: "Ordenar" ganha "Nome (A a Z)" e "Nome (Z a A)", depois das opções atuais, no quadro, no Ciclo e em Tarefas.
- FR-2: a comparação é a do `NaturalKey` do `core`, o mesmo dos materiais; nenhum comparador novo.
- FR-3: nomes iguais mantêm a ordem manual, nos dois sentidos.
- FR-4: como nas outras ordenações, arrastar só muda a raia ou o estado e "Limpar filtros" não a muda.
- FR-5: a ordem escolhida é guardada no aparelho e volta ao reabrir o app: Plano, Materiais e Acervo (este já
  guardava). Escopo ampliado pelo dono durante a intent; substitui o "não é salva entre sessões" da card-date-sort.
- FR-6: valor guardado que não existe mais cai no padrão, sem erro.
- NFR-1: sem mudança de banco nem de sincronização; layout bom em 1000, 800 e 380 dp.

## Fora do escopo

Ordenação em telas que hoje não têm seletor, sincronizar a preferência, bump, tag e release.
