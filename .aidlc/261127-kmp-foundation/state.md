# AI-DLC State — kmp-foundation

- Intent: 261127-kmp-foundation
- Status: COMPLETE (2026-11-29; pendências humanas: T-8.6 latência da caneta no tablet e a primeira execução da CI, que precisa de git push)
- Profile: mvp   Depth: Standard   Tests: Standard
- Project type: brownfield   Repos: ~/Projects/MIND
- Switches: collaborators=off reviewers=off plan_approval=off walking_skeleton=on autonomy=autonomous (Units comuns sem checkpoint; falhas, mudanças de design, o gate humano do LaTeX no UNIT-5, a caneta no UNIT-8 e todo commit seguem pedindo autorização; escolhido em 2026-11-28) iteration=unit-major
- Verification command: `pnpm lint && pnpm format:check && pnpm typecheck && pnpm test --coverage && (cd kmp && ./gradlew spotlessCheck detekt allTests koverVerify :androidApp:assembleDebug)` (approved 2026-11-28; a parte do `kmp/` só vale depois do UNIT-1; Windows pela CI; pnpm em ~/.local/share/pnpm/bin)
- Language: chat=pt-BR files=pt-BR
- Current: phase=construction concluída; intent encerrada em 2026-11-29 (retrospectiva na seção R2 de .aidlc/roadmap.md)   Updated: 2026-11-29T17:30:00-03:00

## Route
Legend: [x] done · [>] current · [ ] pending · [S] skipped (reason) · [!] needs redo
### Inception
- [x] 0.1–0.3 Initialization
- [x] 1.1 Intent Capture & Framing
- [x] 1.3 Feasibility & Constraints (GO; riscos da R1 descartada mapeados)
- [x] 1.4 Scope Definition (S-1 a S-8; M-9 emendada)
- [S] 1.6 Rough Mockups (skeleton só tem telas de diagnóstico descartáveis; mockups ficam para a R4)
- [x] 2.1 Reverse Engineering (codekb atualizado para ca35bd4)
- [x] 2.2 Practices Discovery
- [x] 2.3 Requirements Analysis (FR-1..13, NFR-1..9)
- [x] 2.4 User Stories (US-1..9)
- [S] 2.5 Refined Mockups (idem 1.6)
- [x] 2.6 Domain Design (ADR-1..8)
- [x] 2.7 Units Generation (10 Units)
- [x] 2.8 Contract Design
- [x] 2.9 Delivery Planning (75 tarefas, 5 bolts)
### Construction
- [x] 3.1 Functional Design (nota por Unit)
- [x] 3.2 NFR Requirements (na nota da Unit)
- [x] 3.3 NFR Design (na nota da Unit)
- [x] 3.4 Infrastructure Design (na nota da Unit)
- [x] 3.5 Code Generation
- [x] 3.6 Build & Test
- [x] 3.7 CI Pipeline

## Units (filled by 2.7)

| Unit | Depends on | Status | Verified |
|---|---|---|---|
| UNIT-1 | nenhuma | verified, esqueleto aprovado | 2026-11-28, exit 0 |
| UNIT-2 | UNIT-1 | verified | 2026-11-28, exit 0 |
| UNIT-9 | UNIT-1 | verified localmente; execução real no push (T-9.5) | 2026-11-28, exit 0 |
| UNIT-3 | UNIT-2 | verified | 2026-11-28, exit 0 |
| UNIT-4 | UNIT-2 | verified | 2026-11-28, exit 0 |
| UNIT-5 | UNIT-1 | verified | 2026-11-28, exit 0 |
| UNIT-7 | UNIT-3 | verified | 2026-11-28, exit 0 |
| UNIT-6 | UNIT-3, UNIT-4, UNIT-5 | verified | 2026-11-28, exit 0 |
| UNIT-10 | UNIT-2 | verified, matriz aprovada | 2026-11-29, exit 0 |
| UNIT-8 | UNIT-1 | verified no emulador; T-8.6 (latência no tablet real) pendente humano (A-3) | 2026-11-29, exit 0 |

## Open assumptions

- A1 (0.2): a R1 (spike) foi descartada pelo autor; os três riscos viram os primeiros Units do walking skeleton, e uma reprovação para a intent e revê o roadmap — confirmed: yes (gate 1.3, 2026-11-27)

