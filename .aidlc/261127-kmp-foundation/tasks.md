# Tasks — kmp-foundation

## 2.9 Delivery plan

### Comando de verificação (aprovado pelo autor em 2026-11-28)

```bash
pnpm lint && pnpm format:check && pnpm typecheck && pnpm test --coverage \
  && (cd kmp && ./gradlew spotlessCheck detekt allTests koverVerify :androidApp:assembleDebug)
```

- A primeira parte é a verificação já aprovada do Electron: prova que o app atual não foi tocado (K-7) e cobre os scripts TypeScript novos (`scripts/make-parity-fixtures.ts`, o script de cabeçalhos).
- A segunda parte é do `kmp/` e só vale depois do UNIT-1 (o Gradle wrapper ainda não existe). Até lá, o UNIT-1 usa só a primeira parte mais `./gradlew build` à medida que o wrapper surge.
- Windows e Android instrumentado não rodam aqui: o Windows é coberto pela CI (UNIT-9) e o emulador por verificações manuais registradas por Unit.
- Verificações extras por Unit: UNIT-2 roda `pnpm exec tsx scripts/make-parity-fixtures.ts && git diff --exit-code fixtures/parity` (determinismo); UNIT-5, UNIT-6 e UNIT-8 exigem evidência visual (capturas) e aprovação do autor.
- `pnpm` está em `~/.local/share/pnpm/bin` e fora do PATH de shells não interativos nesta máquina. [mem: nota de operação]

### Estratégia

- **Walking skeleton:** o UNIT-1 é a menor fatia ponta a ponta (build e janela nos três alvos). O autor aprova antes de seguirmos. [state: walking_skeleton=on]
- **Ordem:** UNIT-1, UNIT-2, UNIT-9, UNIT-3, UNIT-4, UNIT-5, UNIT-7, UNIT-6, UNIT-10, UNIT-8 (design.md § 2.7). Os riscos que podem parar a intent (banco, FSRS, LaTeX) vêm antes; a caneta vem por último (A-3).
- **Se um risco reprovar** (A-1): para o Unit, registra o motivo na ADR e pergunta ao autor antes de seguir; o roadmap é revisto.
- **Commits** atômicos, sem `git push` até o fim da Construction, salvo pedido [mem: M-7]; Conventional Commits em inglês [mem: M-8].

### Dependências externas

| ID | Dependência | Necessária em | Dono |
|---|---|---|---|
| X-1 | Android SDK de linha de comando e emulador `tablet` (API 35): **instalados pelo autor em 2026-11-28** | UNIT-1 | feito |
| X-2 | Acesso à internet para baixar o JDK 21 (toolchain), as dependências do Gradle e as bibliotecas candidatas | UNIT-1 em diante | autor |
| X-3 | Tablet real com depuração ativada (D-1) | UNIT-8 (e medições do UNIT-3) | autor |
| X-4 | `git push` para a primeira execução real da CI (M-7) | UNIT-9 | autor |
| X-5 | Checagem de licença de cada biblioteca nova (M-6) | UNIT-1, UNIT-4, UNIT-5 | AI, autor aprova |

### Bolts

| Bolt | Units | Definition of Done | Hipótese de confiança |
|---|---|---|---|
| BOLT-1 | UNIT-1 | Esqueleto compila e abre nos três alvos (Windows via CI), lint e cobertura configurados, versões fixadas na ADR-5, esqueleto aprovado pelo autor | Alta no Linux e no Android; média no Windows, que só se confirma na CI |
| BOLT-2 | UNIT-2, UNIT-9 | Fixtures determinísticas e contrato do skeleton verdes; CI escrita e validada localmente (a primeira execução real depende do X-4) | Alta nas fixtures; média na CI, pelo push pendente |
| BOLT-3 | UNIT-3, UNIT-4 | Banco abre o `workspace.db` de teste em somente leitura, com FTS5 e WAL nos dois drivers, e o FSRS tem paridade exata. Se algum reprovar, a intent para | Média: FTS5 no driver Android e a licença da `FsrsKt` são os pontos incertos |
| BOLT-4 | UNIT-5, UNIT-7, UNIT-6 | LaTeX e Markdown aprovados pelo autor nos dois alvos; convívio com trava testado; fatia ponta a ponta demonstrada | Baixa a média: a qualidade do LaTeX é o risco mais subjetivo |
| BOLT-5 | UNIT-10, UNIT-8 | Matriz de paridade revisada; PDF com caneta funciona no emulador e a latência é aprovada no tablet (ou fica como pendência humana, A-3) | Média nos documentos; baixa na caneta até haver o tablet |

## Tasks

Cada tarefa tem no máximo cerca de uma hora e um estado observável. Formato: `T-n.m` — descrição — requisitos — teste.

### UNIT-1 Walking skeleton de build   Status: verified (2026-11-28, exit 0); esqueleto aprovado pelo autor em 2026-11-28

