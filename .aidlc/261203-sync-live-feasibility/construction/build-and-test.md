# 3.6 Build and test — sync-live-feasibility (BL-38)

## Recomendação

**Seguir, com três condições.** Fundir por linha é viável no MIND: um protótipo sobre as migrações reais junta duas
cópias alteradas em separado sem escolher um lado, sem dependência nova, e troca só o que mudou. O custo não está na
velocidade nem no tamanho das mensagens, e sim nas regras de apagar, reviver e unificar, onde apareceram quase todos os
defeitos.

| Condição | Por quê |
| -------- | ------- |
| 1. Cada troca é aplicada inteira, numa transação, em ordem; o cursor só avança quando nada ficou esperando | Só assim a varredura larga não achou divergência |
| 2. Antes de escrever a fusão do produto, trocar o apagamento físico das tabelas sincronizadas por marca de apagado (ADR-11) | As divergências restantes envolvem vínculos de linhas apagadas, revividas e tópicos unificados. Que a marca as resolva é hipótese a provar |
| 3. Desenhar e testar com três aparelhos desde o começo | O protótipo só provou dois; as regras de "o outro lado já viu" são de um par |

**Não seguir** faria sentido se o formato do banco não pudesse mudar sem compatibilidade, ou se a escolha de um lado
nos conflitos, que existe hoje, for suficiente no uso real.

## Estimativa

Julgamento a partir do protótipo, não medida. Unidade de comparação: a intent da sincronização por rede local teve 8
units.

| Intent sugerida | Conteúdo | Units |
| --------------- | -------- | ----- |
| Formato e conversão | `uid`, registro de mudanças, apagamento por marca nas consultas do app, fatos de aprovação, índices, gatilho da busca, cópia antes de converter, quais ajustes de `meta` viajam, desfazer por horário | 3 a 4 |
| Fusão e troca incremental | Fusão de produção, mensagens e cursor por par, primeiro envio por cópia inteira, três aparelhos, renomear tópico, limpeza das marcas, testes aleatórios na suíte | 4 a 6 |
| Continuidade e telas | Avisar o par depois de gravar, pausar e sincronizar agora, atualizar telas abertas sem apagar o que se digita, lista de perdedoras com restauração (mockups antes) | 3 a 4 |
| Arquivos e Android | Originais dos materiais por conteúdo, segundo plano, medidas no aparelho | 2 a 3 |
| **Total** | 3 a 4 intents | **12 a 17 units**, de 1,5 a 2 vezes a sincronização por rede local, mais o teste com aparelhos reais |

O protótipo tem 2.100 linhas em 25 arquivos de teste; nada dele deve ser copiado para o produto sem revisão.

## Verificação

Comando aprovado, com `--rerun-tasks` a mais, no código de `4f12b57` (ramo `spike/sync-live`):

```
scripts/check-headers.sh && ./gradlew spotlessCheck detekt :data:desktopTest -Pmind.strict=true --rerun-tasks
BUILD SUCCESSFUL
```

`make quality` em `35ed8a6`: cabeçalhos, estilo, formatação, detekt e compilador sem achados; o gancho de pré-commit
rodou em cada commit. O workflow "CI" não roda no ramo do protótipo.

## Requisito → prova

| Requisito | Prova | Situação |
| --------- | ----- | -------- |
| FR-3, FR-8, PR-1 | `SyncSpikeTest` | provado |
| FR-4, FR-5, FR-6, PR-2 | `ConflictSpikeTest` | provado no motor; a tela não existe |
| FR-7, PR-3 | `ReviewSpikeTest` | provado, com a ressalva do desfazer (abaixo) |
| FR-9 | `CounterSpikeTest` | provado para os três contadores de revisão |
| FR-11, PR-4 | `SyncSpikeTest`, `CounterSpikeTest` | provado; a cópia antes da conversão não foi feita |
| NFR-2 | `ConvergenceSpikeTest` | **parcial** (abaixo) |
| NFR-3 | `exchangingAgainChangesNothing`, `ConvergenceSpikeTest` | repetir a troca inteira não muda nada; interrompida e aplicada em parte, ou reaplicada tarde, é parcial |
| NFR-1 | `MeasureSpikeTest` | estimado (abaixo) |
| NFR-4, NFR-5 | diferença do ramo contra a `main` | só a pasta de teste do protótipo; nenhuma dependência nova |
| NFR-6 | desenho | a rede não foi tocada |
| FR-1, FR-2, FR-10, FR-12 | nenhuma | não prototipados, estimados |

## Convergência

Sequências aleatórias de sementes fixas, repetíveis exatamente: criar, gerar rascunhos, aprovar, descartar, recuperar,
editar, revisar, desfazer, restaurar perdedoras, apagar e renomear materiais, apagar sessões e conversas, juntar
tópicos, com relógios até 2 horas errados.

