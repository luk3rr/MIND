# Design: tempos no leitor

## Os números

| Número | Definição |
|---|---|
| Leitura hoje | `TimeState.bySource.reading`: intervalos `reading` do dia de estudo (vira às 4h) do workspace aberto mais os de todos os livros, com o intervalo aberto. Sem workspace (livro aberto na lista de workspaces), só os livros. |
| Neste documento | Os mesmos intervalos, só os do material ou do livro aberto (`TimeApi.documentSeconds`). Inclui os sincronizados de outros aparelhos. |

Com o cronômetro manual ligado a leitura não é contada (regra já existente); o leitor diz "Cronômetro manual ligado". Pausado, diz o motivo e os números ficam parados.

## Componentes

```mermaid
flowchart LR
    R[ReaderScreen] -->|1 por segundo| M[ReaderModel.readingTime]
    M --> S[ReaderSource: timer + documentSeconds]
    S --> T[TimeApi]
    T --> W[(workspace.db: study_session)]
    T --> A[(acervo.db: book_session)]
    R --> F[ReadingTimes: rodapé]
    R --> O[ReadingOverlay: nome + ReadingTimes]
```

- Uma consulta nova (`materialSeconds`), sem mudar as existentes; os livros usam a leitura de intervalos que já existia.
- O nome é `ReaderInfo.title`, o título da lista (sem caminho), com o `NameTip` já usado no app.
- Aba e janela usam o mesmo `ReaderScreen`.
- A faixa do cronômetro na barra de status segue mostrando a sessão, com pausar e encerrar.
