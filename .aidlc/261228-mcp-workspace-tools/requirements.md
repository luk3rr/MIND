# Requisitos — mcp-workspace-tools

## Original request

Pedido do dono, reescrito (M-19), repassado pelo bot de acompanhamento de estudos que usa o servidor MCP do app para
organizar o Plano e os materiais de um edital: o MCP 1.20.0 não deixa terminar esse trabalho.

- Prioridade 1: (1) criar, renomear, arquivar e restaurar workspaces, e listar os arquivados; (2) escrever etiquetas de
  material (lista inteira, adicionar e remover em lote), sempre em maiúsculas; (3) ligar um assunto do Plano a um
  workspace.
- Prioridade 2: (4) reordenar a fila de assuntos; (5) mover card entre quadros mantendo o uid; (6) listar arquivados;
  (7) ver e mudar o assunto atual e marcar assunto concluído; (8) editar e arquivar cards em lote; (9) listar e renomear
  etiquetas do Plano; (10) renomear, arquivar e reordenar colunas; (11) renomear e mover material, `list_materials` com
  `limit`, `offset` e filtro por etiqueta; (12) criar e renomear tópico, mover item de tópico, editar e arquivar item.
- Pendências: sessões de questões (registrar e ler o histórico); ligação tarefa–material com página (conferir e
  documentar).
- Regras: `dryRun` e `idempotencyKey` em toda escrita; nada apaga de verdade; resposta com o objeto novo; erro com campo e
  motivo; `docs/mcp.md` atualizado; ferramentas em paridade com os serviços. Entrega em etapas, cada uma com commit e CI
  verde (etapa 1: itens 1 a 3). Sem bump de versão, tag ou release. Sem tela nova sem perguntar ao dono.
- Complemento (2026-12-28): (13) importar arquivos (PDF, MD, TXT) e pastas para um workspace pelo MCP, com etiquetas na
  importação, `materialId` e estado da leitura na resposta, `dryRun` e idempotência pelo hash do arquivo. Muda a decisão
  de segurança de não abrir arquivo por caminho: o desenho é escolhido pelo dono antes de implementar. Proposta: lista de
  pastas permitidas na tela do servidor MCP, vazia por padrão, com caminho canônico (links simbólicos e `..`), limite de
  tamanho e tipos aceitos; alternativa: conteúdo em base64 para arquivos pequenos. Prioridade logo depois da etapa 1.

## 1.3 Viabilidade (2026-12-28)

- Já existem no núcleo: criar e renomear workspace (`WorkspacesApi`), etiquetas de material em lote (`MaterialTagApi`),
  ligar assunto a workspace (`PlanningApi.linkWorkspace`). Não existe arquivar workspace: a tela só apaga a pasta.
- O nome do workspace fica em `app.db` e não sincroniza; `app.db` nunca viaja. O que viaja por workspace é o
  `workspace.db`, e da tabela `meta` só uma lista fechada de chaves.

## 1.4 Escopo (decisões do dono, 2026-12-28)

| ID | Decisão |
|---|---|
| D-1 | Arquivar workspace sincroniza entre aparelhos (protocolo 9); a tela Workspaces ganha "Arquivar" no menu "Mais" e a seção recolhida "Arquivados" com "Restaurar" |
| D-2 | O nome do workspace também passa a sincronizar (vale o gravado por último, pela tela ou pelo MCP) |
| D-3 | Etiquetas sempre em maiúsculas no app todo (material e Plano, tela e MCP); escrever de novo converte a que estava em minúsculas; sem conversão em massa |
| D-4 | Importação de arquivos pelo MCP só dentro de pastas permitidas, configuradas na tela do servidor MCP, vazias por padrão |
| D-5 | Entregas: 1) itens 1 a 3; 2) importação (13) e itens 4 a 7; 3) itens 8 a 12 e documentação das pendências. Um commit por etapa, pedido ao dono antes, com CI verde |
| D-6 | Sessões de questões ficam no BL-95, em intent próprio |
| D-7 | Perfil enxuto (1.1, 1.3, 1.4, 2.3, 2.9, 3.5, 3.6), Standard |

Fora do escopo: sessões de questões; bump de versão, tag e release.

## 2.3 Requisitos (etapa 1)

- FR-1: `create_workspace {name}` e `rename_workspace {workspaceId, name}` com as regras da tela (nome não vazio, até 80,
  único sem diferenciar maiúsculas, contando os arquivados); devolvem o workspace.
- FR-2: `archive_workspace` e `restore_workspace {workspaceId}` marcam e desmarcam; nada é removido (materiais, cards,
  histórico, pasta e vínculos do Plano ficam). Arquivar o já arquivado e restaurar o ativo são erro.
  `list_workspaces {includeArchived?}` traz também os arquivados, com `archivedAt`.
- FR-3: o arquivado some das listas da tela e do MCP, e das sugestões de menção e de vínculo; menções já escritas
  continuam abrindo. A tela mostra "Arquivados" (recolhida) com "Restaurar".
- FR-4: nome e arquivamento sincronizam (PC e tablet), protocolo 9. Importar um backup como workspace novo usa o nome
  escolhido e entra ativo. Nome que colide no outro aparelho é mostrado com " (2)".
- FR-5: `set_material_tags {workspaceId, materialId, tags}` (lista inteira), `add_material_tags` e
  `remove_material_tags {workspaceId, materialIds?, tags}` (sem `materialIds`, todos os materiais); tudo ou nada;
  devolvem os materiais alterados.
- FR-6: etiquetas gravadas em maiúsculas em qualquer caminho (tela, MCP, importação de pasta).
- FR-7: `set_plan_subject_workspace {subjectUid, workspaceId|null}` devolve o assunto; `workspaceId` inexistente ou
  arquivado é erro.
- NFR-1: toda escrita aceita `dryRun` (valida com as regras reais, não grava nada) e `idempotencyKey`; erro diz o campo e o
  motivo. NFR-2: testes só com dados fictícios; `make quality` e `make check` passam.

## Mudança na etapa 2 (2026-12-28)

- D-8 (substitui D-4): sem pastas permitidas; a IA importa o arquivo no caminho que o dono indicar.
