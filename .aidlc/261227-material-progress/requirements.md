# Requirements — material-progress

Objetivo: os Materiais mostram onde a leitura parou, como os livros do Acervo, no PC e no tablet (pedido do dono).

## Requisitos
- RF-1 O cartão de um material PDF mostra a mesma linha do cartão de um livro, feita pela mesma função: "Página X de Y",
  "Terminado · Y páginas" ou "Y páginas" quando nunca foi aberto. O Acervo não tem barra nem percentual.
- RF-2 "Detalhes" de um material PDF mostra "Páginas" e "Progresso", como os de um livro.
- RF-3 O seletor "Abrir outro PDF" mostra "pág. X de Y" também nos materiais.
- RF-4 A lista reflete a página ao voltar do leitor (aba ou janela própria).

## Decisões
- Material que não é PDF (Word, Markdown, texto, página web) não mostra progresso: o leitor do app não os abre. O cartão
  guarda a linha vazia, para os cartões de uma linha terem a mesma altura.
- PDF ainda em importação, sem número de páginas, não mostra nada.
- PDF nunca aberto mostra o número de páginas, igual ao Acervo.
- A página vem de `meta` (`reader.lastPage.<uid>`), que já é gravada pelo leitor e já sincroniza: o banco, o formato de
  troca e o protocolo de sincronização não mudam. A consulta da lista ganhou uma coluna; o teste `MaterialReadsTest`
  compara com a consulta anterior num workspace grande fictício (M-44).