Na suíte: 60 sementes de 150 passos, em dois modos (trocas inteiras; trocas misturadas), todas convergem, sem item nem
revisão perdidos e com o índice de busca íntegro.

Varredura larga, fora da suíte, 1000 sementes de 200 passos:

| Como as trocas foram feitas (cada troca sorteada) | Sementes que divergem em 1000 |
| ------------------------------------------------- | ---------------------------- |
| Sempre inteiras                                   | **0** |
| Inteiras ou em ordem embaralhada e incompleta     | 0 |
| Inteiras ou cortadas no meio                      | 4 (422, 490, 561, 885) |
| Inteiras ou uma antiga reaplicada                 | 3 (219, 679, 794) |
| Os quatro jeitos misturados                       | 3 (200, 309, 636) |

Cada linha é um sorteio diferente, então zero numa linha não garante que aquele jeito de entrega seja seguro; vale
como regra só o contraste entre as trocas inteiras e as demais.

Para repetir: mudar `SEEDS` e `STEPS` em `ConvergenceSpikeTest.kt`. A correção parou aqui de propósito: o que sobra
está no mecanismo que a ADR-11 propõe substituir. **Quem aceitar o NFR-2 como está aceita que, se o produto aplicar
trocas em parte ou fora de ordem com este desenho, duas cópias podem ficar diferentes sem aviso** (um vínculo de
material ou de tópico presente num lado e vazio no outro).

## Medidas

Workspace fictício: 100 materiais, 30.000 trechos, 12.000 cards, 120.000 revisões, 30.000 respostas, 600 gerações.
Desktop (Ryzen 5 5600X), dois bancos no mesmo processo, sem rede.

| Situação | Mudanças | JSON | Juntar (recolher) | Fundir |
| -------- | -------- | ---- | ----------------- | ------ |
| Nada novo | 0 | 0 | 0 ms | 0 ms |
| Uma noite de estudo (200 revisões, 25 rascunhos) | 426 | 129 kB | 19 ms | 61 ms |
| Material novo (600 trechos, 100 rascunhos) | 702 | 730 kB | 35 ms | 153 ms |
| Material apagado (300 trechos) | 301 | 29 kB | 8 ms | 1,6 s |
| Eco de volta de cada troca | igual | igual | 20 a 33 ms | 27 a 43 ms |

- Conversão: 351 ms; o banco vai de 93,3 MB para 104,4 MB (+12%), quase tudo `uid` e índices.
- Gravar com os gatilhos: a noite de estudo inteira em 28 ms.
- Sem índice em `item (run_id)`, recontar as gerações custava cerca de 3 s em **toda** troca, mesmo vazia.
- Cada troca volta uma vez como eco; no produto o cursor deve pular o que veio do próprio par.
- **NFR-1 (5 s):** no desktop há folga; a rede doméstica leva essas mensagens em bem menos de 1 s (estimativa). Android,
  segundo plano e disco do aparelho não foram medidos.

## Achados para o produto

1. Preencher o `uid` de um trecho novo corrompia o índice de busca: o gatilho `chunk_au` reindexa em qualquer
   atualização. A conversão precisa restringi-lo ao texto.
2. "Desfazer" pega a revisão de maior número local; depois de uma troca, pode desfazer a do outro aparelho.
3. Um desfazer gravado depois de uma revisão que ele não viu vence a agenda: vale a gravação mais recente, e o
   histórico continua com a revisão.
4. Em choque entre mudanças que não se viram, um relógio adiantado vence.
5. "Aprovado sem editar" não pode ser deduzido do formato atual.
6. Apagar um material mantém cards, questões e sessões, sem o vínculo.
7. A lista de perdedoras fica no aparelho onde a versão foi substituída; restaurar um filho exige o pai antes;
   restaurar um tópico cujo nome já foi reusado é recusado.
8. O estado do card fora das perdedoras significa que um card apagado em cascata e restaurado volta sem agenda. Hoje o
   app não apaga cards fisicamente em separado.

## O que ficou sem provar

Transporte pela rede e o prazo de 5 s; três ou mais aparelhos; Android; arquivos originais e arquivos de imagem; telas;
cópia antes da conversão; ajustes guardados em `meta`; renomear um tópico para o nome de outro; descarte das marcas de
apagado (A-6); apagar gerações; edições de respostas já dadas.

## Segurança

Nada do produto mudou: nenhuma porta, permissão ou dependência. Só dados fictícios, em pastas temporárias. As
varreduras longas encheram a pasta temporária do sistema porque o protótipo não apagava os bancos; corrigido em
`4f12b57`. Outros testes do produto também deixam pastas `mind-*` nela; não foram alterados.

### Assumptions & open questions

- Decisão do dono, em 2026-12-04: seguir, com as três condições; o trabalho no produto fica no backlog (BL-42).
- O NFR-2 parcial foi aceito como achado do estudo.
- A-8 (apagamento por marca elimina as divergências restantes) não foi provada.