- [x] T-1.1 Criar `kmp/` com Gradle wrapper (9.x), `settings.gradle.kts`, catálogo `gradle/libs.versions.toml` provisório e toolchain JDK 21 com resolver de JDK — FR-1, NFR-5 — teste: `./gradlew --version` e `./gradlew tasks`
- [x] T-1.2 Criar os módulos `core`, `data`, `ui`, `desktopApp` e `androidApp` com cabeçalho nos arquivos — FR-1, FR-13 — teste: `./gradlew build` compila os cinco
- [x] T-1.3 `core` (commonMain): constante `CONTRACT_VERSION = 2` e um teste em commonTest — FR-1, NFR-3 — teste: `./gradlew :core:allTests`
- [x] T-1.4 `ui`: tela Compose compartilhada com o nome do app e a versão do contrato — FR-1, US-1 — teste: teste de composição que encontra os dois textos
- [x] T-1.5 `desktopApp`: janela Compose Desktop; tarefa `run` no Linux; configuração de empacotamento (Deb e Msi) — FR-1, US-1 — teste: `./gradlew :desktopApp:run` abre a janela (verificado sob Xvfb); a compilação no Windows só se confirma na CI (UNIT-9), pois não há Windows aqui
- [x] T-1.6 `androidApp`: manifesto, atividade e `assembleDebug` — FR-1 — teste: `./gradlew :androidApp:assembleDebug` gera o APK
- [x] T-1.7 Instalar o Android SDK de linha de comando e criar um emulador (X-1, com OK do autor) — FR-1 — teste: o APK instala e abre no emulador
- [x] T-1.8 Configurar Spotless (ktlint) e detekt — FR-13, NFR-9 — teste: `spotlessCheck` e `detekt` passam; um arquivo mal formatado de teste os faz falhar (caso negativo)
- [x] T-1.9 Configurar Kover com mínimo de 80% de linhas no `core` — NFR-3 — teste: `koverVerify` passa com o teste de T-1.3 e falha quando o mínimo sobe além da cobertura (caso negativo)
- [x] T-1.10 Estender `scripts/check-headers.mjs` para `kmp/` (bloco KDoc com `Filename`, `Created on`, `Author`) e ao pre-commit — FR-13, US-1 — teste: teste Vitest do script com arquivo sem cabeçalho (falha) e com cabeçalho (passa)
- [x] T-1.11 Relatório de licenças das dependências do Gradle e verificação de compatibilidade com AGPL — NFR-4 — teste: relatório gerado; nenhuma licença incompatível
- [x] T-1.12 Fixar as versões no catálogo e atualizar a ADR-5; escrever `kmp/README.md` com os comandos — NFR-5 — teste: build limpo com `./gradlew clean build`
- [x] T-1.13 **Gate humano:** capturas da janela desktop e do app no emulador para o autor aprovar o esqueleto — US-1 — teste: aprovação registrada

**Resumo do UNIT-1 (2026-11-28).** Comando aprovado rodado do início ao fim, saída 0: Electron (lint, formato, tipos, 1625 testes, 95,89% de linhas) e `kmp/` (`spotlessCheck detekt allTests koverVerify :androidApp:assembleDebug`).

- **Arquivos novos:** `kmp/` inteiro (Gradle 9.6.1 com wrapper, catálogo de versões, `core`, `data`, `ui`, `desktopApp`, `androidApp`, `config/detekt.yml`, `.editorconfig`, `README.md`, `LICENSES.md`); `tests/check-headers.test.ts`.
- **Arquivos alterados:** `scripts/check-headers.mjs` (cobre `kmp/`, `.kt` e `.kts`, ignora `build`, `.gradle` e `.kotlin`), `scripts/pre-commit.ts` e `tests/pre-commit.test.ts` (cabeçalho de Kotlin no pre-commit), `.gitignore`, `.prettierignore`, `eslint.config.js`.
- **Como rodar:** `cd kmp && ./gradlew :desktopApp:run` e `./gradlew :androidApp:installDebug`; verificação em `kmp/README.md`.
- **Casos negativos provados:** arquivo mal formatado faz `spotlessCheck` falhar; código sem teste derruba o `koverVerify` (3,2% contra o mínimo de 80%); arquivo Kotlin sem cabeçalho falha em `check-headers` (teste Vitest).
- **Evidência visual:** `screenshots/desktop.png` (janela no Linux, sob Xvfb) e `screenshots/android.png` (emulador `tablet`, Android 15); as duas mostram "MIND" e "contract v2".
- **Licenças:** 98 de 98 dependências do desktop são Apache-2.0 (`kmp/LICENSES.md`).
- **Desvios:** (1) sem `build-logic`; configuração nos scripts de módulo; (2) Gradle 9.6.1 em vez de 9.5, porque o AGP 9.5.x exige 9.6.0 ou superior; (3) `compileSdk` 37 em vez de 35, porque o Compose 1.12 exige; instalei a plataforma `android-37.0` no SDK local do autor; (4) detekt na 2.0.0-alpha.6; (5) a compilação para Windows não foi verificada (só pela CI no UNIT-9); (6) o Spotless e o detekt não entram no pre-commit (rodam na CI e no comando de verificação), só o cabeçalho.
- **Achados para os próximos Units:** o `.gitignore` ignora `*.db` (UNIT-2); os testes de `commonTest` rodam também como testes de host do Android (`withHostTest`), o que cobre o código comum nos dois alvos.

