# Verificação da fase — Construction (acervo-android)

- Resultado: PASS (2026-12-10), com as ressalvas abaixo.
- UNIT-1 a UNIT-5 concluídas; `make check` local com exit 0.
- CI da `main` em 1d1edfb: Linux, Windows e Android verdes (run 48656773963).
- Matriz de requisitos, prova no AVD e desvios: `construction/build-and-test.md`.
- Ressalvas: não provado num tablet real nem com um livro real; no AVD, a chegada de um pedido pendente depois de o
  PC voltar não foi vista (coberta em `AcervoSyncTest`).
- Protocolo 6: os dois aparelhos precisam ser atualizados para voltar a sincronizar.
