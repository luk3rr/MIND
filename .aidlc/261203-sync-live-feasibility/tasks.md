# Tarefas — sync-live-feasibility

## 2.9 Delivery plan

**Comando de verificação** (aprovado em 2026-12-04; o modo estrito foi acrescentado na retomada, com aprovação):
`scripts/check-headers.sh && ./gradlew spotlessCheck detekt :data:desktopTest -Pmind.strict=true`

**Onde fica o código:** ramo `spike/sync-live`, em `data/src/desktopTest/kotlin/com/luk3rr/mind/data/spike/`; não vai
para a `main`. Os documentos da intent vão para a `main`.

**Esqueleto andante:** UNIT-1 é a primeira fatia de ponta a ponta (converter, criar nos dois lados, trocar, comparar).

### UNIT-1 — Formato e criações

- [x] T-1.1 Bancos fictícios no formato atual, com linhas em todas as tabelas sincronizadas (PR-4)
- [x] T-1.2 Conversão: `uid`, registro de mudanças e gatilhos; teste de contagens e referências preservadas (FR-11, PR-4)
- [x] T-1.3 Exportar e fundir criações com tradução de referências, inclusive o JSON das citações (FR-3, PR-1)
- [x] T-1.4 Tópicos de mesmo nome unificados (FR-8, PR-1)

**Resultado da UNIT-1** (verificada e aprovada em 2026-12-04)

- Arquivos, no ramo `spike/sync-live`: `SpikeSql.kt`, `SpikeSchema.kt`, `SpikeConversion.kt`, `Change.kt`,
  `SpikeMerge.kt`, `SpikeDevices.kt`, `SyncSpikeTest.kt`. Nenhum arquivo do produto mudou.
- Como rodar: `./gradlew :data:desktopTest --tests '*SyncSpikeTest'`.
- Verificação: o comando aprovado, com `-Pmind.strict=true` a mais, terminou com `BUILD SUCCESSFUL`; os 5 testes do
  protótipo passaram.
- Provado: converter um banco atual mantém contagens e referências; duas cópias convertidas em separado dão o mesmo
  `uid` às mesmas linhas; criações nos dois lados aparecem nos dois, mesmo com os mesmos ids locais; citações do chat
  continuam apontando para o trecho certo; tópicos de mesmo nome viram um; repetir a troca não muda nada.
- Ajuste sobre a ADR-6: além do menor `uid`, a grafia do nome desse tópico passa a valer nos dois lados.
- Ainda não coberto: edições e apagamentos (UNIT-2); estado do card e contadores (UNIT-3); a cópia de segurança antes
  da conversão (FR-11); os ajustes guardados em `meta`; os arquivos de imagem (só as linhas viajam).

### UNIT-2 — Choques

- [x] T-2.1 Carimbo lógico híbrido, com teste de relógio adiantado (FR-4, PR-2)
- [x] T-2.2 Edição contra edição e apagar contra editar, com perdedoras guardadas e restauráveis (FR-4, FR-5, FR-6, PR-2)

**Resultado da UNIT-2** (verificada em 2026-12-04)

- Arquivos novos no ramo: `Version.kt`, `SpikeLosers.kt`, `Dependent.kt`, `SpikeTopics.kt`, `ConflictSpikeTest.kt`;
  ajustados os demais. Nenhum arquivo do produto mudou.
- Verificação: o comando aprovado, com `-Pmind.strict=true` a mais, terminou com `BUILD SUCCESSFUL`; os 12 testes do
  protótipo passaram, também em 3 repetições. Os casos de choque rodam com cada aparelho começando a troca.
- Provado: a edição mais recente vence nos dois; a perdedora de um choque real é guardada e restaurada; editar o que
  chegou não gera perdedora; um relógio adiantado não vence quem já viu a mudança; apagar depois de editar vence e
  guarda a edição; usar um material depois de apagado o traz de volta com os vínculos; desfazer uma revisão vale nos
  dois.

Achados para a estimativa:

- Em choque entre mudanças que não se viram, um relógio adiantado vence mesmo tendo agido antes.
- No app, apagar um material remove só os trechos; cards, questões e sessões ficam sem o vínculo.
- As citações do chat são referências dentro de um JSON: foi preciso guardar o número local de cada linha apagada
  para elas voltarem a apontar certo quando a linha revive.
- A lista de perdedoras fica no aparelho onde a versão foi substituída; restaurar um filho exige o pai antes, e
  restaurar um material não restaura os trechos junto.
- Renomear um tópico para o nome de outro já existente não foi tratado.

### UNIT-3 — Revisões e convergência

Plano de código (aprovado na retomada, em 2026-12-04):

1. O histórico de revisões junta tudo; a agenda do card é a da revisão mais recente; o estado do card não entra na
   lista de perdedoras.
2. Contadores das gerações recalculados a partir dos itens depois de cada troca, como o app os conta hoje.
3. Convergência com sequências aleatórias (sementes fixas): criar, editar, apagar e revisar, com relógios errados e
   trocas parciais, repetidas e fora de ordem.
4. Medidas num workspace fictício grande e `construction/build-and-test.md` com a recomendação e a estimativa.

- [x] T-3.1 Histórico unido e estado do card pela revisão mais recente (FR-7, PR-3) — `fff8596`
- [x] T-3.2 Contadores derivados recalculados (FR-9) — `9486cc0`
- [x] T-3.3 Convergência com alterações aleatórias, trocas repetidas e fora de ordem (NFR-2, NFR-3) — `e71d4bc`, com
      ressalva: fora das sementes fixas, trocas aplicadas em parte ou fora de ordem ainda divergem em alguns casos
- [x] T-3.4 Medir tamanho e tempo de uma troca num workspace fictício grande; estimar o trabalho no produto e
      recomendar — `35ed8a6` (medidas) e `4f12b57` (limpeza dos bancos temporários)

**Resultado da UNIT-3** (verificada em 2026-12-04)

- Arquivos novos no ramo: `Revival.kt`, `SpikeActions.kt`, `SpikeAsserts.kt`, `SpikeRefs.kt`, `SpikeCounters.kt`,
  `SpikeReviewActions.kt`, `SpikeWire.kt`, `LargeWorkspace.kt`, `RandomWork.kt`, `ReviewSpikeTest.kt`,
  `CounterSpikeTest.kt`, `ConvergenceSpikeTest.kt`, `MeasureSpikeTest.kt`; ajustados os demais. Nenhum arquivo do
  produto mudou.
- Verificação: o comando aprovado, com `--rerun-tasks` a mais, terminou com `BUILD SUCCESSFUL` no código de `4f12b57`.
- Medidas, convergência e recomendação: `construction/build-and-test.md`.
- Desvio: a T-3.3 achou defeitos no que as UNIT-1 e UNIT-2 já davam por verificado (índice de busca, nota
  sobrescrita ao reviver um material, citação perdida, vínculos perdidos); foram corrigidos dentro do protótipo.

### Bolts

| Bolt | Units          | Pronto quando |
| ---- | -------------- | ------------- |
| B-1  | UNIT-1         | PR-1 e PR-4 passam; nada do produto mudou (NFR-4, NFR-5) |
| B-2  | UNIT-2, UNIT-3 | PR-2 e PR-3 passam; convergência e repetição passam; recomendação escrita (NFR-6 conferida no desenho) |

### Assumptions & open questions

- NFR-1 (5 s na rede) fica estimado, não provado.
