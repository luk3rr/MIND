# Requirements — ui-controls

Objetivo: o mesmo controle para a mesma coisa. Origem: levantamento de inconsistências de 2026-12-26 (versão 1.16.0),
pontos INC-14, 15, 16 e 17; é a parte 4a da frente 4 de 4.

## Decisões do dono

- Escolhas em caixa de escolha, escolha única e curta em `Segmented`, uma ação principal por área, "Mais" como único
  rótulo de menu (decisões do dono sobre o levantamento, RF-5 e RF-6 do intent ui-consistency).

## Requisitos

- RF-1 Material do "Novo item", papel do trecho, filtro por papel, tópico do Caderno de erros e destino da mescla de
  tópicos abrem pela mesma caixa de escolha (`Chooser`). A ordem dos Materiais e do Acervo já o fazia.
- RF-2 Tipo e subtipo do "Novo item" e do gerar pela seleção, resposta correta, situação da Revisão, campo da imagem,
  período, tema, tamanho do texto, tipo e filtro da Importação usam `SegmentedChoice`; `FilterChip` é proibido fora de
  `ui/controls`. O "Ir para…" vira uma lista de linhas.
- RF-3 Botões repetidos por linha ficam secundários; "Adicionar arquivos" é a ação principal dos Materiais.
- RF-4 Cartão de workspace com "Abrir" e "Mais"; coleções com "Mais".

## Fora do escopo

- INC-19, 21, 22, 25 e 26 (parte 4b). Nenhuma mudança de esquema nem de protocolo de sincronização.
