# Tasks — multi-import

Verification command: `make quality && ./gradlew :core:desktopTest :data:desktopTest :ui:desktopTest`; prova no app
empacotado do desktop; teste no AVD `tablet` se der; `make check` no fim. Um commit de código e um de documentos, cada
um autorizado pelo dono.

## UNIT-1 — importar vários arquivos
- [x] T-1.1 Núcleo: `storedName`; `PickedItem`, `MultiFileChooser`, `BibliotecaModel.addFiles` (repetidos, série,
  resumo), com testes que falham sem a mudança (FR-2, FR-4 a FR-6, NFR-1)
- [x] T-1.2 Tela: botão "Adicionar arquivos", diálogo de repetidos, aviso de andamento e resumo; mockup refinado (FR-1,
  FR-4, FR-5)
- [x] T-1.3 PC: seletor múltiplo e arrastar arquivos/pasta (`droppedItems`), com teste de expansão de pastas (FR-1,
  FR-3)
- [x] T-1.4 Android: `GetMultipleContents` (FR-1)
- [x] T-1.5 Testes de interface e capturas nos dois temas; prova no app empacotado; AVD; codekb, backlog, `make check`
