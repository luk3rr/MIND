# Tarefas — sonarcloud-ci

Verificação: `make quality && make check`; depois do push, CI verde nos três jobs e análise nova na API do SonarCloud.

- [x] T-1 Plugin `org.sonarqube` e Kover nos módulos
- [x] T-2 Passo da análise no job Linux
- [x] T-3 Verificação, commit, push e conferência no SonarCloud
- [x] T-4 Incluir `data/src/jvmShared`, que o plugin não encontra
