# Design — kmp-reader

- As regras ficam no `core` (`reader/`): resolução do material, limites de pixels, cache de 12 páginas, busca sem acentos, localização do trecho (inteiro, ou as 12, 6 ou 3 primeiras palavras), posição em `meta` e recorte a 200 dpi.
- O motor de PDF é a interface `PdfDocuments` (tamanhos, caracteres com caixas, desenho de uma área). No desktop é o PDFBox (M-26), com até 3 documentos abertos, carregados dos bytes.
- Paridade: o PDFBox e o mupdf desenham diferente, então `fixtures/parity/reader/` guarda tamanhos, textos, páginas dos achados, mensagens e linhas de `meta`; as caixas são comparadas com folga de 2 pt na horizontal e 4 pt na vertical.
