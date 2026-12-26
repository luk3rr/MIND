# Requisitos — largura das raias do quadro

## Original request

(Intenção reescrita, M-19.) No PC, com a janela larga, as raias do quadro do Plano têm largura fixa estreita e o resto
da janela fica vazio. Elas devem aproveitar o espaço disponível, até um limite, para não ficarem esticadas demais.

## Requisitos funcionais

- FR-1 As raias dividem a largura do quadro, entre 260dp e 440dp cada (máximo escolhido pelo dono).
- FR-2 Quando nem com 260dp cabem, ficam numa linha só e o quadro rola na horizontal (antes quebravam de linha).
- FR-3 Abaixo de 560dp continuam empilhadas, na largura da tela.
- FR-4 Arrastar e soltar acompanha a nova largura; com um card na mão, o quadro rola sozinho perto das bordas laterais.
- FR-5 No PC há uma barra de rolagem horizontal embaixo do quadro quando há o que rolar.

Fora: outras telas, diálogo do card, banco, sincronização, MCP.
