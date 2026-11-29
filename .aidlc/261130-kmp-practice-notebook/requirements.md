# Requisitos — kmp-practice-notebook

## Original request

Pedido do autor, reescrito pela intenção (regra M-19: os artefatos do AI-DLC não guardam as mensagens literais).

Abrir a intent R4b do roadmap (`.aidlc/roadmap.md`, BL-24), a segunda metade da R4: levar para o app multiplataforma a prática, o pré-teste e o feedback postergado, o caderno de erros, criar, renomear e apagar workspaces e os tópicos da revisão, no desktop e no Android, em Compose, offline. Condições:

- mesmo critério de paridade com o núcleo TypeScript: fixtures gravadas pelo TS, repetidas pelo Kotlin, e reabertura das cópias no Electron;
- o app novo grava só numa cópia dos dados, nunca na pasta do Electron;
- o tablet real ainda não está disponível; o trabalho segue no desktop e no emulador `tablet`.

Origem: BL-24 / R4b do roadmap. Depende da R4 primeira metade (concluída).

## 1.1 Intent & stakeholders

**Intenção, em termos de produto.** A primeira metade da R4 deixou o app multiplataforma estudar cards, medir o tempo e mostrar estatísticas. Falta o resto do estudo: **responder questões** com confiança marcada, o **pré-teste**, o **feedback postergado** (a resposta certa só aparece no fim do bloco), o **caderno de erros** (que vira card) e a **gestão dos workspaces e dos tópicos**. Esta intent leva isso ao desktop e ao Android, com o mesmo resultado do núcleo TypeScript. [src: BL-24, roadmap R4b]

**Fatia desta intent (24 canais novos).**

| Área da matriz | Canais |
|---|---|
| 8 Prática, pré-teste e feedback postergado | `practice:answer`, `counts`, `facets`, `next`, `openFeedback`, `pendingCount`, `releaseAbandoned`, `releaseBlock`, `saveSettings`, `settings` (10) e `pretest:start`, `answer`, `history`, `summary` (4) |
| 9 Caderno de erros | `errors:list`, `errors:makeCard` (2) |
| 1 Workspaces | `workspace:create`, `rename`, `delete` (3; `workspace:list` já existe) |
| 6 Revisão (só tópicos) | `topics:list`, `rename`, `delete`, `merge` (4) |

Ficam de fora: `review:*` (aprovar e descartar itens, R6), `workspace:export` e `workspace:import` (R8). [src: Q1 a Q3 de 1.1]

**Problema que pesa mais.** Duas escritas novas e delicadas: as tentativas de prática (que alimentam a calibração e o feedback) e as operações destrutivas, apagar workspace e juntar ou apagar tópicos, que mexem em muitos itens de uma vez. Uma regra de liberação do feedback diferente da do Electron muda o que o estudante vê e quando. [src: R4 § 1.1]

**Usuário.** O estudante, único usuário do app, no desktop e no tablet. [src: 261127-kmp-foundation § 1.1]

**Dados e convívio.** Como na R4: o app novo só grava numa pasta própria, cópia dos dados do Electron, marcada pelo próprio app; os dois apps não disputam arquivos. O registro de workspaces (`app.db`) também fica nessa pasta. [src: R4 § 1.1, A3]

**Telas.** Layout adaptável, desktop e tablet, testado no desktop e no emulador `tablet`; o aparelho real continua pendência humana. [src: R4 § 1.1]

**Medidas de sucesso.**

| ID | Medida | Como se verifica |
|---|---|---|
| SM-1 | Responder, abrir o feedback e liberar blocos dão as mesmas respostas e as mesmas linhas gravadas que o núcleo TypeScript, incluindo a regra de liberação | fixtures gravadas pelo TS e repetidas pelo Kotlin |
| SM-2 | O pré-teste e o caderno de erros (lista e card criado) dão o mesmo resultado que o Electron | fixtures de paridade |
| SM-3 | Criar, renomear e apagar workspaces e renomear, apagar e juntar tópicos dão o mesmo resultado e os mesmos erros que o Electron | fixtures de paridade, com confirmação nas operações destrutivas |
| SM-4 | Os bancos que o Kotlin grava abrem de volta no núcleo do Electron | `reopen.ts` estendido |
| SM-5 | Tudo funciona no desktop e no emulador, offline, sem permissão de rede | execução nos dois e revisão do manifesto |

