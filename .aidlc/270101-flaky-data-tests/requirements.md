# Requisitos: testes instáveis do módulo `data`

## Original request

Arrumar as três instabilidades do módulo `data` que barram o CI da main (porta aceita conexão depois de desligar a sincronização; cópia de pasta em uso no Windows; queda nativa do processo de teste), achando a causa raiz de cada uma, sem desativar testes nem mascarar com repetição.

## Requisitos

- R1: cada instabilidade tem causa raiz identificada e corrigida (no produto quando a causa é do produto).
- R2: nenhum teste desativado, ignorado ou repetido automaticamente.
- R3: prova por execuções repetidas, locais e no CI (Linux e Windows).
- R4: mudanças restritas às três instabilidades.

## Fora do escopo

- Demora do `LargeWorkspaceTest` no Windows (parte da BL-75).
