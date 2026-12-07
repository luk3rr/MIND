# Requirements — acervo-refinements

## Original request

(Reescrita, M-19.) Quatro ajustes no Acervo depois do uso: barra de rolagem visível e arrastável na grade de livros,
com um botão de voltar ao topo quando a grade não está no topo; renomear livros; marcar livros como ocultos, que somem
da lista por padrão e podem ser filtrados para serem achados; busca também pelo nome do autor.

## Contexto

- Segue a intent 261207-book-library (BL-61). Registrado como BL-64.
- Perfil express sem operações: 2.3 Requirements (gate), 3.5 Code, 3.6 Build and test. Só desktop, como o Acervo.

## Decisões do dono (2026-12-07)

| ID | Decisão |
|---|---|
| D-1 | Nova intent curta, um commit por mudança |
| D-2 | O nome dado pela pessoa vence: o reescaneamento (nem com o PDF editado) nunca o troca; o menu tem "Voltar ao nome original" |
| D-3 | Filtro de ocultos por `SelectBox` "Mostrar: Visíveis / Ocultos / Todos", padrão Visíveis, lembrado no aparelho; cartão oculto com etiqueta "Oculto"; menu "Ocultar da biblioteca" / "Mostrar na biblioteca" |
| D-4 | Autor vindo do Calibre (`dc:creator` do `metadata.opf`), senão do campo Autor do PDF; aparece sob o título no cartão e nos detalhes; a busca acha por título ou autor |

## Requisitos funcionais

| ID | Requisito | Critério de aceite |
|---|---|---|
| FR-1 | A grade do Acervo mostra uma barra de rolagem vertical que se clica e arrasta; um botão "Voltar ao topo" aparece quando a grade não está no topo e some no topo | Teste de tela: o botão só aparece depois de rolar e leva a grade ao primeiro livro |
| FR-2 | "Renomear…" no menu do cartão abre um diálogo com o nome atual; salvar grava o nome escolhido, que passa a valer no cartão, na busca, na ordem e no leitor; nome vazio é recusado | Teste de serviço e de tela |
| FR-3 | O nome escolhido sobrevive a reescaneamento, a arquivo movido e a arquivo editado; "Voltar ao nome original" (só em livro renomeado) devolve o nome vindo de Calibre, PDF ou arquivo | Teste de serviço com PDF editado |
| FR-4 | "Ocultar da biblioteca" marca o livro como oculto; por padrão a tela mostra só os visíveis; "Mostrar: Ocultos" lista só os ocultos e "Todos" lista todos; "Mostrar na biblioteca" desfaz; a escolha fica no aparelho; o cabeçalho conta os ocultos | Teste de tela e de serviço |
| FR-5 | O autor é lido do Calibre e, sem ele, dos metadados do PDF, ao ler um livro novo ou editado; livros já catalogados ganham o autor no próximo reescaneamento sem desenhar a capa de novo | Teste de serviço e de varredura |
| FR-6 | A busca acha pelas palavras do título ou do autor (sem diferenciar maiúsculas e acentos); o cartão mostra o autor sob o título | Teste de tela e da função de busca |
| FR-7 | Renomear e ocultar ficam desativados em só leitura | Teste de tela |

## Requisitos não funcionais

| ID | Requisito |
|---|---|
| NFR-1 | Migração `0001` do `acervo.db` com teste (banco da versão anterior migra mantendo livros e progresso); banco mais novo segue recusado |
| NFR-2 | Nome escolhido, oculto e autor ficam na linha `book`, que viaja (prontos para a sincronização futura) |
| NFR-3 | `make quality`, testes `core`, `data` e `ui` desktop, `check-ui-style` e CI verde |
