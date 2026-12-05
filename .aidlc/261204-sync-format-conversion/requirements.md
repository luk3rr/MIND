# Requisitos — sync-format-conversion (BL-42, parte 1)

> **Situação: requisitos aprovados pelo dono em 2026-12-04.**

## Original request

Abrir a primeira intent da sincronização contínua no produto (BL-42), "formato e conversão", e levá-la até o código
verificado. [reescrito, M-19] [src: .aidlc/backlog.md BL-42]

## 1.1 Intent & stakeholders

**Problema.** O banco do workspace não permite juntar linha por linha: usa números locais como identidade, não registra
o que mudou, remove linhas de verdade e guarda contagens que dois aparelhos não conseguem somar.
[src: 261203-sync-live-feasibility]

**Intenção.** Mudar o formato do banco do workspace, e converter os dados atuais, para que a fusão por linha possa ser
construída na intent seguinte. A pessoa não deve ver diferença no uso, salvo o "Desfazer" da revisão.

**Interessados.**

| Papel      | Quem                                                       |
|------------|------------------------------------------------------------|
| Decide     | O autor do projeto                                         |
| Afetado    | Quem estuda com o MIND e tem dados no formato atual        |
| Consultado | O estudo 261203-sync-live-feasibility e a intent 261204-study-planning |

**Sinais de sucesso.**

| ID   | Sinal                                                                                      |
|------|--------------------------------------------------------------------------------------------|
| SM-1 | Um banco no formato atual é convertido sem perder linha, valor nem referência              |
| SM-2 | Depois da conversão, todas as telas mostram o mesmo que antes, inclusive após apagar algo  |
| SM-3 | Toda linha sincronizável tem identidade global, e toda mudança nela fica registrada        |

### Decisões do dono

| ID  | Decisão | Origem |
|-----|---------|--------|
| D-1 | Rota: 1.1, 1.4, 2.1 (reuso), 2.3, 2.6, 2.7, 2.9, 3.5, 3.6; sem mockups e sem Operations | Q1 |
| D-2 | Commits direto na `main` [mem: M-36] | Q2 |
| D-3 | O backup do planejamento (BL-43) fica separado, como próximo; até lá o planejamento segue sem backup | Q3 |
| D-4 | Texto de material apagado fica no banco, escondido, até a limpeza das marcas (intent seguinte); os arquivos originais continuam sendo apagados | Q5 |
| D-5 | Viajam: ajustes de estudo, opções da prática, meta diária de tempo e última página lida. Contagem automática de tempo e limite de ociosidade ficam por aparelho | Q6 |
| D-6 | "Desfazer" escolhe pelo horário e só alcança revisões feitas neste aparelho | Q7 |
| D-7 | A cópia de antes da conversão fica numa pasta própria do workspace e o app nunca a apaga | Q8 |

### Assumptions & open questions

- Nenhuma.

## 1.4 Scope

| Dentro | Fora (intents seguintes do BL-42) |
|---|---|
| Identificador global nas linhas sincronizáveis do `workspace.db` | Fusão, mensagens, cursores por aparelho, primeiro envio |
| Registro de mudanças com carimbo e aparelho de origem | Lista de versões substituídas e restauração |
| Apagamento por marca e consultas do app ajustadas | Limpeza das marcas |
| Aprovações guardadas como fatos no item | Telas novas |
| Índices e gatilho da busca restrito ao texto | Arquivos originais, imagens e Android além de continuar funcionando |
| Cópia de segurança antes de converter | Tradução de identificadores dentro do texto (citações do chat), feita pela fusão |
| Quais ajustes de `meta` viajam | Backup do planejamento (BL-43) |
| "Desfazer" por horário | |

O `planning.db` já nasceu no formato e não muda. O `app.db` não sincroniza e não muda. [src: 261204-study-planning ADR-1]

A sincronização por rede local de hoje (cópia inteira) e o backup por arquivo continuam funcionando.

### Assumptions & open questions

- ASSUMPTION A-1: a hipótese de que o apagamento por marca elimina as divergências que restaram no estudo (A-8 dele)
  só pode ser provada com a fusão; fica para a intent seguinte. Se falhar, o formato ainda pode mudar. [mem: M-41]

