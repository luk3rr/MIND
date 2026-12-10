# Fluxos principais

Status: draft · Confiança: média

## Estudar

```mermaid
sequenceDiagram
  participant T as Tela
  participant S as StudyApi
  participant B as Banco
  T->>S: proximo card
  S->>B: fila (aprendendo vencidos, revisoes do dia, novos ate o limite)
  S-->>T: frente, verso e previas
  T->>S: avaliar (1 a 4)
  S->>B: card_state e review_log, numa transacao
  T->>S: desfazer, se pedido
```

O dia de estudo vira às 4 h no fuso local. [src: core/clock/StudyDay.kt; core/study/QueueBuilder.kt]

## Sincronizar

Dois aparelhos pareados trocam, por workspace ligado e para o planejamento (com todo par), as linhas mudadas desde a posição que cada um guarda do registro do outro, e juntam linha a linha: não há conflito a escolher (apagar vence; senão a mudança mais nova). Quem não tem o workspace recebe uma cópia inteira; sem posição, compara o conteúdo todo. Antes de substituir algo, fica uma cópia em `sync-backups/`. Acontece pelo botão ou quando um par aparece na rede, não ao vivo; o histórico fica em `sync/history.json`. [src: core/sync/, data/.../exchange/; docs/sync-protocol.md]

## Pastas e tags dos materiais

Cada material fica em no máximo uma pasta (um nível) e tem tags livres. A Biblioteca mostra o painel de pastas e a faixa de tags; pasta e tags combinam com E, e o mesmo filtro vale no Gerar itens e na busca por texto (o serviço resolve os materiais antes de buscar). Apagar uma pasta devolve os materiais a "Sem pasta". Um arquivo importado com uma pasta escolhida entra nela: a UI faz um "mover" depois do import. Pastas de mesmo nome criadas em aparelhos diferentes se juntam na troca, como os tópicos. [src: core/FolderApi.kt; core/library/FolderService.kt; core/library/MaterialFilter.kt; ui/app/FolderPanel.kt]

## Geração

Ver [areas/generation.md](areas/generation.md).

## Selecionar texto do PDF

Arrastar sobre as páginas seleciona texto como num navegador, também entre páginas vizinhas, com rolagem automática
nas bordas da área. Duplo clique pega a palavra, triplo a linha, shift + clique estende, Alt + arrastar desenha um
retângulo (recorte de imagem). Uma barra flutuante junto ao fim da seleção copia, cria card do trecho, gera com o
modelo ou recorta a imagem; Ctrl + C copia e Esc solta (nenhum dos dois durante a digitação). O trecho vale até 8000
caracteres. A citação guarda a página onde o trecho começa; a última página só aparece no texto da barra e do diálogo.
O código está em `SelectionDriver` (gestos), `PageGeometry` (posição na página), `TextSelection` (modelo) e
`SelectionBar`. Páginas sem texto próprio são lidas por OCR sob demanda e a seleção usa as palavras reconhecidas.

## Acervo (livros de uma pasta)

Entrada "Acervo" no menu lateral (depois de Biblioteca) e botão "Acervo" na tela Workspaces; é a mesma tela, que independe do workspace, no desktop e no Android (`core.acervo.available`). Sem pasta, pede "Escolher pasta" (seletor do sistema ou caminho colado; caminho inexistente é recusado); a pasta fica só no aparelho. A tela nunca varre sozinha: "Reescanear" lê a pasta (recursiva, sem pastas ocultas), compara tamanho e data sem ler os arquivos que não mudaram, reconhece movido, editado, sumido e devolvido, e lê os novos um a um (título Calibre > PDF > nome do arquivo; capa `cover.jpg` do Calibre ou página 1), com progresso e "Cancelar". Pasta vazia ou fora do ar com livros conhecidos não muda nada: o catálogo fica esmaecido com "Tentar de novo". O livro abre no leitor com "‹ Voltar" ou em janela à parte; só lê e copia (sem cards, recorte, tempo de estudo nem escrita em workspace) e lembra página, zoom e modo por livro, sem mexer no modo global. O menu do cartão tem Abrir, Abrir em janela, Detalhes, Renomear…, Voltar ao nome original, Ocultar da biblioteca / Mostrar na biblioteca, Zerar progresso… e Remover do catálogo… (os dois últimos com confirmação; os que mudam algo ficam desativados em só leitura). A busca acha por título ou autor; "Mostrar: Visíveis / Ocultos / Todos" (padrão Visíveis) e a ordem ficam no aparelho. A grade tem barra de rolagem e "Voltar ao topo". [src: ui/.../AcervoScreen.kt, AcervoModel.kt, BookCard.kt, core/.../acervo/AcervoScan.kt]

Cópias entre aparelhos (intent 261209-acervo-android): o catálogo chega sozinho; o cartão diz onde está o arquivo e oferece "Baixar" (com confirmação), com fila, progresso, "Esperando", "Sem espaço", "Falhou" e "Cancelar". "Remover deste aparelho…" só para cópias que o app guardou. No Android a pasta é a do app (sem escolher nem reescanear), há "Adicionar PDF" e a tela fica acesa enquanto um livro pedido baixa; no PC o livro baixado vai para `<pasta>/MIND/`. [src: ui/.../{BookCopyViews,BookCopiesModel,AcervoScreen}.kt, core/.../sync/AcervoSync.kt]

## Coleções de workspaces

Na tela Workspaces, o painel `CollectionPanel` (em `SidePanelLayout`; gaveta abaixo de 700 dp) filtra a lista por coleção, "Todos" ou "Sem coleção". Um workspace pode estar em várias coleções ou em nenhuma; "Coleções…" no cartão marca as dela. Apagar uma coleção não toca nos workspaces. O menu de troca (`WorkspaceMenu`) agrupa os outros workspaces por coleção, e o Plano ganha o filtro "Coleção" (vale também para a fila do Ciclo). Em pasta só de leitura nada se altera. Apagar um workspace o tira das coleções. O botão "Backup das coleções…" exporta e importa, com exame e confirmação antes de trocar. [src: ui/.../CollectionPanel.kt, CollectionDialogs.kt, CollectionsBackupDialog.kt, WorkspaceMenu.kt, PlanFilterBar.kt]
