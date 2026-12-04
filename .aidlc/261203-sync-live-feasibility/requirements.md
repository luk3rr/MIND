# Requisitos — sync-live-feasibility (BL-38)

## Original request

Investigar a viabilidade de melhorar a sincronização entre dispositivos para que ela deixe de ser tudo ou nada e passe
a ser contínua: o que for criado ou modificado em um dispositivo reflete no outro. [reescrito, M-19]

## 1.1 Intent & stakeholders

**Problema.** A sincronização por rede local troca o workspace inteiro: quando os dois lados mudam, a pessoa escolhe um
e o que foi feito no outro fica só numa cópia de segurança. [src: docs/sync-protocol.md, seções 7 a 9]

**Intenção.** Descobrir se é viável, e a que custo, uma sincronização contínua em que criações e edições refletem
entre os dispositivos e o trabalho feito em separado se junta, sem descartar um lado inteiro. O resultado desta intent
é uma decisão de seguir ou não, apoiada num protótipo descartável. [src: pedido, rota]

**Interessado.** Quem estuda com o MIND em mais de um dispositivo da mesma pessoa; decide o autor do projeto.

**O que foi decidido.**

| ID    | Decisão                                                                                              | Origem |
| ----- | ---------------------------------------------------------------------------------------------------- | ------ |
| D-1   | Com os dois apps abertos na mesma rede, cada alteração salva aparece no outro em poucos segundos     | [src: Q1] |
| D-2   | Alterações feitas em separado se juntam quando os dispositivos se reencontram                        | [src: Q1] |
| D-3   | Mesmo item editado nos dois lados: vence a edição mais recente e a versão perdedora fica recuperável | [src: Q2] |
| D-4   | Tudo o que hoje viaja no workspace deve refletir (itens, revisões e agenda, tentativas, tópicos, materiais, imagens, tempo de estudo) | [src: Q3] |
| D-5   | Os limites atuais continuam: só rede local, dois apps abertos, mesmo pareamento e TLS; chave, consentimento, custos e configurações do dispositivo não viajam | [src: Q4] [mem: M-38, M-25] |

**Fora desta intent.** Levar a sincronização nova para o produto; nuvem, intermediário ou entrega com um aparelho
desligado; edição colaborativa enquanto se digita.

**Sinais de sucesso do estudo.**

- Está escrito o que, no modelo de dados atual, impede fundir por linha, e o que precisaria mudar.
- As alternativas de projeto foram comparadas, com custo e risco, e uma é recomendada.
- Um protótipo mostra duas cópias de um workspace, alteradas em separado, convergindo para o mesmo conteúdo sem perder
  criação de nenhum lado.
- Há uma recomendação clara de seguir ou não, com o tamanho estimado do trabalho.

### Assumptions & open questions

- ASSUMPTION A-1: "poucos segundos" quer dizer até cerca de 5 s numa rede doméstica.
- ASSUMPTION A-2: o protótipo roda no PC entre duas cópias de dados fictícios; o tablet não é pré-requisito. [mem: M-27, M-21]

## 1.3 Feasibility, constraints & RAID

**Parecer preliminar: viável, com mudança no formato do banco.** Nada encontrado impede a fusão por linha; o custo
está em dar identidade comum às linhas e em registrar o que mudou. A confirmação vem das alternativas (2.6) e do
protótipo.

### O que o código de hoje mostra

