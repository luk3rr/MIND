# Tarefas — sync-format-conversion

## Comando de verificação

```
make quality && ./gradlew :core:desktopTest :data:desktopTest :ui:desktopTest
```

No fim (3.6) roda também `make check` e o CI da `main`. Todo teste usa pastas temporárias com dados fictícios e as
apaga (M-21, M-43).

## Bolts

| Bolt | Units | Pronto quando |
|---|---|---|
| B-1 | UNIT-1 | Um banco fictício no formato atual abre convertido, com a cópia guardada, e toda escrita aparece no registro |
| B-2 | UNIT-2 | Nenhuma linha sincronizada é removida e as leituras dão o mesmo que o apagamento de antes |
| B-3 | UNIT-3 | Contagens e desfazer provados; medidas dentro dos limites; `make check` e CI verdes |

Cada unit termina com o comando de verificação verde, commit explicado e CI verde antes do push seguinte.

## UNIT-1 — formato e conversão (esqueleto)

- [x] T-1.1 Cópia em `format-backups/` antes de migrar um workspace — FR-11, NFR-3; testes: cópia igual ao banco antigo, falha da cópia não migra
- [x] T-1.2 Migração `workspace/0009`: `uid` (derivado nas linhas antigas), `change`, `writer`, gatilhos, gatilho da busca, índices, chave da página lida — FR-1, FR-2, FR-10, FR-12; testes: nada perdido, duas e três cópias convertidas iguais, busca íntegra, interrupção
- [x] T-1.3 Aparelho e hora em toda escrita (`writer-id`); regravações sem `REPLACE` — FR-3; testes: o que entra e o que não entra no registro
- [x] T-1.4 Ajustes que viajam e página lida pela identidade do material — FR-8; testes: registro por chave, leitor reabre na página

Resultado (2026-12-04): `make quality` sem achados; testes de `:core`, `:data` e `:ui` no desktop verdes, com 11
testes novos em `SyncFormatTest`. Arquivos: `data/migrations/workspace/0009_sync_format.sql`, `data/.../DatabaseCopy.kt`,
`BundledStoreFactory`, `SqlStores`, `MindCore`, `SnapshotApplier`, `core/.../ReaderService`, `Stores`, os `*.sq` e os
testes. Desvios: as fixtures congeladas continuam no formato antigo, e os testes convertem as cópias temporárias
(`FrozenFormat.kt`); a cópia antes de migrar também acontece na importação de um backup antigo.

## UNIT-2 — apagado por marca

- [x] T-2.1 Migração `workspace/0010`: `deleted_at`, visões `live_*`, índice parcial do tópico, recusa de `DELETE` — FR-4; teste: remoção recusada
- [x] T-2.2 Apagamentos viram marca e recriar revive — FR-4, FR-6; testes por caso
- [x] T-2.3 Leituras pelas visões — FR-5; testes: cada leitura do app dá o mesmo que no apagamento físico; leitura direta recusada

Resultado (2026-12-04): `make quality` sem achados; testes de `:core`, `:data` e `:ui` no desktop verdes, com 6
testes novos em `TombstoneTest` (cada apagamento dá, pelas visões, o mesmo que remover as linhas). Arquivos:
`data/migrations/workspace/0010_sync_tombstones.sql`, `data/.../Tombstones.kt`, `Views.sq`, as consultas de `data` e
os leitores de linhas dos testes. Desvio: além das tabelas marcáveis, `item` e `generation_run` também são lidos por
visões, que esvaziam o vínculo para o apagado.

## UNIT-3 — fatos de aprovação e desfazer

- [ ] T-3.1 Migração `workspace/0011` e contagens calculadas — FR-7, FR-10; testes: contagens iguais antes e depois, aprovar, descartar, restaurar
- [ ] T-3.2 Desfazer por horário e aparelho — FR-9; testes: relógio e aparelho
- [ ] T-3.3 Medidas no workspace grande fictício; codekb e `docs/sync-protocol.md` se mudarem — NFR-1, NFR-2, NFR-6