### UNIT-2 Fixtures de paridade e contrato do skeleton   Status: verified (2026-11-28, exit 0)

- [x] T-2.1 Esqueleto de `scripts/make-parity-fixtures.ts` com relógio fixo, escrita JSON ordenada e sem data de geração — FR-12 — teste: rodar duas vezes gera arquivos idênticos (comparação de hash)
- [x] T-2.2 Vetores FSRS (`fsrs/vectors.json`) usando o `Scheduler` atual: cartão novo, aprendizado, revisão, esquecimento, quatro notas, parâmetros padrão e com retenção alterada, fuzz desligado, e `previews` — FR-12, US-4 — teste: Vitest confere `after = review(before)` para todos os casos
- [x] T-2.3 `migrations/known.json` com os ids de `workspace` e `app` — FR-12 — teste: Vitest confere contra os arquivos de `migrations/`
- [x] T-2.4 Fixtures de contrato do subconjunto (`workspace:list`, `items:list`, `study:next` com `itemId`) válidas e inválidas, mais `errors.json` com os 31 códigos — FR-7 — teste: Vitest valida cada caso com os esquemas zod
- [x] T-2.5 Gerador do banco de exemplo (`db/sample/`) aplicando as migrações reais com dados fictícios, e `manifest.json` com ids aplicados, contagem e hash; opção `--items 10000` para o teste de desempenho (não versionado) — FR-12, NFR-1 — teste: Vitest confere contagens e que o schema bate com as migrações
- [x] T-2.6 Gerador de `channels.json` e `channel-catalog.md` com o mapa `catalog-map.json` — FR-7, US-6 — teste: Vitest confere que todos os 115 canais e os 5 eventos têm destino e que as contagens por intent batem com o § 2.8
- [x] T-2.7 `core` Kotlin: `Result`, `ErrorCode` (31), `FieldError`, DTOs `@Serializable` do subconjunto e `CONTRACT_VERSION` — FR-7 — teste: commonTest (via `expect fun readFixture`) lê as fixtures, aceita as válidas e rejeita as inválidas com o mesmo código, no desktop e no host do Android
- [x] T-2.8 Teste de que o enum de erros do Kotlin cobre todos os códigos de `errors.json` — FR-7 — teste: commonTest falha se faltar algum
- [x] T-2.9 Tarefa Gradle que copia `fixtures/parity` para os recursos de teste, e `fixtures/parity/README.md` com o comando de regeneração — FR-12 — teste: os testes de T-2.7 leem os arquivos pela tarefa
- [x] T-2.10 Conferir o formato de data do `fsrs_json` (milissegundos e fuso) e registrá-lo no contrato — A-14 — teste: caso dedicado em `vectors.json` com data com milissegundos

**Resumo do UNIT-2 (2026-11-28).** Comando aprovado completo, saída 0: Electron (lint com cabeçalhos em 438 arquivos, formato, tipos, 155 arquivos de teste e 1667 testes, 95,89% de linhas) e `kmp/` (`spotlessCheck detekt allTests koverVerify :androidApp:assembleDebug`).

- **Arquivos novos (TypeScript):** `scripts/make-parity-fixtures.ts`, `scripts/parity/{json,fsrs,sample,contract,catalog}.ts`, `tests/parity-fixtures.test.ts` (42 testes), `fixtures/parity/**` (vetores FSRS, contrato, migrações conhecidas, banco de exemplo, catálogo, `catalog-map.json` e `README.md`).
- **Arquivos alterados:** `package.json` (script `fixtures:parity`), `.gitignore` (`!fixtures/parity/**/*.db`).
- **Arquivos novos (Kotlin):** em `kmp/core`, `ErrorCode`, `Result`, `Dtos`, `StrictIntSerializer`, `Contract.decode`, o teste comum `ParityFixturesTest` com `expect fun readFixture` e os `actual` do desktop e do host Android; `libs.versions.toml` e os `build.gradle.kts` ganharam o kotlinx.serialization e a tarefa `syncParityFixtures`.
- **Como rodar:** `pnpm fixtures:parity` regenera as fixtures (determinístico: duas execuções dão arquivos idênticos); `pnpm fixtures:parity --items 10000 --out <pasta>` gera o banco grande para o UNIT-3.
- **Achados:**
  1. `channel-names.ts` tem **115 canais e 5 eventos**, não 119 canais: o § 2.8 e o plano foram corrigidos (R4 49, R5 8, R6 50, R7 3, R8 5).
  2. O kotlinx.serialization aceita `"1"` como inteiro e o zod recusa; criei o `StrictIntSerializer` para as pontas concordarem.
  3. O formato do `fsrs_json` está documentado no § 2.8 (A-14): `due`, `stability`, `difficulty`, `scheduled_days`, `reps`, `lapses`, `learning_steps`, `state`, `last_review`, datas sempre com milissegundos.
  4. O Kover contava membros gerados dos `data class` como linhas não cobertas (59,6%); as classes `@Serializable` saíram da medida e o resto do `core` fica em 95%.