**Restrições de partida.** AGPL-3.0 [mem: M-6]; código, comentários e commits em inglês, textos ao usuário em pt-BR, cabeçalho nos arquivos de código [mem: M-8]; dados do usuário fora da instalação [mem: M-10]; testes só em cópias temporárias, nunca nas fixtures congeladas nem em dados reais [mem: M-21]; os artefatos não guardam mensagens literais [mem: M-19].

**Partes interessadas.**

| Papel | Quem | O que quer |
|---|---|---|
| Decide | o autor do app (também estudante) | praticar e gerir os dados no app novo com o mesmo comportamento do atual |
| Afetado | o mesmo | continuar usando o Electron até o corte |
| Consultado | nenhum | |

### Assumptions & open questions

- A1 (1.1): o pré-teste entra junto da prática (14 canais) — confirmed: yes (gate 1.1, 2026-11-30)
- A2 (1.1): o caderno de erros tem a lista e a criação de card — confirmed: yes (gate 1.1, 2026-11-30)
- A3 (1.1): workspaces (criar, renomear, apagar) e tópicos (renomear, apagar, juntar) são escritos no app novo, com confirmação nas operações destrutivas — confirmed: yes (gate 1.1, 2026-11-30)
- A4 (1.1): mesma medida de sucesso da R4 (fixtures do TS, repetição no Kotlin, reabertura no Electron) — confirmed: yes (gate 1.1, 2026-11-30)

## 1.3 Feasibility & Constraints

**Veredito.** Viável. Quase tudo reaproveita o que a R2 e a primeira metade da R4 já provaram: SQLite empacotado, escrita transacional, pasta marcada, fixtures do TypeScript e reabertura no Electron.

| ID | Risco ou restrição | Avaliação | Tratamento |
|---|---|---|---|
| K-1 | Regra de liberação do feedback (imediato, no fim do bloco, abandonado) e a mistura de filas | Média: tem relógio e estado entre chamadas | Cenários do TS com relógio movido, como no tempo da R4; regra portada ao `core` sem plataforma |
| K-2 | Criar workspace exige criar um `workspace.db` novo com o esquema completo | Baixa: o Kotlin já tem as migrações SQL do TS (`GeneratedMigrations`) e o controle é a tabela `_migrations` (id e data) | Aplicar as migrações na ordem, cada uma numa transação, e comparar o esquema com o criado pelo TS |
| K-3 | O registro de workspaces é outro banco (`app.db`), com porta de escrita própria | Média: hoje só há escrita por workspace | Nova porta de escrita do registro; criação e exclusão tocam banco e pasta, então um erro no meio não pode deixar pasta sem registro nem registro sem pasta |
| K-4 | Apagar workspace remove a pasta inteira; juntar e apagar tópicos mexem em muitos itens | Alta (destrutivo) | Transação única nos tópicos; no workspace, confirmação digitando o nome; testes só em cópias temporárias [mem: M-21] |
| K-5 | O TS apaga ao abrir as pastas de workspace fora do registro | Risco de perda de dados numa cópia desencontrada | O app novo não apaga órfãs: só as ignora [src: Q1 de 1.3] |
| K-6 | Telas de questão com Markdown, LaTeX, imagens, confiança, blocos e feedback; teclado no desktop, toque e caneta no tablet | Média | Reaproveitar `CardMarkdown`, o tema e o layout adaptável da R4; dica de teclado só no desktop |
| K-7 | A prática registra tempo com a fonte "prática" | Baixa: `time:activity` já existe e o motor conhece a fonte | Ligar a tela ao registro de atividade |
| K-8 | O pré-teste usa rodadas guardadas no banco | A ler em 2.1 | Levantar as tabelas e as regras no reverse engineering |

