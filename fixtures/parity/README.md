# Fixtures de paridade

Referências congeladas geradas pelo núcleo TypeScript atual. O app em Kotlin (`kmp/`) as usa para
provar que se comporta como o Electron. **Não se editam à mão** (M-11): mude o gerador e regenere.

```bash
pnpm fixtures:parity
```

A geração é determinística (relógio fixo, sem sorteio, chaves ordenadas); rodar duas vezes dá os
mesmos arquivos. O teste `tests/parity-fixtures.test.ts` falha se a pasta versionada divergir do que
o gerador produz.

| Pasta | Conteúdo |
|---|---|
| `fsrs/vectors.json` | trajetórias de revisão com `before`, `rating`, `after` e `previews`, para quatro conjuntos de parâmetros (um deles com o fuzz determinístico ligado, como no app) |
| `contract/` | `valid[]` e `invalid[]` de entrada e saída de `workspace:list`, `items:list` e `study:next`; `errors.json` com os 31 códigos |
| `migrations/known.json` | ids das migrações de `app` e de `workspace` |
| `db/sample/` | `app.db` e `workspaces/sample/workspace.db` com **dados inventados**, mais `manifest.json` (migrações, contagens e hash dos arquivos) |
| `catalog/` | `channel-catalog.md` e `channels.json`: os 115 canais e os 5 eventos com a intent que os assume |
| `catalog-map.json` | **mantido à mão**: prefixo de canal para intent (R4 a R8); o gerador falha se algum canal ficar sem destino |

Para um banco grande (teste de desempenho, não versionado):

```bash
pnpm fixtures:parity --items 10000 --out /tmp/mind-perf
```

O app Kotlin lê esta pasta pela tarefa Gradle `:core:syncParityFixtures`, que a copia para os
recursos de teste.