- **Desvios:** os testes de paridade ficaram em `commonTest` com `expect/actual` (o plano dizia só commonTest) e o plano falava em 119 canais.
- **Pendência herdada:** o teste de hash em arquivos `-wal` e `-shm` fica para o UNIT-3, que abre o banco.

### UNIT-9 CI nos três alvos   Status: verified localmente (2026-11-28, exit 0); a primeira execução real depende do push (T-9.5)

- [x] T-9.1 Workflow `.github/workflows/kmp-ci.yml`, job Linux: Spotless, detekt, testes, Kover e build do desktop — FR-10 — teste: `actionlint` sem erros
- [x] T-9.2 Job Windows: testes e compilação do desktop, sem instalador — FR-10 — teste: `actionlint`; revisão do passo a passo
- [x] T-9.3 Job Android: testes de unidade e `assembleDebug` com JDK 21 e SDK instalado pela action — FR-10 — teste: `actionlint`
- [x] T-9.4 Cache do Gradle (`gradle/actions/setup-gradle`) e filtros de caminho (`kmp/**`, `fixtures/parity/**`, `scripts/make-parity-fixtures.ts`), sem alterar o job do Electron — FR-10, K-7 — teste: o `ci.yml` existente fica idêntico (`git diff`)
- [ ] T-9.5 **Passo humano:** primeira execução real depois do push (X-4) — US-8 — teste: os três jobs verdes; pendência registrada se o push ainda não ocorreu

**Resumo do UNIT-9 (2026-11-28).** Comando aprovado completo, saída 0 (as mesmas 1667 testes do Electron e o Gradle do `kmp/`). O `.github/workflows/ci.yml` do Electron ficou idêntico.

- **Arquivo novo:** `.github/workflows/kmp-ci.yml` com três jobs. `linux` roda Spotless, detekt, todos os testes e o Kover, e a build do desktop; `windows` roda os testes do desktop e a build sem instalador; `android` roda os testes de host e gera o APK de debug, guardado como artefato por 7 dias. Disparo só em mudanças de `kmp/`, `fixtures/parity/`, do gerador e do próprio workflow.
- **Validação local:** `actionlint` 1.7.12 sem erros (binário baixado e conferido pelo checksum); os mesmos comandos Gradle dos jobs rodam verdes aqui (`:core:testAndroidHostTest`, `:data:testAndroidHostTest`, `desktopTest` dos três módulos, `:desktopApp:build`); os testes Compose do desktop passam sem display, então os jobs não usam Xvfb.
- **Não verificado:** a execução no GitHub (só depois do push, T-9.5) e o job do Windows, que depende de a imagem ter o `sdkmanager.bat` em `ANDROID_HOME`. O passo de instalar a plataforma Android 37.0 é o ponto mais provável de ajuste na primeira execução.
- **Desvio:** o plano citava `:desktopApp:build` no Linux e o job Android só com testes de unidade; ficou com testes de host e APK, e o Linux roda `allTests` completo.

### UNIT-3 Banco e abertura de workspace   Status: verified (2026-11-28, exit 0)

