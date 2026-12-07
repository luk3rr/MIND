# Build and test — book-library

## Verificação por unit

`make quality && ./gradlew :core:desktopTest :data:desktopTest :ui:desktopTest`, verde em cada unit (UNIT-1 a UNIT-5),
e CI verde na `main` depois de cada commit empurrado.

## Medição com um PDF real grande (T-6.2, NFR-1)

Feita localmente, só leitura, com um livro escaneado do acervo do dono (o arquivo não é citado aqui e nunca entra em
teste ou CI). Tamanho e data do arquivo e o começo do SHA-256 foram conferidos antes e depois: o arquivo ficou igual.

| Medida | Valor |
|---|---|
| Tamanho do PDF | 285 MB (858 páginas) |
| Heap máximo do processo (`-Xmx`) | 96 MB e 256 MB |
| Abrir e ler o tamanho das 858 páginas | 0,20 a 0,23 s |
| Desenhar a página 1 (escala 0,5) | 0,26 a 0,29 s |
| Uso de heap no pico | 89 a 96 MB (o coletor usa o que tiver; com 96 MB o processo termina normalmente) |
| Título do PDF lido | sim |

Conclusão: o PDF abre e desenha com memória menor que um terço do seu tamanho, sem depender do tamanho do arquivo,
como o teste automatizado com PDF sintético de 256 MB e processo filho de 96 MB já mostrava (`LargePdfTest`).

O que não foi medido: a varredura de uma pasta real inteira (o teste de 5 000 PDFs fictícios cobre o custo da
comparação) e o uso em Windows.
