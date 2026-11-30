# Design — kmp-sync-hardening

## 1.6 / 2.5 Telas

Alterações pequenas nas telas da R3, a mostrar em capturas no UNIT-2 (mockup HTML em `mockups/refined.html`): na tela Dispositivos o cartão do aparelho ganha uma faixa vermelha “A última troca falhou às HH:MM: motivo” (some quando uma troca dá certo); na Hoje, um aviso “Falha na sincronização com <aparelho>” com o botão Ver; na tela de conflito cada coluna ganha “N cards · N questões · N tentativas”.

## 2.1 Código que muda

`SyncEngine` (status e problemas), `SyncState` (guarda o problema), `SyncRunner` (resumo e falhas), `SnapshotStore` (resumo e limpeza), `FileSnapshotStore`/`SnapshotApplier` (limpeza das cópias), `OpenWorkspaces` e `CoreWorkspaceCatalog` (espera pela troca), telas `DispositivosScreen`, `ConflictScreen`, `HojeScreen`; protocolo `WorkspaceEntry` (campo `summary` opcional).

## 2.6 Decisões

| ADR | Decisão | Motivo |
|---|---|---|
| ADR-10 | O problema por aparelho fica em `sync/state.json` junto do resto do estado (`PairedDevice.problem`), não nos bancos | continua fora do que viaja; sobrevive a reiniciar |
| ADR-11 | O resumo é `{cards, questions, attempts}` contado direto do `workspace.db` (`SELECT count(*)` por tipo), opcional em `WorkspaceEntry` | barato, sem mudar o esquema, compatível com a versão 1 |
| ADR-12 | A espera pela troca é um `Mutex` por workspace em `OpenWorkspaces`: a troca o segura; abrir espera nele | resolve a corrida sem mudar quem chama |
| ADR-13 | Limpeza das cópias: depois de criar a nova, apagar as mais antigas além das 5 (`KEEP_BACKUPS`), ordenando pelo nome (que leva o horário) | simples e determinístico |

## 2.7 Units

```mermaid
flowchart LR
  U1["UNIT-1 Núcleo e dados: problemas, resumo, limpeza, espera"] --> U2["UNIT-2 Telas e aprovação visual"]
  U2 --> U3["UNIT-3 Protocolo, documentos, verificação e CI"]
```

| Unit | Entrega | FR e US |
|---|---|---|
| UNIT-1 | `SyncState`/motor com problemas; resumo no snapshot e na lista; limpeza das cópias; espera pela troca | FR-1, FR-3, FR-4, FR-6, US-2, US-4 |
| UNIT-2 | Faixa de problema, aviso na Hoje, contagens no conflito; capturas e aprovação do autor | FR-2, FR-5, US-1, US-3 |
| UNIT-3 | `docs/sync-protocol.md`, README, matriz, CI, retrospectiva | NFR-2 |