- [x] T-3.1 SQLDelight no `data`, com `.sq` das tabelas usadas pelo skeleton (`workspace`, `item`, `topic`, `card_state`, `_migrations`) — FR-2, FR-8 — teste: o código gerado compila
- [x] T-3.2 Tarefa Gradle que copia os `.sql` de `src/core/db/migrations/{app,workspace}` e executor de migrações no `data` com `_migrations` e `--> statement-breakpoint` — FR-2, ADR-1 — teste: aplica todas num banco vazio e o schema (`sqlite_master`) bate com o do `db/sample`
- [x] T-3.3 Teste de paridade entre os `.sq` e as colunas reais (`PRAGMA table_info`) das tabelas declaradas — ADR-1 — teste: falha se um nome ou tipo divergir
- [x] T-3.4 Interfaces `AppStore` e `WorkspaceStore` em `core` e implementações em somente leitura sobre o SQLite empacotado (`BundledSqlDriver`) — FR-8 — teste: leitura do `db/sample` nos dois; `core` sem dependência do driver (verificação por Gradle)
- [x] T-3.5 Regras de abertura em `core`: id de migração desconhecido ou ausente devolve `ARCHIVE_INCOMPATIBLE` sem alterar o arquivo — FR-2 — teste: bancos de teste com id a mais e id a menos
- [x] T-3.6 `listWorkspaces` e `listItems` (leitura de `payload_json` para `front` e `back`) — FR-2, US-2 — teste: resultado igual ao `manifest.json` do exemplo
- [x] T-3.7 Teste de integridade: hash do arquivo `.db` (e de `-wal` e `-shm` quando existirem) idêntico antes e depois de abrir e listar; se abrir em modo WAL criar `-shm`, registrar como achado e usar abertura de uma cópia temporária (alternativa na ADR-1) — FR-3, NFR-2 — teste: comparação de hashes
- [x] T-3.8 Provar FTS5 e WAL: consulta `MATCH` em `chunk_fts` no exemplo, no desktop e no Android — R-3, A-9 — teste: resultado esperado no JDBC (automático) e no emulador (manual, evidência registrada)
- [x] T-3.9 Desempenho: 10 mil itens listados em até 2 s — NFR-1 — teste: teste JVM com orçamento de tempo; medição manual no emulador e no tablet
- [x] T-3.10 Atualizar a ADR-1 com os resultados (SQLDelight confirmado ou plano B Room KMP) — A-9 — teste: ADR revisada
- [x] T-3.11 Revisão de portabilidade: listar no `core` e no `data` as dependências só de JVM e confirmar que ficam em adaptadores (`expect/actual` ou módulos de plataforma) — NFR-7 — teste: lista registrada na ADR-1 e verificação de imports do `commonMain`

**Resumo do UNIT-3 (2026-11-28).** Comando aprovado completo, saída 0.

- **Código novo em `core`:** portas (`AppStore`, `WorkspaceStore`, `StoreFactory`, linhas e `KnownMigrations`), `DefaultCoreApi` (`listWorkspaces`, `openWorkspace`, `listItems`) com as regras de abertura e `DefaultCoreApiTest` (8 testes com lojas falsas, no desktop e no host do Android).
- **Código novo em `data`:** SQLDelight 2.4.1 com os `.sq` das tabelas usadas e a consulta `catalog`; `GeneratedMigrations` (tarefa Gradle que copia as migrações `.sql` do Electron); `MigrationRunner`; `BundledSqlDriver` e `BundledStoreFactory` (SQLite empacotado, somente leitura); testes de desktop (10) e instrumentados no emulador (5).
- **Prova no emulador (`make kmp-device-test`):** itens idênticos ao `items:list` do TypeScript, arquivos intactos (hash e WAL vazio), FTS5 e WAL no SQLite empacotado, recusa de migração desconhecida e 10.008 itens listados em 234 ms; o teste `theSystemSqliteStillLacksFts5` documenta que o SQLite do sistema não tem FTS5. No desktop, a mesma listagem leva 79 ms (limite do NFR-1: 2 s). A medição no tablet real continua manual (X-3).
- **Achado principal (R-3):** o SQLite do Android não tem FTS5. Decisão do autor: driver único sobre o SQLite empacotado em todos os alvos (ADR-1 atualizada; Room KMP deixou de ser necessário).
- **Outros achados:** o SQLDelight não aceita `DEFAULT false` (o Drizzle gera na coluna `edited`; o `.sq` usa `0` e o teste normaliza); o driver padrão do SQLDelight no Android estampa a versão do schema no arquivo, por isso não serve para ler um banco alheio; o `ktlint` precisou do limite de linha de 120 por `editorConfigOverride` (o `.editorconfig` sozinho não valeu); `kmp/config/detekt.yml` dispensa `MagicNumber` nos testes.
- **Desvios:** SQLite empacotado no lugar do JDBC e do driver Android (decisão do autor); `kmp/.editorconfig` e o Spotless em 120 colunas em vez de 100; a medição de 10 mil itens usa um banco montado no próprio teste (o gerador `--items` serve para medições manuais no tablet).
- **T-3.7, sobre `-shm` e `-wal`:** abrir um banco em modo WAL, mesmo somente leitura, cria os arquivos `-shm` e `-wal` (vazio) ao lado dele; o `.db` não muda. Os testes afirmam o hash do `.db` e o WAL vazio. A cópia temporária fica como alternativa se um dia o diretório do banco for somente leitura.

### UNIT-4 Agendamento FSRS   Status: verified (2026-11-28, exit 0)

