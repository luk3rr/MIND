# Tasks — mcp-server

Verification command: `make quality && ./gradlew :core:desktopTest :data:desktopTest :ui:desktopTest`; prova com cliente
MCP real (Inspector ou cliente simples) contra o app empacotado do desktop; `make check` no fim. Um commit de código e um
de documentos, cada um autorizado pelo dono.

## UNIT-1 — servidor MCP no desktop
- [x] T-1.1 Licença do SDK conferida na pesquisa (MIT/Apache-2.0); decidido não usar o SDK (ADR-1), sem dependência nova (NFR-1)
- [x] T-1.2 Núcleo (`core`): catálogo fixo de ferramentas sobre o `CoreApi`, com classe leitura/escrita, entradas e saídas
  JSON, e testes (FR-3, FR-4, FR-5, FR-6)
- [x] T-1.3 Desktop: servidor Streamable HTTP em 127.0.0.1, token, Origin/Host, registro das ações; testes com cliente
  HTTP (FR-2, FR-7)
- [x] T-1.4 Configurações: opção ligar/desligar, porta, token, somente leitura, registro; mockup HTML (M-12, M-23) e testes
  de interface (FR-1, FR-6, FR-7)
- [x] T-1.5 Ligar ao `CoreApi` vivo do app e conferir a atualização da janela (FR-8)
- [x] T-1.6 Prova real com cliente MCP no app empacotado; codekb, backlog, emenda da M-38, `make check`
