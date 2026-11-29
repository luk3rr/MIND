# Tarefas — kmp-lan-sync

## 2.9 Delivery plan

### Comando de verificação (proposto; a aprovar no gate 2.9)

```bash
pnpm lint && pnpm format:check && pnpm typecheck && pnpm test --coverage \
  && (cd kmp && ./gradlew spotlessCheck detekt allTests koverVerify :androidApp:assembleDebug) \
  && pnpm exec tsx scripts/parity/reopen.ts kmp/build/reopen
```

- É o mesmo comando da R4b. Os testes de rede usam só o endereço local (loopback) e pastas temporárias dentro de `allTests`.
- Nenhum código TypeScript muda nesta intent (o Electron fica congelado até o corte); `reopen.ts` e as fixtures de paridade são usados como estão.
- Emulador, Windows (CI) e o tablet real ficam fora do comando; rodo `spotlessApply` e `:data:compileAndroidDeviceTest` à parte.
- `pnpm` em `~/.local/share/pnpm/bin`; `nice -n 19`, `org.gradle.workers.max=4`, `pnpm test --maxWorkers=4`; emulador desligado nas verificações.

### Condições da entrega

- **Walking skeleton:** desligado; a base existe. [state: walking_skeleton=off]
- **Ordem:** UNIT-1 a UNIT-8 em ordem numérica (design.md § 2.7). O risco maior (aplicação atômica do snapshot e TLS fixado) vem em UNIT-3 e UNIT-4.
- **Autonomia:** Units comuns sem checkpoint; falhas, mudanças de design e a aprovação visual do UNIT-7 pedem o autor.
- **Commits:** atômicos, Conventional Commits em inglês; autorização do autor vale para esta intent inteira (explicar em palavras simples no chat antes de cada commit); nunca `git push` sem pedido; nunca incluir `.aidlc/261120-import-exam-questions/`.
- **Dados de teste:** só conteúdo fictício [mem: M-2, M-3]; testes que gravam usam cópia temporária [mem: M-21].
- **Dependências novas:** Ktor (servidor e cliente CIO), BouncyCastle, JmDNS, gerador de QR; licença conferida e registrada em `THIRD-PARTY-NOTICES.md` (P-2).

### Dependências externas

| ID | Dependência | Quem | Necessária para |
|---|---|---|---|
| X-1 | Emulador `tablet` (AVD) | autor (instalado) | captura do UNIT-7 |
| X-2 | `git push` | autor | validar o UNIT-8 na CI |
| X-3 | Tablet real | autor | trocar de verdade com o Android pela rede local (passo final humano, T-8.5) |

### Bolts

| Bolt | Units | Definition of Done | Risco |
|---|---|---|---|
| BOLT-1 | UNIT-1, UNIT-2 | Especificação e vetores; o Kotlin passa nos vetores estáticos; decisão de vetores correta | Baixo |
| BOLT-2 | UNIT-3, UNIT-4 | Snapshot aplicado de forma atômica e que abre no Electron; canal TLS que recusa qualquer certificado não fixado | Alto: integridade e segurança |
| BOLT-3 | UNIT-5, UNIT-6 | Dois motores em memória convergem pela rede de loopback com conflito resolvido; descoberta atrás da porta | Médio |
| BOLT-4 | UNIT-7, UNIT-8 | Telas aprovadas no desktop e no emulador; dois processos convergem; M-9 emendada; CI | Médio |

## UNIT-1 — Especificação e vetores (FR-1, US-8, NFR-9)

- [x] T-1.1 Escrever `docs/sync-protocol.md`: rotas, oferta, manifesto, vetor, erros, regras de comparação. Teste: revisão de consistência com design 2.8.
- [x] T-1.2 Vetores estáticos em `fixtures/sync/vectors.json` (comparação, mescla, incremento, SHA-256, ofertas válidas e inválidas). Teste: lidos pelos testes Kotlin do UNIT-2. [NFR-9]
- [S] T-1.3 (removida) Verificador em TypeScript: o código TypeScript está congelado até o corte, então os vetores são independentes por serem JSON estático.

**Resumo do UNIT-1 (2026-11-29).** Arquivos: `docs/sync-protocol.md`, `fixtures/sync/vectors.json`. Sem código executável: `pnpm format:check` verde. Os vetores só ganham teste no UNIT-2. Desvio: o verificador TypeScript foi removido a pedido do autor (TypeScript congelado).

## UNIT-2 — Núcleo: vetor, decisão, mensagens (FR-2)

