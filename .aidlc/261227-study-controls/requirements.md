# Requirements — study-controls

Objetivo: estudar no celular sem rolar a cada card ou questão. Origem: validação do dono na 1.18.0 no emulador do
celular (384×832 dp) e CEL-12 do relatório do celular.

## Problema
- Filtros e ajustes empurram o enunciado para o pé da tela.
- Em Questões, `scroll.scrollTo(0)` a cada questão nova voltava ao topo. Em Cards, o card seguinte ficava onde a
  rolagem anterior o deixasse.
- Depois de "Mostrar resposta", as notas ficavam abaixo da dobra.

## Decisões do dono
- D-1: fechado, ficam título, "Novo item", "Filtros" e o resumo do que está ativo; o resto (inclusive contadores longos
  de Questões) some. O Caderno de erros, com um filtro e uma busca, não muda.
- D-2: antes da escolha, fechado só com largura ou altura menor que 600 dp; cada aparelho lembra a escolha.
- D-3: os botões de resposta ficam presos no pé quando o conteúdo não cabe; "Desfazer", "Editar" e "Descartar" passam a
  ficar entre o card e eles.

## Requisitos
- RF-1 "Filtros" em Cards e Questões, em todo tamanho (D-1, D-2).
- RF-2 O próximo card ou questão aparece à vista (se não couber à vista, a tela vai para o começo dele).
- RF-3 Ações de resposta sempre visíveis (D-3); com menos de 240 dp de altura útil elas rolam com o conteúdo, para não
  tampar a leitura.

Fora do escopo: cabeçalho fixo e paisagem (CEL-1, CEL-2), que aguardam decisão do dono.