| ID   | Fato                                                                                                                       | Consequência para fundir por linha                                   | Origem |
| ---- | -------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------- | ------ |
| F-1  | As linhas usam inteiros `AUTOINCREMENT` locais, e as tabelas se referenciam por eles                                        | Dois aparelhos criam o mesmo número para coisas diferentes           | [src: data/migrations/workspace/] |
| F-2  | Há referência a ids também dentro de texto: as citações do chat guardam `chunkId` e `materialId` em JSON                    | Trocar ou traduzir ids alcança o JSON                                | [src: core/.../chat/ChatService.kt] |
| F-3  | Não há registro por linha de quando mudou (só `card_state.updated_at`); o vetor de versões conta o workspace inteiro        | É preciso registrar mudanças por linha                               | [src: data/.../SyncMeta.kt] |
| F-4  | As escritas do app passam por um ponto único (`SqlWritableWorkspaceStore.write`), uma transação por vez                     | Bom lugar para registrar mudanças, na mesma transação                | [src: data/.../SqlStores.kt] |
| F-5  | O SQLite empacotado (`sqlite-bundled` 2.7.1) não traz o módulo de sessões nem o gancho de pré-atualização                   | A captura seria por gatilhos ou pelo próprio app                     | [src: biblioteca nativa linux_x64 inspecionada] |
| F-6  | Há apagamentos físicos (material com seus trechos em cascata, tópico, estado do card, revisão desfeita, sessão, chat, imagem) | É preciso guardar marcas de apagado                                 | [src: data/src/commonMain] |
| F-7  | `topic.name` é único                                                                                                        | O mesmo tópico criado nos dois lados precisa ser unificado           | [src: data/migrations/workspace/0000_init.sql] |
| F-8  | `card_state` resume o histórico de revisões; `generation_run` guarda contadores                                             | "Vence a mais recente" pode perder uma revisão ou uma contagem: pedem recálculo ou regra própria | [src: data/migrations/workspace/0000_init.sql] |
| F-9  | O snapshot leva o banco e as imagens; os arquivos originais dos materiais não viajam                                        | Transferência de originais é trabalho novo                           | [src: docs/sync-protocol.md §7] |
| F-10 | A tabela `job` e os `job_id` descrevem trabalho em andamento no próprio aparelho                                            | Não devem ser fundidos como dados de estudo                          | [src: data/migrations/workspace/0000_init.sql] |

### Restrições

| ID  | Restrição                                                                                                             | Origem |
| --- | --------------------------------------------------------------------------------------------------------------------- | ------ |
| C-1 | Só rede local, dispositivos pareados, TLS 1.3 com certificado fixado; segredos e configurações do aparelho não viajam   | [mem: M-38, M-25] |
| C-2 | O formato do banco pode mudar sem compatibilidade com versões antigas do app; a próxima release é de quebra            | [src: Q6] |
| C-3 | Preferir solução própria; uma biblioteca nativa de fusão é comparada, não favorecida; licença compatível com a AGPL     | [src: Q7] [mem: M-37] |
| C-4 | Os arquivos originais dos materiais também devem refletir, transferidos por conteúdo e só quando faltam                 | [src: Q5] |
| C-5 | Apagar contra editar: vale a ação mais recente, e o apagado fica recuperável                                           | [src: Q8] |
| C-6 | Linux, Windows e Android; testes só em cópias e com dados fictícios; o tablet não é pré-requisito                       | [mem: M-21, M-27] |

### RAID

| ID  | Tipo        | Item                                                                                              | Resposta |
| --- | ----------- | ------------------------------------------------------------------------------------------------- | -------- |
| R-1 | Risco       | Relógios diferentes entre aparelhos fazem a edição "mais recente" ser a errada                     | Relógio lógico híbrido, a avaliar em 2.6; testar com relógios adiantados |
| R-2 | Risco       | Fusão errada corrompe ou perde dados sem aviso                                                     | Cópia antes de aplicar, verificação de integridade e teste de convergência |
| R-3 | Risco       | Revisões do mesmo card em dois aparelhos deixam a agenda incoerente                                | Avaliar recalcular a agenda a partir do histórico unido |
| R-4 | Risco       | O registro de mudanças e as marcas de apagado crescem sem limite                                   | Definir quando podem ser descartados |
| R-5 | Risco       | Entregar em poucos segundos com o Android em segundo plano pode não ser possível                    | Fora do protótipo; medir com o aparelho |
| A-3 | Decisão     | Os dados de estudo já existentes são migrados para o formato novo, não recomeçados                 | Confirmado no gate 1.3 |
| I-1 | Problema    | O tablet real não está disponível                                                                  | Protótipo no PC |
| P-1 | Dependência | A decisão de seguir depende do protótipo convergir nos casos escolhidos                            | Casos definidos em 2.3 |

**Recomendação:** seguir com o estudo.

### Assumptions & open questions

- Nenhuma pendente (A-3 confirmada).

## 2.3 Requirements

Os FR-1 a FR-12 descrevem a sincronização contínua que o estudo avalia. Os NFR-4 e NFR-5 e os critérios PR valem para
esta intent, que não muda o produto.