**Restrições vindas do autor.** Apagar workspace pede a confirmação digitando o nome; nada de lixeira. O app não apaga pastas órfãs. [src: Q1 e Q2 de 1.3]

**Dependências.** R2 e R4 (concluídas). Nenhuma biblioteca nova esperada, então a licença não muda [mem: M-6].

### Assumptions & open questions

- A5 (1.3): as migrações SQL do TypeScript bastam para criar um workspace novo no Kotlin — confirmed: no (verificar no UNIT de workspaces comparando o esquema com o do TS)
- A6 (1.3): o app novo não apaga pastas órfãs — confirmed: yes (gate 1.3, 2026-11-30)
- A7 (1.3): apagar workspace exige digitar o nome — confirmed: yes (gate 1.3, 2026-11-30)

## 1.4 Scope Definition

**Dentro.**

| ID | Item |
|---|---|
| S-1 | Prática: responder questões com confiança, fila e contagens, facetas, ajustes (modo de feedback e blocos), abrir o feedback, liberar bloco e questões abandonadas (`practice:*`, 10 canais) |
| S-2 | Pré-teste: iniciar, responder, resumo e histórico (`pretest:*`, 4 canais) |
| S-3 | Caderno de erros: lista por tópico e criar o card de um erro (`errors:*`, 2 canais) |
| S-4 | Workspaces: criar, renomear e apagar (`workspace:create`, `rename`, `delete`), com a regra de nome único e a confirmação digitando o nome para apagar |
| S-5 | Tópicos: listar, renomear, apagar e juntar (`topics:*`, 4 canais) |
| S-6 | Telas: Praticar e Caderno como seções do menu, tópicos dentro de Estatísticas, criar, renomear e apagar na tela de workspaces; layout adaptável, estados vazio, carregando e erro, pt-BR [src: Q1 de 1.4] |
| S-7 | Contrato: DTOs e erros iguais aos do TS (mesmos códigos, nenhum novo), decodificação com validação |
| S-8 | Fixtures de paridade das novas áreas, geradas pelo TS, e a reabertura no Electron estendida |
| S-9 | CI e matriz de paridade (áreas 1, 8, 9) atualizadas |

**Fora, com destino.**

| Item | Destino |
|---|---|
| `review:*` (aprovar, descartar, editar, restaurar itens) | R6, já em BL-20 |
| `workspace:export` e `workspace:import` (backup) | R8 |
| Limpeza de pastas órfãs ao abrir | não será feita no app novo (A6) |
| Lixeira recuperável de workspaces | não prevista |
| Medições e caneta no tablet real | pendência humana, junto da R4 |
| Sincronização entre aparelhos | R3 |

**Critérios de pronto.** As cinco medidas SM-1 a SM-5 do enquadramento verificadas; as telas aprovadas visualmente pelo autor (desktop e emulador).

**Dependências.** R2 e R4 primeira metade (concluídas).

### Assumptions & open questions

- A8 (1.4): o menu passa a ter Hoje, Estudar, Praticar, Caderno, Tempo e Estatísticas; tópicos dentro de Estatísticas — confirmed: yes (gate 1.4, 2026-11-30)

## 1.6 Rough Mockups

Arquivo: `mockups/rough.html` (HTML autocontido, paleta e temas do app, abas de tela, de estado e de formato; valores fictícios) [mem: M-12].

**Telas.**

| Tela | Onde fica | Estados |
|---|---|---|
| Praticar questões (com confiança, anterior, pular, responder, ajustes das práticas, ver o feedback agora) | seção Praticar do menu | normal, vazio, erro |
| Feedback pendente | aberto a partir de Praticar e de Hoje | normal, vazio, erro |
| Pré-teste (rodada, resumo e histórico) | começa pelo progresso de um material em Estatísticas | normal, vazio, erro |
| Caderno de erros (filtro por tópico, virar card, refazer questões) | seção Caderno | normal, vazio, erro |
| Tópicos (renomear, mesclar, excluir) | dentro de Estatísticas | normal, vazio, erro |
| Workspaces (abrir, criar, renomear, excluir digitando o nome) | tela de workspaces | normal, vazio, erro |

