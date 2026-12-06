# Varredura larga de convergência (UNIT-1)

Data: 2026-12-06. Comando: `MIND_SWEEP_SEEDS=1000 MIND_SWEEP_STEPS=200 ./gradlew :data:desktopTest --tests '*ConvergenceTest*' --rerun-tasks`.

Resultado: 2 aparelhos, 1000 sementes de 200 passos, 0 falhas; 3 aparelhos, 1000 sementes de 200 passos, 0 falhas. Duração: 1382 s.

As histórias sorteadas incluem criar, renomear, juntar e apagar pastas, mover materiais, pôr e tirar tags (`FolderWork` em `RandomWork.kt`), além do que já existia.
