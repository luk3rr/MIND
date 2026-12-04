# Convenções

Status: draft · Confiança: alta

- Código, comentários e commits em inglês; textos ao usuário em pt-BR; cabeçalho `Filename/Created on/Author` em todo arquivo de código (`scripts/check-headers.sh`). [mem: M-8]
- Telas seguem `docs/guides/style-guide.md`: controles só de `ui/controls`, cores só do tema (`scripts/check-ui-style.sh`). [mem: M-35]
- Conventional Commits direto na `main`. [mem: M-36]
- detekt: até 11 funções por arquivo ou classe, métodos até 60 linhas; ktlint com linha de 120.
- Testes que gravam usam cópia temporária; `fixtures/parity/` nunca é aberto em escrita. [mem: M-21]
- Toda ação com atalho no desktop também tem botão. [mem: M-22]
