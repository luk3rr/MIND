# Requirements — study-sets

## Original request

(Reescrita, M-19.) O dono quer agrupar workspaces em "conjuntos de estudo", uma estrutura acima dos workspaces, como pastas: por exemplo, as matérias de um concurso num grupo e as de outro concurso em outro. O desenho deve prever a sincronização contínua (BL-42), que virá depois e precisará sincronizar essa entidade, sem implementar a troca ao vivo agora. Nome na interface, um workspace estar em mais de um grupo, relação com o planejamento, sincronização, seleção e troca de workspace e backup são decisões do dono. Mockup antes de implementar.

## 1.1 Intent & stakeholders

- Dono do MIND, que estuda para mais de um objetivo e hoje vê todos os workspaces numa lista só.
- Valor: separar o que pertence a cada objetivo, achar e trocar de workspace depressa e ver o plano de um objetivo por vez.
- Nome na interface: **Coleção** (D-1). No código: `Collection`.

## 1.4 Scope

### Dentro
- Coleção: criar, renomear, apagar; workspace em várias coleções ou em nenhuma ("Sem coleção").
- Tela Workspaces com painel de coleções (filtro, contagens, menu da coleção), cartões que mostram as coleções do workspace e "Coleções…" para marcá-las.
- Menu lateral de troca de workspace agrupado por coleção.
- Filtro "Coleção" nas telas do Plano (a fila continua única e global).
- Banco novo local, `collections.db`, na pasta de dados, já no formato pronto para sincronizar (uid, apagado por marca, log de mudanças, `writer`), sem troca.
- Backup das coleções em arquivo próprio (exportar e importar, com cópia antes de substituir).
- Mockups HTML nos dois temas (M-12, M-23); guia de estilo se o padrão mudar (M-35); codekb e backlog.

### Fora
- Sincronização das coleções entre aparelhos e `sync_log`, `sync_peer`, protocolo e junção de coleções de mesmo nome (BL-42; a intent só deixa o formato pronto).
- Um ciclo ou fila por coleção; "coleção ativa" global no app.
- Coleção dentro de coleção; cor, ícone ou ordem manual de coleções (ordem alfabética).
- Levar as coleções no backup de um workspace; teclas no estilo vim.

### Decisões do dono
Ver `audit.md` (D-1 a D-9).

### Assumptions & open questions
Ver 2.3.

## 2.1 Reuso da codekb

Brownfield com codekb atual (`.aidlc/codekb/MIND/`). Lido para esta intent: `data-model.md`, `docs/sync-protocol.md`, `docs/guides/style-guide.md`, as intents `261204-study-planning`, `261205-planning-backup`, `261205-sync-merge-exchange` e `261206-material-folders-tags`. Achados que moldam o desenho:

- Cada workspace é um banco (`workspace.db`) em pasta própria; a lista deles (`workspace`: id inteiro, nome, pasta) fica no `app.db`, local. Entre aparelhos o workspace é identificado pelo `sync.workspace_id` (uuid em `meta`), que `PlanningDevice.identify` já dá sob demanda, sem ligar a sincronização, e `PlanningDevice.linked` já procura por esse uuid. A coleção liga workspaces por esse uuid, não pelo id local, e assim o formato serve à troca depois.
- O `planning.db` é o modelo de banco "acima dos workspaces": uid em toda linha, `deleted_at` (gatilho recusa `DELETE`), tabelas `change` e `writer` preenchidas por gatilhos, migrações em `data/migrations/planning`, `PlanningDatabase` que recusa banco mais novo e guarda cópia antes de migrar, backup em `.zip` (manifesto `mind-planning`) com importação examinada e cópias em `planning-backups/` (M-45).
- O vínculo `task_tag` é o análogo do vínculo coleção–workspace: uid derivado do par, apagar marca e pôr de novo limpa a marca.
- O planejamento já guarda `subject.workspace_uid` e o filtro do Plano (`PlanFilter`) combina critérios; um critério a mais cabe nele.
- A tela Workspaces (`WorkspacesScreen`) é uma coluna de cartões; o menu de troca (`WorkspaceMenu`) é uma lista plana; o painel lateral (`SidePanelLayout`, `FolderPanel`) já existe.
- Não existe tabela de coleção em nenhum lugar; nada converte (banco novo, criado na primeira gravação).

## 2.3 Requirements