### Funcionais

| ID    | Requisito                                                                                                                              | Origem |
| ----- | -------------------------------------------------------------------------------------------------------------------------------------- | ------ |
| FR-1  | Com a sincronização ligada e os dois apps abertos, uma criação ou alteração salva num aparelho aparece no outro sem ação da pessoa     | [src: D-1, Q11] |
| FR-2  | A pessoa pode pausar o envio automático e pode pedir a sincronização na hora                                                           | [src: Q11] |
| FR-3  | O que foi criado em separado em cada aparelho aparece nos dois, sem uma criação sobrescrever outra                                     | [src: D-2] |
| FR-4  | Quando o mesmo item foi alterado nos dois lados, fica a alteração mais recente, igual nos dois                                         | [src: D-3] |
| FR-5  | Quando um lado apaga o que o outro altera ou usa, vale a ação mais recente                                                             | [src: C-5] |
| FR-6  | Toda versão substituída ou apagada pela sincronização aparece numa lista no app, de onde pode ser restaurada uma a uma                 | [src: Q10] |
| FR-7  | As revisões feitas nos dois lados ficam todas no histórico; a agenda do card é a resultante da revisão mais recente                     | [src: Q9] |
| FR-8  | Tópicos de mesmo nome criados nos dois lados viram um só, com os itens de ambos                                                        | [src: F-7, FR-3] |
| FR-9  | Contagens exibidas (por exemplo, as das gerações) ficam coerentes com os itens depois da junção                                        | [src: F-8] |
| FR-10 | Imagens e arquivos originais dos materiais passam a existir nos dois lados, transferindo só o que falta                                | [src: C-4] |
| FR-11 | Os dados de estudo atuais são convertidos para o formato novo sem perda, com cópia antes                                               | [src: A-3] |
| FR-12 | As telas abertas passam a mostrar o que chegou sem apagar o que a pessoa está digitando                                                | [src: 2.1] |

### Não funcionais

| ID    | Requisito                                                                                                               | Origem |
| ----- | ----------------------------------------------------------------------------------------------------------------------- | ------ |
| NFR-1 | Numa rede doméstica, uma alteração aparece no outro aparelho em até 5 s                                                  | [src: A-1] |
| NFR-2 | Depois de trocar tudo o que havia a trocar, as duas cópias têm o mesmo conteúdo, em qualquer ordem de entrega           | [src: D-2] |
| NFR-3 | Uma troca interrompida ou repetida não duplica nem perde dados                                                          | [src: R-2] |
| NFR-4 | Provas só com dados fictícios, em cópias temporárias; nada do produto nem das fixtures congeladas é alterado            | [mem: M-21, M-39] |
| NFR-5 | O protótipo não acrescenta dependência ao app                                                                           | [src: C-3] |
| NFR-6 | Continuam valendo os limites de rede e o que nunca sincroniza                                                           | [src: C-1] |

### O que o protótipo precisa provar

| ID   | Caso                                                                                                                     | Cobre |
| ---- | ------------------------------------------------------------------------------------------------------------------------ | ----- |
| PR-1 | Cards, questões e tópicos novos nas duas cópias aparecem nas duas, sem colisão de identificadores                        | FR-3, FR-8, NFR-2 |
| PR-2 | Mesmo item editado ou apagado nos dois lados, inclusive com um relógio adiantado, termina igual e com a perdedora guardada | FR-4, FR-5, FR-6, NFR-2 |
| PR-3 | Mesmo card revisado nos dois lados: histórico unido e a mesma agenda nas duas cópias, a da revisão mais recente           | FR-7, NFR-2 |
| PR-4 | Um banco fictício no formato de hoje é convertido sem perder linhas nem referências                                      | FR-11, NFR-4 |

Em todos os casos, aplicar a mesma troca duas vezes não muda o resultado (NFR-3).

**Não provado pelo protótipo** (fica estimado no estudo): transporte pela rede e o prazo de 5 s (NFR-1), arquivos
originais (FR-10), telas (FR-2, FR-6, FR-12) e o Android.

### Assumptions & open questions

- ASSUMPTION A-5: "vale a mais recente" para revisões significa que a outra revisão continua no histórico (e nas
  estatísticas), mas não altera a agenda; no caso PR-3 não há recálculo.
