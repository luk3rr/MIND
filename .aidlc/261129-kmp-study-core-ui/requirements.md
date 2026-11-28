# Requisitos — kmp-study-core-ui

## Original request

Pedido do autor, reescrito pela intenção (regra M-19: os artefatos do AI-DLC não guardam as mensagens literais).

Abrir a intent R4 do roadmap (`.aidlc/roadmap.md`, BL-18): levar o estudo do MIND para o app multiplataforma, com cards (FSRS), prática, revisão, estatísticas, tempo e "hoje", no desktop e no Android, offline, em Compose. Condições informadas pelo autor:

- o app novo só entra em produção depois que a migração terminar, então os dois apps não precisam conviver sobre a mesma pasta de dados; o app novo grava só numa pasta própria (cópia dos dados), nunca na do Electron;
- o tablet real ainda não está disponível; o trabalho segue no desktop e no emulador `tablet`, e o que depender do aparelho fica como pendência humana.

Origem: BL-18 / R4 do roadmap. Depende da R2 (concluída).

## 1.1 Intent & stakeholders

**Intenção, em termos de produto.** O app multiplataforma (R2) já abre uma cópia dos dados do MIND e mostra um card com a prévia do agendamento, mas só lê. Esta intent faz dele um app em que se **estuda de verdade**: responder um card, gravar a revisão, ver a fila de hoje, acompanhar o tempo e as metas e ler as estatísticas, no desktop e no Android, offline. [src: roadmap R4, BL-18]

**Fatia desta intent.** A R4 foi dividida em duas por tamanho (cerca de 50 canais). Esta é a primeira, o **laço de estudo**: estudo e fila de hoje (área 7 da matriz de paridade), tempo e metas (11) e estatísticas e calibração (10). A segunda, a abrir depois, leva prática, pré-teste e feedback postergado (8), caderno de erros (9), criar, renomear e apagar workspaces (1) e os tópicos da revisão (6). [src: Q1 de 1.1; `.aidlc/parity-matrix.md`]

**Problema que pesa mais.** Gravar revisões é a primeira escrita do app novo nos dados do estudante. Um agendamento que difere do Electron, ou uma escrita que corrompe o banco, estraga o histórico de estudo. A paridade tem de ser exata e a escrita, segura. [src: roadmap § Riscos]

**Usuário.** O estudante, único usuário do app, no desktop e no tablet. [src: 261127-kmp-foundation § 1.1]

**Dados e convívio.** O app novo só entra em produção depois da migração (R8). Até lá ele grava somente numa pasta própria, com uma **cópia** da pasta de dados do Electron, e nunca na pasta original; os dois apps não disputam arquivos e o BL-23 segue adiado. Quem faz a cópia e quando (a pasta de dados reais fica fora do repositório) é confirmado no momento de testar com dados reais. [src: Q2 de 1.1; backlog BL-23; mem: M-2, M-3]

**Telas.** Um layout adaptável, que serve à janela do desktop e à tela do tablet, testado no desktop e no emulador `tablet`. O tablet real ainda não está disponível; o que depender dele fica como pendência humana. [src: Q3 de 1.1]

**Medidas de sucesso.**

| ID | Medida | Como se verifica |
|---|---|---|
| SM-1 | Uma sessão de estudo no app novo grava a revisão e o agendamento resultante é idêntico ao do núcleo atual (estado do card, `reps`, `lapses`, vencimento e registro da revisão) | testes de paridade com vetores gerados pelo núcleo TypeScript |
| SM-2 | A fila de hoje, o tempo e as metas dão o mesmo resultado que o Electron para os mesmos dados | testes de paridade com bancos de exemplo e capturas lado a lado |
| SM-3 | As estatísticas e a calibração dão os mesmos números que o Electron para os mesmos dados | testes de paridade |
| SM-4 | O banco original nunca é alterado; o app grava só na cópia e o banco abre de volta no Electron | hash do original, teste de abertura no núcleo TypeScript |
| SM-5 | O estudo funciona no desktop e no emulador, offline, sem declarar permissão de rede | execução nos dois e revisão do manifesto |

