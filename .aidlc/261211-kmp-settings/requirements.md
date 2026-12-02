# Requisitos — kmp-settings

## Original request
Seguir até poder aposentar o TypeScript. Terceira fatia da migração restante: as configurações do provedor de modelo no app novo (chave, modelos, limite mensal, consentimento e custos), como no app atual. Decisões do autor: provedor OpenRouter e chave guardada como hoje (variável de ambiente ou arquivo cifrado, sem cofre do sistema). Origem: área 16 da matriz de paridade.

## Intenção e medidas
O app novo ainda não tem onde guardar a chave, escolher os modelos nem dar o consentimento de enviar trechos ao provedor, que são o primeiro passo para gerar itens e analisar materiais.

| ID | Medida | Como se verifica |
|---|---|---|
| SM-1 | `settings:get`, `save`, `clearKey`, `setConsent` e `getCost` dão as mesmas respostas e gravam as mesmas linhas de `app.db` que o TypeScript (inclusive as bordas dos meses e a ordem dos custos) | cenário gravado com os handlers reais (relógio fixo) e repetido no Kotlin |
| SM-2 | O arquivo da chave do Electron é lido aqui e o escrito aqui é lido pelo Electron | arquivos gravados pelo `SecretStore` do TypeScript e `reopen.ts` |
| SM-3 | `testConnection` e `refreshModels` dizem o que aconteceu em português | testes com um servidor local |
| SM-4 | A tela Configurações mostra a chave, os modelos, o consentimento e os custos por mês | testes de tela e aprovação visual |

## Requisitos
- FR-1: a chave vem da variável `OPENROUTER_API_KEY` ou de um arquivo cifrado com AES-256-GCM em `<pasta>/ai`, no mesmo formato do Electron; a variável vence; arquivo danificado vale "sem chave".
- FR-2: salvar valida os modelos (identificador de até 128 caracteres) e o limite (de 0 a 10 000), tudo ou nada, com as mesmas mensagens; uma chave em branco não muda a guardada.
- FR-3: o consentimento é por provedor, com a data; dar duas vezes não muda a data.
- NFR-1: a chave e o consentimento nunca sincronizam (a sincronização só troca o `workspace.db`); sem biblioteca nova.
