# Build and test — ui-usability

## Entrega 1 (2026-12-25)
- `make quality`: tudo ok. `make check`: código de saída 0.
- Testes novos: `StudyNewItemTest` (abre o formulário em Cards, Questões e Caderno; ausente em pasta só de leitura).
- App empacotado no PC (Xvfb, pasta de dados temporária), Dracula e Alucard: menu com o ícone novo e sem "Acervo"; aba Acervo em Biblioteca; "Novo item" nas três abas; card criado entra no estudo; opções de tipo espaçadas.
- Emulador de tablet: menu, "Novo item" em Cards com as opções espaçadas (Dracula) e aba Acervo (Alucard).
- Achado e corrigido na prova: o Acervo como aba ficava com margem dupla.
- Não provado: tablet real e S Pen.

## Entrega 2 (2026-12-25)
- `make quality`: tudo ok. `make check`: código de saída 0.
- Testes novos: `FolderToTagConversionTest` (400 materiais fictícios, pastas unidas e apagadas, nomes com acento, cópia antes), `MaterialTagTest`, `LibraryGridTest`; os testes de pasta e da tabela saíram.
- App empacotado no PC (Xvfb, dados fictícios): capas nos PDFs e inicial no texto; clique abre a leitura; botão direito abre o menu; "Detalhes"; seleção de dois materiais; Dracula e Alucard. Pastas inseridas no banco e a migração reaplicada: viraram tags, com cópia em `format-backups`.
- Emulador de tablet: cartão de um arquivo de texto, toque longo, "Detalhes" nos dois temas.
- Achado e corrigido na prova: rótulos desalinhados dos botões em "Detalhes".
- Não provado: capa de PDF e várias colunas no Android (o tablet não importa PDF como material, BL-90; só chega por sincronização), sincronização entre dois aparelhos após a conversão, tablet real e S Pen.

## Entrega 3 (2026-12-25)
- `make quality`: tudo ok. `make check`: código de saída 0.
- Testes novos em `GerarScreenTest`: opcionais fechados e "?" abrindo no clique; quantidade com − e +.
- App empacotado no PC (Xvfb, dados fictícios): blocos, "?", Cards e Questões, opcionais abertos, Dracula e Alucard.
- Emulador de tablet: a mesma tela, "?" por toque, Dracula e Alucard.
- Achado e corrigido na prova: vão acima do campo "Tópico" (rótulo vazio).
- Não provado: geração real com provedor de IA (sem chave nos dados de teste), tablet real e S Pen.

## Entrega 4 (2026-12-25)
- `make quality`: tudo ok. `make check`: código de saída 0.
- Testes novos em `GerarScreenTest`: disposição em 1900, 1300 e 800 de largura, e a quantidade com altura inteira.
- App empacotado no PC (Xvfb, dados fictícios): 2300, 1300 e 800 de largura, Dracula e Alucard; com os opcionais abertos o botão fica no rodapé.
- Emulador de tablet: paisagem em duas colunas (Alucard e Dracula) e retrato em uma coluna (Dracula).
- Achado e corrigido nas fotos: a linha "Quantidade" ficava esmagada ao igualar as colunas por altura intrínseca.
- Não provado: gerações recentes com linhas no app empacotado e no emulador (sem chave de IA; visto só nas fotos dos testes), tablet real e S Pen.

## Entrega 5 (2026-12-25)
- `make quality`: tudo ok. `make check`: código de saída 0.
- Testes novos: 300 materiais na grade sem páginas, com as capas fora da tela não desenhadas; abrir o workspace limpa as imagens sem uso com a carência de 1 hora; pasta só de leitura não limpa.
- Limpeza automática (opção escolhida pelo dono): usa `image:sweep` sem `now`, então imagens com menos de 1 hora ficam. Restaurar uma versão antiga de um item (dados perdidos na sincronização) pode apontar para uma imagem já apagada, como já acontecia ao editar um item.
- App empacotado no PC (Xvfb, 300 PDFs fictícios), Dracula e Alucard: rolagem pela roda e pela barra até o último, "Voltar ao topo", filtro pelo nome, seleção; imagem órfã antiga apagada ao abrir e a recente mantida.
- Emulador de tablet, mesmos 300 PDFs: capas e várias colunas, rolagem por toque, Dracula e Alucard.
- Achado e corrigido na prova: no fim da lista, "Voltar ao topo" cobria o "Mais" da última capa (a folga vale também para o Acervo).
- Não provado: fluidez em aparelho (o emulador sem tela desenha por software, as medidas de quadros não servem), tablet real e S Pen.
