# Servidor MCP (para IAs)

O MIND no desktop pode abrir um servidor [MCP](https://modelcontextprotocol.io) para que uma IA de sua confiança
(Claude, ou qualquer cliente MCP) consulte e altere os seus estudos. Não há chat dentro do app. O servidor é só do
desktop (Linux e Windows); o Android não tem.

## Como ligar

1. Abra o MIND, uma pasta de dados e vá em **Configurações → Servidor MCP (para IAs)**.
2. Ligue o servidor. O app mostra o **endereço** (`http://127.0.0.1:47654/mcp`) e o **token**.
3. Configure o cliente de IA com o endereço e o cabeçalho `Authorization: Bearer <token>`.

Por exemplo, no Claude Code:

```sh
claude mcp add --transport http mind http://127.0.0.1:47654/mcp --header "Authorization: Bearer <token>"
```

O servidor só funciona **com o app aberto** e uma pasta de dados aberta. Ele começa desligado e a escolha fica neste
computador (nunca sincroniza).

## Segurança

- Escuta só em `127.0.0.1`; nada é anunciado na rede.
- Exige o token em todo pedido; recusa pedidos com `Origin` (página da web) e com `Host` que não seja o do próprio
  computador. **Gerar outro token** corta quem tinha o antigo.
- **Somente leitura** (opção na tela): as ferramentas que alteram dados somem da lista e são recusadas.
- O **registro das chamadas** (hora, ferramenta, workspace e resultado, sem o conteúdo nem o token) aparece na tela e
  fica em `mind-mcp.log`, ao lado das configurações do app (`mind-mcp.properties`, com permissão só do seu usuário).
- A lista de ferramentas é fechada. Nenhuma ferramenta apaga dados, sincroniza, faz ou restaura backup, gera itens com
  o modelo (gasta dinheiro), abre arquivos pelo caminho nem lê a chave do provedor.

## Ferramentas

Leitura: `list_workspaces`, `list_items`, `get_card`, `list_topics`, `list_materials`, `material_chunks`,
`search_library`, `study_today`, `study_summary`, `study_next`, `review_runs`, `review_list`, `notebook_errors`,
`study_plan`.

Escrita: `create_item` (card ou questão, sempre com origem `manual`), `study_rate` (nota de um card), `notebook_make_card`,
`create_plan_subject`, `import_material_url`, `import_material_text`.

Toda ferramenta de workspace recebe o `workspaceId` (veja `list_workspaces`). O que a IA muda aparece na janela do app na
hora.

## Protocolo

Streamable HTTP, só respostas JSON (sem fluxo SSE), `POST /mcp`. Versões do protocolo aceitas: 2025-11-25, 2025-06-18,
2025-03-26 e 2024-11-05. É feito sobre o servidor HTTP do JDK, sem biblioteca nova.
