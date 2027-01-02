# Guia de estilo do MIND

O padrão visual do app. Vale para toda tela nova e para toda mudança em tela existente.

- **Direção:** painéis, no estilo do Obsidian.
- **Temas:** Dracula (escuro, padrão) e Alucard (a variante clara do Dracula).
- **Referência visual:** `.aidlc/261203-app-shell/mockups/style-directions.html`, direção C.

## Princípios

1. **Cada coisa tem a sua forma.** Ação, escolha e digitação nunca se parecem.
2. **Dados que se comparam vão em tabela**, não em parágrafos.
3. **A cor de destaque é rara:** uma ação principal por área, o item selecionado e os links.
4. **Compacto no PC, confortável no toque.** O tamanho depende da plataforma; a disposição, da largura.
5. **Nada depende de passar o mouse**, e todo atalho de teclado tem também um botão.

## Cores

Definidas em `ui/.../ui/theme/Palette.kt`. As telas usam os papéis do `MaterialTheme.colorScheme` ou o
`LocalPalette`; nunca escrevem uma cor.

| Papel | Dracula | Alucard | Onde |
|---|---|---|---|
| `background` | `#282A36` | `#FFFBEB` | Fundo da tela e aba atual |
| `panel` | `#21222C` | `#F5F0DC` | Cartões, painéis, diálogos, menus e campos |
| `frame` | `#191A21` | `#EBE6D1` | Menu lateral, barra de abas e barra de status |
| `raised` | `#343746` | `#FFFFFF` | Botões e o que está selecionado |
| `line` | `#44475A` | `#D9D4C0` | Bordas e divisões |
| `text` | `#F8F8F2` | `#1F1F1F` | Texto |
| `muted` | `#A7ABBE` | `#5F5A45` | Rótulos, dicas e texto secundário |
| `accent` | `#BD93F9` | `#644AC9` | Ação principal, seleção e links |
| `success` | `#50FA7B` | `#14710A` | Aprovado, acerto |
| `warning` | `#FFB86C` | `#A34D14` | Rascunho, pendente, vencido |
| `danger` | `#FF5555` | `#CB3A2A` | Erro e ação destrutiva |
| `info` | `#8BE9FD` | `#036A96` | Em andamento |
| `highlight` | `#FF79C6` | `#A3144D` | Quarta série dos gráficos |

As quatro cores das notas do estudo (`RatingColors`) têm significado e não mudam com o tema.

## Letra

Definida em `theme/Typography.kt`. Em Configurações, "Aparência" escolhe Compacto (92%), Normal ou Grande (115%).

| Estilo | Tamanho | Uso |
|---|---|---|
| `headlineMedium` | 20, seminegrito | Título da tela |
| `titleMedium` | 14,5, seminegrito | Título de painel |
| `titleSmall` | 13,5, seminegrito | Abas e menu |
| `bodyMedium` | 13,5 | Texto comum, campos e tabelas |
| `bodySmall` | 12,5 | Rótulos de campo e barra de status |
| `labelLarge` | 13,5 | Botões |
| `displayMedium` | 38 | Cronômetro |

## Formas e espaços

Definidos em `theme/Sizes.kt`.

- **Cantos:** controles 4, painéis 6, diálogos 8, abas 6 (só em cima).
- **Espaços:** `xs` 4, `s` 6, `m` 12, `l` 16, `xl` 24.
- **Altura de controle:** 30 no PC e 48 no Android (`controls/TOUCH_TARGET`). Nenhuma tela fixa outra.

## Movimento

- O app quase não anima; um movimento só entra quando conta o que aconteceu.
- **Card do Estudar:** ao revelar, gira como uma página em torno do eixo vertical (350 ms) e mostra o verso, sem espelhar;
  o card seguinte entra deslizando do lado (200 ms).
- A animação nunca atrasa uma ação: o estado muda na hora, e botões e atalhos valem desde o primeiro quadro.
- "Animações do card", em Aparência, desliga as duas; no Android, "remover animações" do sistema também.

## Componentes

Todos em `com.luk3rr.mind.ui.controls`, com os mesmos nomes e parâmetros dos do Material que substituem.

