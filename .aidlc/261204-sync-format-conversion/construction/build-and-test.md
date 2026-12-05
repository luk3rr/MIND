# 3.6 Build and test — sync-format-conversion (BL-42, parte 1)

## Verificação

Código de `262d0ae`.

| Comando | Resultado |
|---|---|
| `make quality && ./gradlew :core:desktopTest :data:desktopTest :ui:desktopTest` | verde (cabeçalhos, estilo, formatação, detekt e compilador sem achados) |
| `make check` (todos os testes, cobertura, builds de desktop e Android) | BUILD SUCCESSFUL, 2026-12-05 |
| CI da `main` | verde em `00dde8a` (UNIT-1) e `80e510c` (UNIT-2); `262d0ae` (UNIT-3, execução 47475837015) |

## Requisito → prova

| Requisito | Prova (testes em `data/src/desktopTest`) |
|---|---|
| FR-1, FR-3 | `SyncFormatTest`: toda escrita sincronizável é anotada e os dados do aparelho não; uma linha guarda uma mudança e o carimbo não anda para trás; escrita que falha não anota |
| FR-2 | `SyncFormatTest`: cópias convertidas em separado concordam; linhas de aparelhos diferentes nunca repetem identificador; cada pasta de dados escreve como ela mesma |
| FR-4 | `TombstoneTest`: o banco recusa a remoção; apagar é anotado como mudança com a hora |
| FR-5 | `TombstoneTest`: o que se lê depois de cada apagamento é o que a remoção deixava; nenhuma consulta do app lê uma tabela que tem visão; a busca omite o texto do material apagado |
| FR-6 | `TombstoneTest`: o que foi apagado pode ser feito de novo |
| FR-7 | `ReviewFactsTest`: contagens iguais depois da conversão; uma decisão muda o item e as contagens acompanham |
| FR-8 | `SyncFormatTest` (o que entra no registro, por chave) e cenário do leitor (reabre na página) |
| FR-9 | `ReviewFactsTest`: desfaz a revisão mais recente por horário; não mexe nas de outro aparelho nem na agenda que elas deram; a revisão feita agora diz onde foi feita |
| FR-10 | `SyncFormatTest`: a conversão mantém todas as linhas e não anota mudança; cenários sobre cópias convertidas das fixtures |
| FR-11 | `SyncFormatTest`: a cópia é guardada antes da conversão, e sem ela nada é convertido |
| FR-12 | `SyncFormatTest` e `TombstoneTest`: a busca continua achando o texto e segue as mudanças |
| NFR-1 | `LargeWorkspaceTest`: 83 MB convertidos em 1,7 s (limite 30 s), banco 23% maior (limite 25%) |
| NFR-2 | medição temporária, descrita abaixo |
| NFR-3 | `SyncFormatTest`: conversão interrompida deixa o formato anterior |
| NFR-4 | nenhum arquivo de build ou de dependências mudou desde `f0e2f51` |
| NFR-5 | fixtures sem diferença; todos os testes novos usam pastas temporárias com dados inventados |
| NFR-6 | `make check` local (desktop e Android) e CI (Linux, Windows, Android) |

## Leituras sobre o workspace grande (NFR-2)

Comparação com o código anterior à intent, em rodadas alternadas, numa máquina com carga entre 31 e 40 em 12 núcleos.
Os tempos oscilam muito de uma rodada para outra; a conclusão vale como ordem de grandeza, não como número exato. Na
última série (41 repetições, 3 rodadas), valor mediano dos mínimos, em ms:

| Leitura | Antes | Depois |
|---|---|---|
| Hoje | 55 | 50 |
| Próximo card | 35 | 50 |
| Lista de gerações | 269 | 5 |
| Biblioteca | 61 | 24 |
| Estatísticas, visão geral | 209 | 189 |
| Estatísticas, por material | 42 | 60 |

As que subiram ficam dentro da folga de 50 ms. A visão geral das Estatísticas chegou a passar do limite (567 para
919 ms numa série anterior) antes de os índices de `review_log` cobrirem `deleted_at` e de os tópicos deixarem de ser
calculados duas vezes.

## Cobertura e segurança

`koverVerify` passou. Nada de rede, chave, consentimento ou dependência mudou. O texto de um material apagado continua
no banco, escondido (D-4); a cópia de antes da conversão fica em `format-backups/` e não é apagada pelo app (D-7).

## O que ficou sem provar

- Que o apagamento por marca resolve as divergências que o estudo deixou: depende da fusão, que é a próxima intent.
- Nada rodou sobre dados reais; a conversão foi provada em dados inventados e em cópias das fixtures.
- No Android, só compilação e testes de host; nada em aparelho.
- A sincronização por rede local com dois aparelhos reais no formato novo.

## Para a intent de fusão

- Traduzir identificadores locais para `uid` na troca, inclusive nas citações do chat e em `origin_item_id`.
- Recalcular a ordem local (`seq`) depois de uma cópia inteira.
- Unificar tópicos de mesmo nome e limpar marcas antigas.
- O gatilho de inserção em `review_log` preenche o aparelho quando vem vazio: uma revisão recebida sem aparelho passaria
  a contar como local.