- [x] T-2.1 `VersionVector` e `SyncDecision` no `core`. Teste: vetores de `fixtures/sync` e propriedades (simetria, transitividade). [FR-2]
- [x] T-2.2 Mensagens, manifesto e erros em DTOs com JSON. Teste: ida e volta contra os vetores.
- [x] T-2.3 Codec da oferta de pareamento (gerar, ler, validade). Teste: vetores e casos inválidos. [US-1]
- [x] T-2.4 Portas `PeerClient`, `SyncHandlers`, `SyncServer`, `Identity`, `Discovery` (`SnapshotStore`, `SyncState` e `SyncApi` nascem nos UNIT-3 e UNIT-5, com seus dublês). Teste: compilação e uso nos testes seguintes.

**Resumo do UNIT-2 (2026-11-29).** Arquivos: `core/.../sync/{VersionVector,SyncMessages,PairingOffer,Ports}.kt`, testes `SyncVectorsTest` (7) e `SyncMessagesTest` (4), `core/build.gradle.kts` (vetores entram nos recursos de teste). Verificação (parte Kotlin do comando: spotlessCheck, detekt, allTests, koverVerify, APK) verde em 2026-11-29; a parte TypeScript não mudou. Desvio: as portas `SnapshotStore`, `SyncState` e `SyncApi` ficam para os Units que as usam; o SHA-256 dos vetores é testado no UNIT-3 (a JVM já tem `MessageDigest`).

## UNIT-3 — Snapshot e vetor na gravação (FR-3, FR-4, FR-5, FR-15, FR-17, FR-18, US-7, NFR-4, NFR-5)

- [x] T-3.1 Vetor em `meta` avançando na transação de cada gravação do app e `sync.workspace_id`. Teste: cada escritor (tentativas, pré-teste, caderno, tópicos, estudo, tempo) avança o contador. [FR-3]
- [x] T-3.2 `SnapshotStore.create` com `VACUUM INTO`, SHA-256 e lista de arquivos por hash. Teste: cópia consistente com o app gravando; só `workspace.db` entra. [FR-4, FR-15]
- [x] T-3.3 `apply` atômico: temporário, hash, `integrity_check`, esquema (mais novo recusa, mais antigo migra), cópia de segurança, renomeação sob trava, pasta marcada. Teste: falha injetada em cada passo deixa o estado anterior; esquema novo recusado. [FR-12 parte, FR-17, FR-18, NFR-5]
- [x] T-3.4 Arquivos ausentes por hash com verificação. Teste: hash errado recusado. [FR-5]
- [x] T-3.5 Provar que o banco aplicado abre no núcleo do Electron usando o `reopen.ts` como está, sem alterar TypeScript (se não cobrir o caso, só integridade e esquema no Kotlin). Teste: `reopen.ts`. [NFR-4]

**Resumo do UNIT-3 (2026-11-29).** Arquivos: `core/.../sync/SnapshotStore.kt` (porta), `VersionVector.kt` (JSON do vetor); `data/.../SyncMeta.kt`, `SqlStores.kt` (a gravação conta no vetor), `BundledStoreFactory.kt` (recebe o id do dispositivo), `jvmShared/.../{FileSnapshotStore,SnapshotApplier,SnapshotFiles}.kt` (nova pasta de código comum a desktop e Android), `Meta.sq`; teste `SnapshotStoreTest` (15 casos). Verificação (spotlessCheck, detekt, allTests, koverVerify, APK, `:data:compileAndroidDeviceTest` e `reopen.ts`) verde em 2026-11-29. A parte TypeScript do comando não mudou. Desvios: o vetor só avança em workspaces com a sincronização ligada (um workspace sem `sync.workspace_id` não é tocado); aplicar exige o workspace fechado neste processo (a coordenação fica no UNIT-5); sem TypeScript novo (`reopen.ts` usado como está, o teste grava `synced-snapshot` na pasta que ele abre).

## UNIT-4 — Identidade, TLS e pareamento (FR-7, FR-8, FR-9, FR-10, US-1, NFR-2, NFR-3, NFR-6)

- [x] T-4.1 `Identity`: certificado auto-assinado (BouncyCastle), impressão digital, arquivo restrito. Teste: gera, recarrega, impressão estável. [FR-9]
- [x] T-4.2 Servidor e cliente com TLS 1.3 do JSSE (no lugar do Ktor; ver ADR-4), certificado do cliente exigido e conferido contra os pareados. Teste: certificado diferente, não pareado e esquecido são recusados antes de qualquer dado. [FR-9, FR-10, NFR-2]
- [x] T-4.3 `POST /v1/pair` com segredo de uso único, validade de 2 minutos e 5 tentativas. Teste: reuso, vencimento, tentativas. [FR-8, NFR-3, US-1]
- [x] T-4.4 Porta só abre em `start` e fecha em `stop`; nenhum anúncio com a sincronização desligada. Teste: porta fechada antes e depois. [FR-7]
- [x] T-4.5 Logs sem segredo nem impressão digital completa. Teste: captura de log. [NFR-6]

