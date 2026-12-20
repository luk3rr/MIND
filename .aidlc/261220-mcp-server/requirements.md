# Requisitos — mcp-server

## Original request

Pedido do dono, reescrito (M-19): em vez de um chat dentro do app (pelo menos por enquanto), oferecer um servidor MCP na
app desktop, para que qualquer LLM do dono consiga fazer coisas no app. Só desktop; Android fora. Item BL-91 do backlog.

## 1.3 Viabilidade (2026-12-20)

- O núcleo expõe `CoreApi` (`core/.../CoreApi.kt`) com estudo, prática, tópicos, workspaces, biblioteca, planejamento,
  geração e outros: o servidor MCP seria uma camada fina de ferramentas sobre ele.
- Banco: SQLite em WAL com `busy_timeout`; dois processos conseguem abrir a mesma pasta. A trava de escritor
  (`.mind-writer.lock`) só é lida pelo núcleo (para o app antigo); o app novo não a escreve. Um processo MCP separado leria
  e escreveria, mas a janela do app aberta não se atualiza com escritas de outro processo (o fluxo `syncWrites` é interno),
  e a sincronização/registro de mudanças só roda no app.
- SDK: `io.modelcontextprotocol:kotlin-sdk` (servidor, transportes stdio e Streamable HTTP via Ktor); licença MIT/Apache-2.0
  (a conferir no `LICENSE` oficial), compatível com AGPL-3.0 (M-37). Ktor é Apache-2.0.
- M-38 hoje: porta de rede só com a sincronização ligada, na rede local, com dispositivos pareados. Um servidor HTTP em
  127.0.0.1 exigiria emenda da regra; o transporte stdio não abre porta.

## 1.4 Decisões do dono (2026-12-20)

| ID | Decisão |
|---|---|
| D-1 | Transporte: servidor HTTP (Streamable HTTP) em 127.0.0.1 dentro do app desktop, ligado por opção do dono; stdio fica fora |
| D-2 | Escopo: leitura mais escrita segura (criar cards e tarefas, anotar, importar material, revisar/estudar). Proibido: apagar, sincronizar, chaves do provedor. Geração com o modelo (gasta tokens) fica fora desta versão |
| D-3 | Segurança: modo somente leitura (opção) e registro das ações (log local visível nas configurações). Sem confirmação na tela por ação |
| D-4 | Token obrigatório gerado no app, revogável; o servidor também recusa requisições com `Origin` de navegador e `Host` diferente de loopback |
| D-5 | O LLM enxerga todos os workspaces e escolhe o workspace em cada chamada; funciona só com o app aberto |
| D-6 | Emenda da M-38: o app também pode abrir uma porta só em 127.0.0.1 para o servidor MCP, desligada por padrão, ligada pelo dono, sem anunciar na rede e independente da sincronização. A emenda vai a `memory/project.md` no fim da intent |

## 2.3 Requisitos

- FR-1 (Must): nas configurações do desktop, uma opção liga e desliga o servidor MCP (padrão desligado), mostra porta,
  URL e o token, e permite gerar outro token (o antigo deixa de valer). O estado fica neste aparelho e nunca sincroniza.
- FR-2 (Must): o servidor escuta só em 127.0.0.1, fala Streamable HTTP, exige `Authorization: Bearer <token>`, recusa
  `Origin` de navegador e `Host` que não seja loopback. Android não tem o servidor (M-38, só desktop).
- FR-3 (Must): ferramentas de leitura (sem efeito): listar workspaces; listar e buscar itens e materiais; ver um card;
  trechos de um material; tópicos; resumo de hoje e estatísticas; plano de estudo; fila de revisão da geração.
- FR-4 (Must): ferramentas de escrita segura: criar card ou questão (origem `manual`, M-13); criar assunto no
  planejamento; importar material por URL ou por texto; estudar (próximo card e nota FSRS); anotar no caderno.
- FR-5 (Must): nenhuma ferramenta apaga, sincroniza, faz backup/restauração, gera com o modelo, abre arquivo do disco por
  caminho nem lê ou grava configurações do provedor (M-25); o conjunto fica numa lista fixa coberta por teste.
- FR-6 (Must): modo somente leitura (opção): as ferramentas de escrita somem da lista e respondem erro se chamadas.
- FR-7 (Must): cada chamada vira uma linha no registro local (hora, ferramenta, workspace, resultado; sem o conteúdo
  longo nem o token), visível e com botão de limpar nas configurações.
- FR-8 (Must): a janela do app reflete as escritas na hora (mesmo `CoreApi` do app).
- NFR-1: dependência nova só com licença compatível com AGPL-3.0 (M-37); relatório em `make licenses`.
- NFR-2: testes que falham sem a mudança (token, Origin, somente leitura, lista fechada de ferramentas, registro) e prova
  com cliente MCP real contra o app empacotado (M-36, M-21, M-43).
- NFR-3: textos da interface em pt-BR; código, logs e mensagens de commit em inglês.

## Fora do escopo
- Chat dentro do app; Android; stdio; geração; apagar; sincronizar; app fechado; confirmação por ação na tela
  (candidato a iteração futura, ver BL-91).