| Preciso de | Uso | Aparência |
|---|---|---|
| A ação principal da área | `Button` | Preenchido com a cor de destaque |
| Qualquer outra ação | `OutlinedButton` | Elevado, com borda |
| Ação discreta ou de navegação | `TextButton` | Só o texto, na cor de destaque |
| Ação que destrói ou descarta algo | `DangerButton` | Como o `OutlinedButton`, com o texto em `danger`; com `confirm`, o botão da confirmação, preenchido em `danger` |
| Rodapé de diálogo que também destrói | `DialogFooter` | A ação destrutiva sozinha à esquerda; "Cancelar" e a principal juntas à direita |
| Recolher algo até o próprio cabeçalho | `FoldButton` | Seta ▾ (aberto) ou ▸ (recolhido) no começo do cabeçalho; o cabeçalho mantém a contagem. Onde há várias, "Recolher tudo" e "Expandir tudo" |
| Voltar à tela de onde se veio | `BackLink` | "‹ Destino" em texto, no topo da tela |
| Escolher uma entre muitas opções, ou uma lista que cresce (material, tópico, papel, ordem) | `Chooser`, sobre o `SelectBox` | Rebaixado, "Rótulo: valor" e seta para baixo |
| Tags de algo, com as já existentes para escolher | `TagPicker` | Campo "Nova tag" com sugestões sem diferenciar maiúsculas (Enter adiciona, setas escolhem), as tags usadas como botões e as da coisa como "#tag ×" |
| Escolher uma data | `DateField` | Botão com a data (ou "Escolher data") que abre o calendário embaixo; nunca se digita; "Sem data" limpa |
| Digitar | `OutlinedTextField` | Rótulo acima e caixa compacta; em buscas e filtros, só o `placeholder` |
| Agrupar conteúdo | `Card` | Painel com borda fina; o que a pessoa pediu para ver numa lista ganha `highlighted` (borda grossa na cor de destaque) e a lista abre rolada até ele |
| Ir à fonte de um trecho (busca, Chat, Estudar, Praticar, Revisão, Caderno) | `SourceActions` | "Ver trecho" (a lista de trechos, no trecho) e "Ver no PDF" (o leitor, na página; só com PDF cujo arquivo está no aparelho) |
| Ligar e desligar | `Checkbox` ou `Switch` do Material | |
| As ações menos usadas de uma linha ou cartão | `ActionMenu` com `MenuAction` | "Mais" com seta; a ação destrutiva em `danger` |
| O menu de contexto de um cartão, linha ou aba | `ContextMenuArea` em volta dele | As mesmas ações, abertas onde se pressionou |
| Comparar dados | `DataTable` com `TableColumn` | Cabeçalho discreto em maiúsculas, linhas listradas, números à direita |
| Números de destaque lado a lado (Hoje, Estatísticas) | `FigureRow` | Um cartão por número; abaixo de 600 dp, dois por linha |
| Mudar várias coisas de uma vez | `BulkBar` com `BulkAction` | Painel logo acima da lista; ver "Seleção em lote" |
| Escolher uma entre poucas opções fixas (tipo, situação, tema, período, resposta) | `SegmentedChoice` (ou `Segmented`, por posição) | Todas à vista numa moldura rebaixada, a escolhida preenchida; quebra linha quando não cabe (Gerar itens, "Novo item", filtros da Revisão e da Importação, Aparência; "Renderizado" e "Texto" na descrição da tarefa, que tem alça de altura no diálogo largo, com "Expandir") |
| Explicar um campo ou um bloco | `HelpButton`, ao lado do rótulo | "?" discreto que abre o texto no clique e no toque; a tela não traz parágrafos de instrução, só os erros |
| Um nome que pode não caber (aba, seletor, cartão, índice, lista de PDFs, caixa de escolha, fila do Plano) | `NameTip` em volta dele, com `rememberCutText` no `onTextLayout` | Só quando o nome foi cortado: o ponteiro parado (0,5 s) abre o nome completo embaixo (ou em cima), dentro da janela, sem tomar o foco; no toque, o toque longo abre a dica, e onde há menu de contexto o nome vai no topo do menu |
| Estado de algo | `Pill` | Etiqueta na cor do estado; nunca se clica |
| Comparar uma taxa | `Meter`, junto do número | Barra curta |
| Andamento em duas partes (feito e em andamento) | `SplitMeter`, junto da contagem em texto | Barra curta com o feito e o em andamento em tons diferentes |
| Botão só de ícone numa barra, ou que abre um resumo | `BarIconButton` e `BarPanelButton` | Ícone centrado num alvo largo (48) na altura da barra, com dica no ponteiro; o painel é ancorado a ele como a lista do "Mais", e Esc, voltar ou clique fora fecham só o painel |
| Painel ao lado de uma tela | `SidePanelLayout`, com `PanelTabs` e `PanelRow` | Fixo ao lado; sem espaço (menos de 700 dp), gaveta sobre o conteúdo; as abas do painel seguem o padrão das abas da moldura: a atual na cor do painel, unida ao conteúdo, e as demais recuadas na barra da cor `frame`, com cantos só em cima |
| Alargar um painel lateral (leitor e Coleções) | `SidePanelLayout` com `PanelResize` | A borda se arrasta (cursor ↔ no PC; no toque, a alça no meio dela), de 200 a 600 e no máximo meia tela; na gaveta, sobra um trecho para fechar. Duplo clique ou toque volta aos 230; com a alça em foco, ← → e Enter. A largura é do aparelho, uma para o leitor e outra para as Coleções |
| Aba "Páginas" do leitor (`ReaderPageList`) | grade de miniaturas e `FastScroller` | Número sob cada miniatura, a atual com borda na cor de destaque; o painel mais largo dá miniaturas maiores ou mais colunas (mínimo 150); a barra ao lado se arrasta com mouse ou dedo e mostra a página |
| Índice do leitor (`ReaderOutlinePanel`) | `OutlinedTextField` de busca, `FoldButton` e `PanelRow` | "Buscar no índice" sem diferenciar maiúsculas nem acentos, com o trecho destacado, o caminho até cada resultado, "×" (ou Esc) para limpar e "Nenhum resultado."; entradas com subtópicos têm ▾/▸ e há "Recolher tudo" e "Expandir tudo"; abre tudo aberto, a entrada atual recolhida acende a de cima, e a busca e o recolhimento valem enquanto o livro está aberto |
| Coleções de workspaces | `CollectionPanel` em um `SidePanelLayout` (tela Workspaces) | "Todos os workspaces", "Sem coleção" e cada coleção com a contagem; o menu "Mais" tem Renomear e Apagar; os cartões mostram as coleções e têm "Abrir" e "Mais" (Exportar, Coleções…, Renomear, Arquivar, Apagar); embaixo, "Arquivados (n)" recolhido por um `FoldButton`, cada um com "Restaurar" e "Mais" (Apagar) |
| Coisas com capa (Materiais e Acervo) | `CoverCard` numa grade `coverColumns()` | Colunas pela largura (crescem com a letra), no mínimo duas e todas iguais; **todos os cartões têm a mesma altura**: capa em retrato (ou a inicial do título sobre `surfaceVariant` enquanto não há capa), título em duas linhas, uma linha discreta (tipo ou autor), o lugar de uma `Pill` (usada só quando há o que dizer), a linha de andamento e "Mais" embaixo. Nenhum texto do cartão cresce: tem número fixo de linhas e reticências. O que só alguns cartões têm (caixa de seleção, "Oculto", "Baixar", "Cancelar", barra do download) vai sobre a capa. O clique abre a leitura. A grade tem barra de rolagem arrastável (`GridScrollbar`, só no desktop) e, longe do topo, o botão "↑ Voltar ao topo" no canto de baixo. Todo PDF mostra onde a leitura parou na mesma linha (`CoverProgress`): "Pág. X de Y" ou "Y páginas" antes de ser aberto; o PDF lido ganha a `Pill` "Terminado" e, parado na última página, a linha "Y páginas" ("Pág. X de Y" se a leitura voltou ao meio ou se a `Pill` já diz outra coisa). Lido é guardado: marca sozinho ao chegar à última página e só sai à mão ("Marcar como lido" / "Marcar como não lido", no mesmo menu das outras ações); Materiais e Acervo filtram pelo seletor "Leitura" (Todos, Lidos, Não lidos); o que não é PDF deixa a linha vazia, e "Detalhes" repete em "Progresso" ("Terminado · Y páginas"). No Acervo, o cartão mostra ainda onde está o arquivo, em duas linhas reservadas quando algum livro da grade tem o que dizer, e esmaece quando o livro não abre |
| Faixa de filtro de uma lista de materiais | `TagFilter` (Biblioteca e Gerar itens) | As tags como botões; a tag ativa é preenchida e leva ×; várias somam com E; "Limpar filtro" aparece enquanto algo filtra |
| "Detalhes" de um material ou livro | `DetailsDialog` com `Fact` | O nome no título, rótulos numa coluna, "Fechar" em texto e "Abrir" como ação principal |
| Lista sem nada a mostrar | `EmptyState` | Cartão com a frase e, quando há saída, o botão dela |
| Materiais (Biblioteca) | `MaterialCard` | "Selecionar" mostra as caixas de marcação e a barra de seleção |

