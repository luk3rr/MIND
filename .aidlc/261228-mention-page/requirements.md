# Requirements — mention-page

## Pedido
Nas citações `@` de livros e materiais, poder marcar também a página; "Abrir" abre já nela (item 158).

## Decisões do dono (2026-12-28)
- D-1: a página se marca digitando `:12` no fim da busca do `@`; numa menção pronta, pelo menu "Definir página…".
- D-2: abrir pela menção só muda a posição salva se a pessoa folhear a partir da página aberta.
- D-3: a página fica numa marca ao lado do link, não na URL (o app anterior mostraria a menção como quebrada).

## Requisitos funcionais
- FR-1 Livros do Acervo e materiais PDF aceitam página (opcional); os demais alvos ignoram o `:12`.
- FR-2 A lista mostra "p. N" nas linhas que aceitam página; número além do total vira a última.
- FR-3 A menção aparece como `@Título · p. 12`; menções sem página continuam iguais.
- FR-4 "Abrir" e "Abrir em nova janela" vão à página, também com o PDF já aberto. Página além do documento: abre a
  última e avisa.
- FR-5 MCP: `search_link_targets` e `add_plan_task_links` aceitam `page`; respostas de tarefa dizem a página.

## Não funcionais
- NFR-1 Sem mudança de banco nem do protocolo de sincronização (8).
- NFR-2 O app anterior continua abrindo a menção (sem a página).
- NFR-3 PC, tablet (teclado virtual: a lista não cobre o teclado) e celular.