**Restrições de partida.** AGPL-3.0, então toda dependência nova precisa ser compatível [mem: M-6]. Código, comentários e commits em inglês, textos ao usuário em pt-BR, cabeçalho nos arquivos de código [mem: M-8]. Dados do usuário fora da instalação [mem: M-10]. Fixtures e testes só com conteúdo fictício [mem: M-2]. Arquivos públicos, sem nome do autor nem finalidade pessoal [mem: M-3]. As bibliotecas de Markdown capazes de rede (Coil, Ktor) têm de ser bloqueadas antes de mostrar conteúdo externo [src: parity R2 § achados].

**Partes interessadas.**

| Papel | Quem | O que quer |
|---|---|---|
| Decide | o autor do app (também estudante) | estudar no app novo com o mesmo comportamento do atual |
| Afetado | o mesmo | continuar estudando no Electron até o corte |
| Consultado | nenhum | |

### Assumptions & open questions

- A2 (1.1): a R4 se divide em duas intents; esta cobre estudo e fila de hoje, tempo e metas, estatísticas e calibração — confirmed: yes (gate 1.1, 2026-11-29)
- A3 (1.1): o app grava só numa cópia da pasta de dados; a cópia é feita fora do repositório e a forma exata (por quem, quando) é confirmada ao testar com dados reais; a resposta do autor foi curta e pode ser lida de duas maneiras — confirmed: yes (gate 1.1, 2026-11-29; o detalhe de quem copia segue aberto até o teste com dados reais)
- A4 (1.1): layout adaptável para desktop e tablet — confirmed: yes (Q3 de 1.1)

## 1.3 Feasibility & Constraints

**Avaliação.** Viável, com risco moderado e concentrado na escrita. O código TypeScript a portar é pequeno e bem coberto por testes: cerca de 2,2 mil linhas de produção em `study` (agendador, intercalação, renderização, serviço), `today`, `time` (serviço de 611 linhas) e `stats` (serviço e tópicos), com testes ao lado. O agendador FSRS-6, o card com Markdown e LaTeX e as prévias já existem no app novo (R2). O que falta é gravar, a fila do dia, o tempo e as estatísticas. [src: `src/core/{study,today,time,stats}`; R2 § Resumos]

**Restrições.**

| Tema | Restrição |
|---|---|
| Dados | O app novo grava só numa cópia da pasta de dados; o banco original nunca é tocado [src: A3 de 1.1] |
| Compatibilidade | O banco gravado pelo app novo tem de abrir de volta no Electron: mesmas tabelas, mesmas migrações aplicadas, mesmo formato do `fsrs_json` [src: R2 ADR-1, A14] |
| Paridade | Mesmo resultado que o núcleo TypeScript para os mesmos dados (agendamento, fila, tempo, estatísticas) [src: SM-1 a SM-3] |
| Plataformas | Desktop (Linux e Windows) e Android; offline; sem permissão de rede [src: SM-5] |
| Licença | AGPL-3.0; dependências novas compatíveis [mem: M-6] |
| Ambiente | Sem tablet real; emulador `tablet` e desktop [src: pedido do autor] |

**RAID.**

