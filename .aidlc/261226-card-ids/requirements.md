# Requisitos — IDs nos cards do quadro

## Original request

(Intenção reescrita, M-19.) Os cards do quadro do Plano precisam de um identificador como o do Jira, para serem citados,
por exemplo, numa conversa com um modelo que usa o servidor MCP. Cada quadro tem um prefixo definido pelo dono (ex.:
PORT, ECON, SWE) e cada card uma numeração (PORT-1, PORT-2...). Os quadros e cards que já existem também recebem IDs. O
ID aparece entre colchetes antes do título, em cinza esbranquiçado.

## Escopo (1.4)

Dentro: tarefas do quadro do Plano; prefixo por quadro (assunto); numeração; telas do PC e do tablet; servidor MCP e
`docs/mcp.md`; sincronização; migração do `planning.db`.

Fora: flashcards, questões, materiais; busca por ID na interface; renomear o histórico de sincronização com IDs.

## Requisitos funcionais

- FR-1 Cada assunto do Plano pode ter um prefixo: 2 a 10 caracteres, letras A–Z e dígitos, começando por letra; o que for
  digitado em minúsculas é convertido. Único entre os assuntos não apagados.
- FR-2 Ao definir o prefixo, os cards não arquivados do quadro recebem 1, 2, 3... na ordem de criação (empate: posição,
  depois uid).
- FR-3 Card novo num quadro com prefixo recebe o próximo número. Um número nunca é reutilizado no mesmo quadro, mesmo
  com o card arquivado, apagado ou movido.
- FR-4 Trocar o prefixo muda todos os IDs do quadro (PORT-12 vira INV-12), sem memória do prefixo antigo, que fica livre.
- FR-5 Mover o card para outro quadro dá um número novo do destino; o ID antigo continua achando o card pelo MCP.
- FR-6 Restaurar um card arquivado (MCP) devolve o mesmo número.
- FR-7 O ID aparece como `[PORT-12]` antes do título, na cor `muted` do tema, em cards do quadro, na visão de todos os
  cards, no card arrastado, no diálogo da tarefa, na referência à tarefa pai e nas listas de escolha de pai.
- FR-8 O prefixo é definido, trocado e removido no cabeçalho do quadro (PC e tablet).
- FR-9 MCP: as respostas trazem `id` e o prefixo do assunto; todo argumento que aceita uid de tarefa aceita o ID;
  `list_plan_tasks` filtra por prefixo; ferramenta nova para definir o prefixo.

## Requisitos não funcionais

- NFR-1 PC e tablet convergem para os mesmos IDs. Se dois aparelhos derem o mesmo número offline, o card criado primeiro
  fica com ele e o outro recebe o próximo, na sincronização. A regra é determinística.
- NFR-2 Se dois quadros ganharem o mesmo prefixo em aparelhos diferentes, o quadro criado primeiro fica com ele e o outro
  volta a ficar sem prefixo.
- NFR-3 Migração do banco com cópia de segurança antes (M-45), sem perder dados.
- NFR-4 Protocolo de sincronização sobe de 7 para 8; PC e tablet são atualizados juntos.

## Suposições a confirmar no gate

- A-1 Cards já arquivados não recebem número na numeração inicial (evita buracos); ganham um se forem restaurados.
- A-2 Importar um backup antigo do planejamento pode reemitir números dados depois dele.
