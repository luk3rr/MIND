# Tasks — multi-pdf

Verification command: `make quality && ./gradlew :core:desktopTest :data:desktopTest :ui:desktopTest`; teste no AVD
`tablet`; `make check` no fim. Um commit atômico por unit, cada um autorizado pelo dono.

## UNIT-1 — abertos, abas e botão
- [x] T-1.1 `OpenPdfs`: abrir, trocar, fechar, esconder; materiais e livros passam por ele (FR-1 a FR-4)
- [x] T-1.2 Cabeçalho com abas, "⋯" e botão "Abertos (n)" no leitor e nas demais telas (FR-5, FR-6, FR-9)
- [x] T-1.3 Testes de interface (estado preservado, fechar, voltar, estreito), capturas nos dois temas, guia de estilo

## UNIT-2 — lembrar e atalhos
- [x] T-2.1 Persistir e restaurar a lista por pasta de dados (FR-7)
- [x] T-2.2 Ctrl+Tab, Ctrl+Shift+Tab, Ctrl+W e ajuda (FR-8); testes

## UNIT-3 — provas e fechamento
- [x] T-3.1 AVD `tablet`: vários PDFs fictícios, um perto de 285 MB, memória medida, app reaberto (NFR-1)
- [x] T-3.2 codekb, backlog, `make check`, push, CI, proposta de release
