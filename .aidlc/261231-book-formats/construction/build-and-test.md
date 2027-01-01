# Build and test — book-formats (2026-12-31)

## Comando aprovado

`make quality && make check`: passou em cada Unit antes do push. O CI (Linux, Windows e Android) roda a cada push na
`main`.

## Requisito → prova

| Requisito | Prova |
| --- | --- |
| FR-1 a FR-7, NFR-6, NFR-7 | testes de varredura, migração, troca e sincronização (UNIT-1) |
| FR-8 a FR-14, FR-18 | `MuPdfDocumentsTest`, `AcervoFlowingTest`, `FlowingReaderTest`, app real em tela virtual |
| FR-8 e FR-11 em telefone e tablet | `ReaderPhoneTest` e emulador nas duas larguras |
| FR-15 | `MuPdfDocumentsTest` (MOBI) e teste no emulador |
| FR-16 | `BookFormatsTest` e `AcervoScreenTest` com AZW3 |
| FR-17 | `AcervoCopiesTest`, `AcervoScreenTest`, download do EPUB no emulador pareado com um computador de teste |
| NFR-1 | CI em Linux, Windows e Android |
| NFR-2, NFR-3 | livro grande fictício nos testes do computador e do emulador |
| NFR-8 | só livros fictícios gerados nos testes |

## Segurança

Nada de um livro é executado nem buscado fora dele (teste com livro hostil); JavaScript fica fora do motor; DRM é
recusado; zip grande demais é recusado; um livro que derrubou o app não é tentado de novo.

## Falhas intermitentes conhecidas

Aborto nativo do SQLite em `:data:desktopTest` (em `sqlite3WalCheckpoint`): visto duas vezes na UNIT-5, passou ao rodar de
novo.

## Não verificado

Aparelho real (arm64), uso no Windows além do CI, livros reais do dono, MOBI real de Calibre ou Kindle, sincronização
entre dois aparelhos reais.

## Sugestões fora do escopo

- "Adicionar PDF" no celular aceitar também EPUB e MOBI.
- Capa de um MOBI solto vinda da imagem de capa do arquivo.
- O APK cresce cerca de 41 MB com o MuPDF nas quatro ABIs (o desenho estimava 21 MB): dividir por ABI.