Regras de uso:

- **Menu de contexto:** tudo que tem "Mais" responde ao botão direito e ao toque longo, com o menu no ponteiro.
  Onde segurar o dedo já significa outra coisa (arrastar no quadro), só o botão direito. Abas fecham com o botão do meio.
  O cartão de tarefa não tem "Mais": o menu dele traz "Histórico" e, no quadro, "Mover para …"; a janela da tarefa
  também tem "Histórico".
- **Nome cortado:** todo nome que leva reticências ganha um `NameTip`. Conteúdo (texto de item, prévia de trecho, avisos) não:
  ele se lê abrindo a coisa. Onde o nome não aparece (menu lateral recolhido), a dica existe sempre.
- **Abrir:** "Abrir", "Abrir em nova janela" e "Abrir no sistema", sempre com esses nomes.
- Esc no PC e o voltar do Android fecham só o que está por cima, nesta ordem: menu, diálogo ou pergunta aberta, campo
  (só tira o foco), tela. Quem abre algo por cima sem usar `Dialog` ou menu registra o próprio `SystemBack`.
- Uma `Button` por área. Duas ações principais lado a lado é erro.
- Ação que se repete por linha ou por cartão ("Abrir", "Revisar", "Aprovar", "Salvar") é `OutlinedButton`: a
  principal é a da área ("Novo workspace", "Adicionar arquivos", "Aprovar os N rascunhos"). O cronômetro nunca é a
  ação principal.