## 2.3 Requirements

### Funcionais

| ID    | Requisito | Origem |
|-------|-----------|--------|
| FR-1  | Cada linha sincronizável do workspace (material, trecho, geração, item, tópico, revisão, resposta, pré-teste, intervalo de estudo, mensagem do chat; estado do card pela identidade do item; imagem pelo conteúdo; ajuste pela chave) tem um identificador global que não muda | study F-1, ADR-2 |
| FR-2  | Duas cópias do mesmo banco convertidas em separado dão o mesmo identificador à mesma linha antiga; linhas criadas depois, em aparelhos diferentes, nunca repetem identificador, em três ou mais aparelhos | study ADR-10 |
| FR-3  | Toda criação, alteração e apagamento de linha sincronizável fica registrado, na mesma transação, com a ordem local, um carimbo que nunca anda para trás e o aparelho que escreveu. Mudanças só em dados do aparelho (trabalhos em andamento) não contam | study F-3, ADR-1 |
| FR-4  | Nenhuma linha sincronizável é removida do banco: apagar é marcar, e o banco recusa a remoção | study ADR-11 |
| FR-5  | O que foi apagado não aparece em tela, contagem, fila, estatística nem busca, e o que apontava para ele se comporta como hoje (cards e questões de um material apagado continuam, sem o vínculo) | study achado 6 |
| FR-6  | Recriar o que foi apagado funciona como hoje: um tópico com o nome de um apagado, uma imagem com o mesmo conteúdo, o primeiro estudo de um card depois do desfazer, o ajuste regravado | study F-7 |
| FR-7  | A aprovação e o descarte na revisão ficam guardados no item (aprovado sem editar ou editado antes; descartado), e as contagens das gerações são calculadas disso | study achado 5, ADR-7 |
| FR-8  | O banco distingue os ajustes que viajam (D-5) dos que ficam no aparelho; a última página lida passa a ser guardada pela identidade global do material | D-5, study F-2 |
| FR-9  | "Desfazer" retira a revisão mais recente pelo horário entre as feitas neste aparelho; se o card já tem revisão posterior de outro aparelho, ela sai do histórico e a agenda não muda | D-6, study achados 2 e 3 |
| FR-10 | Os dados atuais são convertidos ao abrir o workspace, sem perder linhas, valores nem referências; as contagens exibidas não mudam | study FR-11 |
| FR-11 | Antes de converter, o app grava uma cópia íntegra do banco em `format-backups/` do workspace e não a apaga; se a cópia falhar, nada é convertido | D-7 |
| FR-12 | Preencher o identificador ou marcar uma linha não corrompe o índice de busca | study achado 1 |

### Não funcionais

| ID    | Requisito | Origem |
|-------|-----------|--------|
| NFR-1 | Um workspace fictício do tamanho do estudo (30 mil trechos, 12 mil cards, 120 mil revisões) converte em até 30 s, e o banco cresce no máximo 25% | study, Medidas |
| NFR-2 | Nas telas Hoje, Revisão, Biblioteca e Estatísticas, as leituras sobre esse workspace não ficam mais que 20% (ou 50 ms) mais lentas | SM-2 |
| NFR-3 | Cada conversão é uma transação: interrompida, o banco fica no formato anterior e abre de novo | FR-10 |
| NFR-4 | Nenhuma dependência nova, porta nova ou mudança no que nunca sincroniza | study C-1, C-3 [mem: M-38, M-37] |
| NFR-5 | Provas só com dados fictícios, em cópias temporárias que os testes apagam; fixtures congeladas intocadas | [mem: M-21, M-39, M-43] |
| NFR-6 | Linux, Windows e Android continuam compilando e passando no CI | study C-6 |

### Rastreio

| Sinal | Requisitos |
|---|---|
| SM-1 | FR-2, FR-10, FR-11, FR-12, NFR-3 |
| SM-2 | FR-5, FR-6, FR-7, FR-9, NFR-2 |
| SM-3 | FR-1, FR-3, FR-4, FR-8 |

### Assumptions & open questions

- ASSUMPTION A-2: os limites de NFR-1 e NFR-2 são os desta intent; o estudo mediu 351 ms e +12% na conversão dele.
