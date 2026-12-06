# Requisitos — sync-live (BL-42, parte 3)

## Original request

Abrir a terceira intent da sincronização contínua (BL-42), "continuidade e telas": troca ao vivo (criações e edições
refletem entre aparelhos sem acionar o botão) e telas abertas que se atualizam quando chegam mudanças. Fora desta
intent: arquivos originais (PDFs e imagens) e a prova em aparelho Android real. Novidade a considerar: as coleções de
workspaces (BL-58) já têm `collections.db` no formato pronto para sincronizar, mas sem troca; decidir com o dono se esta
intent as liga à troca. Condições do BL-42 mantidas: cada troca aplicada inteira, numa transação e em ordem; apagado por
marca; três aparelhos desde o desenho; recusar relógio muito adiantado. Estimativa do BL-42 para esta intent: 5 a 7
units. [reescrito, M-19] [src: .aidlc/backlog.md BL-42]

## 1.1 Intent & stakeholders

**Problema.** Hoje a sincronização troca só pelo botão ou quando um aparelho pareado é descoberto, e uma tela aberta só
mostra o que chegou ao ser reaberta. O planejamento troca, mas as coleções de workspaces (BL-58) ainda são locais a
cada aparelho, e a lista do que perdeu em conflito não tem tela.
[src: 261205-sync-merge-exchange A-1, D-1; 261206-study-sets D-9]

**Intenção.** Fazer o que se cria e edita num aparelho aparecer nos outros em segundos, sem apertar nada, com as telas
abertas se atualizando, e levar as coleções à mesma troca.

| Papel      | Quem                                                                                  |
|------------|---------------------------------------------------------------------------------------|
| Decide     | O autor do projeto                                                                    |
| Afetado    | Quem estuda com o MIND em mais de um aparelho                                         |
| Consultado | Os estudos e intents 261203, 261204 e 261205 (sync) e 261206-study-sets (coleções)   |

| ID   | Sinal de sucesso                                                                                                   |
|------|--------------------------------------------------------------------------------------------------------------------|
| SM-1 | Uma gravação num aparelho chega ao outro em segundos, sem botão, com as duas telas abertas                          |
| SM-2 | A tela aberta do outro aparelho mostra a mudança sem perder o que a pessoa está digitando                           |
| SM-3 | Com três aparelhos, uma mudança passa adiante sem eco e todos chegam ao mesmo conteúdo                              |
| SM-4 | As coleções viajam como o planejamento                                                                              |

### Decisões do dono

| ID  | Decisão                                                                                                           |
|-----|-------------------------------------------------------------------------------------------------------------------|
| D-1 | Rota custom, igual à de sync-merge-exchange: 1.1, 1.4, 1.6, 2.1 (reuso), 2.3, 2.5, 2.6, 2.7, 2.9, 3.5, 3.6; sem Operations (2026-12-06) |
| D-2 | As coleções entram na troca nesta intent (2026-12-06)                                                              |
| D-3 | A lista de versões substituídas, com restauração, entra como última unit (2026-12-06)                              |
| D-4 | A troca ao vivo nasce ligada junto com a sincronização, com Pausar e Sincronizar agora (2026-12-06)               |
| D-5 | A estimativa passa a 8 a 9 units (acima das 5 a 7 do BL-42), mantendo as coleções e a lista de perdedoras (2026-12-06) |
| D-6 | Editor aberto com texto não salvo: as listas se atualizam sozinhas, o editor mantém o rascunho e mostra um aviso discreto de que o item mudou em outro aparelho, com ação para ver a versão nova (2026-12-06) |
| D-7 | Pausar pára tudo que é automático: o aviso ao par, o atendimento de avisos e a troca ao achar o par; só "Sincronizar agora" troca. A pausa fica gravada até retomar e a tela de Dispositivos mostra "pausada" (2026-12-06) |
| D-8 | Histórico: trocas seguidas com o mesmo aparelho, na mesma direção e do mesmo tipo, dentro de 2 minutos viram uma linha com as contagens somadas; falhas continuam separadas; o limite de 200 linhas fica (2026-12-06) |

