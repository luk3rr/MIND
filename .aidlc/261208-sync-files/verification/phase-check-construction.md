# Verificação da fase — Construction (sync-files)

- Resultado: PASS (2026-12-08), com as ressalvas abaixo.
- Units: UNIT-1 a UNIT-5 verificadas, cada uma com `make quality && ./gradlew :core:desktopTest :data:desktopTest :ui:desktopTest` (exit 0) e checkpoint; `make check` no fim (exit 0).
- Unit → código → testes: resumo de cada unit em `tasks.md`, com os arquivos e as provas; matriz requisito → teste em `construction/build-and-test.md`.
- NFR: NFR-1 (208 MB em 1,1 s com heap de 128 MB), NFR-3 (sementes fixas, dois e três aparelhos), NFR-5 (M-44 sem mudança), NFR-7 (CI Linux, Windows e Android; AVD).
- Ressalvas: FR-15 parcial (caminho inválido nunca é escrito, mas o material aparece "Não está aqui", não "falhou"); abrir o PDF no Android não provado (sem leitor no Android ainda); prova num tablet real fica para o dono.
- Desvios aprovados no caminho: hash gravado pelo preenchimento, não pela importação (UNIT-1); `retryOriginal` unido a `fetchOriginal` (UNIT-3); textos do painel sem contagem de leva (UNIT-4).