- "Mais" é o único rótulo de um menu de ações (nunca "⋯"); um cartão mostra a ação do dia a dia e "Mais".
- Escolha de uma opção: poucas e fixas em `SegmentedChoice`, muitas ou que crescem em `Chooser`. Não há chips:
  `FilterChip` é barrado por `scripts/check-ui-style.sh`. Marcar várias é com `Checkbox` ou botões de alternar.
- O título de uma tela é o nome da sua aba (ou do menu, quando a tela não tem aba própria).
- O caminho de volta fica sempre no topo, num `BackLink` com o nome do destino; nunca no rodapé nem com "←". Só o
  cabeçalho do leitor usa "‹ Voltar", porque o destino varia.
- A explicação de uma tela ou bloco fica num "?" (`HelpButton`); texto fixo de explicação só num estado vazio.
  Permanecem à vista o que pede consentimento e o que descreve o formato do que se vai enviar.
- Atalhos, só no desktop: a tecla vai no rótulo, entre parênteses ("Desfazer (Ctrl+Z)"; num ícone, na dica que abre
  com o ponteiro), e um "?" (`HelpHint`) da tela lista todos.
- Lista em páginas usa o `Pager` (ou `PageControls`, quando as páginas vêm do banco): intervalo, "Anterior" e
  "Próxima". Passo entre meses, questões e ocorrências não é paginação de lista.
