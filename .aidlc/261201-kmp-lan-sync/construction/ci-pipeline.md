# Pipeline de CI — kmp-lan-sync

Arquivo: `.github/workflows/kmp-ci.yml`. Mudança desta intent: os filtros de caminho passaram a incluir `fixtures/sync/**` e `docs/sync-protocol.md` (os vetores e a especificação do protocolo).

Os testes novos entram nos jobs que já existem:

| Job | O que roda de novo |
|---|---|
| `linux` | `allTests` com os testes de rede em loopback (`TlsSyncTest`, `SyncIntegrationTest`), o de dois processos (`TwoProcessSyncTest`), a descoberta (`DiscoveryTest`, que se auto-ignora quando a máquina não tem multicast) e `reopen.ts` com os bancos recebidos por sincronização |
| `windows` | os mesmos testes de desktop; o Windows é o primeiro lugar onde a abertura de processos, as permissões de arquivo da identidade e o JmDNS rodam nesse sistema (primeira execução depois do `git push`) |
| `android` | testes de host, APK de debug (com o empacotamento do Bouncy Castle) e a compilação dos testes instrumentados, entre eles `SyncAndroidTest` (rodado no emulador e no tablet à mão) |

Pontos de atenção na primeira execução na CI: o firewall do runner do Windows não deve pedir permissão para portas em loopback; o teste de multicast pode ser ignorado nos runners (é o comportamento esperado).