**Resumo do UNIT-4 (2026-11-29).** Arquivos: `core/.../sync/PairingWindow.kt` (+ teste); `data/.../jvmShared/{DeviceIdentity,TlsContexts,HttpWire,SyncRoutes,TlsSyncServer,TlsPeerClient}.kt`; teste `TlsSyncTest` (10 casos em loopback); `androidApp/build.gradle.kts` (empacotamento), `LICENSES.md`, `THIRD-PARTY-NOTICES.md`, catálogo de versões (Bouncy Castle 1.87). Verificação (spotlessCheck, detekt, allTests, koverVerify, APK, `:data:compileAndroidDeviceTest`) verde em 2026-11-29. Desvio: JSSE com HTTP mínimo no lugar do Ktor (ADR-4 revisado). Risco aberto: a geração do certificado com Bouncy Castle só foi exercitada na JVM do desktop; o Android é verificado no UNIT-8 (emulador) e no tablet real.

## UNIT-5 — Motor de sincronização (FR-6, FR-12, FR-13, FR-14, FR-16, US-2, US-3, US-4, US-6, NFR-1)

- [x] T-5.1 `SyncState` em `app.db` (`setting`) e `meta`: pareados, ligações, conflitos, última troca. Teste: persistência e nada disso no snapshot. [US-6]
- [x] T-5.2 `SyncEngine.syncNow`: listar, comparar, puxar, pedir pull, aplicar com cópia de segurança. Teste: dois motores sobre loopback convergem nos dois sentidos. [FR-12]
- [x] T-5.3 Conflito: pendência sem aplicar, `resolve(KeepLocal|KeepRemote)`, vetor máximo, cópia de segurança. Teste: cenários dos dois lados e “decidir depois”. [FR-13, US-4]
- [x] T-5.4 Ligar por workspace e dispositivo; workspace desligado não aparece nem responde. Teste: `SYNC_OFF`. [FR-6, US-2]
- [x] T-5.5 Registro de workspaces: criar na primeira troca, sem apagar pastas sozinho. Teste: workspace novo chega; apagar não propaga. [FR-16]
- [x] T-5.6 Disparo automático (aparelho pareado online e workspace ligado) e manual, com resultado para o aviso. Teste: relógio e descoberta falsos. [FR-14, US-3]
- [x] T-5.7 Medir NFR-1 (sem mudança e 50 MB) em loopback. Teste: cronômetro com limite folgado. [NFR-1]

**Resumo do UNIT-5 (2026-11-29).** Arquivos: `core/.../sync/{SyncApi,SyncEngine,SyncHost,SyncRunner,LocalLinks,SyncState,CoreWorkspaceCatalog}.kt`, `CoreApi.kt` (`syncCatalog`), portas ajustadas (`PairRequest.port`, `PullRequest.port`, `keepLocal`), `data/.../jvmShared/FileSyncState.kt`; testes `SyncEngineTest` (14, com dublês em `SyncFakes.kt`) e `SyncIntegrationTest` (4, dois dispositivos sobre TLS real). Medida (NFR-1, loopback): 50 MB em ~0,5 s; workspace sem mudança em ~0,15 s. Verificação (spotlessCheck, detekt, allTests, koverVerify, APK, `:data:compileAndroidDeviceTest`, `reopen.ts`) verde em 2026-11-29. Desvios: o estado fica em `sync/state.json` na pasta de dados (e não em `app.db`), o que deixa o `app.db` intocado; o protocolo ganhou o campo `port` em `pair` e `pull-request` para o outro lado saber onde conectar de volta (documento atualizado); a tela de conflito mostra versões e datas, não contagens de cards, porque o outro lado não envia contagens (ajuste do mockup no UNIT-7).

## UNIT-6 — Descoberta (FR-11, US-5)

- [x] T-6.1 `Discovery` com JmDNS (desktop) e NsdManager (Android), com IP manual. Teste: dublê no `core`; JmDNS em loopback no desktop quando possível; Android só compila. [FR-11]
- [x] T-6.2 Adicionar por IP: conecta, confere a impressão digital pareada. Teste: IP errado e impressão diferente recusados. [US-5]

