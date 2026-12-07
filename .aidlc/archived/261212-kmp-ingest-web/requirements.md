# Requisitos — kmp-ingest-web

## Original request
Seguir até poder aposentar o TypeScript. Oitava fatia: importar páginas da web (decisão M-29).

## Intenção e medidas
| ID | Medida | Como se verifica |
|---|---|---|
| IT-1 | `material:importUrl` cria os mesmos materiais, trechos, tarefas e recusas que o TypeScript | cenário gravado com os handlers reais e páginas roteirizadas |
| IT-2 | O título e o nome do arquivo vindos do endereço são os mesmos | vetores de `web/addresses.json` |
| IT-3 | A Biblioteca adiciona uma página pelo endereço | testes de tela e aprovação visual |

## Requisitos
- FR-1: só http e https, sem usuário e senha; até 5 redirecionamentos, 5 MB e 20 s.
- NFR-1: dependências novas só Readability4J e jsoup.

## Diferenças aceitas
- O texto principal de páginas complexas pode diferir do Readability do Mozilla.
- A codificação declarada pela página é respeitada (o TypeScript assume UTF-8).