| Tipo | ID | Item | Resposta |
|---|---|---|---|
| Risco | K-1 | Escrever com o SQLite empacotado em modo WAL a partir do app novo pode divergir do `better-sqlite3` (pragmas, `-wal`, bloqueio) e deixar o banco que o Electron não abre | Testar a abertura do banco gravado pelo núcleo TypeScript (SM-4) e fixar os pragmas iguais aos do Electron |
| Risco | K-2 | Escrita é a primeira do app novo: um erro corrompe o histórico | Operar só em cópia, transação por revisão, teste de hash do original e de reabertura no Electron |
| Risco | K-3 | "Hoje" depende de fuso horário e de hora de corte do dia; relógios diferentes mudam a fila | Porta de relógio injetada (já usada no `StudyService`) e vetores com datas fixas, inclusive viradas de dia e fuso |
| Risco | K-4 | Estatísticas e calibração usam contas com ponto flutuante e ordenação; a saída pode diferir na última casa | Comparar com tolerância definida por campo, e igualdade exata nos inteiros |
| Risco | K-5 | O tempo de estudo tem cronômetro e eventos (`time:changed`, `window:focus-requested`); o ciclo de vida no Android difere do Electron (app em segundo plano, tela apagada) | Modelar o cronômetro por instantes gravados, não por contagem em memória; comportamento em segundo plano decidido no 2.8 |
| Risco | K-6 | As bibliotecas de Markdown trazem Coil e Ktor, capazes de rede, e passam a mostrar conteúdo de dados reais | Bloquear rede nessas bibliotecas e manter o manifesto sem `INTERNET` |
| Dependência | D-1 | R2 concluída (contrato, driver SQLite, FSRS, cartão, CI) | feita |
| Dependência | D-2 | Núcleo TypeScript como referência: fixtures geradas por `pnpm fixtures:parity`, estendidas para fila, tempo e estatísticas | UNIT próprio |
| Pendência | I-1 | A CI do `kmp/` ainda não rodou no GitHub (precisa de `git push`) | do autor |

**Recomendação: GO.** Os riscos são conhecidos, têm teste que os pega e nenhum bloqueia o início. A escrita (K-1 e K-2) vem cedo, no primeiro Unit, antes da fila, do tempo e das estatísticas. Se a reabertura no Electron falhar, a intent para e a decisão do driver é revista.

### Assumptions & open questions

- A5 (1.3): o SQLite empacotado, aberto em leitura e escrita com os mesmos pragmas do Electron, produz um banco que o Electron abre sem erro — confirmed: no (provar no primeiro Unit; falha para a intent)
- A6 (1.3, corrigida em 2.1): o fuso do dia de estudo vem do relógio do aparelho (injetável), com hora de rollover fixa; não vem do banco. A premissa original estava errada — confirmed: yes (gate 2.1, 2026-11-29)

## 1.4 Scope Definition

Esta intent entrega a paridade completa de **21 canais** do núcleo atual: estudo e "hoje" (6), tempo e metas (12, mais o evento `time:changed`) e estatísticas (3), com telas em Compose para desktop e Android, gravando só numa cópia dos dados. [src: Q1 de 1.4, `.aidlc/parity-matrix.md` áreas 7, 10 e 11]

**Dentro.**

| ID | Item | Canais ou fonte |
|---|---|---|
| S-1 | Escrita segura: abrir a cópia em leitura e escrita com os pragmas do Electron, uma transação por operação, banco que o Electron abre de volta | K-1, K-2, SM-4 |
| S-2 | Estudo: próximo card, avaliar (grava `card_state` e o registro da revisão), desfazer a última avaliação, fila de hoje, ajustes de estudo | `study:next`, `study:rate`, `study:undo`, `study:today`, `study:saveSettings` |
| S-3 | Resumo de hoje | `today:summary` |
| S-4 | Tempo de estudo: iniciar, pausar, retomar, parar, estado, registro de atividade nos cartões (`time:activity`, que liga a contagem automática), sessões, apagar sessão, estatísticas de tempo, ajustes e metas; pausa automática ao sair do app (no Android, app em segundo plano) | `time:start`, `time:stop`, `time:pause`, `time:resume`, `time:blur`, `time:state`, `time:sessions`, `time:deleteSession`, `time:activity`, `time:stats`, `time:getSettings`, `time:saveSettings`, evento `time:changed` |
| S-5 | Estatísticas e calibração, com paridade numérica | `stats:overview`, `stats:calibration`, `stats:materials` |
| S-6 | Telas adaptáveis (desktop e tablet) para estudar, ver hoje, o tempo e as estatísticas, com Markdown e LaTeX nos cards | SM-5, A4 |
| S-7 | Fixtures de paridade estendidas (revisão gravada, fila, tempo, estatísticas) geradas pelo núcleo TypeScript, e a CI do `kmp/` cobrindo-as | D-2 |
| S-8 | Contrato do núcleo (Kotlin e fixtures) estendido com os canais acima, com a mesma regra de versionamento e de erros da R2 | R2 § 2.8 |