### Functional
| ID | Requirement | Rationale | Acceptance criteria | Priority | Source |
|---|---|---|---|---|---|
| FR-1 | A pessoa cria uma coleção dando um nome. O nome é aparado, tem de 1 a 80 caracteres e não repete o de outra coleção (sem diferenciar maiúsculas). | Agrupar workspaces | Dado nome livre, a coleção aparece no painel com 0 workspaces; nome vazio, longo ou repetido é recusado com mensagem e nada é gravado | Must | D-1, D-8 |
| FR-2 | A pessoa renomeia uma coleção com as mesmas regras do nome. | Corrigir nome | Mudar só maiúsculas do próprio nome é aceito; usar o nome de outra é recusado | Must | D-8 |
| FR-3 | A pessoa apaga uma coleção: nenhum workspace é apagado; os que não estão em outra coleção voltam a "Sem coleção". O diálogo diz quantos workspaces tem e quantos passam a "Sem coleção"; o botão usa `danger`. | Decisão do dono | Dada coleção com 4 workspaces, 3 só nela: apagar deixa os 4 intactos, 3 em "Sem coleção"; a coleção some do painel; se era a escolhida, o filtro vira "Todas" | Must | D-8 |
| FR-4 | Um workspace pode estar em várias coleções ou em nenhuma. Workspace novo nasce em "Sem coleção". | Matérias comuns a dois concursos | Dado "Matemática Básica" marcado em A e B, aparece nas duas, uma vez em cada; não há cópia de dados | Must | D-2 |
| FR-5 | "Coleções…" no cartão do workspace abre um diálogo com uma caixa de seleção por coleção e "Nova coleção e marcar"; salvar grava todas as mudanças de uma vez. | Marcar a quais coleções pertence | Dado A marcada e B desmarcada, ao salvar com B marcada e A desmarcada o workspace está só em B; "Nova coleção e marcar" cria e marca na mesma gravação | Must | D-6 |
| FR-6 | A tela Workspaces tem um painel de coleções (Todas, Sem coleção, cada coleção em ordem alfabética, com a contagem de workspaces) que filtra os cartões, e um resumo "n de m workspaces". Cada cartão mostra as coleções do workspace. | Decisão do dono | Dada a coleção A escolhida, só os workspaces dela aparecem; "Sem coleção" mostra os que não estão em nenhuma | Must | D-6 |
| FR-7 | O painel é fixo ao lado em telas largas e vira gaveta abaixo de 700 dp. | Guia de estilo | Em tela estreita o botão "Coleções" abre a gaveta | Must | guia de estilo |
| FR-8 | O menu lateral de troca de workspace lista os outros workspaces agrupados por coleção (um workspace em duas coleções aparece nas duas, "Sem coleção" por último). Sem coleções criadas, é a lista plana de hoje. | Decisão do dono | Dadas duas coleções, o menu mostra dois grupos; sem coleções, o menu é igual ao atual | Must | D-6 |
| FR-9 | As telas do Plano ganham o critério "Coleção" na faixa de filtros, que combina com os demais: só ficam os assuntos ligados a um workspace da coleção. Assunto sem workspace só aparece com "todas". A fila, o item de hoje e o avanço continuam únicos e globais. | Decisão do dono | Dada a coleção A, a fila e os cartões mostram só assuntos de workspaces de A; sem coleção escolhida o Plano é idêntico ao de hoje | Must | D-3 |
| FR-10 | Apagar um workspace o tira de todas as coleções; as contagens e o menu deixam de contá-lo. | Consistência | Dado workspace em A e B apagado, A e B perdem 1 | Must | D-8 |
| FR-11 | Um vínculo a um workspace que não existe neste aparelho fica guardado; a contagem dessa coleção mostra "n fora deste aparelho" e o workspace não aparece na lista. | Coleções criadas noutro aparelho ou vindas de backup | Dado um vínculo a uuid desconhecido, a coleção o conta como ausente e não falha | Must | D-8 |
| FR-12 | Quando outro aparelho está escrevendo (sem permissão de escrita), criar, renomear, apagar e marcar coleções ficam desativados, como as demais ações. | Regra do app | Em modo só leitura nenhuma dessas ações grava | Must | convenção |
| FR-13 | O backup das coleções é um arquivo próprio (`.zip`, manifesto `mind-collections` e o banco): exportar grava; importar examina antes (quantas coleções e vínculos traz, quantas substitui), guarda uma cópia das coleções atuais em `collections-backups/`, troca num passo só e não age se a cópia falhar. Recusa o backup de planejamento, o de workspace e um de versão mais nova. | Pedido do dono (D-7), M-45 | Provado com ida e volta, com os três arquivos recusados e com interrupção simulada que deixa as coleções antigas ou as novas, nunca um banco pela metade | Must | D-7, M-45 |
| FR-14 | O formato do `collections.db` é pronto para sincronizar: toda linha tem `uid` global, apagar marca `deleted_at` (gatilho recusa `DELETE`), `change` e `writer` registram a última mudança de cada linha por gatilhos, e o uid do vínculo deriva do par. Nenhuma tabela ou coluna fica sem classificação (viaja ou é local). Não há troca nesta intent. | Pedido de projetar para o BL-42 | Teste de classificação de colunas e de gatilhos; ida e volta das linhas por um leitor genérico das mudanças | Must | D-4, D-5 |
| FR-15 | O workspace ganha o id de sincronização (`sync.workspace_id`) ao ser marcado numa coleção, sem ligar a sincronização; um backup de workspace importado ao lado do original continua recebendo id novo e, por isso, não herda as coleções do original. | Vínculo estável entre aparelhos | Dado workspace sem id, ao marcar o id é criado e `linked` o encontra; `sync.enabled` não muda | Must | design |
| FR-16 | O banco só é criado na primeira gravação; um banco de versão mais nova do app é recusado sem alteração e um mais antigo é atualizado só quando a gravação está liberada, com cópia antes (M-45). | Segurança dos dados | Provado abrindo bancos de revisões diferentes (cópias de teste) | Must | M-41, M-45 |
| FR-17 | O app não abre porta, não anuncia nada e não envia coleções a nenhum aparelho nesta intent; o `collections.db` não entra no snapshot nem na troca. | M-38 | Teste: a troca de workspaces e do planejamento não lê o `collections.db` | Must | D-4 |

