# Desenho

## 1. Porta aberta depois de desligar (`TwoProcessSyncTest`)

Causa: fechar um `ServerSocket` com uma thread dentro de `accept` só pede que ela saia; até sair, a porta continua aceitando. Reproduzido em programa isolado: 13 de 5000 desligamentos; com espera pela thread, 0 de 5000.

Correção (produto): `TlsSyncServer` aceita em uma thread própria e `stop()` espera por ela.

## 2. Cópia de pasta em uso (`SyncIntegrationTest`)

Causa: `copyRecursively` só chama o tratador de erro quando o arquivo já não existe ao ser listado; se some entre a checagem e a cópia, a exceção de `copyTo` sobe direto. O tratador do auxiliar nunca a via. Além disso, copiar banco em uso não garante cópia íntegra.

Correção (teste): a pasta do terceiro aparelho é copiada antes de qualquer aparelho ligar; o auxiliar de cópia de pasta em uso foi removido.

## 3. Queda nativa

Causa: a conexão SQLite era fechada por uma thread enquanto outra executava uma consulta nela (`close()` das stores não usa a trava). O SQLite empacotado não protege uma conexão usada por duas threads. Reproduzido: SIGSEGV em `walIndexTryHdr` na suíte completa e, no teste novo sem a correção, 5 falhas em 5 (4 quedas e 1 erro de uso indevido).

Correção (produto): `BundledSqlDriver` usa a conexão de forma exclusiva; `close()` espera a consulta em andamento e o uso posterior vira exceção.