- A3 (1.3): SM-5 (caneta) só fecha com o tablet real; a intent pode terminar com essa verificação como pendência humana — confirmed: yes (gate 1.3, 2026-11-27)
- A12 (2.7): conjunto de cards de referência e banco de teste só com texto fictício (M-2) — confirmed: yes (gate 2.7, 2026-11-28)
- A13 (2.7): CI logo depois do UNIT-2; jobs Android só compilam e rodam testes de unidade — confirmed: yes (gate 2.7, 2026-11-28)
- A14 (2.8): paridade FSRS inclui ler e escrever o `fsrs_json` e as regras de `reps` e `lapses` — confirmed: yes (gate 2.8, 2026-11-28)
- A15 (2.8): `warnings` fica só no Kotlin por enquanto — confirmed: yes (gate 2.8, 2026-11-28)
- A16 (2.8): banco antigo também é recusado nesta intent, sem migrar — confirmed: yes (gate 2.8, 2026-11-28)
- A9 (2.6): o SQLDelight abre o `workspace.db` real com FTS5 e WAL nos dois drivers; se falhar, troca-se por Room KMP — confirmed: yes (gate 2.6, 2026-11-28)
- A10 (2.6): o `ts-fsrs` 6 implementa o FSRS-6; confirmar no Unit de FSRS — confirmed: yes (gate 2.6, 2026-11-28)
- A11 (2.6): o arquivo de trava ainda não existe no Electron (BL-23); nesta intent o app novo só lê — confirmed: yes (gate 2.6, 2026-11-28)
- A7 (2.3): o fuzz do FSRS fica fora da paridade exata; vira requisito da R4 depois de verificar se o fuzz do `ts-fsrs` é determinístico — confirmed: yes (gate 2.3, 2026-11-28)
- A8 (2.3): a medição de desempenho do tablet é manual do autor; no emulador só como referência — confirmed: yes (gate 2.3, 2026-11-28)
- A6 (2.2): JDK 21 por toolchain é o padrão; o ADR de 2.6 confirma a combinação Kotlin, Gradle, AGP e JDK depois de testar a compilação — confirmed: yes (gate 2.2, 2026-11-28)
- A5 (1.4): instaladores (.deb, Windows, APK) ficam para a R8 ou antes se a R3/R4 precisarem; esta intent só compila e testa — confirmed: yes (gate 1.4, 2026-11-27)
- A2 (1.1): fora desta intent: R3 sincronização LAN, R6 ingestão e geração, R5 leitor completo, R8 migração de usuários — confirmed: yes (gate 1.1, 2026-11-27)

## Memory candidates  (proposed, not yet approved — see protocols.md §Memory)

- C1 (0.2, APROVADA e gravada no gate 1.4 em 2026-11-27): emendar a M-9 para "o app só abre porta de rede quando o usuário ativa a sincronização, apenas na rede local, com pareamento por QR e TLS com certificado fixado" — scope guess: project — decisão do autor: emendar no gate 1.4 (nada gravado antes)
- C2 (0.2, proposta de novo no gate 2.2, SEM resposta; nada gravado): M-4 e M-5 (TypeScript/Electron/Vitest/Playwright) passam a valer só para o app em Electron; o app novo ganha regras próprias (Kotlin, Gradle, testes) definidas em 2.2 — scope guess: project
- C4 (Inception): nova regra: `.aidlc/roadmap.md` é o mapa da migração para KMP, revisado ao fim de cada intent, e cada R-n vira um BL-n antes de abrir a intent — scope guess: project — pergunta dispensada pelo autor; nada gravado
- C5 (Inception): nova regra: enquanto o Electron existir, mudanças de schema entram primeiro em `src/core/db/migrations` e o app KMP as recebe (ADR-1) — scope guess: project — pergunta dispensada pelo autor; nada gravado
- C3 (2.2): nova M-20 com as regras do app em `kmp/` (texto em design.md § 2.2) — scope guess: project — sem resposta no gate 2.2; nada gravado; perguntar de novo no 2.9 ou na retrospectiva

## Notes

- Existem duas intents abertas que ficam como estão por decisão do autor: `261120-import-exam-questions` (parada no 2.8) e `261121-images-in-cards` (pausada; UNIT-7 depende da primeira).
- Roadmap geral em `.aidlc/roadmap.md`; backlog BL-15 a BL-22 em `.aidlc/backlog.md`.
