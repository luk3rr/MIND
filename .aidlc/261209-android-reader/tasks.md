# Leitor de PDF no Android — tarefas

Verificação por unit: `make quality && ./gradlew :core:desktopTest :data:desktopTest :ui:desktopTest`; no AVD `tablet`, os testes instrumentados afetados; `make check` no fim.

## UNIT-1 Motor
- [x] T-1.1 Dependência PDFium em `data` (androidMain)
- [x] T-1.2 `PdfiumDocuments` e ligação em `pdfDocuments`
- [x] T-1.3 Testes instrumentados (texto, índice, rotação e recorte, arquivo inválido)

## UNIT-2 Toque
- [x] T-2.1 Pinça e dois toques
- [x] T-2.2 Deslizar no modo por página
- [x] T-2.3 Toque longo, alças, caneta e área
- [x] T-2.4 Testes de interface dos gestos

## UNIT-3 Fechamento
- [x] T-3.1 Voltar e textos sem teclado
- [x] T-3.2 `LICENSES.md`, backlog e prova no AVD (inclui arquivo grande)
