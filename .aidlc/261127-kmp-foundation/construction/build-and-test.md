# Build e testes — kmp-foundation

Data: 2026-11-29 · Estratégia de testes: Standard (unidade e integração nas fronteiras dos Units, mais a verificação de aceitação das histórias).

## 1. Resultado da execução completa

Comando aprovado (rodado do início ao fim depois do último Unit, saída 0):

```
pnpm lint && pnpm format:check && pnpm typecheck && pnpm test --coverage \
  && (cd kmp && ./gradlew spotlessCheck detekt allTests koverVerify :androidApp:assembleDebug)
```

| Parte | Resultado |
|---|---|
| Electron: lint (inclui cabeçalhos), formato, tipos | sem erros |
| Electron: Vitest | 155 arquivos, 1686 testes verdes |
| `kmp/`: Spotless, detekt | sem violações |
| `kmp/`: `allTests` (desktop e host Android) | `core` 90, `data` 15, `ui` 19 testes verdes |
| `kmp/`: `koverVerify` (mínimo 80% de linhas) | passa; 98,1% no agregado da raiz e 95,4% no módulo `core`, com as classes `@Serializable` excluídas |
| `kmp/`: `:androidApp:assembleDebug` | APK gerado |

Testes instrumentados no emulador (`make kmp-device-test`, Android 15, AVD `tablet`), fora do comando aprovado porque exigem dispositivo:

| Módulo | Cobre | Resultado |
|---|---|---|
| `data` | itens idênticos ao `items:list` do TypeScript, hash do `.db` intacto, FTS5 e WAL, migração desconhecida recusada, 10.008 itens em 234 ms, `cardView` com os 4 cards de referência | verdes (6 de 6 no UNIT-6) |
| `androidApp` | caneta desenha, dedo ignorado, desfazer, borracha e desfazer, recriar a atividade; cada teste em processo próprio (Test Orchestrator) | verdes em 4 execuções seguidas |

Windows: roda só pela CI (job `windows`), que ainda não foi executada (ver `ci-pipeline.md`).

## 2. Matriz de requisitos para testes

| Requisito | Evidência |
|---|---|
| FR-1 | build e janela no Linux (Xvfb) e no emulador; `kmp-ci.yml` cobre os três alvos (Windows ainda não rodou) |
| FR-2, FR-3, NFR-2 | `data` instrumentado: lista idêntica ao TypeScript, hash do `.db` e WAL vazio antes e depois |
| FR-4 | `GalleryTest`, nove cards de referência; aprovação visual do autor (SM-3) |
| FR-5 | `FsrsParityTest` e `FsrsUnitTest` em 50 vetores FSRS, três conjuntos de parâmetros mais o fuzz padrão; `cardView` nos 4 cards do `study:next` |
| FR-6, NFR-8 | `AnnotationHistoryTest` (comum) e `ReaderInkTest` (emulador); a latência no tablet real é o passo humano T-8.6 (pendente) |
| FR-7, FR-12 | `ParityFixturesTest` decodifica cada campo dos payloads congelados; `tests/parity-fixtures.test.ts` confere o gerador e o determinismo |
| FR-8 | `DefaultCoreApiTest` com lojas falsas: o domínio só enxerga as portas |
| FR-9 | `WriterLockTest` e testes de `openWorkspace` (aviso `WRITER_ACTIVE`, trava velha ou inválida sem aviso); ADR-2 |
| FR-10 | `kmp-ci.yml` validado com `actionlint`; primeira execução real pendente |
| FR-11 | `.aidlc/parity-matrix.md` (17 áreas, 115 canais) aprovada pelo autor |
| FR-13, NFR-9 | Spotless, detekt, Kover e `check-headers` com casos negativos provados no UNIT-1 |
| NFR-1 | 10.008 itens listados em 234 ms no emulador |
| NFR-3 | Kover acima do mínimo (ver acima) |
| NFR-4 | `kmp/LICENSES.md`: dependências do desktop Apache-2.0 ou MIT; `androidx.ink` e `input-motionprediction` são Apache-2.0 (não entram no relatório do desktop) |
| NFR-5 | catálogo de versões e Gradle wrapper; build limpo na CI pendente |
| NFR-6 | sem sockets no código; o manifesto do Android não declara `INTERNET`; sem dados pessoais nas fixtures |
| NFR-7 | `expect/actual` só para arquivo e processo; o restante em `commonMain` |

## 3. Notas de segurança

- Os bancos só são abertos em leitura; nenhuma escrita do app novo no `workspace.db` (FR-3).
- Sem rede: o manifesto não pede `INTERNET`. A biblioteca de Markdown traz Coil, Ktor e renderizadores de diagrama capazes de rede; a R4 deve bloqueá-los antes de mostrar conteúdo externo.
- Fixtures e PDF de teste têm só conteúdo inventado.
- A tinta do leitor fica só em memória; nada é gravado.

## 4. Falhas, lacunas e pendências

- **Nenhuma falha aberta.** As falhas encontradas no caminho (FTS5 ausente no Android, instabilidade do front buffer no emulador, segunda vista sem `eagerInit`) estão nas ADRs e nos resumos dos Units.
- **Passo humano T-8.6 (SM-5):** comparar a latência da caneta com um app de anotação nativo no tablet real. Pendente (A-3).
- **CI no GitHub:** nunca rodou; precisa de `git push` (M-7, X-4). O passo do `sdkmanager.bat` no Windows é o ponto mais provável de ajuste.
- **Testes instrumentados fora da CI:** o job Android roda testes de host e o APK, não o emulador. Rodam à mão com `make kmp-device-test`; entra na R3 ou R4 se a CI ganhar emulador.
- O formato de `Double` na semente do fuzz no Android antes da API 33 não foi testado (testado só na API 35).
