# Fixtures de paridade

Referências congeladas gravadas pelo núcleo TypeScript do MIND antes de ele ser removido do repositório. Os testes
de `kmp/` as usam para provar que o comportamento se mantém. O gerador não existe mais na árvore: ele está no histórico
do git, até o commit `546ad9c`. Mudar um arquivo daqui significa mudar de propósito o comportamento do app, junto com o
teste que o lê.

| Pasta | Conteúdo |
|---|---|
| `fsrs/vectors.json` | trajetórias de revisão com `before`, `rating`, `after` e `previews`, para quatro conjuntos de parâmetros (um deles com o fuzz determinístico ligado, como no app) |
| `contract/` | `valid[]` e `invalid[]` de entrada e saída de `workspace:list`, `items:list` e dos 21 canais do laço de estudo (`study:*`, `today:summary`, `time:*`, `stats:*`); as saídas válidas são respostas reais dos cenários e os casos inválidos são verificados contra os esquemas zod; `errors.json` com os 31 códigos |
| `migrations/known.json` | ids das migrações de `app` e de `workspace` |
| `db/sample/` | `app.db` e `workspaces/sample/workspace.db` com **dados inventados**, mais `manifest.json` (migrações, contagens e hash dos arquivos) |
| `db/study/` | `app.db` e `workspaces/study/workspace.db` com **dados inventados**, feitos com os handlers reais: 36 cards em dois materiais e dois tópicos, 40 dias de revisões, sessões de tempo, respostas com confiança e cards novos; o dia termina com cards aprendendo, vencidos e por vir. `manifest.json` traz as contagens e o hash dos arquivos |
| `study/` | cenários do laço de estudo, cada um com a entrada, o relógio, o fuso e a resposta real do núcleo TypeScript: `rate-undo.json` (avaliar e desfazer, com as linhas gravadas e as viradas de dia às 4 h), `queue.json` (fila e contagens por hora, fuso, filtro, mistura e limite de novos), `settings.json` (ajustes válidos e recusados), `time.json` (cronômetro manual e automático, pausa por foco ou ociosidade, virada do dia) e `stats.json` (visão geral, calibração e materiais, com `tolerance` para os números reais) |
| `catalog/` | `channel-catalog.md` e `channels.json`: os 115 canais e os 5 eventos com a intent que os assume |
| `catalog-map.json` | **mantido à mão**: prefixo de canal para intent (R4 a R8); o gerador falha se algum canal ficar sem destino |
