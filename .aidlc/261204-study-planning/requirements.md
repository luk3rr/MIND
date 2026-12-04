# Requisitos — study-planning (BL-39)

> **Situação: requisitos aprovados pelo dono em 2026-12-04.** OQ-1 e OQ-2 respondidas na retomada (D-16 a D-18).

## Original request

Abrir a intent do planejamento de estudos (BL-39): dar a visão do todo (o que foi estudado, o que falta e onde se
parou), de forma visual e sem rigidez, com uma fila de itens por ordem e um board por item. Esta entrega vai só até
requisitos e mockups aprovados. [reescrito, M-19] [src: .aidlc/backlog.md BL-39]

## 1.1 Intent & stakeholders

**Problema.** Quem estuda com o app vê cada workspace por dentro, mas não vê o todo: o que já estudou, o que falta,
onde parou e há quanto tempo não volta a cada assunto. [src: BL-39]

**Intenção.** Um planejamento visual e sem rigidez, acima dos workspaces: uma fila de assuntos por ordem (sem
calendário) e um board de tarefas por assunto, com uma visão global. [src: BL-39]

**Interessados.**

| Papel      | Quem                                              |
|------------|---------------------------------------------------|
| Decide     | O autor do projeto                                |
| Afetado    | Quem estuda vários assuntos com o app             |
| Consultado | A intent 261203-sync-live-feasibility (guarda e sincronização) |

**Sinais de sucesso.**

| ID   | Sinal                                                                                           |
|------|-------------------------------------------------------------------------------------------------|
| SM-1 | Nas telas do planejamento, sem clicar, vê-se o assunto atual e há quanto tempo cada outro foi visto |
| SM-2 | Numa única tela vê-se, por assunto, quanto está feito, em andamento e por fazer                 |
| SM-3 | Todas as revisões pendentes, de todos os assuntos, aparecem com um único filtro                 |
| SM-4 | Mudar a ordem, as raias ou o assunto atual nunca exige refazer o planejamento                 |

### Decisões do dono

| ID   | Decisão                                                                                                          | Origem |
|------|------------------------------------------------------------------------------------------------------------------|--------|
| D-1  | Rota: 1.1, 1.4, 1.6, 2.1, 2.3, 2.4, 2.5; para antes do desenho técnico                                            | Q1 |
| D-2  | O cartão do board se chama **tarefa**                                                                             | Q2 |
| D-3  | O que entra na fila se chama **assunto**                                                                          | Q3 |
| D-4  | O assunto pode apontar para um workspace, só com o atalho "Abrir workspace", sem números automáticos              | Q4 |
| D-5  | Uma única fila, **sem chave de modo**: sempre volta ao começo; concluir um assunto é opcional e, concluindo, a lista se esgota | Q5, Q15, Q20 |
| D-6  | Avanço manual e flexível: várias vezes se quiser, com desfazer; dá para escolher o assunto atual e reordenar      | Q6 |
| D-7  | O botão se chama **Avançar** (um avanço não é necessariamente um dia) e o destaque se chama **atual**             | Q15, Q17, Q18 |
| D-8  | "Visto há" conta do último avanço daquele assunto; sem tela de histórico na primeira versão                       | Q7 |
| D-9  | A faixa aparece **só nas telas do planejamento** e pode ser recolhida a uma linha                                 | Q8, Q19 |
| D-10 | Cada board cria as suas raias (nasce com A fazer, Fazendo, Feito) e cada raia pertence a um desses três estados   | Q9 |
| D-11 | "O que foi feito" são marcadores editáveis, começando com Teoria e Questões, válidos para o planejamento todo     | Q10, Q16 |
| D-12 | Uma só data opcional, o prazo; a revisão fica pendente enquanto "o que revisar" tiver texto                       | Q11 |
| D-13 | Tarefa pai só no mesmo assunto e com um nível: uma filha não tem filhas                                           | Q12 |
| D-14 | Ligar tarefas a tópicos, materiais e caderno de erros fica para depois                                            | Q13 |
| D-15 | Entrada nova **Plano** no menu, depois de Hoje, com as abas Ciclo e Tarefas                                       | Q14 |
| D-16 | O planejamento fica num banco próprio, `planning.db`, na pasta de dados                                           | OQ-1 |
| D-17 | O formato nasce completo para a sincronização por linha (identificador global, apagado por marca, registro de mudanças, três aparelhos); a troca fica para o BL-42 e até lá o planejamento fica só no aparelho | OQ-1 |
| D-18 | Backup do planejamento fica fora da primeira versão (BL-43); o dono aceita perdê-lo se o disco for perdido ou a pasta de dados apagada | OQ-2 |
| D-19 | Rota da retomada: 2.6, 2.7, 2.9, 3.5 e 3.6; sem fase de Operations                                                 | rota |