- Só pede confirmação o que não tem volta, com uma exceção: **todo "Descartar" de item confirma** (`DiscardDialog`:
  no Estudar, nos Itens, na Revisão e em lote), porque um toque por engano é fácil, mesmo o item podendo ser restaurado.
  "Limpar a página" (tem desfazer) age na hora; apagar, esquecer um aparelho, remover um livro ou uma chave, limpar o
  histórico e substituir dados perguntam antes.
- Todo botão destrutivo é um `DangerButton`, o que abre a confirmação e o que confirma; num menu, é o `MenuAction`
  destrutivo.
- Vocabulário: **Apagar** destrói o dado (nunca "Excluir"); **Remover** tira de um lugar, e a coisa continua em outro;
  **Descartar** é para itens, que se restauram. "Esquecer" é só para aparelho pareado.
- "Fechar" é sempre um `TextButton`. Num rodapé, a ação destrutiva fica isolada à esquerda (`DialogFooter`).
- Enter (e "concluído" no teclado de toque) confirma um diálogo ou uma linha de um só campo (`onConfirm` do
  `OutlinedTextField`). Não confirma o que destrói, e nunca vale para texto que vai ao modelo, que é uma caixa de
  várias linhas (M-17).
- Um menu de **escolhas** nunca é aberto por um botão: é um `SelectBox`. Um menu de **ações** é um `ActionMenu`.
- Numa linha de tabela ficam à vista no máximo duas ou três ações, as do dia a dia; as demais vão para o `ActionMenu`.
- Um campo ao lado de um botão tem de ficar alinhado com ele: busca usa só o `placeholder`; campo com rótulo alinha a
  linha pela base.
- Comparar "antes" e "proposta" é um bloco para cada um, com nome em `Pill` e um traço da cor (`danger` e `success`).

## Rótulos em qualquer escala

Vale para as três letras do app, o tamanho de fonte e de exibição do sistema e qualquer largura de janela.

- Uma palavra de um rótulo de botão ou segmento nunca quebra ao meio; `ui/controls` garante isso (`wholeWords`).
- Sem espaço para uma linha, quem cede é o entorno: o botão cresce, a coluna de texto encolhe, o rodapé e os segmentos
  passam para a linha de baixo. Um rótulo com várias palavras pode quebrar entre elas; rótulo de ação não usa
  reticências. Reticências ficam para nomes e conteúdo (título de um livro, valor de um `SelectBox`).
- Botão não tem largura nem altura fixa. Largura que contém texto usa `withLetters()`, e altura mínima usa `heightIn`.

## Tabelas

- Cada coluna diz a largura de que precisa, se cresce com o espaço que sobra e se é **principal**.
- Quando as colunas não cabem, as secundárias saem do cabeçalho, da última para a primeira, e passam a abrir embaixo
  da linha tocada. Uma tabela nunca rola para o lado: nada fica escondido fora da vista.
- São principais o que identifica a linha, o que se compara com mais frequência e as ações dela.
- Números vão à direita, com algarismos de mesma largura.
- Uma taxa (acerto, parte do tempo) é uma barra com o número ao lado, numa linha só (`MeterValue`; o acerto usa
  `accuracyColumn`). Na linha empilhada ela ocupa a largura toda, depois do nome da coluna (`wide`).
- Quando a linha é uma coisa que se edita ou abre, tocar na linha faz isso; as colunas escondidas abrem pela seta.
  As demais ações da linha ficam no "Mais".
- As larguras das colunas crescem junto com a letra escolhida.
- A coluna dos botões da linha é uma `actionColumn`: ela nunca é mais estreita que o botão escrito em uma linha; se
  faltar espaço, cedem as colunas que crescem ou saem as secundárias.
- Texto corrido em tabela nunca se espreme: abaixo de 600 dp, quando as colunas principais não cabem, a linha vira duas
  camadas, o texto que a identifica em cima e as demais colunas embaixo, sem cabeçalho e com o nome antes de cada
  número. Nos Itens, o texto tem no máximo duas linhas, com reticências, e o "Editar" passa para dentro do "Mais".

## Ordem por nome

