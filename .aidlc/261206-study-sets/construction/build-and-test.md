# Build and test — 261206-study-sets

Verificado em 2026-12-06.

- `make quality`: ok (cabeçalhos, guia de estilo, formato, detekt, compilador).
- `./gradlew :core:desktopTest :data:desktopTest :ui:desktopTest`: sem falhas.
- `make check`: ok (inclui a montagem do APK de depuração do Android; nada foi rodado num aparelho).

## Provas novas

- Banco: `CollectionsDatabaseTest` (criação só pela migração, anotação de mudanças, apagado por marca, transação que falha, classificação de colunas para a sincronização).
- Núcleo: `CollectionsServiceTest`, `CollectionsTest` (banco real, vários workspaces, snapshot sem coleções, 60 workspaces com 200 coleções e 2.000 vínculos), caso de coleção em `PlanFiltersTest`.
- Backup: `CollectionsBackupTest` (ida e volta, recusas, cópia antes de trocar, interrupção em cada passo).
- Telas: `CollectionsScreenTest` (lista, filtro, criar, renomear, apagar, marcar, só leitura, ausentes, menu agrupado, filtro do Plano, gaveta estreita, backup) e `CollectionsScreenshots` (dois temas, largura 420).

## Não provado

- Os 500 workspaces do requisito NFR-3 não foram medidos (o teste usa 60).
- Aparelho Android real.
- A troca das coleções entre aparelhos (BL-42): só o formato e as regras de coluna ficam prontos.

## Retrospectiva

- A segunda cópia da infraestrutura de arquivos do `planning.db` saiu enxuta, mas é uma cópia: o BL-42 pode juntar as duas.
- Nome único só no serviço, sem índice no banco, foi decidido de propósito para a futura troca nunca falhar por ele.
- O fake em memória do núcleo tem um só workspace; o comportamento com vários foi provado em SQLite real.
