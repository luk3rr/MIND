# Phase check — Construction

Resultado: **FAIL em um item (NFR-2 parcial), aceito como achado do estudo**; o restante passa (2026-12-04)

| Verificação | Resultado |
| ----------- | --------- |
| Toda Unit com tarefas marcadas, código no ramo e resultado em `tasks.md` | ok: UNIT-1 a UNIT-3, 10 de 10 tarefas |
| Comando de verificação aprovado passa | ok: `BUILD SUCCESSFUL` em `4f12b57` |
| PR-1 a PR-4 com teste | ok |
| NFR-2 (mesmo conteúdo em qualquer ordem de entrega) | **parcial**: 0 em 1000 sementes com trocas inteiras; 3 a 4 em 1000 com trocas cortadas ou reaplicadas |
| NFR-3 (interrompida ou repetida) | parcial pelo mesmo motivo; a troca inteira repetida não muda nada |
| NFR-1 | estimado, como planejado |
| NFR-4, NFR-5 | ok: só a pasta de teste do protótipo mudou |
| NFR-6 | conferido no desenho |
| Recomendação e estimativa escritas | ok: `construction/build-and-test.md` |

Decisão sobre o item reprovado: aceitar como achado; o estudo fecha com a ressalva, e a troca aplicada inteira vira
condição para o produto.

## Retrospectiva

| O que funcionou | O que não funcionou |
| --------------- | ------------------- |
| O protótipo só em testes, sobre as migrações reais, achou problemas sem tocar no produto | As UNIT-1 e UNIT-2 passaram com casos escolhidos e escondiam perda de dados e índice corrompido |
| O sorteio com sementes fixas achou o que os casos escolhidos não acharam | A primeira versão do sorteio não era repetível: dependia do relógio e de `uid` aleatório |
| Medir num workspace grande mostrou dois índices que faltavam | As varreduras longas encheram a pasta temporária antes de os testes passarem a limpar |

Regras propostas para a memória: nenhuma foi escolhida; continuam como candidatas em `state.md`.