```mermaid
flowchart LR
  Hoje --> Praticar
  Praticar -->|modo bloco ou dia seguinte| Pendente[Feedback pendente]
  Estat[Estatísticas: material] --> Pretest[Pré-teste]
  Estat --> Topicos[Tópicos]
  Praticar --> Caderno
  Caderno -->|virar card| Estudar
  Workspaces --> Hoje
```

**Achado do rascunho.** O pré-teste do app atual começa na Biblioteca, que o app novo ainda não tem; ele passa a começar pelo progresso de cada material em Estatísticas. [src: A9]

### Assumptions & open questions

- A9 (1.6): o pré-teste começa pelo material listado em Estatísticas, e não por uma Biblioteca — confirmed: no (gate 1.6)

## 2.3 Requirements Analysis

### Requisitos funcionais

| ID | Requisito | Por quê | Aceitação |
|---|---|---|---|
| FR-1 | O sistema deve montar a fila de questões da prática e as contagens (`practice:next`, `counts`, `facets`): nunca respondidas, depois erradas da última vez e, com `redo`, as certas; filtros por tópico, material e subtipo; exclusão de ids e intercalação | Núcleo da prática [src: S-1] | Dados os cenários gravados pelo TS, a mesma questão e as mesmas contagens saem em cada passo |
| FR-2 | O sistema deve registrar uma resposta (`practice:answer`): só questão aprovada, alternativa existente, confiança de 1 a 3 (obrigatória se o ajuste pede), gravando a tentativa com o dia de estudo do fuso do aparelho | Alimenta calibração e feedback [src: S-1, SM-1] | A linha em `attempt` e a resposta são iguais às do TS; entrada inválida dá `VALIDATION_ERROR` e nada é gravado |
| FR-3 | O sistema deve aplicar a regra de liberação do feedback: imediato (visível e visto na hora), ao fim do bloco (sem data até a liberação) ou no dia seguinte (na virada do dia de estudo); a resposta só traz o gabarito quando o feedback já é visível | Técnica de estudo central [src: S-1] | Os três modos reproduzem o `releaseAt` e o `seenAt` do TS, inclusive na virada do dia |
| FR-4 | O sistema deve abrir e liberar o feedback (`practice:openFeedback`, `pendingCount`, `releaseBlock`, `releaseAbandoned`): contar o pendente, devolver até o limite marcando como visto, liberar um bloco e liberar o abandonado | Fecha o ciclo do feedback postergado [src: S-1] | Os cenários do TS dão os mesmos números e as mesmas linhas |
| FR-5 | O sistema deve ler e gravar os ajustes das práticas (`practice:settings`, `saveSettings`): modo de feedback, pedir confiança, misturar tópicos, com a validação de tudo ou nada | Os ajustes mudam a prática [src: S-1] | Ajuste inválido dá `VALIDATION_ERROR` com os campos e nada muda |
| FR-6 | O sistema deve oferecer o pré-teste (`pretest:start`, `answer`, `summary`, `history`): elegíveis do material, rodada de 1 a 20 questões, respostas fora da prática e do caderno, resumo e histórico | Técnica de estudo [src: S-2] | Os cenários do TS dão as mesmas questões, o mesmo resumo e o mesmo histórico; nada entra em `attempt` |
| FR-7 | O sistema deve listar o caderno de erros (`errors:list`: entradas por tópico, contagens e tópicos) e criar o card de um erro (`errors:makeCard`), uma vez só | Fecha o laço do erro [src: S-3] | A lista e o card criado, com a execução sintética, são iguais aos do TS; repetir devolve o mesmo card; questão sem erro dá `VALIDATION_ERROR` |
| FR-8 | O sistema deve gerir os tópicos (`topics:list`, `rename`, `merge`, `delete`): nome limpo e único sem diferenciar maiúsculas, mesclagem em transação, exclusão deixa os itens sem tópico | Organização dos dados [src: S-5] | Mensagens, códigos e linhas iguais; `TOPIC_NOT_FOUND` para tópico que não existe |
| FR-9 | O sistema deve criar, renomear e apagar workspaces (`workspace:create`, `rename`, `delete`): nome limpo, até 80 caracteres, único sem diferenciar maiúsculas e acentos; criar gera o banco com as migrações; apagar remove a linha e a pasta; um erro no meio não deixa pasta sem registro nem registro sem pasta | Gestão dos dados [src: S-4] | Os cenários do TS dão as mesmas respostas e o mesmo registro; o esquema criado é igual ao do TS; `WORKSPACE_NOT_FOUND` para id desconhecido |
| FR-10 | O sistema não deve apagar pastas de workspace que não estejam no registro | Proteger a cópia desencontrada [src: A6] | Um teste com pasta órfã mostra que ela continua lá depois de abrir |
| FR-11 | O sistema deve registrar atividade de prática no cronômetro (fonte `practice`) enquanto o estudante interage nas telas de prática e de pré-teste | Tempo por origem [src: S-1] | Responder e navegar nas questões gera `time:activity` com a fonte da prática |
| FR-12 | O sistema deve ter as telas Praticar, Feedback pendente, Pré-teste, Caderno, Tópicos (em Estatísticas) e a gestão de workspaces, com layout adaptável, textos em pt-BR iguais aos do app atual, estados vazio, carregando, erro e somente leitura; a dica de teclado só no desktop; apagar workspace pede digitar o nome | Usar de verdade nos dois formatos [src: S-6, mockups] | Testes de interface por tela e estado; capturas no desktop e no emulador aprovadas pelo autor |
| FR-13 | O sistema deve estender o contrato com os canais acima, com validação das entradas e os mesmos códigos de erro, sem códigos novos | Contrato estável [src: S-7] | Payload inválido dá `VALIDATION_ERROR`; os DTOs decodificam as respostas gravadas pelo TS |
| FR-14 | O sistema deve ter fixtures de paridade para prática, pré-teste, caderno, tópicos e workspaces, geradas pelo TS, determinísticas e regeneráveis por um comando | Paridade verificável [src: S-8] | Duas execuções do gerador dão arquivos idênticos; o Kotlin repete cada cenário |
| FR-15 | O sistema deve ter a CI do `kmp/` cobrindo os novos testes e fixtures, e o teste de reabertura no Electron cobrindo os bancos gravados pelas novas áreas | Evita regressão [src: S-9] | A CI roda os testes de paridade e o `reopen.ts` estendido |
| FR-16 | O sistema deve funcionar offline, sem permissão de rede | Privacidade [src: R4 FR-15] | O manifesto do Android segue sem `INTERNET` |