Toda lista ordenada por nome ou título usa a ordem natural do `core` (`NaturalKey`, `NaturalOrder`, `sortedByName`):
números contam pelo valor ("2." antes de "10.", "Capítulo 2" antes de "Capítulo 10", "1" antes de "01"), quem começa
com número vem antes de quem começa com letra, e maiúsculas e acentos não contam. Não ordene nomes com `lowercase()`,
`sorted()` ou só com o `ORDER BY` do banco: o SQL pode entregar as linhas, mas a ordem que se vê é a do comparador.
A ordem manual (fila, raias, cards, marcadores) e as ordens por data não mudam.

## Seleção em lote

Listas em cartões com capa entram num modo ("Selecionar" mostra as caixas); tabelas e a Revisão têm as caixas sempre.
As duas usam a mesma `BulkBar`, logo acima da lista, na mesma ordem: "N selecionados", as ações (a destrutiva escrita em
`danger`), "Selecionar a página" (só em lista paginada com mais de uma página), "Selecionar todos" (tudo que o filtro e a
busca deixam passar) e "Cancelar seleção". Com as caixas sempre à vista e nada marcado, ficam só as formas de marcar.
Ações com o mesmo efeito têm o mesmo nome e a mesma ordem em toda lista: "Atribuir tópico…", "Remover tópico",
"Aprovar", "Restaurar", "Descartar"; nos materiais, "Tags…" e "Apagar".

## Moldura

- **Menu lateral** (a partir de 840 dp): cor `frame`, 216 de largura, recolhível para ícones. O ícone do app tem 52
  (40 recolhido); o workspace recolhido é um sinal de troca, nunca a primeira letra do nome. A entrada atual é
  elevada e marcada com um traço na cor de destaque.
- **Abas:** no topo, como as de um editor; a atual tem a cor da tela.
- **Barra de status:** versão, provedor, cronômetro, sincronização, tema e "Ir para".
- **Sincronização na barra** (`SyncIndicatorButton`): só ícone, como o botão do tema (lua ou sol), com um desenho por estado: desligada ou sem pareamento
  (setas riscadas), sem aparelho (lupa), em dia (nuvem com marca), sincronizando (setas girando, `info`), concluída
  (marca, `success`, por 3 s), atenção (triângulo, `danger`) e pausada (`warning`). Só gira enquanto há dados em
  andamento. Abaixo de 840 dp não há barra: a sincronização fica em Configurações → Dispositivos.
- **PDFs abertos:** dentro do leitor, o cabeçalho é uma faixa na cor `frame` com "‹ Voltar", as abas dos PDFs
  (iguais às de um editor; abaixo de 600 dp só o título), um "+" logo depois delas (fica à vista quando as abas deslizam), o botão
  "Abertos (n)" e o menu "Mais" do PDF. O "+" (Ctrl+T no PC) e o item "+ Abrir outro PDF" no topo de "Abertos"
  abrem o seletor (`PdfPickerHost`): diálogo com busca e lista em grupos (Recentes, materiais, livros). Fora do leitor,
  enquanto houver PDF aberto, "Abertos (n)" fica no canto superior direito de toda tela (`PdfMenu`, `SectionRow`).
- **Abaixo de 840 dp:** abas embaixo no lugar do menu, sem barra de status.
- **Colunas numa tela:** pela largura do conteúdo, não da janela. A partir de 840 dp (`WIDE_LAYOUT`), blocos que se
  preenchem juntos vão lado a lado; no Gerar, a partir de 1320 dp as gerações recentes ganham uma coluna própria à direita,
  e o custo e o botão ficam fora da área que rola. Abaixo disso, uma coluna só.
- **Modo leitura:** o botão "Modo leitura" do leitor (ou F no PC) tira tudo o que é do app e deixa as páginas, com
  uma etiqueta "página / total" no canto de baixo. Tocar ou clicar nas páginas sem arrastar mostra uma barra flutuante
  na cor `frame` com "‹ Sair do modo leitura", o nome do documento (uma linha, cortado com reticências e inteiro na dica), os tempos de leitura, a página, "Abertos (n)" e "Foco". O **modo foco** é o modo leitura com a
  tela toda (sem as barras do Android; janela em tela cheia no PC). Esc e o voltar do Android saem dos dois antes de
  fechar o leitor. Nada disso é lembrado.

## Telas de estudar