**Fora (e para onde vão).**

| Item | Destino |
|---|---|
| Prática, pré-teste e feedback postergado; caderno de erros; criar, renomear e apagar workspaces; tópicos da revisão | R4b (BL-24) |
| Aprovar e descartar itens gerados; geração, importação e busca | R6 |
| Sincronização por LAN | R3 |
| Leitor de PDF e anotações | R5 (a prova de conceito da R2 fica como está) |
| Backup, exportação e migração dos dados do Electron | R8 |
| Trava de escritor único no Electron | BL-23 (adiado) |
| Instaladores (.deb, Windows, APK assinado) | R8, ou antes se a R3 precisar |
| Teste no tablet real | pendência humana quando o aparelho chegar |
| iOS e web | fora do roadmap |

**Sinais de que a intent terminou.** As cinco medidas de 1.1 verdadeiras; os 21 canais com teste de paridade verde; o banco gravado abre de volta no Electron; estudar uma sessão inteira funciona no desktop e no emulador, offline. [src: SM-1 a SM-5]

### Assumptions & open questions

- A7 (1.4): "estudar" no app novo grava no formato exato do Electron, sem campos novos; qualquer coluna ou tabela nova fica para uma intent com migração conjunta — confirmed: yes (gate 1.4, 2026-11-29)
- A8 (1.4): o comportamento do cronômetro em segundo plano no Android replica a regra do `time:blur` (pausa e retoma), com a decisão fina no 2.8 — confirmed: yes (gate 1.4, 2026-11-29)

## 1.6 Rough Mockups

Arquivo: `mockups/rough.html` (HTML autocontido, paleta e temas do app atual, valores fictícios) [mem: M-12]. Quatro telas, em dois formatos (desktop com menu lateral; tablet com menu inferior e alvos de toque de 44 px), com temas claro e escuro e os estados normal, vazio e erro.

| Tela | O que mostra | Canais |
|---|---|---|
| Hoje | Vencidos, aprendendo, novos, feitos hoje, meta diária de cards e de tempo, botão "Estudar agora" | `today:summary`, `study:today` |
| Estudar | Card com Markdown e LaTeX, contagem restante, mostrar resposta, quatro notas com o intervalo de cada uma, desfazer, atalhos | `study:next`, `study:rate`, `study:undo` |
| Tempo | Cronômetro (iniciar, pausar, retomar, encerrar), tópico, meta, origem do tempo, sessões de hoje com apagar, ajustes; no estado "erro", pausa por o app ter ido para segundo plano | `time:*`, evento `time:changed` |
| Estatísticas | Sequência, maior sequência, retenção de 30 dias, atividade de 30 dias, calibração, progresso por material | `stats:overview`, `stats:calibration`, `stats:materials`, `time:stats` |

**Decisões de layout para o gate.**

- Um só conjunto de telas; o formato muda só a navegação (lateral no desktop, inferior no tablet) e a largura. Alvos de toque de pelo menos 44 px em todos os formatos.
- A nota de cada botão mostra o intervalo previsto (já calculado desde a R2).
- Erro de escrita é um aviso na própria tela, sem perder o card atual; nada é gravado pela metade.
- Textos iguais aos do app atual (`strings.ts`), em pt-BR.

### Assumptions & open questions

- A9 (1.6): a navegação do tablet é inferior e a do desktop é lateral, com as mesmas quatro entradas; as áreas da R4b (prática, caderno) entram depois no mesmo menu — confirmed: yes (gate 1.6, 2026-11-29)

## 2.3 Requirements

Sobre o escopo S-1 a S-8 (1.4). Cada requisito é verificável; a paridade se refere ao núcleo TypeScript atual para os mesmos dados.

### Requisitos funcionais

