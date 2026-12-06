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

## Coleções de workspaces

Na tela Workspaces, o painel `CollectionPanel` (em `SidePanelLayout`; gaveta abaixo de 700 dp) filtra a lista por coleção, "Todos" ou "Sem coleção". Um workspace pode estar em várias coleções ou em nenhuma; "Coleções…" no cartão marca as dela. Apagar uma coleção não toca nos workspaces. O menu de troca (`WorkspaceMenu`) agrupa os outros workspaces por coleção, e o Plano ganha o filtro "Coleção" (vale também para a fila do Ciclo). Em pasta só de leitura nada se altera. Apagar um workspace o tira das coleções. O botão "Backup das coleções…" exporta e importa, com exame e confirmação antes de trocar. [src: ui/.../CollectionPanel.kt, CollectionDialogs.kt, CollectionsBackupDialog.kt, WorkspaceMenu.kt, PlanFilterBar.kt]
