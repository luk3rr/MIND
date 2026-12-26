# Requirements — context-menus

Objetivo: cartões, linhas e abas respondem igual ao botão direito e ao toque longo, e o Acervo e os Materiais têm o
mesmo desenho. Origem: levantamento de inconsistências de 2026-12-26 (versão 1.16.0), pontos INC-1, 2, 8, 20 e 23, com
as decisões D-1 e D-4 do dono.

## Requisitos
- RF-1 O que tem "Mais" ou "⋯" responde ao botão direito e ao toque longo, com o menu no ponteiro (INC-1, INC-2, D-1).
- RF-2 No quadro do plano só o botão direito, porque o toque longo arrasta (D-1).
- RF-3 As abas do leitor têm menu de contexto e fecham com o botão do meio (INC-2).
- RF-4 O Acervo usa a mesma ordem e os mesmos rótulos dos Materiais, inclusive "Renomear" (INC-8, D-4).
- RF-5 Um só desenho de cartão e de "Detalhes", situação em `Pill`, "Abrir" nos dois, estados vazios iguais e os botões
  do cabeçalho do Acervo separados (INC-20).
- RF-6 "Abrir", "Abrir em nova janela" e "Abrir no sistema" em todos os lugares (INC-23).

## Fora
- No Acervo: tags, seleção em lote, arrastar arquivos e busca no conteúdo (D-4).