| ID | Requisito | Por quê | Aceitação |
|---|---|---|---|
| FR-1 | O sistema deve gravar somente dentro da pasta de dados do app novo e recusar abrir em escrita qualquer caminho fora dela | O banco do Electron nunca é alterado [src: 1.1, A3] | Dado um caminho de dados que não é o do app novo, quando se pede escrita, então falha com erro e nada é aberto; um teste confere o hash do original antes e depois |
| FR-2 | O sistema deve abrir um workspace em leitura e escrita com os mesmos pragmas do Electron (chaves estrangeiras e WAL), mantendo as migrações aplicadas | Compatibilidade de formato [src: K-1, A5] | Dada uma cópia do banco de exemplo, quando o Kotlin grava e o núcleo TypeScript a abre, então abre sem erro e lê os mesmos valores |
| FR-3 | O sistema deve avaliar um card (`study:rate`), gravando o estado do card e o registro da revisão numa só transação, com o resultado do agendador idêntico ao do núcleo atual | Revisões não podem mudar ao migrar [src: SM-1] | Dados os vetores do TypeScript, quando se avalia, então `fsrs_json`, `due`, `state`, `reps`, `lapses`, `rating`, `previous_state_json`, `day` e `duration_ms` são iguais; item inexistente dá `ITEM_NOT_FOUND`; item que não é card aprovado dá `VALIDATION_ERROR`; falha no meio não grava nada |
| FR-4 | O sistema deve desfazer a última avaliação do workspace (`study:undo`) | Parte da paridade de estudo [src: S-2] | Dada uma avaliação feita, quando se desfaz, então o card volta ao estado anterior (ou perde o estado se era novo) e a linha do registro some; sem avaliações devolve "nada a desfazer" |
| FR-5 | O sistema deve montar a fila e as contagens de hoje (`study:next`, `study:today`): aprendendo, revisões até o fim do dia, novos limitados por dia, antecipar, filtros por tópico e material e intercalação | O núcleo da sessão de estudo [src: S-2] | Dados bancos e datas fixas (inclusive viradas de dia e fusos), quando se pede a fila, então a ordem e as contagens são iguais às do TypeScript |
| FR-6 | O sistema deve ler e gravar os ajustes de estudo (`study:saveSettings`) com os mesmos limites e validações | Os ajustes mudam o agendamento [src: S-2] | Dado um ajuste fora do limite, quando se grava, então `VALIDATION_ERROR` e nada muda; ajuste válido altera o agendamento seguinte como no TypeScript |
| FR-7 | O sistema deve informar o resumo da biblioteca (`today:summary`) | Paridade [src: S-3] | Dado o banco de exemplo, o resumo traz as mesmas contagens do TypeScript |
| FR-8 | O sistema deve controlar o tempo de estudo (`time:start`, `pause`, `resume`, `stop`, `state`, `activity`) com contagem manual e automática por atividade registrada, ociosidade, fontes (cartões, prática, leitura, manual) e divisão na virada do dia | Paridade de tempo [src: S-4] | Dada uma sequência de eventos com relógio fixo, quando se executa, então estado, segundos por fonte e sessões gravadas são iguais às do TypeScript |
| FR-9 | O sistema deve listar e apagar sessões, calcular as estatísticas de tempo de 7 e 30 dias, e ler e gravar os ajustes de tempo e a meta (`time:sessions`, `deleteSession`, `stats`, `getSettings`, `saveSettings`) | Paridade [src: S-4] | Os mesmos dados dão os mesmos números; ajuste fora do limite dá `VALIDATION_ERROR` |
| FR-10 | O sistema deve pausar a contagem automática quando o app perde o foco (desktop) ou vai para segundo plano (Android) e retomá-la na interação seguinte | Paridade do `time:blur` [src: S-4, A8] | Dada a contagem automática ativa, quando o app perde o foco, então fica pausada com motivo "blur"; ao interagir, volta a contar |
| FR-11 | O sistema deve calcular as estatísticas (`stats:overview`, `stats:calibration`, `stats:materials`): sequência, maior sequência, retenção de 30 dias, atividade de 30 dias, calibração por nível de confiança e progresso por material com o foco sugerido | Paridade [src: S-5] | Os mesmos dados dão os mesmos números: inteiros e textos exatos, reais até 1e-9 |
| FR-12 | O sistema deve ter as telas Hoje, Estudar, Tempo e Estatísticas, com layout adaptável a desktop e tablet, Markdown e LaTeX no card, estados vazio e erro e textos em pt-BR iguais aos do app atual | Estudar de verdade nos dois formatos [src: S-6, mockup 1.6] | Dado o banco de exemplo, quando se percorre cada tela no desktop e no emulador, então os dados aparecem e o erro de escrita mostra um aviso sem perder o card atual |
| FR-13 | O sistema deve estender o contrato do núcleo com os canais acima, com validação das entradas e os mesmos códigos de erro | Contrato estável para R3 a R6 [src: S-8] | Dado um payload inválido, quando decodificado, então `VALIDATION_ERROR`; os DTOs decodificam todos os campos das fixtures |
| FR-14 | O sistema deve ter fixtures de paridade para fila, avaliar e desfazer, tempo e estatísticas, geradas pelo núcleo TypeScript, determinísticas e regeneráveis por um comando | Paridade verificável [src: S-7] | Dado o comando de geração, duas execuções dão arquivos idênticos e o teste de frescor falha se o núcleo mudar |
| FR-15 | O sistema deve funcionar offline, sem declarar permissão de rede, e as bibliotecas de Markdown capazes de rede não podem acessá-la | Privacidade [src: K-6] | O manifesto do Android não declara `INTERNET`; um teste mostra que um card com imagem remota não faz requisição |
| FR-16 | O sistema deve ter a CI do `kmp/` cobrindo os novos testes e as novas fixtures | Evita regressão [src: 2.2] | A CI roda os testes de paridade e o teste de reabertura no Electron |