### Assumptions & open questions

- Nenhuma.

## 1.4 Scope

| Dentro | Fora |
|---|---|
| Avisar o par depois de gravar (workspace, planejamento e coleções), com pequena espera para juntar gravações seguidas | Arquivos originais dos materiais (PDFs e imagens de origem) |
| Receber o aviso, trocar só o que falta e passar adiante a um terceiro aparelho, sem eco | Prova em aparelho Android real e segundo plano do Android |
| Pausar (tudo que é automático) e Sincronizar agora; estado "ao vivo", "pausada" e "sem par" na tela de Dispositivos | Troca fora da rede local, nuvem ou conta |
| Sinal de dados novos no núcleo e telas abertas que se atualizam sem perder rascunho nem posição, com aviso no editor aberto | Edição simultânea do mesmo texto (fusão de caracteres) |
| Coleções na troca: regras, protocolo, fusão por linha, junção de coleções de mesmo nome, tela de Workspaces atualizada | Remover linhas marcadas como apagadas (continuam guardadas) |
| Histórico com trocas seguidas juntadas (D-8) | Apagar do disco o que veio de um par que foi esquecido |
| Lista de versões substituídas, com restauração (pai antes do filho; nome reusado recusado) | Mudar o formato do `workspace.db` além do que a lista pedir |
| Convergência provada com troca ao vivo, dois e três aparelhos, por sorteios de semente fixa e varredura larga | |
| Contrato `docs/sync-protocol.md` e vetores atualizados | |

### Assumptions & open questions

- ASSUMPTION A-1: "ao vivo" significa em segundos com os aparelhos na mesma rede e o app aberto nos dois; sem rede ou
  com o par fechado, a troca acontece ao reencontrá-lo, como hoje. [D-4]
- ASSUMPTION A-2: o código é comum, mas a prova nesta intent é só no desktop (Linux no CI e Windows no CI); o Android
  compila e passa nos testes, sem prova no aparelho. [escopo]

## 2.1 Reverse engineering

Reuso da `.aidlc/codekb/MIND/` e do que as intents 261204 e 261205 deixaram. Fatos usados, conferidos no código de
`8885010`:

- O aviso ao par já existe: `POST /v1/workspaces/{syncId}/pull-request` (`SyncHost.pullRequested`, `SyncEngine.pullRequested`). Quem recebe roda uma troca completa com quem avisou. Hoje só o fim de uma troca o dispara (`WorkspaceExchange`).
- `ChangeLog.pending(peer)` diz se esta cópia tem mudanças que o par ainda não viu; `noteSeen` e `resume` mantêm os cursores por par.
- A aplicação já usa o workspace aberto, na mesma trava de escrita (`CoreWorkspaceCatalog.exchanging`).
- Nenhuma tela é reativa: cada `*Model` lê por `load()` ao abrir; `ShellModels` guarda todos os modelos do workspace aberto.
- `collections.db` (`data/migrations/collections/0000_init.sql`) já tem `uid`, `deleted_at`, `change` por gatilhos e `writer`, mas não tem `sync_log`, `sync_peer`, `sync_discarded` nem `merged_into`; o planejamento ganhou isso na migração `planning/0002`.
- `sync_discarded` existe em cada banco e guarda a versão que perdeu (`values_json`, `stamp`, `device`, `replaced_at`).
- O histórico (`ExchangeHistory`) grava uma linha por troca com mudança e por falha, 200 no máximo.

## 2.3 Requirements

### Funcionais

