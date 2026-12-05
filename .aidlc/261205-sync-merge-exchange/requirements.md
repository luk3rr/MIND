# Requisitos — sync-merge-exchange (BL-42, parte 2)

## Original request

Abrir a segunda intent da sincronização contínua (BL-42), "fusão e troca incremental", e levá-la até o código
verificado: fusão de produção, mensagens e cursor por par, primeiro envio por cópia inteira, três ou mais aparelhos
desde o desenho, tradução de identificadores locais para `uid`, recálculo da ordem local, tópicos de mesmo nome e
renomear tópico, limpeza das marcas, revisão recebida sem aparelho e testes aleatórios de convergência na suíte.
Continuidade e telas, arquivos originais e Android ficam para intents seguintes. Acréscimo do dono durante a
elaboração: uma tela simples e discreta com o histórico da sincronização (o que foi enviado ou recebido, para quem ou
de quem, e se houve sucesso ou falha). [reescrito, M-19] [src: .aidlc/backlog.md BL-42]

## 1.1 Intent & stakeholders

**Problema.** Sincronizar hoje copia o banco inteiro de um workspace; se os dois aparelhos mudaram, a pessoa escolhe um
lado e o outro só fica como cópia de segurança. O planejamento de estudos não sincroniza.
[src: docs/sync-protocol.md, 261204-study-planning]

**Intenção.** Juntar as mudanças dos dois lados, linha por linha, trocando só o que o outro ainda não viu, e mostrar o
que foi trocado.

| Papel      | Quem                                                                     |
|------------|--------------------------------------------------------------------------|
| Decide     | O autor do projeto                                                       |
| Afetado    | Quem estuda com o MIND em mais de um aparelho                            |
| Consultado | O estudo 261203-sync-live-feasibility e a intent 261204-sync-format-conversion |

| ID   | Sinal de sucesso                                                                                           |
|------|------------------------------------------------------------------------------------------------------------|
| SM-1 | Dois aparelhos mudam o mesmo workspace e, depois de sincronizar, ficam iguais, sem escolher um lado         |
| SM-2 | O mesmo vale com três aparelhos, em qualquer ordem de pares                                                |
| SM-3 | A pessoa vê no histórico o que foi enviado e recebido, com quem, e se deu certo                             |
| SM-4 | O planejamento de estudos passa de um aparelho a outro sem exportar arquivo                                |

### Decisões do dono

| ID   | Decisão                                                                                                   |
|------|-----------------------------------------------------------------------------------------------------------|
| D-1  | A fusão é ligada no app: o botão e a troca automática ao achar o aparelho juntam os dois lados. Aviso ao par depois de gravar e telas que se atualizam sozinhas ficam para a intent seguinte |
| D-2  | O planejamento entra, como última unit                                                                    |
| D-3  | Commits direto na `main` [mem: M-36]                                                                      |
| D-4  | Rota: 1.1, 1.4, 2.1 (reuso), 2.3, 2.6, 2.7, 2.9, 3.5, 3.6; com a tela nova, entram 1.6 e 2.5; sem Operations |
| D-5  | Apagar vence: material, conversa, tópico, revisão desfeita e intervalo apagados continuam apagados, mesmo com gravação mais nova do outro lado. Agenda do card, imagem e ajustes seguem a gravação mais recente |
| D-6  | Limpeza: depois que todos os pares receberam o apagamento, o texto de material e de conversa apagados é esvaziado; as linhas ficam |
| D-7  | Com a sincronização ligada, o planejamento é juntado com todo aparelho pareado, sem opção separada          |
| D-8  | Tela de histórico simples e discreta: contagens por tipo, com nomes ao abrir uma linha                     |
| D-9  | Um botão "Histórico" na tela de sincronização, sem entrada no menu; ficam as 200 trocas mais recentes; troca sem mudança não é listada, falha sempre é |
| D-10 | A regra M-44 volta às regras ativas                                                                       |
| D-11 | Relógio errado: recusar a troca e reparar o próprio aparelho (proposta trazida na construção)             |

### Assumptions & open questions

- Nenhuma.

## 1.4 Scope

| Dentro | Fora |
|---|---|
| Fusão por linha do `workspace.db` e do `planning.db` | Avisar o par depois de gravar, pausar a troca (intent de continuidade) |
| Troca só do que o par não viu, com cursor por par | Atualizar telas abertas com o que chegou |
| Primeiro envio: cópia inteira ou junção do estado inteiro | Lista de versões substituídas e restauração (as versões já passam a ser guardadas) |
| Três ou mais aparelhos | Arquivos originais dos materiais (continuam não viajando; imagens viajam) |
| Tópicos de mesmo nome e renomear | Prova em aparelho Android |
| Esvaziar o conteúdo do que foi apagado | Remover linhas marcadas |
| Substituir a troca por cópia inteira e a escolha de lado no app | |
| Tela de histórico da sincronização | |

### Assumptions & open questions

- ASSUMPTION A-1: ao fim desta intent a sincronização **não é ao vivo**: acontece pelo botão e quando um aparelho
  pareado é descoberto, e uma tela já aberta só mostra o que chegou ao ser reaberta. [D-1]

## 1.6 / 2.5 Mockups

`mockups/sync-history.html`: a tela de sincronização com o botão "Histórico", o histórico (com registros, linha aberta,
falha, vazio, carregando, erro ao ler) e a janela estreita.

## 2.3 Requirements

### Funcionais

