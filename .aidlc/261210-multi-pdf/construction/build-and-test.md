# Build e testes — multi-pdf

## Provas automáticas

| Requisitos | Teste |
|---|---|
| FR-1 a FR-6, FR-8 | `PdfTabsTest` (estado por aba, vizinho ao fechar, lista no canto, voltar, tela estreita, livro e material juntos, atalhos) |
| FR-7 | `PdfTabsTest` (volta com página e zoom sem abrir o arquivo; texto ilegível ignorado) |
| FR-9 | `ReaderWindowTest` |
| Visual | `PdfTabsScreenshots`, PC e estreito, nos dois temas |

## Prova no AVD `tablet` (2026-12-10)

Quatro PDFs fictícios no Acervo, um de 285.762.497 bytes (200 páginas), adicionados por "Adicionar PDF".

| Situação | Memória (PSS total) |
|---|---|
| Acervo, nada aberto | 122 MB |
| Livro grande aberto | 152 MB |
| Quatro abertos, depois de visitar cada um | 209 MB |
| De volta ao grande | 187 MB |
| App reaberto, antes de mostrar um PDF | 108 MB |

- Depois de matar o app a lista voltou com os quatro, e o livro grande na página 150.
- Em pé (800 dp) as abas cabem; elas só somem abaixo de 600 dp (o mockup mostrava uma tela mais estreita).
- O voltar do Android esconde o leitor e mantém a lista.
- Defeito achado e corrigido: o zoom de um livro só era salvo ao virar de página ou sair; matar o app o perdia.
  `PdfTabsTest.theZoomOfABookIsSavedWhileItIsStillOnScreen` falha sem a correção. No AVD, 200% sobreviveu.

## Não provado

Tablet real e livros reais; material no AVD (coberto pelos testes de interface); os atalhos e a "Nova janela" numa
janela real do PC (testados pelo manipulador de teclas e pela janela simulada).

## Desvios

- Escolher um material de outro workspace entra naquele workspace, na Biblioteca.
- Ações do PDF no menu "Mais".