- [x] T-4.1 Confirmar no código-fonte instalado do `ts-fsrs` que a versão 6 implementa o FSRS-6 (A-10) e registrar a versão — A-10 — teste: nota na ADR-6
- [x] T-4.2 Interface `Scheduler`, `CardSchedule`, `Rating` e as regras de `reps` e `lapses` em `core` — FR-5 — teste: commonTest das regras com casos de `vectors.json`
- [x] T-4.3 Codec do `fsrs_json` (ler e escrever o formato do `ts-fsrs`, datas ISO-8601) — FR-5, A-14 — teste: ida e volta idêntica para todos os `before` e `after` das fixtures
- [x] T-4.4 Verificar a licença da `FsrsKt` e a compatibilidade com AGPL (X-5) — NFR-4 — teste: licença registrada; sem compatibilidade, vá para T-4.7
- [x] T-4.5 (dispensada) Adaptador sobre a `FsrsKt`: não se fez, porque a leitura do código dela (T-4.4) mostrou que não tem etapas de aprendizado nem estados — FR-5
- [x] T-4.6 Teste de paridade: todos os casos de `vectors.json` batem exatamente (`due`, `stability`, `difficulty`, `state`, `reps`, `lapses`, `fsrs_json` e `previews`) — FR-5, US-4 — teste: commonTest verde
- [x] T-4.7 Portar o `ts-fsrs` (FSRS-6) para Kotlin com os mesmos testes (feito: a `FsrsKt` não serve) — FR-5, ADR-6 — teste: o mesmo conjunto de T-4.6
- [x] T-4.8 Atualizar a ADR-6 com a decisão, a versão da biblioteca e a licença — FR-5 — teste: ADR revisada

**Resumo do UNIT-4 (2026-11-28).** Comando aprovado completo, saída 0.

- **Código novo em `core`:** `study/Scheduler.kt` (`Rating`, `CardState`, `CardSchedule`, `Scheduler`), `fsrs/Fsrs6.kt` (modelo FSRS-6), `fsrs/FsrsEngine.kt` (agendador básico com etapas de aprendizado e intervalos), `fsrs/FsrsCardJson.kt` (leitura e escrita do `fsrs_json` e das datas ISO), `fsrs/FsrsScheduler.kt`; testes `FsrsParityTest` (os 31 vetores, no desktop e no host do Android) e `FsrsUnitTest` (12 testes). `kmp/THIRD-PARTY-NOTICES.md` e `LICENSES.md` com o aviso MIT.
- **Resultado:** o port reproduz **todos os 31 vetores exatamente** (JSON, vencimento, estado, `reps`, `lapses` e as quatro prévias), com os três conjuntos de parâmetros, datas com milissegundos e revisões atrasadas.
- **Decisão (ADR-6):** a `FsrsKt` (GPL-3.0) foi avaliada pelo código e descartada (sem etapas de aprendizado); portou-se o `ts-fsrs` 6.0.0 (MIT). A-10 confirmada (21 pesos, FSRS-6).
- **Achados:** o fuzz do `ts-fsrs` é determinístico (semente `tempo_reps_dificuldade×estabilidade`), então a paridade exata com fuzz é possível e fica para a R4 (fecha A-7); o `Math.round` do JavaScript difere do `round` do Kotlin e foi imitado com `floor(x + 0.5)`; o detekt dispensa `MagicNumber` só no pacote `fsrs` (fórmulas e algoritmo de calendário) e passou a aceitar cláusulas de guarda no limite de retornos.
- **Desvios:** nenhum nos requisitos; o plano previa testar a `FsrsKt` rodando os vetores, e a decisão saiu da leitura do código dela (cinco arquivos, sem etapas).

### UNIT-5 Card com Markdown e LaTeX   Status: verified (2026-11-28, exit 0); qualidade visual aprovada pelo autor (T-5.8)

- [x] T-5.1 Conjunto de cards de referência (texto fictício, listas, código, fórmulas em linha e em bloco) como recurso de teste — FR-4, M-2 — teste: arquivo versionado e lido por um teste
- [x] T-5.2 Verificar licença e manutenção das bibliotecas candidatas (Markdown com LaTeX) — NFR-4, ADR-4 — teste: tabela de critérios preenchida
- [x] T-5.3 (ajustada) Galeria de cards no `ui` com o motor de Markdown e LaTeX; a tela de card com `Piece(text, hit)` fica para o UNIT-6 — FR-4 — teste: `GalleryTest`
- [x] T-5.4 Integrar a candidata principal e renderizar o conjunto de referência no desktop (capturas) — FR-4, US-3 — teste: nenhum card falha; capturas anexadas
- [x] T-5.5 O mesmo no emulador Android (capturas) — FR-4, US-3 — teste: nenhum card falha; capturas anexadas
- [x] T-5.6 (dispensada) Repetir com a próxima candidata: a primeira passou nos critérios técnicos — FR-4 — teste: tabela de comparação
- [ ] T-5.7 Só se nenhuma passar: plano B com KaTeX em WebView (Android) e JCEF (desktop), isolado em adaptador — FR-4, ADR-4 — teste: o mesmo conjunto renderiza
- [x] T-5.8 **Gate humano:** o autor avalia a qualidade das capturas e a ADR-4 é atualizada com a escolha — US-3 — teste: aprovação registrada

**Resumo do UNIT-5 (2026-11-28).** Comando aprovado completo, saída 0; qualidade visual aprovada pelo autor.

