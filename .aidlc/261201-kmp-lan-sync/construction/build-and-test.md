# Build e testes — kmp-lan-sync

Comando de verificação aprovado (2026-11-29), rodado de ponta a ponta no fim da Construction:

```sh
pnpm lint && pnpm format:check && pnpm typecheck && pnpm test --coverage \
  && (cd kmp && ./gradlew spotlessCheck detekt allTests koverVerify :androidApp:assembleDebug) \
  && pnpm exec tsx scripts/parity/reopen.ts kmp/build/reopen
```

## Resultado (2026-11-29)

| Parte | Resultado |
|---|---|
| Electron (`pnpm lint`, `format:check`, `typecheck`, `test --coverage`) | verde: 156 arquivos e 1743 testes, o mesmo de antes (nenhum código TypeScript mudou) |
| Kotlin (`spotlessCheck`, `detekt`, `allTests`, `koverVerify`, APK) | verde: `core` 200 testes, `data` 92, `ui` 95; cobertura do `core` 96,2% (mínimo 80%) |
| `reopen.ts` | 8 pastas abrem no núcleo do Electron, entre elas `synced-snapshot` e `synced-two-processes` (bancos recebidos por sincronização) |
| `:data:compileAndroidDeviceTest` e testes no emulador `tablet` | verde: 10 testes instrumentados (3 novos de sincronização: identidade com os certificados do Android, TLS 1.3 fixado entre dois aparelhos, endereço local) |

Fora do comando: Windows (pela CI, depois do `git push`) e o tablet real (T-8.4, humano).

## Requisito → teste

| Requisito | Onde é provado |
|---|---|
| FR-1, NFR-9 (especificação e vetores) | `docs/sync-protocol.md`, `fixtures/sync/vectors.json`, `SyncVectorsTest`, `PairingProofsTest` |
| FR-2 (decisão pelos vetores) | `SyncVectorsTest` (10 casos e a simetria), `SyncMessagesTest` |
| FR-3 (contador avança em toda gravação) | `SnapshotStoreTest.theVectorCountsEveryWriteOfTheDeviceAndNothingBeforeSyncIsOn`, `aWriteThatFailsDoesNotCountInTheVector` |
| FR-4, FR-5, FR-17, FR-18, NFR-4, NFR-5 (snapshot, arquivos, aplicação atômica) | `SnapshotStoreTest` (falha injetada em cada passo, hash, integridade, esquema novo, pasta não marcada, escritor ativo, nomes de arquivo), `reopen.ts` |
| FR-6, FR-16 (ligar por workspace e dispositivo, registro) | `SyncEngineTest` (workspace não ligado não aparece nem é servido; workspace novo recebido) |
| FR-7, SM-4 (sem porta sem sincronização) | `SyncEngineTest` (ligar abre, desligar fecha), `TlsSyncTest.noPortIsOpenAfterStop`, `TwoProcessSyncTest` (conexão recusada depois de desligar), `AndroidManifestTest` |
| FR-8 (pareamento por código curto e QR) | `SyncEngineTest` (código digitado, endereço, QR, aparelhos próximos), `TlsSyncTest`, `SyncIntegrationTest`, `PairingWindowTest`, `SyncScreensTest` |
| FR-9, FR-10, NFR-2 (certificado fixado, não pareado recusado) | `TlsSyncTest` (certificado diferente, não pareado, esquecido, TLS 1.3), `SyncAndroidTest` |
| FR-11 (mDNS e IP manual) | `DiscoveryTest` (multicast real), `SyncIntegrationTest.anAddressTypedByHandIsChecked...`, `SyncEngineTest` |
| FR-12 a FR-14 (trocar, conflito, disparo) | `SyncEngineTest` (14 cenários), `SyncIntegrationTest`, `TwoProcessSyncTest` |
| FR-15, SM-5 (nada de chave, consentimento, configurações) | `SnapshotStoreTest.aSnapshotHoldsOnlyTheWorkspaceAndTheLatestWrite` (sem as tabelas do `app.db`), `SyncIntegrationTest.theStateLivesOutsideTheExchangedDatabases` |
| FR-19, NFR-8 (telas, 48 dp, botão para toda ação) | `SyncScreensTest` (19), capturas aprovadas pelo autor |
| FR-20 (emenda da M-9) | `.aidlc/memory/project.md` (M-9), `kmp/README.md` |
| NFR-1 (desempenho) | `SyncIntegrationTest.aWorkspaceOfFiftyMegabytes...`: 50 MB em ~0,5 s e workspace sem mudança em ~0,15 s (loopback) |
| NFR-3 (segredo de uso único, 2 min, 5 tentativas) | `PairingWindowTest` |
| NFR-6 (logs sem segredo) | `TlsSyncTest.theLogNeverHoldsASecretOrAFingerprint` |
| NFR-7 (portabilidade) | `core` sem JVM (Kover 96,2%); só rede, TLS, arquivos e mDNS em `data` |
| SM-1 (dois processos convergem) | `TwoProcessSyncTest` (pareia, sincroniza nos dois sentidos, resolve conflito, desliga) |
| SM-3 (abre no Electron) | `reopen.ts` com `synced-snapshot` e `synced-two-processes` |

## Notas de segurança

- Canal: TLS 1.3, certificado de cliente obrigatório, impressão digital fixada; nada de cadeia do sistema. O servidor fecha a conexão sem ler pedido de certificado desconhecido, salvo `pair`.
- Pareamento: o segredo (60 bits, 2 minutos, 5 tentativas) nunca vai pela rede; as provas HMAC amarram o segredo aos dois certificados da conexão. Um aparelho no meio não produz nenhuma delas.
- Aplicar um snapshot: hash, integridade e esquema checados antes de qualquer mudança; cópia de segurança; troca atômica; nomes de arquivo validados contra saída da pasta.
- A chave privada do aparelho fica em `sync/identity.key` com permissão só do dono (ADR-9, risco aceito).
- Achado do emulador: ler o fluxo TLS byte a byte, como o primeiro `readHead` fazia, trava no Conscrypt do Android por até o tempo limite; a leitura passou a ser com buffer (e a escrita do pedido, em um único bloco).

## Falhas e correções durante a Construction

Ver `audit.md` e os resumos de cada Unit em `tasks.md` (detekt e ktlint, empacotamento do Bouncy Castle no APK e nos testes instrumentados, `NetworkInterface` nulo no Android, leitura sem buffer no Android).