As escolhas D-9 (faixa só no planejamento) e D-7 (textos do botão e do destaque) mudam o desenho registrado em BL-39.

### Assumptions & open questions

- Perguntas Q1 a Q13: primeiro lote; Q14 menu, Q15 fim da fila, Q16 marcadores, Q17 texto do botão, Q18 rótulo do
  destaque, Q19 recolher, Q20 chave de modo.
- Ver "Perguntas em aberto" no fim deste arquivo.

## 1.4 Scope

**Dentro da primeira versão (proposta).**

| Bloco         | Conteúdo                                                                                       | Prioridade |
|---------------|------------------------------------------------------------------------------------------------|------------|
| Fila          | Assuntos em ordem, assunto atual, avanço com desfazer, "visto há", concluir e devolver         | Must |
| Faixa         | No topo das telas do planejamento, recolhível                                                  | Must |
| Board         | Raias por assunto, tarefas com marcadores, onde parou, o que revisar, tags, prazo, tarefa pai  | Must |
| Visão global  | Visão do ciclo, todas as tarefas e filtros                                                     | Must |
| Atalho        | Assunto ligado a um workspace abre o workspace                                                 | Should |

**Fora da primeira versão.** Calendário, horários e lembretes; ordem escolhida pelo app; vínculo de tarefas com
tópicos, materiais, itens e caderno de erros (D-14); números automáticos vindos do workspace (D-4); histórico dos dias
estudados (D-8); várias filas e chave de modo (D-5); data "revisar em" (D-12); faixa fora do planejamento (D-9); qualquer uso de modelo de linguagem; anexos e imagens em tarefas.

**Fora desta entrega.** Desenho técnico, plano de tarefas e código.

### Assumptions & open questions

- ASSUMPTION A-1 (confirmada no gate): anexos e imagens em tarefas ficam fora da primeira versão; o pedido não os menciona.

## 2.3 Requirements

### Functional

