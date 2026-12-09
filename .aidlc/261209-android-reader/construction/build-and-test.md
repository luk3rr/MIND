# Leitor de PDF no Android — build e testes

## Provas (2026-12-09, AVD `tablet`, Android 15)

| O que | Como | Resultado |
|---|---|---|
| Motor: texto e posição, índice, página girada e recortada, desenho de página e de área, arquivo inválido e com senha, arquivo de 700 MB | `PdfiumDocumentsTest` (instrumentado) | 6 de 6 |
| Gestos de dedo e caneta | `ReaderTouchTest` (interface, desktop) | 11 de 11 |
| App real: abrir da Biblioteca, toque longo, caneta, pinça, dois toques, rolagem, virar página, voltar, original que não chegou | `PdfReaderTest` (instrumentado) | passa; primeira página em 0,6 a 0,8 s (PDF fictício de 40 páginas) |
| Demais testes do app | `connectedDebugAndroidTest` | todos passam |
| Demais testes de `data` no AVD | `connectedAndroidDeviceTest` | só `AndroidSampleTest` falha (4 de 7), já conhecido (BL-70) |
| APK de release | `assembleRelease`, sem assinatura | 81 MB (62 MB na v1.3.0) |

## Defeito achado e corrigido

Movimentos da caneta que esperavam na fila antes de a seleção começar rodavam depois dela e apagavam o trecho já lido. A seleção agora só é substituída quando muda.

## Não provado

- Tablet real: toque, caneta (rejeição de palma, latência) e fluidez.
- PDFs reais grandes: memória e tempo de busca em centenas de páginas; o teste de 700 MB prova a leitura por partes, não um livro de verdade.
- Original recebido por sincronização e aberto no tablet (a sincronização dos arquivos foi provada na intent anterior).
- Acima de cerca de 200% de zoom o texto perde nitidez no tablet (teto de 4 pixels por ponto, o mesmo do PC).
