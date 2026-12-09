# Leitor de PDF no Android — design

## Componentes

```mermaid
flowchart LR
    UI["ui: ReaderScreen (compartilhado) + gestos de toque"] --> Core["core: ReaderService / PdfReading"]
    Core --> Port["porta PdfDocuments"]
    Port --> PdfBox["desktopMain: PdfBoxDocuments"]
    Port --> Pdfium["androidMain: PdfiumDocuments"]
    Pdfium --> Fd["ParcelFileDescriptor (leitura por partes)"]
```

## ADRs

- ADR-1: PDFium atrás da porta `PdfDocuments`; o núcleo e o leitor não mudam de contrato. O arquivo é aberto por descritor; poucos documentos ficam abertos e uma chamada roda por vez (como no PdfBox).
- ADR-2: as caixas dos caracteres são convertidas do sistema do PDF (origem embaixo, sem rotação) para pontos da página vista (origem em cima), pela própria conversão do PDFium.
- ADR-3: os gestos de toque ficam no código compartilhado, separados pelo tipo de ponteiro (dedo ou caneta); o mouse continua como antes. Assim são testados nos testes de interface do desktop.
- ADR-4: durante a pinça as páginas só são ampliadas na tela; o zoom é aplicado (e redesenhado) ao soltar.

## Units

| Unit | Entrega | Depende de |
|---|---|---|
| UNIT-1 | Motor PDFium: páginas, índice, texto, desenho e recorte, com testes instrumentados | - |
| UNIT-2 | Toque: pinça, dois toques, deslizar, toque longo com alças, caneta, área | UNIT-1 |
| UNIT-3 | Voltar, textos de toque, licenças, prova no AVD e fechamento | UNIT-2 |