Cards e Questões têm a mesma montagem (`StudyScaffold`) em todo tamanho:

- **"Filtros ▾ / ▴"**, ao lado do título, mostra e esconde os filtros e os ajustes da fila. Fechado, ficam o título,
  "Novo item" e uma linha com o que está ativo ("Todos · como nos ajustes"). A escolha é do aparelho; antes dela,
  começa fechado quando a janela tem menos de 600 dp de largura ou de altura.
- **Responder e avaliar** ("Mostrar resposta", as quatro notas, "Anterior", "Pular", "Responder", "Próxima") vêm logo
  abaixo do conteúdo enquanto ele cabe e ficam presos no pé da tela quando não cabe. "Desfazer", "Editar" e
  "Descartar" ficam junto do card ou da questão, na área que rola.
- **O próximo card ou questão** aparece sem rolar: se não estiver inteiro à vista, a tela vai para o começo dele.

## PC e Android

| Elemento | PC | Tablet deitado | Tablet em pé ou tela estreita |
|---|---|---|---|
| Controles | 30 | 48 | 48 |
| Menu | Lateral | Lateral, recolhível | Abas embaixo |
| Painel lateral de uma tela | Fixo | Fixo, com botão para esconder | Gaveta sobre o conteúdo |
| Tabelas | As colunas que couberem | As colunas que couberem | As principais; o resto abre sob a linha; no celular, linha em duas camadas |
| Barra de status | Visível | Visível | Oculta; o cronômetro vai para o topo |
| Dicas de teclado | Sim | Não | Não |

A tabela e o painel lateral se adaptam sozinhos ao espaço; nenhuma tela cria a sua própria versão.

## Barras de ferramentas

Os controles vêm em grupos que não se quebram (no leitor: painel, página, zoom, modo de leitura e busca), separados
por um espaço maior. Todos têm a mesma altura, e um campo curto não carrega texto dentro dele: "de 154" fica ao lado.

## Plano com muitos assuntos

- A faixa da fila, recolhida, é uma linha só, da altura de um botão (48 no toque): o assunto atual com reticências,
  "Desfazer" quando há, "Avançar" e "▾". A partir de 600 dp a linha mostra também o "depois: …".
- A fila do topo é uma única fileira, que rola para o lado quando não cabe, esmaecida no lado que tem mais; abre com o
  assunto atual no meio, o seguinte com borda tracejada. No PC a roda do mouse a rola e as setas andam entre os assuntos.
- Assuntos (Ciclo), raias (quadro) e estados (Tarefas) recolhem pelo cabeçalho, e o aparelho lembra. Uma raia ou estado
  recolhido continua recebendo o card arrastado, que vai para o fim.
- A busca (nome de assunto ou tarefa, ID, `#tag`, marcador; sem acentos) e os filtros valem no Ciclo, em Tarefas e no
  quadro, são os mesmos nas três telas, e a busca mostra aberto o que acha. O quadro não tem Assunto, Coleção nem Raia,
  que ele já separa, e a contagem da raia é a das tarefas à vista. Abaixo de 600 dp os filtros ficam atrás de
  "Filtros".
- "Ordenar" (manual, prazo mais próximo ou mais distante, mais recentes, mais antigos, nome de A a Z ou de Z a A)
  fica com os filtros, vale nas três telas e "Limpar filtros" não o muda. O nome segue a ordem natural (`NaturalKey`).
  Sem prazo vai para o fim; no empate vale a ordem manual. Fora do "Manual", arrastar só muda o card de raia ou de
  estado. Numa tela estreita, a ordem em uso aparece mesmo com os filtros fechados.
- Toda ordem que a pessoa escolhe numa lista (Plano, Materiais, Acervo) fica guardada no aparelho, sem sincronizar, e
  volta ao reabrir o app; um valor guardado que deixou de existir cai no padrão.

## Largura das raias do quadro

As raias ficam lado a lado e dividem a largura da janela, de 260 a 440dp cada. Quando nem com 260dp cabem, o quadro
rola na horizontal (no PC, com barra embaixo), sem espremer nem quebrar de linha. Abaixo de 560dp ficam empilhadas, na
largura da tela. Com um card na mão, o quadro também rola sozinho perto das bordas laterais.

