# Verificação da Construction — kmp-lan-sync (2026-11-29)

Resultado: **PASS**, com a pendência humana T-8.4.

| Passo | Resultado |
|---|---|
| Unit → código | 8 Units verificados; cada um com resumo em `tasks.md` |
| Código → testes | `construction/build-and-test.md` (requisito → teste) |
| Testes → resultado | comando aprovado verde de ponta a ponta; `core` 200, `data` 92, `ui` 95 testes; Kover 96,2%; `reopen.ts` abre 8 pastas; 10 testes instrumentados no emulador |
| NFR | NFR-1 medido (50 MB em ~0,5 s), NFR-2 a NFR-6 testados, NFR-7 pela cobertura do `core`, NFR-8 pela aprovação visual, NFR-9 pelos vetores estáticos |
| Sucesso (SM-1 a SM-5) | todos provados (SM-1 com dois processos) |

Pendências: **T-8.4** (humano): sincronizar de verdade com o tablet real pela rede local e medir; CI (`git push`), em especial o Windows.

Desvios do plano, todos registrados: TLS do JSSE no lugar do Ktor (ADR-4); estado em `sync/state.json`; pareamento por código curto com prova HMAC (pedido do autor); sem TypeScript novo (pedido do autor); conflito sem contagem de cards do outro lado.