### Non-functional
| ID | Category | Measurable target | Verification | Source |
|---|---|---|---|---|
| NFR-1 | Compatibilidade de dados | Nenhuma coluna ou tabela sem classificação; `deleted_at` em vez de `DELETE` | Teste de classificação e de gatilhos | docs/sync-protocol.md |
| NFR-2 | Segurança dos dados | Substituir ou atualizar o banco só age se a cópia deu certo; interrupção simulada não deixa banco pela metade | Teste com falha simulada | M-45 |
| NFR-3 | Desempenho | Listar 200 coleções com 2.000 vínculos e agrupar 500 workspaces em menos de 200 ms no PC; o Plano sem coleção escolhida lê o mesmo que antes | Teste com dados fictícios; comparação do `PlanView` antes e depois | M-44 |
| NFR-4 | Interface | Controles só de `ui/controls`, cores só do tema, telas vistas nos dois temas e abaixo de 840 dp, ação com tecla também tem botão | `scripts/check-ui-style.sh`, mockup, capturas | M-35, M-12, M-22 |
| NFR-5 | Testes | Só dados fictícios em pastas temporárias apagadas pelos testes; `fixtures/parity/` intacto; sem mudar o AGP | Revisão, `allTests`, `make check` | M-21, M-39, M-43 |
| NFR-6 | Privacidade | Nada de nomes reais nem dados do autor nos arquivos, exemplos e testes | Revisão do diff | M-2, M-3 |

### Constraints
- Migração nova em `data/migrations/collections/0000_init.sql`, registrada como o `planning`; o AGP não sobe.
- Uma só entidade de coleção: sem hierarquia (D-8 e escopo).

### Out of scope
Ver 1.4. Também: ordenar à mão, cor, ícone, coleção "favorita", abrir a última coleção usada ao iniciar.

### Glossary
- **Coleção:** grupo nomeado de workspaces. **Sem coleção:** estado de um workspace que não está em nenhuma (não é uma linha). **Vínculo:** a relação entre uma coleção e um workspace, guardada pelo uuid de sincronização do workspace. **Ausente:** vínculo a um workspace que não existe neste aparelho.

### Assumptions & open questions
- A-1: o filtro da tela Workspaces e o do Plano não são lembrados entre sessões (abre em "Todas"). O filtro do Plano segue a regra dos demais filtros do Plano (guardado enquanto se anda entre as telas do Plano).
- A-2: coleções em ordem alfabética, sem diferenciar maiúsculas.
- A-3: duas coleções de mesmo nome criadas em aparelhos diferentes não se juntam nesta intent (não há troca); a regra de junção é do BL-42, que pode somar uma coluna `merged_into` por migração nova (M-41).
- A-4: "Backup das coleções…" fica na tela Workspaces, ao lado de "Importar backup".
