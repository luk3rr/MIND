# Requisitos — kmp-backup

## Original request
Seguir até poder aposentar o TypeScript. Segunda fatia da migração restante: backup e restauração de um workspace no app novo (`workspace:export` e `workspace:import`), com o arquivo igual ao do Electron. Origem: área 1 da matriz de paridade.

## Intenção e medidas
O app novo cria, renomeia e apaga workspaces, mas não exporta nem restaura um. Sem isso a pessoa não leva os dados de um aparelho para outro nem guarda uma cópia.

| ID | Medida | Como se verifica |
|---|---|---|
| SM-1 | Cada um dos 10 arquivos (um backup real do Electron, arquivos recusados por 8 motivos e um feito à mão) é importado ou recusado com o mesmo código, a mesma mensagem, o mesmo nome (com sufixo quando já existe), as mesmas linhas e os mesmos arquivos que no TypeScript | vetores gravados com `importWorkspace` e repetidos no Kotlin |
| SM-2 | O nome do arquivo de backup sai igual (`mind-<assunto>-<data>.zip`) | vetores de `downloadName` |
| SM-3 | O backup escrito pelo app novo é importado pelo código do Electron, com itens e imagens | `reopen.ts` |
| SM-4 | A lista de workspaces tem "Exportar" em cada um e "Importar backup" | testes de tela e aprovação visual |

## Requisitos
- FR-1: exportar escreve `manifest.json`, uma cópia consistente do banco e os arquivos do workspace, sem carregar tudo na memória.
- FR-2: importar confere o formato, a versão, a revisão do banco, os membros e os caminhos antes de gravar; falha remove a pasta; o banco de uma versão mais antiga é migrado.
- FR-3: o nome do workspace importado ganha " (importado)" quando já existe.
- NFR-1: sem biblioteca nova; sem TypeScript novo no app.
