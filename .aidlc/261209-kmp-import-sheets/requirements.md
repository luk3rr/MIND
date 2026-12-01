# Requisitos — kmp-import-sheets

## Original request
Seguir até poder aposentar o TypeScript ("pode ir seguindo com a implementação até podermos matar o typescript"). Primeira fatia da migração restante: importar planilhas de cards e questões no app novo (CSV, XLSX e .zip com imagens), com templates. Origem: R6 em `.aidlc/roadmap.md`; área 13 da matriz de paridade.

## Intenção e medidas
O app novo cria itens à mão, mas não importa uma planilha cheia deles.

| ID | Medida | Como se verifica |
|---|---|---|
| SM-1 | Para cada arquivo de teste (21: CSV com vírgula, ponto e vírgula e tab, erros, XLSX, templates, .zip com imagens, arquivos recusados), a prévia, a paginação, o resultado e os itens gravados são iguais aos do TypeScript | vetores gravados com o `ImportService` real e repetidos no Kotlin |
| SM-2 | O template em .xlsx escrito pelo app novo é lido pelo código do Electron como os exemplos que ele guarda | `reopen.ts` |
| SM-3 | A tela Importar mostra a prévia linha a linha, filtra, deixa incluir repetidas e confirma | testes de tela e aprovação visual |

## Requisitos
- FR-1: ler CSV (separador adivinhado entre `;`, `,` e tab, BOM, aspas), XLSX (texto, número, data, texto em linha) e .zip com uma planilha e as imagens que ela cita; limites de tamanho, linhas e arquivos.
- FR-2: cada linha vira item ou erro em português; repetidas (do arquivo ou do workspace) ficam de fora, salvo as que a pessoa pedir; tópicos novos são criados.
- FR-3: a confirmação grava tudo ou nada, guarda as imagens do .zip e dá o resultado.
- FR-4: baixar o template de cards ou de questões em CSV ou XLSX.
- NFR-1: sem biblioteca nova (o XLSX é lido e escrito à mão sobre `java.util.zip`, para funcionar também no Android); sem TypeScript novo no app.