| ID    | Requisito | Origem |
|-------|-----------|--------|
| FR-1  | Depois de uma gravação que muda dados trocados (workspace, planejamento ou coleções), este aparelho avisa cada aparelho pareado, visível e ligado ao que mudou, para que ele puxe; o aviso sai até 2 s depois da última gravação de uma sequência | SM-1, D-4 |
| FR-2  | Gravações seguidas viram um aviso por par; uma gravação durante uma troca com o mesmo par agenda outra troca para depois dela; nunca há duas trocas ao mesmo tempo com o mesmo par | SM-1 |
| FR-3  | Só se avisa o que o par ainda não viu (`pending`); o que veio de um par não é avisado de volta a ele pelo aviso ao vivo, mas passa adiante aos outros pareados; entre três aparelhos a troca se aquieta sem laço (a troca em si ainda pede ao par uma volta, como antes, e essa volta não encontra nada novo) | SM-3 |
| FR-4  | Sem aparelho visível, ou com o par fechado, nada é enviado; o aviso é refeito ao reencontrá-lo (troca ao achar o par, como hoje). Após uma falha, o app tenta de novo com espera crescente (1 min, 2 min, 4 min, até 10 min) e a cada gravação nova | A-1 |
| FR-5  | Pausar pára tudo que é automático: avisar, atender avisos e a troca ao achar o par. Só "Sincronizar agora" troca. A pausa fica gravada até retomar, vale ao reiniciar e vale para todos os aparelhos pareados | D-7 |
| FR-6  | A tela de Dispositivos mostra o estado da troca ao vivo (ao vivo, pausada, sem aparelho por perto, com falha), a hora da última troca de cada par, e os botões Pausar ou Retomar e Sincronizar agora | D-4, mockup |
| FR-7  | O núcleo publica um sinal de dados novos depois de aplicar uma troca ou uma restauração, dizendo o que mudou (que workspace, o planejamento, as coleções) sem mandar dados | SM-2 |
| FR-8  | As telas abertas do workspace, o painel de coleções e o quadro do planejamento releem o que mostram quando o sinal os atinge, mantendo rolagem, página, filtro, seleção, diálogos abertos e o que a pessoa digita | SM-2, D-6 |
| FR-9  | No editor com texto ainda não salvo, o item que mudou em outro aparelho não é sobrescrito: aparece o aviso "Este item mudou em outro aparelho" com "Ver a versão nova" (pergunta antes de trocar o texto) e "Manter a minha"; salvar vale a gravação mais recente | D-6 |
| FR-10 | O card ou a questão que a pessoa está respondendo não muda no meio da resposta; a fila é relida ao terminar o item. Cartão ou questão que foi apagado em outro aparelho continua visível até o fim da resposta | SM-2 |
| FR-11 | Telas que não mostram o que mudou não releem; só a tela visível relê na hora, as demais ficam marcadas como desatualizadas e leem ao abrir. No máximo uma releitura por segundo por tela | NFR-4 |
| FR-12 | As coleções (`collection`, `collection_workspace`) entram na troca como o planejamento: id de troca `collections`, ao aparelho pareado todo, com as regras de versão, de apagado e de referência já usadas, e as mesmas garantias de FR-7 e FR-11 da intent 261205 (transação, em ordem, cópia antes) | D-2, SM-4 |
| FR-13 | Apagar uma coleção vence; tirar um workspace de uma coleção e pô-lo de volta vale a gravação mais recente; coleções de mesmo nome (sem diferenciar maiúsculas) viram uma, e os workspaces de cada uma passam à que ficou | D-2 |
| FR-14 | Importar um backup de coleções, ou restaurá-lo, faz o banco esquecer a identidade de log e os cursores, e o que os pares têm de mais novo volta a valer, como no planejamento | D-2, M-45 |
| FR-15 | A lista de versões substituídas mostra, do workspace aberto, do planejamento e das coleções, as versões que perderam: quando, o aparelho de onde vieram, o tipo, o nome e o que mudou; as mais novas primeiro; guarda no máximo 100 por tipo | D-3 |
| FR-16 | Restaurar uma versão substituída grava essa versão como mudança nova (que passa a valer em todos os aparelhos), guarda a versão que valia como substituída e é uma transação; recusa, sem mudar nada, quando o pai está apagado ou ausente (restaurar o filho exige o pai) e quando o nome já é de outro tópico, pasta ou coleção vivos | D-3, 261203 achado 7 |
| FR-17 | O histórico junta trocas seguidas com o mesmo aparelho, no mesmo sentido e do mesmo tipo, dentro de 2 minutos, em uma linha com as contagens somadas e a faixa de horas; falha fica sempre em linha própria; o limite de 200 linhas fica | D-8 |
| FR-18 | Protocolo e contrato: a troca de coleções e o que mais mudar no protocolo constam de `docs/sync-protocol.md` e de `fixtures/sync/vectors.json`; um aparelho com protocolo diferente é recusado com mensagem, sem mudar nada | 261205 FR-17, M-41 |
| FR-19 | Desligar a sincronização, fechar o app ou esquecer um aparelho cancela os avisos pendentes; nada é enviado a quem não está pareado nem ligado ao workspace | M-38 |
| FR-20 | Os limites de relógio da intent anterior continuam valendo na troca ao vivo: relógio diferente em mais de 5 minutos, ou carimbo mais de 5 minutos à frente, recusa a troca antes de aplicar e o estado "com falha" diz para conferir a data | BL-42 |