### Requisitos não funcionais

| ID | Categoria | Requisito | Verificação | Origem |
|---|---|---|---|---|
| NFR-1 | Desempenho | Com 10 mil itens no desktop, montar a fila e o próximo card em até 300 ms e avaliar um card em até 100 ms; no emulador, só como referência | teste de medição com banco montado no teste | [src: Q1 de 2.3] |
| NFR-2 | Integridade | O banco original do Electron nunca muda; cada operação é uma transação; uma falha não deixa gravação parcial | hash antes e depois; teste que força erro no meio | [src: FR-1, FR-3] |
| NFR-3 | Paridade | Inteiros e textos iguais; reais com diferença máxima de 1e-9 | testes de paridade com a tolerância declarada na fixture | [src: Q2 de 2.3] |
| NFR-4 | Qualidade | Cobertura mínima de 80% de linhas no `core` (Kover) | `koverVerify` na CI | [src: 2.2] |
| NFR-5 | Licença | Dependências novas compatíveis com AGPL-3.0 | lista de licenças revisada | [mem: M-6] |
| NFR-6 | Privacidade | Sem rede; fixtures e testes só com conteúdo fictício; dados reais só numa cópia fora do repositório, nunca commitados | revisão do manifesto e das fixtures; `git status` limpo de dados reais | [mem: M-2, M-3] |
| NFR-7 | Portabilidade | O código comum evita APIs só de JVM; relógio, fuso e arquivos entram por portas, com adaptadores por alvo | revisão e testes em `commonTest` | [src: R2 NFR-7] |
| NFR-8 | Usabilidade | Alvos de toque de pelo menos 44 px; as telas não quebram nas larguras de desktop e de tablet | testes de interface e capturas | [src: 1.6] |
| NFR-9 | Manutenibilidade | Spotless e detekt sem violações; cabeçalho em todo arquivo novo | pre-commit e CI | [mem: M-8] |
| NFR-10 | Resiliência | Fechar o app ou perder o foco não perde mais do que o intervalo de gravação (30 s) de tempo de estudo; o encerramento limpo grava tudo | teste com relógio fixo que interrompe o cronômetro | [src: `TimeService.flush`] |

### Assumptions & open questions

- A13 (2.3): o código de erro para "caminho de escrita não permitido" é novo ou reaproveita um dos 31 existentes; decidir no 2.8 — confirmed: yes (gate 2.3, 2026-11-29)
- A14 (2.3): a medição de desempenho do tablet é manual do autor quando o aparelho chegar; no emulador vale só como referência — confirmed: yes (gate 2.3, 2026-11-29)