**Resumo do UNIT-6 (2026-11-29).** Arquivos: `data/.../desktopMain/JmdnsDiscovery.kt`, `androidMain/NsdDiscovery.kt`, `jvmShared/LocalAddress.kt`; testes `DiscoveryTest` (2, o de multicast roda de verdade nesta máquina) e um caso novo em `SyncIntegrationTest` (endereço digitado: certificado diferente do pareado é recusado). Verificação (spotlessCheck, detekt, allTests, koverVerify, APK, `:data:compileAndroidDeviceTest`) verde em 2026-11-29. Risco aberto: `NsdDiscovery` (Android) só compila; ele roda no emulador/tablet no UNIT-8 e no passo humano. O IP manual já existe no motor (`setAddress`, UNIT-5).

## UNIT-7 — Telas (FR-19, NFR-8)

- [ ] T-7.1 Tela Dispositivos (ligar, listar, ligar por workspace, sincronizar agora, esquecer com confirmação, adicionar por IP). Teste: UI com dublê. [FR-6]
- [ ] T-7.2 Tela Parear (QR, texto, copiar, colar, impressão digital). Teste: UI. [US-1]
- [ ] T-7.3 Tela de conflito (duas colunas, manter uma, decidir depois). Teste: UI. [FR-13]
- [ ] T-7.4 Aviso na Hoje (última troca e conflito pendente) e entrada no menu. Teste: UI. [FR-19]
- [ ] T-7.5 Alvos de 48 dp, botão para toda ação, dica de teclado só no desktop; capturas no desktop e no emulador e aprovação visual do autor. Teste: revisão e capturas. [NFR-8]

**Resumo do UNIT-7 (2026-11-29).** Arquivos: `ui/.../app/{SyncModel,DispositivosScreen,PairScreen,ConflictScreen,QrCode}.kt`, `QrModules.{desktop,android}.kt`, ajustes em `AppModel`, `MindApp`, `MindShell`, `HojeScreen`, `Section`, `ShellModels`, `WorkspacesScreen`; fiação em `desktopApp/Main.kt` e `androidApp/MainActivity.kt` (leitura de QR com `zxing-android-embedded`, `INTERNET` no manifesto); `data/.../jvmShared/{MindSync,HmacPairingProofs}.kt`; testes `SyncScreensTest` (19) e `SyncScreenshots` (capturas só com `MIND_SCREENSHOTS`). Por pedido do autor o pareamento passou a ter código curto digitável (protocolo, vetores `pairingProofs` e documento atualizados; segredo fora da rede, prova HMAC; porta preferida 47653). Aprovado visualmente pelo autor em 2026-11-29 (capturas em `screenshots/sync-*`, desktop escuro e tablet claro; o emulador não foi usado). Verificação (spotlessCheck, detekt, allTests, koverVerify, APK, `:data:compileAndroidDeviceTest`) verde. Desvios: a tela de conflito mostra versões e quantidade de alterações, não contagens de cards (o outro lado não as envia); o Android só compila (NsdDiscovery, leitor de QR): roda no emulador e no tablet no UNIT-8 e no passo humano.

## UNIT-8 — Prova, M-9 e CI (FR-20, NFR-7)

- [x] T-8.1 Teste com dois processos desktop (duas pastas temporárias): parear, sincronizar nos dois sentidos, conflito resolvido; `reopen.ts` abre o resultado. Teste: tarefa Gradle de integração. [SM-1, SM-3]
- [x] T-8.2 Verificar a porta fechada com a sincronização desligada e o manifesto Android (permissões de rede só quando necessário). Teste: verificação em teste e revisão do manifesto. [SM-4]
- [x] T-8.3 Emendar a M-9 (memória e documentos), README do `kmp/`, `THIRD-PARTY-NOTICES.md`, matriz de paridade e CI. [FR-20]
- [ ] T-8.4 (humano) Sincronizar de verdade com o tablet real pela rede local e medir; registrar. [X-3]

**Resumo do UNIT-8 (2026-11-29).** Arquivos: `data/.../desktopTest/{SyncProcess,TwoProcessSyncTest,SyncDevice,AndroidManifestTest}.kt`, `androidDeviceTest/SyncAndroidTest.kt` e o manifesto de teste, `kmp/README.md`, `.aidlc/memory/project.md` (M-9), `.aidlc/parity-matrix.md`, `.github/workflows/kmp-ci.yml`, `construction/*`, `verification/phase-check-construction.md`. Dois processos desktop pareiam, sincronizam nos dois sentidos, resolvem um conflito e desligam sem porta aberta; `reopen.ts` abre o banco recebido. O emulador revelou dois defeitos reais do Android que a JVM não mostrava (leitura do TLS byte a byte e `NetworkInterface` nulo), ambos corrigidos. T-8.4 fica com o autor.