### Não funcionais

| ID    | Requisito | Origem |
|-------|-----------|--------|
| NFR-1 | Uma gravação chega ao banco do par em até 5 s, no workspace fictício grande (30 mil trechos, 12 mil cards, 120 mil revisões), no desktop, sem rede real (transporte simulado): até 2 s de espera mais a troca; a tela do par relê em até 1 s depois | SM-1 |
| NFR-2 | Sem gravação não há tráfego além da descoberta; o custo de olhar se há algo a avisar é de até 50 ms no workspace grande e não escreve nada | FR-1 |
| NFR-3 | Convergência provada por sequências aleatórias de semente fixa na suíte, com troca ao vivo misturada a períodos offline, com dois e três aparelhos, e varredura larga registrada fora da suíte | [mem: M-42] |
| NFR-4 | Nenhuma tela perde rascunho, rolagem, seleção ou filtro por causa de uma troca; provado por testes de interface com troca no meio de uma digitação | SM-2 |
| NFR-5 | Nenhuma porta, permissão ou dependência nova; o que nunca sincroniza continua sem sincronizar; rede só entre pareados com TLS fixado | [mem: M-37, M-38] |
| NFR-6 | Se a mudança tocar consultas ou o formato dos bancos, as leituras são comparadas com o código anterior no workspace grande: no máximo 20% (ou 50 ms) mais lentas | [mem: M-44] |
| NFR-7 | Provas só com dados fictícios em cópias temporárias que os testes apagam; fixtures congeladas intocadas | [mem: M-21, M-39, M-43] |
| NFR-8 | As telas seguem o guia de estilo e os dois temas; Linux, Windows e Android compilam e passam no CI | [mem: M-35, M-36] |

### Rastreio

| Sinal | Requisitos |
|---|---|
| SM-1 | FR-1 a FR-6, FR-19, FR-20, NFR-1, NFR-2 |
| SM-2 | FR-7 a FR-11, NFR-4 |
| SM-3 | FR-3, NFR-3 |
| SM-4 | FR-12 a FR-14, FR-18 |

Também D-3 (FR-15, FR-16) e D-8 (FR-17).

### Assumptions & open questions

- ASSUMPTION A-3: o protocolo sobe de versão (3) para trazer as coleções, sem compatibilidade com o 2, como a M-41 permite; a mensagem de recusa já existe. [M-41]
- ASSUMPTION A-4: as coleções só têm `collection_workspace.workspace_uid` apontando para workspaces que talvez este aparelho não tenha; essas linhas ficam guardadas e escondidas, como hoje. [BL-58]
- ASSUMPTION A-5: a lista de versões substituídas mostra só o que o app sabe restaurar com segurança: tópicos, pastas, materiais, cards, questões, tarefas e coleções; revisões e respostas, que nunca perdem (ficam todas), não aparecem. [ADR-4 de 261205]
- ASSUMPTION A-6: "pausar" vale para o aparelho todo, não por par nem por workspace. [D-7]
