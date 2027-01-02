# Tarefas

Verificação: `./gradlew spotlessCheck detekt :data:desktopTest` mais as repetições locais e no CI

- [x] Porta fechada quando `stop()` retorna, com teste
- [x] Cópia do terceiro aparelho sem banco em uso
- [x] Fechamento de conexão exclusivo, com teste
- [x] Repetições locais (30 execuções da suíte `data` inteira e 100 do grupo de sincronização, sem falha)
- [ ] Commits, merge na main, push e CI repetido
