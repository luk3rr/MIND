# Build e testes — sync-files

Data: 2026-12-08. Comando por unit: `make quality && ./gradlew :core:desktopTest :data:desktopTest :ui:desktopTest`
(exit 0 em cada uma). No fim: `make check` (resultado abaixo). CI: UNIT-1 a UNIT-3 verdes (runs 48206053249 depois de
rodar de novo os jobs instáveis, e 48209937550); UNIT-4 no run 48213996993.

## Requisitos e provas

| Requisito | Prova | Resultado |
|---|---|---|
| FR-1 | `OriginalHashTest` (conversão com backup, hash vira mudança e chega ao par, cache não relê); `OriginalsTest` | Passa. Desvio: o hash é gravado pelo preenchimento em segundo plano, não na importação |
| FR-2 | `OriginalSyncTest` (originais chegam depois da troca; comparação ao ligar) | Passa |
| FR-3 | `FileTransfersTest` (um por vez, prioridade); `OriginalsScreensTest` (Ler sem original põe à frente) | Passa |
| FR-4 | `FileTransfersTest` (40 sementes de quedas, retomada do `.part` com outra fonte); `OriginalTransferTest` (leitura a partir de um byte sobre TLS real) | Passa |
| FR-5, FR-6 | `FileTransfersTest` (sem espaço, acima do limite só a pedido); `OriginalsScreensTest` (botão "Baixar neste aparelho") | Passa |
| FR-7 | `FileTransfersTest` (aparelho sem o arquivo pulado, sem nenhum espera); `OriginalSyncTest` (três aparelhos em cadeia: C recebe de B) | Passa |
| FR-8 | `OriginalSyncTest` (exclusão em A apaga em B); `OriginalsTest` e `OriginalTransferTest` (só caminhos válidos; caminho antigo só o arquivo) | Passa |
| FR-9 | `OriginalSyncTest` (versão nova em A substitui a de B) | Passa |
| FR-10 | `OriginalSyncTest` (pausado não busca, retomado busca; desligar esvazia a fila); esquecer: refaz as fontes (coberto pelo código, sem teste próprio) | Passa |
| FR-11, FR-12 | `OriginalsScreensTest`; capturas `sync-20` a `sync-23` nos dois temas e na janela estreita; AVD | Passa. Desvios do mockup em `tasks.md` (UNIT-4) |
| FR-13 | `SyncVectorsTest` (protocolo 5, `FILE_MISSING`); `OriginalTransferTest` | Passa |
| FR-14 | `FileTransfers` genérica (`FileJob`, `FileSource`, `FileTarget`), testada com fontes e alvos simulados | Passa |
| FR-15 | `SyncVectorsTest` (`originalPaths`), `OriginalTransferTest` (caminhos recusados) | Parcial: caminho inválido nunca é escrito nem apagado, mas o material aparece como "Não está aqui" e não como "falhou" |
| NFR-1 | `TwoProcessSyncTest.anOriginalOfTwoHundredMegabytes…`: 208.667.603 bytes em 1,1 s entre dois processos com heap de 128 MB | Passa |
| NFR-2 | Preenchimento fora da troca e da tela, cache por tamanho e data (`OriginalHashTest`) | Passa |
| NFR-3 | `FileTransfersTest` (sementes fixas), `OriginalSyncTest` (dois e três aparelhos), hash errado descartado | Passa |
| NFR-4 | Sem porta, permissão ou dependência nova; a rota de arquivos é a mesma, só pareados | Passa |
| NFR-5 | M-44: lista de materiais 2,65–2,70 s depois contra 2,67–2,68 s antes; conversão do workspace grande 1,15 s contra 1,14 s | Passa |
| NFR-6 | Testes em `scratchFolder`; prova no AVD com pasta e PDF fictícios no scratchpad | Passa |
| NFR-7 | `make quality` (guia de estilo), CI Linux, Windows e Android; AVD `tablet` | Passa (CI da UNIT-4 pendente na escrita) |

## Prova no AVD `tablet`

- PC: um processo de teste (`SyncProcess`) com a pasta fictícia `practice` e um PDF sintético de 5.244.156 bytes
  (3 páginas) no material 1; nada do dono foi usado.
- AVD: APK de depuração instalado na pasta interna do app, sincronização ligada e pareamento pelo código com o endereço
  `10.0.2.2:<porta>`. O harness do PC tem relógio fixo (10/03/2026 15:00 UTC), então o relógio do AVD foi posto nesse
  instante (hora automática desligada) só durante a prova e religado ao fim.
- Resultado: a primeira troca trouxe o workspace e, logo depois, os três originais; o SHA-256 do PDF no AVD é o mesmo do
  PC (`95e5a1ee…00af`). Dispositivos mostrou o painel "Em dia" e a Biblioteca a coluna "Original" com "✓ Aqui" nos três.
- Não provado no AVD: abrir o PDF. O Android ainda não tem leitor nem "Abrir original" (o leitor é a próxima intent do
  dono); o estado "chegando" na tela do AVD também não foi visto, pois 5 MB chegam em menos de um segundo (está nos testes
  de interface e nas capturas).

## Instabilidades vistas no CI

`LargeWorkspaceTest` (Windows) e `TwoProcessSyncTest.twoProcessesPair…NoPortOpen` (Linux) falharam uma vez e passaram ao
rodar de novo, sem mudança de código (BL-75). `OriginalHashTest` falhou duas vezes no Windows por ler o banco enquanto o
aparelho gravava; corrigido no auxiliar `open` dos testes (commit `3ca0fc9`).

## Segurança

O caminho que chega na linha só é escrito ou apagado se casar a forma de um original (`isOriginalPath`, ADR-7, vetores);
o arquivo só é servido se o cache provar que é a versão da linha; o `.part` é conferido por tamanho e SHA-256 antes de
trocar de lugar; nada novo escuta na rede.
