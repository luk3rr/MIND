# Build e testes — acervo-android

## Provas automáticas

| Requisitos | Teste |
|---|---|
| FR-1, FR-3, FR-9 | `AcervoExchangeTest` (três aparelhos, fusão aleatória, 5.000 livros), `AcervoCopiesTest`, `AcervoSyncTest` |
| FR-2, FR-5, FR-6, FR-7, FR-8, FR-11 | `AcervoSyncTest` (dois e três aparelhos reais com TLS, bancos e arquivos temporários: pedido, retomada, outro desligado, remoções, junção) |
| FR-4, FR-10, FR-12 | `AcervoCopiesTest`, `FolderBookFilesTest` |
| FR-14, FR-17 | `BookCopiesScreenTest`, `AcervoScreenTest`, capturas `acervo-6-tablet` nos dois temas |
| FR-16 | `SyncVectorsTest` (protocolo 6) |

## Prova no AVD `tablet` (2026-12-10)

PC: processo de teste temporário (não commitado) com pasta fictícia, um PDF sintético de 297.903.374 bytes e um
pequeno. Nada real foi usado.

| Passo | Resultado |
|---|---|
| Parear e sincronizar | Catálogo com capas no tablet |
| Pedir o livro grande | Progresso no cartão; `KEEP_SCREEN_ON` ativo durante o download e solto depois |
| Matar o app no meio (126 MB) e reabrir | Retomou da parte; SHA-256 final igual ao do PC |
| Abrir no leitor, ir à página 7 | Leitor abriu o livro; o PC recebeu a página 7 e o aparelho que tem o arquivo |
| "Adicionar PDF" | Entrou no catálogo; o PC pediu e recebeu em `MIND/`, bytes iguais |
| Remover deste aparelho | Cópia apagada, livro, progresso e arquivo do PC mantidos |
| Pedir com o PC desligado | Cartão "Esperando PC de teste" |

Não provado no AVD: a chegada do pedido pendente depois de o PC voltar. O emulador não recebe o anúncio de rede, e o
`adb forward` usado para o PC alcançar o tablet fez o tablet gravar `127.0.0.1` como endereço do PC (conferido em
`sync/state.json`). O caso está coberto em `AcervoSyncTest`.

Não provado: tablet real e um livro real.

## Desvios do mockup

- O cartão diz "Em <aparelho>" (o nome do aparelho não tem gênero conhecido), não "No <aparelho>".
- "Mostrar" tem Visíveis, Neste aparelho, Ocultos e Todos.
