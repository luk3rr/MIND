# AI-DLC State — kmp-study-core-ui

- Intent: 261129-kmp-study-core-ui
- Status: COMPLETE (2026-11-30; pendência humana: medições no tablet real, T-9.4)
- Profile: mvp   Depth: Standard   Tests: Standard
- Project type: brownfield   Repos: ~/Projects/MIND
- Switches: collaborators=off reviewers=off plan_approval=off walking_skeleton=off (a fundação da R2 já existe) autonomy=autonomous (Units comuns sem checkpoint; falhas, mudanças de design, aprovação visual nos UNIT-7 e UNIT-8 e todo commit seguem pedindo autorização; escolhido em 2026-11-29) iteration=unit-major
- Verification command: `pnpm lint && pnpm format:check && pnpm typecheck && pnpm test --coverage && (cd kmp && ./gradlew spotlessCheck detekt allTests koverVerify :androidApp:assembleDebug) && pnpm exec tsx scripts/parity/reopen.ts kmp/build/reopen` (approved 2026-11-29; o passo final `reopen.ts` só vale depois do UNIT-1; Windows pela CI; pnpm em ~/.local/share/pnpm/bin)
- Language: chat=pt-BR files=pt-BR
- Current: phase=construction Construction fechada; CI verde nos três jobs; só a medição no tablet real (T-9.4) segue pendente   Updated: 2026-11-30T20:00:00-03:00

## Route
Legend: [x] done · [>] current · [ ] pending · [S] skipped (reason) · [!] needs redo
### Inception
- [x] 0.1–0.3 Initialization
- [x] 1.1 Intent Capture & Framing
- [x] 1.3 Feasibility & Constraints 
- [x] 1.4 Scope Definition 
- [x] 1.6 Rough Mockups 
- [x] 2.1 Reverse Engineering 
- [x] 2.2 Practices Discovery
- [x] 2.3 Requirements Analysis 
- [x] 2.4 User Stories 
- [x] 2.5 Refined Mockups 
- [x] 2.6 Domain Design 
- [x] 2.7 Units Generation 
- [x] 2.8 Contract Design
- [x] 2.9 Delivery Planning 
### Construction
- [ ] 3.1 Functional Design 
- [ ] 3.2 NFR Requirements 
- [ ] 3.3 NFR Design 
- [ ] 3.4 Infrastructure Design 
- [ ] 3.5 Code Generation
- [ ] 3.6 Build & Test
- [ ] 3.7 CI Pipeline

## Units (filled by 2.7)

| Unit | Depends on | Status | Verified |
|---|---|---|---|
| UNIT-1 | nenhuma | verified | 2026-11-30, exit 0 |
| UNIT-2 | nenhuma | verified | 2026-11-30, exit 0 |
| UNIT-3 | UNIT-1, UNIT-2 | verified | 2026-11-30, exit 0 |
| UNIT-4 | UNIT-3 | verified | 2026-11-30, exit 0 |
| UNIT-5 | UNIT-1, UNIT-2, UNIT-3 | verified | 2026-11-30, exit 0 |
| UNIT-6 | UNIT-2, UNIT-3 | verified | 2026-11-30, exit 0 |
| UNIT-7 | UNIT-4 | verified, aprovação visual do autor | 2026-11-30, exit 0 |
| UNIT-8 | UNIT-5, UNIT-6, UNIT-7 | verified, aprovação visual do autor | 2026-11-30, exit 0 |
| UNIT-9 | UNIT-8 | not started | |

## Open assumptions

- A1 (0.2): o app novo grava só numa pasta própria (cópia dos dados), nunca na do Electron (BL-23 adiado); o tablet real não está disponível, então desktop e emulador `tablet` cobrem os testes

- A2 (1.1): a R4 se divide em duas intents; esta cobre estudo e fila de hoje, tempo e metas, estatísticas e calibração — confirmed: yes (gate 1.1, 2026-11-29)
- A3 (1.1): o app grava só numa cópia da pasta de dados, feita fora do repositório; quem copia e quando fica para o teste com dados reais — confirmed: yes (gate 1.1, 2026-11-29)

- A5 (1.3): o SQLite empacotado, em leitura e escrita com os pragmas do Electron, gera um banco que o Electron abre — confirmed: yes (provado no UNIT-1, 2026-11-30)
- A6 (1.3, corrigida em 2.1): o fuso do dia de estudo vem do relógio do aparelho (injetável) com rollover fixo, não do banco — confirmed: yes (gate 2.1, 2026-11-29)

- A7 (1.4): estudar grava no formato exato do Electron, sem colunas novas — confirmed: yes (gate 1.4, 2026-11-29)
- A8 (1.4): o cronômetro em segundo plano no Android replica a regra do `time:blur`; decisão fina no 2.8 — confirmed: yes (gate 1.4, 2026-11-29)

- A9 (1.6): navegação lateral no desktop e inferior no tablet, mesmas quatro entradas; R4b entra no mesmo menu — confirmed: yes (gate 1.6, 2026-11-29)

- A10 (2.1): `review_log.day` guarda o dia de estudo no fuso do aparelho que gravou; não se reescreve — confirmed: yes (gate 2.1, 2026-11-29)
- A11 (2.1): calibração e estatísticas por tópico leem `attempt`, vazio ou copiado do Electron antes da R4b — confirmed: yes (gate 2.1, 2026-11-29)

- A12 (2.2): o teste de reabertura no Electron roda o núcleo TypeScript por script do pnpm; forma exata no 2.9 — confirmed: yes (gate 2.2, 2026-11-29)

- A13 (2.3): o código de erro de "caminho de escrita não permitido" é novo ou reaproveita um dos 31; decidir no 2.8 — confirmed: yes (gate 2.3, 2026-11-29)
- A14 (2.3): a medição de desempenho do tablet é manual do autor; no emulador só referência — confirmed: yes (gate 2.3, 2026-11-29)

- A15 (2.5): "Estudar mais 10 novos" corresponde ao `extraNew` do núcleo atual — confirmed: yes (gate 2.5, 2026-11-29)

- A16 (2.6): a biblioteca de Markdown permite desligar imagens remotas por configuração; plano B é um adaptador que recuse rede — confirmed: no (verificar no Unit de telas)
- A17 (2.6): uma conexão por workspace com Mutex basta para a concorrência — confirmed: yes (gate 2.6, 2026-11-29)

- A18 (2.7): lógica do FolderGuard no UNIT-1; aviso e confirmação na tela no UNIT-7 — confirmed: yes (gate 2.7, 2026-11-29)
- A19 (2.7): aprovação visual do autor como gate nos UNIT-7 e UNIT-8 — confirmed: yes (gate 2.7, 2026-11-29)

- A13 (2.3/2.8): sem código de erro novo; `FOLDER_NOT_CLAIMED` é aviso e a escrita sem marcador falha com `VALIDATION_ERROR` — confirmed: yes (gate 2.8, 2026-11-29)
- A20 (2.8): `pendingFeedback` fica 0 sem a prática (R4b), lido de `attempt` — confirmed: yes (gate 2.8, 2026-11-29)
- A21 (2.8): `time:changed` vira `Flow<TimeState>` — confirmed: yes (gate 2.8, 2026-11-29)

## Memory candidates  (proposed, not yet approved — see protocols.md §Memory)

- C2, C3, C5 da intent kmp-foundation seguem sem aprovação; nada gravado
- C6 (retrospectiva da Inception, APROVADA e gravada em 2026-11-29): testes que gravam usam cópia temporária; fixtures nunca em escrita; sem dados reais no repositório — gravada como M-21