### Requisitos não funcionais

| ID | Categoria | Requisito | Verificação | Origem |
|---|---|---|---|---|
| NFR-1 | Desempenho | Com 10 mil questões no desktop, montar a fila e a próxima questão em até 300 ms e registrar uma resposta em até 100 ms; no emulador, só como referência | teste de medição com banco montado no teste | [src: R4 NFR-1] |
| NFR-2 | Integridade | Cada operação é uma transação; uma falha não deixa gravação parcial; criar e apagar workspace desfazem o que fizeram se um passo falha | testes que forçam erro no meio | [src: FR-9] |
| NFR-3 | Paridade | Inteiros e textos iguais; reais, se houver, com diferença máxima de 1e-9 | testes de paridade | [src: R4 NFR-3] |
| NFR-4 | Qualidade | Cobertura mínima de 80% de linhas no `core` (Kover) | `koverVerify` | [src: 2.2] |
| NFR-5 | Licença | Dependências novas compatíveis com AGPL-3.0 | lista de licenças | [mem: M-6] |
| NFR-6 | Privacidade | Sem rede; fixtures e testes só com conteúdo fictício; dados reais só numa cópia fora do repositório | revisão do manifesto e das fixtures | [mem: M-2, M-3] |
| NFR-7 | Portabilidade | O código comum evita APIs só de JVM; identificadores, relógio, fuso e arquivos entram por portas | revisão e testes em `commonTest` | [src: R4 NFR-7] |
| NFR-8 | Usabilidade | Alvos de toque de pelo menos 44 px; telas sem quebra nas larguras de desktop e de tablet | testes de interface e capturas | [src: R4 NFR-8] |
| NFR-9 | Manutenibilidade | Spotless e detekt sem violações; cabeçalho em todo arquivo novo | pre-commit e CI | [mem: M-8] |
| NFR-10 | Segurança dos dados | Testes destrutivos só em cópias temporárias; o app nunca apaga pastas fora do registro; apagar workspace exige digitar o nome | testes e revisão | [mem: M-21] |

