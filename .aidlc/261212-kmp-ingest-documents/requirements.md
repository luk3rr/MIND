# Requisitos — kmp-ingest-documents

## Original request
Seguir até poder aposentar o TypeScript. Sétima fatia: importar PDF e Word (área 2 da matriz; decisão M-26).

## Intenção e medidas
| ID | Medida | Como se verifica |
|---|---|---|
| IT-1 | `material:import` de `.docx` e `.pdf` cria os mesmos materiais, trechos, avisos, tarefas e recusas que o TypeScript nos arquivos de teste | cenário gravado com os handlers reais e repetido no Kotlin |
| IT-2 | A reconstrução de parágrafos é a mesma | vetores de `documents/reflow.json` |
| IT-3 | A Biblioteca oferece os formatos que o aparelho lê | testes de tela e aprovação visual |

## Requisitos
- FR-1: PDF sem texto é recusado com `OCR_UNAVAILABLE` até a intent do OCR.
- FR-2: no Android só o Word é lido (M-27).
- NFR-1: dependência nova só o PDFBox (Apache-2.0).
- NFR-2: XML com `DOCTYPE` é recusado.

## Diferenças aceitas
- No Word, quebras de linha e parágrafos de uma mesma célula viram espaço (o TypeScript cola as palavras).
- O texto e os parágrafos de PDFs complexos vêm do PDFBox e podem diferir do MuPDF.
