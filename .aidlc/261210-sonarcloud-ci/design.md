# Desenho — sonarcloud-ci

- Plugin Gradle `org.sonarqube`: descobre fontes, testes e classpath de cada módulo (testado com KMP e AGP 9.4.1).
  Alternativa descartada: `sonarqube-scan-action` com `sonar-project.properties`, que exige listar as pastas à mão.
- Cobertura: relatório Kover agregado na raiz (`core`, `data`, `ui`, `desktopApp`), gerado na mesma chamada do Gradle
  que roda os testes. A regra de 80% passa para `core/build.gradle.kts` e continua valendo só para o `core`.
- Sem exclusões de cobertura: o código só de Android (cerca de 2% das linhas) conta como não coberto.
- `sonar.projectVersion` = `mind.version`.
- CI: passo no fim do job Linux, `fetch-depth: 0`, condicionado a `HAS_SONAR_TOKEN`.
- `data/build.gradle.kts` lista os fontes à mão: o plugin não encontra o source set próprio `jvmShared`.