| ID    | O app deve                                                                                                                  | Aceite                                                                                           | Prioridade | Origem |
|-------|-----------------------------------------------------------------------------------------------------------------------------|--------------------------------------------------------------------------------------------------|------------|--------|
| FR-1  | Manter um planejamento único, acima dos workspaces                                                                          | Trocar de workspace não muda a fila nem as tarefas                                                | Must   | BL-39, D-5 |
| FR-2  | Permitir criar, renomear, reordenar e apagar assuntos, com qualquer nome                                                    | Um assunto sem workspace é criado só com o nome; apagar pede confirmação e diz quantas tarefas vão junto | Must | BL-39, D-3 |
| FR-3  | Permitir ligar um assunto a um workspace e abri-lo por um atalho                                                            | "Abrir workspace" troca para ele; apagado o workspace, o assunto continua, sem o atalho           | Should | D-4 |
| FR-4  | Manter uma única fila que sempre volta ao começo, sem modo a escolher                                                       | Avançar no último assunto da fila torna o primeiro não concluído o atual                          | Must   | D-5 |
| FR-5  | Mostrar, no topo das telas do planejamento, uma faixa com os assuntos na ordem, o "atual" destacado e há quanto tempo cada um foi visto | Visível nas abas Ciclo e Tarefas e no board; nunca rola para o lado (quebra em linhas); assunto nunca visto diz "ainda não visto"; fora do planejamento não aparece | Must | BL-39, D-7, D-9 |
| FR-6  | Permitir recolher e abrir a faixa, lembrando a escolha no aparelho                                                          | Recolhida, mostra em uma linha o atual, o próximo e o botão Avançar                               | Should | D-9 |
| FR-7  | Avançar para o próximo assunto pelo botão "Avançar", na faixa, com desfazer                                                 | O assunto deixado passa a contar como visto hoje; desfazer restaura o atual e a data anterior; pode avançar várias vezes seguidas | Must | D-6, D-7, D-8 |
| FR-8  | Permitir concluir um assunto, tirando-o da faixa, e devolvê-lo à fila                                                       | O concluído aparece em "Concluídos" com as tarefas intactas; concluído o atual, o seguinte vira atual; concluídos todos, a faixa diz que a fila acabou | Must | D-5 |
| FR-9  | Permitir tornar qualquer assunto o atual                                                                                    | "Estudar este agora" muda o atual sem marcar o anterior como visto                                | Must   | D-6 |
| FR-10 | Abrir o board de um assunto ao tocar nele na faixa ou na visão do ciclo                                                     | O board mostra as raias do assunto na ordem escolhida                                             | Must   | BL-39 |
| FR-11 | Permitir criar, renomear, reordenar e apagar raias por assunto, cada uma em um estado (a fazer, fazendo, feito)             | Assunto novo nasce com três raias; apagar raia com tarefas pede a raia de destino; o assunto mantém ao menos uma raia | Must | BL-39, D-10 |
| FR-12 | Permitir criar, editar, mover e apagar tarefas, só o título sendo obrigatório                                               | Mover entre raias é possível por arrastar e por ação em botão                                     | Must   | BL-39, D-2 |
| FR-13 | Registrar em cada tarefa o que foi feito por marcadores editáveis, inicialmente Teoria e Questões                           | Marcadores criados, renomeados ou removidos valem para o planejamento todo; a tarefa mostra os marcados e os que faltam | Must | D-11 |
| FR-14 | Registrar onde parou e o que revisar em textos livres de várias linhas                                                      | Enter quebra a linha; os dois textos aparecem resumidos no cartão da tarefa                       | Must   | BL-39 |
| FR-15 | Permitir tags livres e um prazo opcional                                                                                    | Prazo vencido em tarefa não feita é destacado                                                     | Must   | BL-39, D-12 |
| FR-16 | Indicar revisão pendente e permitir marcá-la como revisada                                                                  | Pendente enquanto "o que revisar" tiver texto; "Marcar como revisada" limpa o texto, com desfazer | Must   | D-12 |
| FR-17 | Permitir escolher uma tarefa pai no mesmo assunto, com um só nível                                                          | Filha não pode ter filhas nem tarefa com filhas pode ter pai; a pai mostra "2 de 3 filhas feitas"; apagar a pai mantém as filhas, sem pai | Should | BL-39, D-13 |
| FR-18 | Mostrar a visão do ciclo: por assunto, a posição, o progresso por estado e as tarefas                                       | Barra com número ("1 de 4 feitas"); o atual é destacado; assunto sem tarefas diz isso             | Must   | BL-39 |
| FR-19 | Mostrar todas as tarefas juntas, agrupadas por estado, com o assunto e a raia de cada uma                                   | Cada tarefa aparece uma vez, na coluna do estado da sua raia                                      | Must   | BL-39, D-10 |
| FR-20 | Filtrar por assunto, raia, tag, revisão pendente, prazo e tarefa pai, combinando filtros                                    | Os filtros valem para a visão do ciclo e para todas as tarefas; "Limpar filtros" volta ao total   | Must   | BL-39 |

### Non-functional

| ID    | Categoria     | Alvo                                                                                          | Verificação | Origem |
|-------|---------------|-----------------------------------------------------------------------------------------------|-------------|--------|
| NFR-1 | Dados         | O planejamento fica na pasta de dados do usuário e sobrevive a instalar, atualizar e remover   | Teste de migração sobre cópia | M-10, M-21 |
| NFR-2 | Privacidade   | Nenhuma chamada a modelo ou à internet; nenhuma porta nova                                     | Revisão e teste sem provedor | M-38 |
| NFR-3 | Interface     | Segue o guia de estilo: controles do app, temas escuro e claro, letra Grande                   | `scripts/check-ui-style.sh` e conferência nos dois temas | M-35 |
| NFR-4 | Plataformas   | Utilizável abaixo de 840 dp e por toque; toda ação com atalho tem botão; nada depende de hover | Teste de interface em largura estreita | M-22 |
| NFR-5 | Desempenho    | Com 30 assuntos e 500 tarefas, abrir uma tela do planejamento ou filtrar leva menos de 1 s     | Teste com dados fictícios | ASSUMPTION A-2 |
| NFR-6 | Integridade   | Cada ação é salva de uma vez; fechar o app no meio não deixa o planejamento pela metade        | Teste de falha na escrita | ASSUMPTION A-3 |

