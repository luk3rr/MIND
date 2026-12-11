# Requisitos — open-from-reader

## Original request

Pedido do dono, reescrito (M-19): depois de usar a v1.7.0, abrir outro PDF estando no leitor é difícil. A ideia é um
botão de abrir ("+") ao lado da última aba, direto da tela de leitura. Vale no PC e no tablet.

## 1.1 Contexto

Hoje, com um só PDF aberto, a aba dele aparece (a partir de 600 dp; abaixo disso, só o título). Nem as abas nem o
"Abertos (n)" abrem outro: é preciso "‹ Voltar", ir ao Acervo ou à Biblioteca e abrir de lá.

## 1.4 Decisões do dono (2026-12-10)

| ID | Decisão |
|---|---|
| D-1 | "+" logo depois da última aba (mockup `mockups/open-another.html`) |
| D-2 | Abre um seletor com busca por texto: livros do Acervo e materiais PDF do workspace aberto, recentes primeiro |
| D-3 | Ctrl+T abre o seletor no PC |
| D-4 | O menu "Abertos (n)" ganha "+ Abrir outro PDF" (modo leitura e demais telas) |

## 2.3 Requisitos

- FR-1 (Must): o cabeçalho do leitor tem "+" depois da última aba; com muitas abas ele fica parado no fim da faixa; em
  área estreita, ao lado do título.
- FR-2 (Must): o seletor lista os livros do Acervo que abrem neste aparelho (sem os ocultos) e os materiais PDF do
  workspace aberto que estão neste aparelho; fora de um workspace, só os livros.
- FR-3 (Must): "Recentes" no topo (até 5 dos últimos mostrados neste aparelho e que não estão abertos); depois os
  materiais e os livros em A–Z. A busca vale para título e autor, sem diferenciar maiúsculas e acentos.
- FR-4 (Must): escolher abre numa aba nova, ou vai para a aba ou janela que o PDF já tem. Esc, voltar do Android e
  "Fechar" saem sem mudar nada.
- FR-5 (Must): "Abertos (n)" tem "+ Abrir outro PDF" no topo.
- FR-6 (Must): PC: Ctrl+T abre o seletor enquanto houver PDF aberto; setas escolhem, Enter abre. A ajuda do leitor o
  lista. Tablet sem dicas de teclado.
- NFR-1: listar não abre nenhum PDF; nada novo no banco nem na sincronização (os recentes vão na preferência da lista
  de abertos).
- NFR-2: telas conforme `docs/guides/style-guide.md`, nos dois temas.

## Fora do escopo

Abrir um arquivo qualquer do computador, materiais de outros workspaces, botão "+" nas janelas próprias.

### Assumptions & open questions

- A-1: PDF já aberto continua listado nos grupos, marcado "aberto".