- **Código novo em `ui`:** `ReferenceCard.kt` (nove cards de referência), `CardGallery.kt` (galeria com `Markdown` e o LaTeX da biblioteca), o `App` com as abas "Skeleton" e "Cards" (`AppTab`), `GalleryTest`; o `Main` do desktop aceita `-Pmind.tab=cards` e a `MainActivity` aceita `--es tab cards`. A biblioteca entrou no catálogo (`markdown-renderer` 1.7.3).
- **Resultado:** a `huarangmeng/Markdown` 1.7.3 renderiza texto, listas, código com realce, tabela e LaTeX em linha e em bloco no desktop e no emulador; capturas em `screenshots/unit5-*.png`. Escolha registrada na ADR-4.
- **Ajustes necessários:** `enableScroll = false` (a biblioteca traz rolagem própria), cores do tema do Material e `LatexTheme.material3()`.
- **Achados:** dependência única com Coil3, Ktor3 e renderizadores de diagrama (capazes de rede; a R4 deve bloqueá-los); o fundo das fórmulas fica um pouco mais claro que o card (cosmético, aceito); as 174 dependências do desktop são Apache-2.0 ou MIT.
- **Desvios:** a tela de card com `Piece(text, hit)` foi para o UNIT-6; as outras candidatas e o plano B (KaTeX em WebView) não foram necessários.

### UNIT-7 Convívio com o Electron   Status: verified (2026-11-28, exit 0)

- [x] T-7.1 Modelo e leitor do arquivo `.mind-writer.lock` (JSON com `app`, `pid`, `startedAt`, `version`) — FR-9 — teste: commonTest de leitura, JSON inválido e ausente
- [x] T-7.2 Verificação de `pid` vivo no desktop (JVM) e ignorar a trava no Android — FR-9 — teste: teste JVM com pid vivo e pid inexistente
- [x] T-7.3 `openWorkspace` devolve `warnings: ["WRITER_ACTIVE"]` em somente leitura quando a trava é válida — FR-9, A-15 — teste: casos com trava ativa, trava velha e sem trava
- [x] T-7.4 Aviso na interface quando houver `WRITER_ACTIVE` — FR-9, US-7 — teste: teste de composição que mostra o aviso
- [x] T-7.5 Teste de que nada é gravado em nenhum caso — FR-3, FR-9 — teste: hash do banco e da pasta de dados idêntico
- [x] T-7.6 Atualizar a ADR-2 com a regra implementada e a referência ao BL-23 — FR-9 — teste: ADR revisada

**Resumo do UNIT-7 (2026-11-28).** Comando aprovado completo, saída 0; testes instrumentados no emulador verdes.

- **Código novo em `core`:** `store/WriterLock.kt` (`WriterLock`, `WRITER_LOCK_FILE`, `WRITER_ACTIVE`), `writerLockText` e `processAlive` em `StoreFactory`, `withWarnings` no `openWorkspace`, `ItemCatalog` (mapeamento extraído). **Em `data`:** `readTextOrNull` e `isProcessAlive` por plataforma (`FileExists.kt`) e a implementação no `BundledStoreFactory`. **Em `ui`:** `WriterActiveBanner`. Testes: `WriterLockTest`, três casos novos no `DefaultCoreApiTest`, `WriterLockFileTest` (trava real de um processo vivo, de um processo que não existe mais e sem trava, com o hash de todos os arquivos conferido) e `WriterActiveBannerTest`.
- **Resultado:** com trava válida de processo vivo, o app abre só leitura e devolve `WRITER_ACTIVE`; trava velha, ausente ou inválida não gera aviso; nenhum arquivo muda.
- **Desvio:** a ligação do banner a uma tela fica para o UNIT-6 (que cria o fluxo de telas).

### UNIT-6 Fatia ponta a ponta   Status: verified (2026-11-28, exit 0)

- [x] T-6.1 Fluxo no `ui`: escolher a pasta de dados, listar workspaces, listar itens, abrir um card e ver a prévia das quatro notas — FR-2, FR-4, FR-5 — teste: teste de composição com um `CoreApi` falso e outro sobre o `db/sample`
- [x] T-6.2 Executar no Linux com o `db/sample` e capturar telas — SM-1, SM-2, SM-3, SM-4 — teste: evidência anexada
- [x] T-6.3 Executar no emulador com o `db/sample` copiado para a pasta do app e capturar telas — SM-1, SM-2, SM-3, SM-4 — teste: evidência anexada
- [x] T-6.4 Revisão de NFR-6: nenhum socket de servidor, nenhuma chamada externa e nenhum dado pessoal em fixtures e testes — NFR-6 — teste: busca no código e nos arquivos, resultado registrado em `construction/`
- [x] T-6.5 Tabela SM-1 a SM-6 com a evidência de cada uma — todos — teste: tabela revisada pelo autor