### Assumptions & open questions

- A14 (2.3): os limites de desempenho da R4 valem também para a prática — confirmed: yes (gate 2.3, 2026-11-30)

## 2.4 User stories

O único usuário é o estudante (também autor do app). Os requisitos de produto são FR-1 a FR-16; as histórias abaixo os cobrem por completo.

| ID | História | Aceitação (resumo) | Requisitos |
|---|---|---|---|
| US-1 | Como estudante, quero praticar questões no app novo (responder com a confiança marcada, escolher quando o gabarito aparece, ver o feedback pendente e ajustar essas opções), para que a prática funcione como no app atual | Dado um workspace, quando respondo no modo ao fim do bloco, então o gabarito só aparece quando libero o bloco; no modo imediato aparece já; a tentativa gravada é igual à do app atual | FR-1, FR-2, FR-3, FR-4, FR-5, FR-11, FR-12 |
| US-2 | Como estudante, quero fazer um pré-teste de um material antes de estudá-lo, para medir o que já sei sem sujar as estatísticas | Dado um material com questões aprovadas, quando faço uma rodada, então vejo o resumo e o histórico e nada entra na prática | FR-6, FR-12 |
| US-3 | Como estudante, quero ver meu caderno de erros e virar um erro em card, para reforçar o que errei | Dado um erro, quando peço o card, então ele entra uma vez só na fila de estudo | FR-7, FR-12 |
| US-4 | Como estudante, quero renomear, juntar e excluir tópicos, para manter meus dados organizados | Dados dois tópicos parecidos, quando junto, então os itens passam para o escolhido; excluir deixa os itens sem tópico | FR-8, FR-12 |
| US-5 | Como estudante, quero criar, renomear e apagar workspaces no app novo, sem apagar nada por engano | Dado um nome repetido, o app recusa; para apagar preciso digitar o nome; pastas fora do registro não são apagadas | FR-9, FR-10, FR-12 |
| US-6 | Como estudante, quero as mesmas telas no desktop e no tablet, com atalhos de teclado só no desktop e botões nos dois, para estudar onde eu estiver | Dadas as larguras de desktop e de tablet, a navegação e os toques se adaptam e nada quebra | FR-12 |
| US-7 | Como estudante que estuda offline e protege seus dados, quero que o app não use rede e só grave em pastas de cópia, para estudar em qualquer lugar sem risco | O manifesto não declara rede; os testes destrutivos usam cópias | FR-16 |
| US-8 | Como mantenedor, quero fixtures, contrato e CI que provem a paridade das novas áreas, para a sincronização e a migração se apoiarem nelas | O gerador produz fixtures idênticas; o contrato decodifica tudo; a CI roda a paridade e a reabertura | FR-13, FR-14, FR-15 |

### Rastreabilidade FR para história

| FR | História |
|---|---|
| FR-1 a FR-5, FR-11 | US-1 |
| FR-6 | US-2 |
| FR-7 | US-3 |
| FR-8 | US-4 |
| FR-9, FR-10 | US-5 |
| FR-12 | US-1 a US-6 |
| FR-13 a FR-15 | US-8 |
| FR-16 | US-7 |

Os requisitos não funcionais valem para todas as histórias e são verificados nos Units (2.7): NFR-1 e NFR-2 nos Units de prática, de workspaces e de tópicos, NFR-3 nos testes de paridade, NFR-4, NFR-5 e NFR-9 em toda a intent, NFR-6 e NFR-7 no `core`, NFR-8 nas telas, NFR-10 nos Units destrutivos.