## Arrastar no quadro do plano

Mouse e caneta arrastam um card ao movê-lo; o dedo rola o quadro e só arrasta depois de um toque longo, com vibração.
O card na mão segue o ponteiro, um pouco maior, inclinado e com sombra; a raia sob ele ganha a borda `accent` e um
espaço tracejado do tamanho do card se abre onde ele vai cair. A área de soltar de uma raia desce até o fim da raia
mais alta da mesma linha. Ao soltar, ele assenta no espaço em 200 ms; fora de uma
raia, ou com o gesto cancelado, volta ao lugar. Perto do topo ou do fim, o quadro rola sozinho. O botão "Mover para"
continua em todo card.

Na aba Tarefas, as colunas são os estados e cada card pertence a um assunto: soltar numa coluna leva a tarefa para a
primeira raia daquele estado no assunto dela; a coluna sem raia correspondente não recebe o card. O espaço se abre onde
o card vai aparecer, já que a ordem ali vem dos assuntos e raias. Em largura menor que 720 dp as colunas viram uma lista
e só "Mover para" move.

## ID dos cards do quadro

O ID vem entre colchetes antes do título (`[PORT-12] Título`), na cor `muted`, com a mesma letra do título (`CardTitle`
e `cardTitle`). Vale no cartão, na tarefa pai citada e no título do diálogo; nas listas de escolha vai como texto junto
do nome. O prefixo se define no cabeçalho do quadro ("Definir prefixo" ou "Prefixo: PORT").

## Anotar no leitor

O leitor abre em **Navegar**: dedo e caneta rolam e selecionam segurando; o mouse seleciona texto. O botão "Escrever"
(tecla A), preenchido enquanto a escrita está ligada, entra na **escrita**: caneta e mouse desenham, o dedo só rola e dá
zoom. Os botões da anotação ficam numa barra flutuante vertical, na cor `frame`, à direita das páginas (quebra em mais
colunas quando não cabe na altura); no modo leitura ela tem também o botão de ligar e desligar a escrita, e só ele com a
escrita desligada. Com a escrita desligada, esse botão aparece e some junto com a barra flutuante do modo leitura; com ela
ligada, a barra de anotação fica sempre à vista. A ferramenta em uso é preenchida com `accent`; os ícones são desenhados (`InkIcon`), porque muitas
fontes não têm os caracteres. O painel de cor e traço abre ao lado da barra. O botão da caneta, a ponta de borracha e o
botão direito do mouse apagam enquanto pressionados. As cores de tinta (`theme/InkColors`) são conteúdo da página: não
mudam com o tema.

## Seleção de texto no leitor

Arrastar sobre as páginas seleciona texto, sem botão nem modo. O realce usa a cor `accent` com transparência, uma
faixa por linha e por página. Junto ao fim da seleção fica uma barra flutuante, na cor `frame`, com a contagem de
caracteres e o intervalo de páginas (ou "área" no retângulo de Alt + arrastar) e as ações Copiar, Criar card do trecho,
Gerar com o modelo, Recortar imagem e Fechar. Ela não cobre o fim da seleção, fica dentro da área das páginas e some
com Esc ou ao clicar fora. Os gestos e teclas ficam num ícone "?" discreto na faixa de baixo, que os lista em grupos ao passar o mouse
(`HelpHint`); a faixa só mostra a página. Num livro do Acervo a barra só tem Copiar e Fechar.

## Como o padrão é mantido

- `scripts/check-ui-style.sh` (no pre-commit, no `make check` e no CI) falha se uma tela importar um controle do
  Material que o app substitui, ou escrever uma cor fora do tema.
- Componente novo entra em `controls` e ganha uma linha neste guia.
- Mudança de padrão começa por este guia.

## Ao criar ou mudar uma tela

- [ ] Usa só os controles de `controls` e as cores do tema.
- [ ] Tem no máximo uma ação principal por área.
- [ ] Lista com mais de um atributo por linha é uma tabela.
- [ ] Funciona abaixo de 840 dp e com a letra Grande.
- [ ] Foi vista nos dois temas.