**Resumo do UNIT-6 (2026-11-28).** Comando aprovado completo, saída 0; testes instrumentados no emulador verdes (6 de 6).

- **Código novo:** em `core`, `StudyService`, `CoreApi.cardView` e `previewReview`, `Intervals` (`formatInterval` como o do TypeScript), `StudySettings` (lê a tabela `meta`), `Rendering` (peças e cloze) e `Fuzz` (fuzz do `ts-fsrs`); em `data`, `Meta.sq`, `catalogById`, `item` e `meta` no store e `MindCore`; em `ui`, `StudyModel`, `StudyTab`, `CardMarkdown` e a aba "Estudo" do `App`; fiação no `desktopApp` e no `androidApp`. Vetores FSRS passam de 31 para 50 (conjunto com fuzz) e o gerador, o teste Vitest e o README das fixtures foram ajustados.
- **Paridade:** `cardView` reproduz os quatro cards do `study:next` do TypeScript (texto, peças, `isNew` e as quatro prévias com fuzz) no desktop e no emulador; o port reproduz os 50 vetores.
- **Evidência ponta a ponta:** o app abre o workspace de exemplo, lista o workspace e os itens, mostra o card com Markdown e LaTeX e as prévias no Linux (Xvfb) e no emulador; capturas em `screenshots/unit6-*.png`. As prévias são maiores que as do vetor porque o card de exemplo venceu há meses (o app usa a data de hoje).
- **NFR-6:** busca no código próprio sem socket nem rede; o manifesto do Android não declara `INTERNET`; sem dados pessoais nas fixtures e nos testes.
- **Tabela SM-1 a SM-6:** SM-1 build e execução no Linux, no Windows (só pela CI) e no emulador; SM-2 abre o `workspace.db` sem alterá-lo (hash conferido); SM-3 Markdown e LaTeX aprovados pelo autor; SM-4 FSRS exato em 50 vetores e nos 4 cards; SM-5 caneta, no UNIT-8; SM-6 contrato, interface de banco e fixtures prontos (UNIT-2 e UNIT-3).
- **Desvios:** o fuzz, que a A-7 deixava para a R4, foi portado aqui porque a prévia depende dele; a aba usa `ReviewOutcome` e não grava nada.

### UNIT-10 Matriz de paridade   Status: verified (2026-11-29, exit 0); matriz aprovada pelo autor

- [x] T-10.1 Documento `.aidlc/parity-matrix.md` com as 16 áreas do codekb, o módulo atual, a intent R-n de destino e a situação — FR-11, US-9 — teste: toda área tem destino
- [x] T-10.2 Ligar cada área ao catálogo de canais (contagem por área) — FR-11 — teste: soma igual a 115 canais (e os 5 eventos listados)
- [x] T-10.3 Revisão do autor e atualização do `roadmap.md` — US-9 — teste: aprovação registrada

**Resumo do UNIT-10 (2026-11-29).** Comando aprovado completo, saída 0; matriz aprovada pelo autor.

- **Arquivo novo:** `.aidlc/parity-matrix.md` (17 áreas, código atual, canais por área, destino e situação, mais os 5 eventos); `.aidlc/roadmap.md` aponta para ela.
- **Achado:** são **17 áreas**, não 16: a prática, o pré-teste e o feedback postergado formam uma área e o caderno de erros é outra. A soma dos canais é 115, igual ao catálogo.
- **Estado hoje:** parcial em workspaces (lista e abre), revisão (`items:list`) e estudo (agendador, card e prévias); a busca só tem a base (FTS5); o leitor terá a prova de conceito no UNIT-8; o resto não foi iniciado.

### UNIT-8 PDF com caneta no tablet   Status: implementado no emulador; falta o passo humano no tablet real (T-8.6, A-3)

- [x] T-8.1 PDF de teste fictício (algumas páginas com texto e figura) como recurso do app — FR-6, M-2 — teste: arquivo versionado
- [x] T-8.2 Renderizar páginas com `PdfRenderer` em Compose, com rolagem e troca de página (o zoom ficou para a R5: os traços precisam de coordenadas da página, parte do formato persistente) — FR-6 — teste: a página aparece no emulador (captura)
- [x] T-8.3 Camada de tinta com `androidx.ink` sobre a página, capturando eventos de caneta — FR-6, ADR-8 — teste: traços aparecem com entrada simulada no emulador
- [x] T-8.4 Apagar e desfazer, só em memória — FR-6, US-5 — teste: teste instrumentado conta os traços depois de desfazer
- [x] T-8.5 Sinalizar entrada de dedo versus caneta (a palma não desenha) — NFR-8 — teste: eventos de dedo ignorados no teste instrumentado
- [ ] T-8.6 **Passo humano no tablet (X-3):** comparação lado a lado de latência com um app de anotação nativo; registrar na ADR-8 — SM-5, NFR-8 — teste: veredito do autor; se o tablet não estiver disponível, a pendência fica registrada (A-3)
