# Requisitos — kmp-ocr

## Original request
Seguir até poder aposentar o TypeScript. Nona fatia: OCR de PDF escaneado com o Tesseract embutido (M-26, M-28).

## Intenção e medidas
| ID | Medida | Como se verifica |
|---|---|---|
| IT-1 | Um PDF escaneado vira material com o texto reconhecido e a confiança | teste com o Tesseract real sobre `fixtures/pdfs/scanned.pdf` |
| IT-2 | As regras em volta do motor (páginas enviadas, média, recusas) são as do TypeScript | testes com um motor roteirizado |

## Requisitos
- FR-1: nada a instalar e nenhuma rede.
- NFR-1: só no desktop (M-27); bibliotecas nativas do sistema que gera o instalador.
