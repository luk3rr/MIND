# Requirements — plan-many-subjects

Origem: item 147. O dono validou a 1.18.0 no celular e apontou que, com muitos assuntos, a fila no topo do Plano
ocupa a tela e a lista de assuntos fica longa demais para achar um.

## Requisitos (aprovados em 2026-12-27)
- RF-1 A fila do topo é uma única fileira, que rola na horizontal quando não cabe, com esmaecimento na borda que ainda
  tem o que mostrar; o atual e o seguinte destacados; abre com o atual no centro; roda do mouse e setas no PC, dedo no
  toque. Cabendo tudo, não rola.
- RF-2 Cada assunto (aba Ciclo), raia (quadro) e estado (aba Tarefas) pode ser recolhido pelo cabeçalho, que mostra a
  contagem de tarefas. "Recolher tudo" e "Expandir tudo". O estado é lembrado por aparelho.
- RF-3 Busca por nome de assunto ou tarefa, ID (atual ou antigo), tag e marcador, sem diferenciar acentos, nas abas
  Ciclo e Tarefas. O que a busca acha aparece expandido, sem mudar o que foi lembrado, e a lista vai ao primeiro
  resultado.
- RF-4 Uma raia ou estado recolhido continua recebendo o card arrastado.
- RF-5 Sem mudança de banco nem de sincronização.

## Decisões do dono
- D-1: tudo abre expandido; cada aparelho lembra o que foi recolhido.
- D-2: tocar num assunto da fila continua abrindo o quadro.
- D-3: abaixo de 600 dp a busca fica à vista e os filtros atrás de "Filtros (n)".
- D-4: desenho do mockup aprovado, com a busca.
