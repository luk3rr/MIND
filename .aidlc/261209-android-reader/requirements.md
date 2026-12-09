# Leitor de PDF no Android — requisitos

## Original request

Leitor de PDF no Android para os materiais, o mais próximo possível do leitor do desktop (zoom com os dedos, rolagem contínua ou por página, progresso e modo lembrados, painel de páginas e índice, busca, seleção e cópia de texto), adaptado a toque. Deve servir depois aos livros do Acervo, com centenas de MB, sem carregar o arquivo inteiro na memória. Material sem original no aparelho mostra o estado e oferece baixar. O botão voltar do Android fecha o leitor e as barras do sistema são respeitadas. Tablet em paisagem, com caneta; anotação à caneta não faz parte (BL-19).

## Contexto

O leitor do desktop já é Compose compartilhado (`ui/app/Reader*`); no Android ele só não aparecia porque não há implementação da porta `PdfDocuments`.

## Decisões do dono (2026-12-09)

- D-1: motor PDFium (`io.legere:pdfiumandroid`, Apache-2.0).
- D-2: a barra de seleção oferece tudo do PC: copiar, criar card, gerar com o modelo e recortar imagem.
- D-3: no modo por página, deslizar para o lado vira a página; pinça dá zoom e dois toques ajustam à largura.
- D-4: toque longo seleciona a palavra, com alças; a caneta arrasta e seleciona direto; o dedo rola.
- D-5: o leitor mantém o menu lateral, que pode ser recolhido como no PC (layout A do mockup).
- D-6: mockup, requisitos, exclusões e plano aprovados.

## Funcionais

- FR-1: "Ler" aparece nos materiais PDF da Biblioteca, e os "Ver no PDF" existentes abrem o leitor.
- FR-2: páginas, índice, busca, trecho citado, progresso, zoom e modo de leitura como no desktop.
- FR-3: pinça (50% a 300%) em torno dos dedos e dois toques para ajustar à largura.
- FR-4: no modo por página, deslizar vira a página quando ela cabe na largura.
- FR-5: toque longo seleciona a palavra e as alças ajustam; a caneta seleciona arrastando.
- FR-6: toque longo fora do texto e arrasto marcam uma área para recortar (o Alt + arrastar do PC).
- FR-7: original que não chegou mostra o estado e permite baixar (diálogo que já existe).
- FR-8: voltar fecha o painel sobreposto, depois a seleção, depois o leitor.

## Não funcionais

- NFR-1: o arquivo é lido por partes (descritor de arquivo), nunca inteiro na memória.
- NFR-2: sem mudança no banco nem no protocolo de sincronização.
- NFR-3: dependência nova com licença compatível com a AGPL-3.0, listada em `LICENSES.md`.

## Fora do escopo

Tinta e anotação (BL-19), Acervo no Android, reconhecimento de texto em página escaneada, "Nova janela", "Abrir no sistema", APK por arquitetura (BL-66).
