# AI-DLC State — multi-import

- Intent: 261220-multi-import
- Status: COMPLETE (código pronto e provado; falta autorização do commit, push e CI)
- Profile: custom (curta)   Depth: Minimal   Tests: Standard
- Project type: brownfield   Repos: MIND
- Switches: collaborators=off reviewers=off plan_approval=on walking_skeleton=off autonomy=gated iteration=unit-major
- Verification command: `make quality && ./gradlew :core:desktopTest :data:desktopTest :ui:desktopTest`; prova no app empacotado; `make check` no fim
- Language: chat=pt-BR files=pt-BR
- Current: construção e provas feitas em 2026-12-20; aguardando commit autorizado, push e CI   Updated: 2026-12-20
- Base: origin/main 9dfa772

## Route
- [x] 1.1 Intent capture
- [x] 1.4 Scope
- [x] 1.6 Mockups
- [x] 2.3 Requirements
- [x] 2.9 Delivery planning
- [x] 3.5 Code generation
- [x] 3.6 Build and test

## Provas (2026-12-20)
- `make quality` limpo; `make check` verde (inclui `koverVerify` e o APK de depuração); `:core`, `:data` e `:ui` desktopTest verdes.
- Testes novos: `MultiImportTest` (9) e `DroppedTreeTest` (5) em `ui`, `theStoredNameOf…` em `core`. Eles usam APIs novas, então
  não compilam sem a mudança; o teste antigo do arquivo único passou a exigir o aviso de falhas (`library-add-failures`).
- App empacotado do desktop (`createDistributable`, num display virtual Xvfb, dados temporários): 4 PDFs marcados de uma vez no
  seletor do sistema entraram como "Pronto"; os mesmos 4 mais um novo abriram o diálogo de repetidos e "Pular repetidos"
  adicionou só o novo ("4 pulados por já existirem").
- AVD `tablet` (APK de depuração): 3 `.md` e 1 `.pdf` marcados juntos no seletor do Android; 3 entraram e o PDF foi listado como
  recusado.
- Não provado: soltar arquivos ou pasta na janela do PC (só `droppedTree` testado; o gesto de arrastar entre aplicativos não
  se automatiza aqui) e o tablet real.

## Achado
- No Android o núcleo não lê PDF como material (só Word, Markdown e texto); o rótulo do botão no tablet já diz isso. Importar
  PDF no tablet precisa de leitor de PDF no `data` do Android (PDFium já existe para o leitor): possível novo item de backlog.
