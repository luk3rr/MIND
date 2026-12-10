# Requisitos — multi-pdf

## Original request

Pedido do dono, reescrito (M-19): é preciso uma maneira fácil de abrir mais de um PDF e trocar entre eles.

## Contexto

O leitor é o mesmo no PC e no Android. Material e livro do Acervo abrem na tela do leitor, um de cada vez; no PC há
ainda a janela própria. Para trocar é preciso voltar à lista e abrir outro. Há livros de centenas de megabytes.

## Decisões do dono (2026-12-10)

| ID | Decisão |
|---|---|
| D-1 | Abas no cabeçalho do leitor e botão "Abertos (n)" no canto superior direito de todas as telas (mockup `mockups/open-pdfs.html`) |
| D-2 | Vale no PC e no tablet |
| D-3 | Uma só lista: livros do Acervo e materiais de qualquer workspace |
| D-4 | Lado a lado fica fora (backlog) |
| D-5 | Sem limite de abertos |
| D-6 | A lista volta depois de fechar o app, só neste aparelho |
| D-7 | PC: Ctrl+Tab e Ctrl+Shift+Tab trocam, Ctrl+W fecha; "Nova janela" continua |

## Requisitos funcionais

- FR-1 (Must): abrir um material ou livro acrescenta uma aba; abrir um que já está aberto vai para a aba dele (e à
  página citada, se houver).
- FR-2 (Must): tocar numa aba ou num item da lista troca de PDF; cada um mantém página, zoom, modo de rolagem e busca.
- FR-3 (Must): × fecha um; a lista tem "Fechar todos". Fechar o atual mostra o vizinho; sem nenhum, o leitor sai.
- FR-4 (Must): "‹ Voltar", o voltar do Android e a escolha de uma seção do menu escondem o leitor sem fechar nada.
- FR-5 (Must): "Abertos (n)" aparece em todas as telas enquanto houver PDF aberto; cada item mostra título, origem
  (Acervo ou nome do workspace) e página.
- FR-6 (Must): em área estreita, o cabeçalho mostra só o título e o botão; com muitas abas, elas deslizam e a atual
  fica visível.
- FR-7 (Must): a lista é guardada por pasta de dados, neste aparelho; ao voltar, o arquivo só é aberto quando o PDF é
  mostrado. Página, zoom e modo voltam.
- FR-8 (Must): PC: Ctrl+Tab, Ctrl+Shift+Tab, Ctrl+W; a ajuda do leitor os lista. Tablet sem atalhos nem dicas.
- FR-9 (Should): "Nova janela" tira o PDF das abas e abre a janela; um PDF que já tem janela a traz para a frente.
  Para material, só quando é do workspace aberto.

## Requisitos não funcionais

- NFR-1: só o PDF na tela tem páginas desenhadas; os outros guardam estado. O limite de 3 documentos abertos e o cache
  de 12 páginas não mudam. Nenhum arquivo é carregado inteiro.
- NFR-2: nada novo no banco nem na sincronização.
- NFR-3: telas conforme `docs/guides/style-guide.md`, nos dois temas.

## Fora do escopo

Lado a lado, sincronizar a lista entre aparelhos, Ctrl+1..9, reordenar abas.