| ID    | Requisito | Origem |
|-------|-----------|--------|
| FR-1  | Depois de uma troca entre dois aparelhos, o que cada um criou, editou e apagou vale nos dois; com três ou mais, mudanças passam adiante por qualquer par e todos chegam ao mesmo conteúdo | SM-1, SM-2 |
| FR-2  | Quando a mesma linha mudou nos dois lados, vence a gravação mais recente; a versão que perdeu fica guardada no aparelho que juntou as duas | study ADR-3 |
| FR-3  | Apagar vence nos casos de D-5; recriar o que se pode recriar hoje continua funcionando | D-5 |
| FR-4  | Revisões, respostas, pré-testes e intervalos de estudo de todos os aparelhos ficam no histórico; a agenda do card é a da gravação mais recente; uma revisão recebida sem aparelho não passa a contar como feita aqui | study ADR-5; format "Para a intent de fusão" |
| FR-5  | Dois tópicos com o mesmo nome (sem distinguir maiúsculas), criados em separado ou por renomear, viram um, e tudo o que apontava para qualquer deles aponta para o que ficou; juntar tópicos na tela vale também para o que chegar depois apontando para o juntado | study ADR-6 |
| FR-6  | Referências entre linhas são traduzidas na troca, inclusive citações do chat e a questão de origem de um card; dados do aparelho (trabalhos em andamento, índices) não viajam nem são apagados pela fusão | format ADR-1 |
| FR-7  | Cada troca é aplicada inteira, numa transação, em ordem; o cursor só avança quando nada ficou esperando; repetir uma troca não muda nada | condição 1 do estudo |
| FR-8  | Depois da primeira, uma troca leva só o que o par ainda não viu, sem devolver a ele o que veio dele | study ADR-9 |
| FR-9  | Um aparelho que não tem o workspace recebe uma cópia inteira; dois que já o têm juntam o estado inteiro na primeira troca, sem descartar um lado; um banco substituído (cópia recebida, backup) volta a trocar o estado inteiro | format "Para a intent de fusão" |
| FR-10 | Imagens que faltam chegam junto; os arquivos originais dos materiais continuam não viajando | scope |
| FR-11 | Antes de uma troca alterar ou apagar o que já existe, o app guarda uma cópia do banco (as 5 mais recentes); se a cópia falhar, nada é aplicado | [mem: M-45] |
| FR-12 | A troca é aplicada com o workspace aberto; o botão e a troca automática usam a fusão, e a escolha entre versões deixa de existir | D-1 |
| FR-13 | Com todos os aparelhos ligados ao workspace tendo recebido o apagamento, o texto dos trechos de material apagado e das conversas apagadas é esvaziado | D-6 |
| FR-14 | Com a sincronização ligada, o planejamento é juntado com todo aparelho pareado, com as mesmas garantias de FR-1, FR-2, FR-7, FR-8 e FR-11 | D-2, D-7 |
| FR-15 | O histórico lista as trocas com data, aparelho, o que (workspace ou planejamento), direção, contagens por tipo e resultado (concluída, falhou com o motivo, sem confirmação); ao abrir uma linha, os nomes e se cada um foi criado, alterado ou apagado | D-8, D-9 |
| FR-16 | O histórico fica só neste aparelho, guarda as 200 trocas mais recentes, não lista troca sem mudança e sempre lista falha | D-9 |
| FR-17 | Um par com versão incompatível (protocolo ou formato do banco) é recusado com uma mensagem, sem mudar nada | study C-6 |
| FR-18 | Se os relógios dos dois aparelhos diferem mais de 5 minutos, ou chega um carimbo mais de 5 minutos à frente do relógio local, nada é aplicado e a falha pede para conferir a data; quando os relógios voltam a concordar, os carimbos do próprio aparelho que ficaram no futuro são trazidos para a hora atual | D-11 |

### Não funcionais

| ID    | Requisito | Origem |
|-------|-----------|--------|
| NFR-1 | No workspace fictício grande (30 mil trechos, 12 mil cards, 120 mil revisões), no desktop e sem rede: uma noite de estudo (cerca de 400 mudanças) é juntada em até 5 s, com a cópia de FR-11; uma troca sem novidade em até 1 s; a primeira junção do estado inteiro em até 60 s | study, Medidas |
| NFR-2 | Convergência provada por sequências aleatórias de semente fixa na suíte, com dois e três aparelhos, e uma varredura larga registrada, fora da suíte | [mem: M-42] |
| NFR-3 | Uma troca interrompida em qualquer passo deixa o banco como antes ou com a troca inteira | FR-7 [mem: M-45] |
| NFR-4 | Nenhuma porta, permissão ou dependência nova; o que nunca sincroniza continua sem sincronizar; rede só entre pareados com TLS fixado | [mem: M-38, M-37] |
| NFR-5 | Mudança de formato ou consulta é comparada com o código anterior no workspace grande: leituras no máximo 20% (ou 50 ms) mais lentas | [mem: M-44] |
| NFR-6 | Provas só com dados fictícios em cópias temporárias que os testes apagam; fixtures congeladas intocadas | [mem: M-21, M-39, M-43] |
| NFR-7 | A tela segue o guia de estilo; Linux, Windows e Android compilam e passam no CI | [mem: M-35, M-36] |

### Rastreio

| Sinal | Requisitos |
|---|---|
| SM-1 | FR-1 a FR-12, FR-18, NFR-1, NFR-3 |
| SM-2 | FR-1, FR-5, FR-8, FR-9, NFR-2 |
| SM-3 | FR-15, FR-16 |
| SM-4 | FR-14 |

### Assumptions & open questions

- ASSUMPTION A-2: os limites de NFR-1 são os desta intent; o desktop do estudo ficou bem abaixo deles.
- ASSUMPTION A-3: os dois aparelhos precisam da mesma versão do formato do banco para trocar (FR-17); o app não está em
  produção. [mem: M-41]
- ASSUMPTION A-4: importar um backup do planejamento e depois sincronizar junta o backup com o que os pares têm: o que
  neles for mais novo volta a valer, inclusive apagamentos.
