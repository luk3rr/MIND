# Requirements: medição do tempo de estudo (BL-120)

## Original request

Avaliar como o tempo de estudo é calculado: parece que o tempo não é contado direito (um erro na regra de parar por inatividade, por exemplo). Relato: uma manhã inteira lendo PDF no leitor, no PC, contou 18 minutos. Fazer uma revisão e corrigir tudo, com planejamento e implementação.

## Decisões do dono (gate 1.4, 2027-01-01)

| ID | Decisão |
|---|---|
| D-1 | Na leitura, a contagem pausa depois de **10 min** sem atividade (ajustável). |
| D-2 | Ao estourar o limite, o tempo **até o limite é contado**; na volta, o app oferece somar o resto ("Somar mais N min?"). |
| D-3 | O tempo lendo um livro do Acervo aparece como leitura em Hoje, Tempo e Estatísticas de **qualquer workspace** e conta na meta diária. |

## Revisão do código

### Bugs (confirmados no código; os marcados com `T` reproduzidos com relógio simulado)

| ID | Bug |
|---|---|
| B-1 `T` | Página lida por mais que o limite (120 s) não conta nada depois da última mudança: 1 h com uma página a cada 5 min conta 0 s. |
| B-2 | No leitor, só abrir o documento e mudar de página, zoom ou modo contam; rolar, selecionar, desenhar, buscar e teclar não. |
| B-3 | Livro do Acervo não conta (`BookSource` não implementa `interact`). |
| B-4 | Janela separada de **livro** não vale como foco do app e pausa o cronômetro; só as janelas de material valem. |
| B-5 | A prévia de texto de um material não conta (contraria o FR-3 de `261114`). |
| B-6 `T` | `stop`, `pause`, `resume` não aplicam o limite antes de fechar: depois de o PC dormir, contam a noite inteira. |
| B-7 `T` | `stats` grava o intervalo aberto sem aplicar o limite; na virada do dia de estudo conta o tempo parado (8 h no teste) no dia anterior. |
| B-8 | Só o workspace aberto é verificado e gravado periodicamente. Ao trocar de workspace, o cronômetro manual e a leitura de outro workspace (aba ou janela) não são mais gravados; fechar o app perde tudo desde a última gravação. |
| B-9 | Há um cronômetro por workspace: dois podem contar ao mesmo tempo (contraria o FR-5). |
| B-10 | Sair do leitor ou da tela de estudo não encerra o intervalo (hoje só não conta por causa de B-1). |
| B-11 | Na lista de workspaces (sem workspace aberto) não há verificação de foco nem gravação periódica. |
| B-12 | No Android, abrir um menu ou diálogo tirava o foco da janela e pausava a contagem (era a H-2, confirmada no emulador). |

### Regras mal desenhadas

| ID | Regra | Tratamento |
|---|---|---|
| R-1 | O mesmo limite curto (120 s) vale para ler e para responder cards; o que passa dele é descartado sem aviso. | D-1, D-2 |
| R-2 | Voltar o foco ao MIND não retoma sozinho. | No leitor, voltar o foco retoma |
| R-3 | "Pausado" sem o motivo. | Mostrar o motivo |
| R-4 | Só as 20 últimas sessões aparecem, e só podem ser apagadas. | Listar todas e editar a duração |
| R-5 | O cronômetro manual conta enquanto o PC dorme. | Não muda: no Android ele precisa contar em segundo plano; a sessão passa a ser corrigível |

### Hipóteses não confirmadas

| ID | Hipótese |
|---|---|
| H-1 | O relato dos 18 minutos se explica por B-1, B-2 e B-3 somados a R-2. Não foi conferido nos dados reais. |
| H-2 | Confirmada no emulador: virou B-12. |
| H-3 | Ler no PC e no tablet ao mesmo tempo soma o tempo duas vezes. Fora do escopo. |

Sincronização: as sessões viajam linha a linha e a exclusão vence; nenhum bug achado nelas.

## Requisitos

| ID | Requisito |
|---|---|
| FR-1 | A leitura (material ou livro, aba ou janela, PDF/EPUB/MOBI, prévia de texto) conta com o leitor à vista e a janela ativa. |
| FR-2 | Rolagem, toque, caneta, mouse, seleção, busca e teclado são atividade. |
| FR-3 | Limite de leitura próprio, padrão 10 min, ajustável de 1 a 60 min, por aparelho. Cards e prática seguem o limite atual do workspace. |
| FR-4 | Estourado o limite, conta até o limite (D-2); se a volta for em até 60 min e sobrar 1 min ou mais, oferece somar o resto. Depois de o PC dormir, nada é somado nem oferecido. |
| FR-5 | Sair do leitor ou da tela de estudo encerra a contagem ali. Há no máximo um cronômetro contando. |
| FR-6 | O leitor e a faixa do cronômetro mostram que está pausado e por quê. |
| FR-7 | Tempo de livro do Acervo é gravado, sincronizado e somado como leitura (D-3). |
| FR-8 | Todas as sessões podem ser vistas, ter a duração editada e ser apagadas. |
| NFR-1 | Erro de até 1 min por hora de leitura (SC-1), provado com relógio simulado. |

Fora do escopo: separar teoria e prática e registrar tempo à mão (BL-121); métricas de leitura por MCP.
