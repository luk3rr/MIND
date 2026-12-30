# Requisitos: PDF marcado como lido

## Pedido original (reescrito)

Hoje "Terminado" é calculado pela página em que a leitura parou, e some ao reabrir o PDF e sair em outra página. O
pedido: a marca deve ser automática e permanecer, deve poder ser posta e tirada à mão, e as listas devem filtrar por ela.

## Requisitos

- FR-1: cada PDF (material de workspace e livro do Acervo) guarda o estado "lido", que é o que acende "Terminado".
- FR-2: chegar ao fim marca sozinho; sair em outra página não desmarca; só uma ação manual desmarca.
- FR-3: "Marcar como lido" e "Marcar como não lido" no menu "Mais", no botão direito e no toque longo, para materiais e
  livros.
- FR-4: filtro de leitura (lidos, não lidos) na lista de materiais e no Acervo, somado aos filtros que já existem.
- FR-5: o estado vai para os outros dispositivos; vence a escrita mais recente. PDFs que já estão na última página
  começam lidos.
- FR-6: o MCP expõe o estado em `list_materials` e ganha uma ferramenta para marcar, com as regras das outras escritas.
- NFR-1: telefone e tablet; os cards da grade continuam do mesmo tamanho.

## Decisões do dono (2026-12-30)

- Marca sozinho só na última página.
- Depois de desmarcado à mão, volta a marcar quando a leitura sai de outra página e chega à última.
- Só PDFs têm a marca; os filtros mostram só PDFs.
- "Zerar progresso" do Acervo também tira a marca.

Aprovado pelo dono em 2026-12-30.