### Constraints

- O planejamento cruza workspaces, e o banco geral do app (`app.db`) hoje não sincroniza. [src: codekb/MIND/data-model.md]
- Textos da interface em pt-BR. [mem: M-8]

### Glossary

| Termo       | Significado |
|-------------|-------------|
| Assunto     | O que ocupa uma posição na fila; pode apontar para um workspace (D-3, D-4) |
| Fila        | Os assuntos em ordem; volta sempre ao começo |
| Assunto atual | O que a faixa destaca como "atual" |
| Faixa       | A representação da fila no topo das telas do planejamento |
| Board       | As raias e tarefas de um assunto |
| Raia        | Coluna criada por quem usa; pertence a um estado |
| Estado      | A fazer, fazendo ou feito |
| Tarefa      | O cartão do board (D-2); "card" continua sendo o flashcard |
| Marcador    | Etapa que se marca como feita numa tarefa (Teoria, Questões) |

### Assumptions & open questions

- ASSUMPTION A-2 (confirmada no gate): o volume de referência (30 assuntos, 500 tarefas) e o limite de 1 s são propostos.
- ASSUMPTION A-3 (confirmada no gate): sem edição simultânea do planejamento; com outro escritor ativo, a tela fica só para leitura.

## 2.4 User stories

Persona única: **quem estuda** vários assuntos e quer ver o todo.

| ID   | História                                                                        | Critério de aceite (Dado / Quando / Então)                                                                 | Requisitos |
|------|---------------------------------------------------------------------------------|------------------------------------------------------------------------------------------------------------|------------|
| US-1 | Montar a minha fila, para decidir a ordem sem calendário                        | Dado o planejamento vazio, quando crio três assuntos, então a faixa mostra os três, o primeiro como atual    | FR-1, FR-2, FR-4 |
| US-2 | Ver o assunto atual no planejamento, para não precisar procurar                 | Dado um planejamento, quando abro uma tela dele, então a faixa mostra o atual e há quanto tempo vi os outros; posso recolhê-la | FR-5, FR-6 |
| US-3 | Avançar a fila, para ela andar no meu ritmo                                     | Dado o último assunto como atual, quando avanço, então o primeiro vira o atual; quando desfaço, volta como antes | FR-4, FR-7, FR-9 |
| US-4 | Concluir um assunto, para a fila se esgotar quando eu quiser                    | Quando concluo o atual, então ele sai da faixa, o seguinte vira atual e posso devolvê-lo                     | FR-8 |
| US-5 | Organizar o board de um assunto com as minhas raias                             | Dado um board, quando crio a raia "Revisando" no estado fazendo, então as tarefas dela contam como em andamento | FR-10, FR-11 |
| US-6 | Anotar numa tarefa o que fiz, onde parei e o que revisar                        | Dada uma tarefa, quando marco Teoria e escrevo onde parei, então o cartão mostra as duas coisas             | FR-12, FR-13, FR-14 |
| US-7 | Marcar prazos, tags e revisões, para não esquecer                               | Dada uma tarefa com texto em "o que revisar", quando a marco como revisada, então deixa de ser pendente      | FR-15, FR-16 |
| US-8 | Quebrar um tema grande em tarefas filhas                                        | Dadas três filhas e duas feitas, então a pai mostra "2 de 3 filhas feitas"; uma filha não aceita filhas      | FR-17 |
| US-9 | Ver o ciclo inteiro e todas as tarefas, com filtros                             | Dado o filtro de revisão pendente, então aparecem só as pendentes, de todos os assuntos                      | FR-18, FR-19, FR-20 |
| US-10 | Ir do planejamento ao material de estudo                                       | Dado um assunto ligado a um workspace, quando escolho "Abrir workspace", então o app troca para ele          | FR-3 |

## Perguntas em aberto

| ID   | Pergunta                                                                                            | Situação |
|------|-----------------------------------------------------------------------------------------------------|----------|
| OQ-1 | Onde guardar o planejamento (cruza workspaces e o `app.db` não sincroniza) e como sincronizá-lo?     | Respondida em 2026-12-04: D-16 e D-17 |
| OQ-2 | O planejamento entra no backup?                                                                      | Respondida em 2026-12-04: D-18 |