## 2.4 User stories

O único usuário é o estudante (também autor do app). Os requisitos de produto são FR-1 a FR-16; as histórias abaixo os cobrem por completo.

| ID | História | Aceitação (resumo) | Requisitos |
|---|---|---|---|
| US-1 | Como estudante, quero estudar uma sessão de cards no app novo (ver o card com fórmulas, mostrar a resposta, dar a nota, ver o próximo intervalo, desfazer a última nota e ajustar meu limite de novos), para que meu agendamento continue igual ao do app atual | Dado um workspace, quando respondo cinco cards com notas diferentes, então cada card tem o vencimento previsto; "Desfazer" volta o último; um ajuste fora do limite é recusado com aviso | FR-3, FR-4, FR-5, FR-6, FR-12 |
| US-2 | Como estudante, quero ver em "Hoje" o que preciso fazer (vencidos, aprendendo, novos, feitos e a meta), para decidir se estudo agora | Dado o banco de exemplo, a tela mostra os mesmos números do app atual e o botão "Estudar agora" abre a sessão; sem cards mostra a tela vazia | FR-5, FR-7, FR-12 |
| US-3 | Como estudante, quero medir meu tempo de estudo (cronômetro manual ou automático, pausa quando eu saio do app, sessões, metas e ajustes), para acompanhar a meta do dia | Dado o cronômetro automático, quando o app vai para segundo plano, então pausa e, ao voltar a interagir, retoma; as sessões do dia listam a duração por fonte e permitem apagar uma | FR-8, FR-9, FR-10, FR-12 |
| US-4 | Como estudante, quero ver minhas estatísticas (sequência, retenção, atividade, calibração e progresso por material), para saber onde reforçar | Dado o banco de exemplo, os números são iguais aos do app atual; sem revisões a tela é vazia | FR-11, FR-12 |
| US-5 | Como estudante, quero que o app novo nunca estrague meus dados do app atual, para estudar nos dois sem medo | Dado o caminho de dados do app atual, o app novo recusa gravar nele; uma cópia gravada pelo app novo abre no app atual e mostra as mesmas revisões | FR-1, FR-2 |
| US-6 | Como estudante, quero usar as mesmas telas no desktop e no tablet, com navegação e toques adequados a cada um, para estudar onde eu estiver | Dadas as larguras de desktop e de tablet, a navegação muda (lateral ou inferior), os alvos têm pelo menos 44 px e nada quebra | FR-12 |
| US-7 | Como estudante que estudará offline, quero que o app não use rede nem peça permissão de rede, para estudar em qualquer lugar e sem expor meus dados | O app abre e funciona sem conexão; o manifesto não declara rede; um card com imagem remota não faz requisição | FR-15 |
| US-8 | Como mantenedor do app, quero fixtures, contrato e CI que provem a paridade das novas funções, para as próximas intents (sincronização, prática) não precisarem refazê-las | Dado o comando de geração, as fixtures saem idênticas; o contrato decodifica todos os campos; a CI roda os testes de paridade e de reabertura no Electron | FR-13, FR-14, FR-16 |

### Rastreabilidade FR para história

| FR | História |
|---|---|
| FR-1, FR-2 | US-5 |
| FR-3, FR-4, FR-6 | US-1 |
| FR-5 | US-1, US-2 |
| FR-7 | US-2 |
| FR-8, FR-9, FR-10 | US-3 |
| FR-11 | US-4 |
| FR-12 | US-1, US-2, US-3, US-4, US-6 |
| FR-13, FR-14, FR-16 | US-8 |
| FR-15 | US-7 |

Os requisitos não funcionais valem para todas as histórias e são verificados nos Units (2.7): NFR-1 e NFR-2 nos Units de escrita e de fila, NFR-3 nos testes de paridade, NFR-4, NFR-5 e NFR-9 em toda a intent, NFR-6 e NFR-7 no `core`, NFR-8 nas telas, NFR-10 no tempo.

