# Arquitetura

Status: draft · Confiança: alta

```mermaid
flowchart TB
  D[desktopApp: janela e plataforma] --> UI
  A[androidApp: atividades] --> UI
  UI[ui: telas Compose, modelos de tela] -->|CoreApi| C[core: regras, contrato e portas]
  DATA[data: SQLite, arquivos, PDF, OCR, rede] -->|implementa as portas| C
  D --> DATA
  A --> DATA
  C --> LLM[OpenRouter]
```

- `core` não conhece SQLite, Compose nem plataforma: declara portas (`core/store`, `core/sync/Ports.kt`, `core/llm/Llm.kt`) que `data` implementa. [src: core/src/commonMain]
- A tela fala com as regras só pela interface `CoreApi` e suas partes (`study`, `practice`, `library`, `generation`, `reader` etc.); as respostas são `Result<T>` com códigos de erro estáveis. [src: core/src/commonMain/kotlin/com/luk3rr/mind/core/CoreApi.kt]
- Partes que só o desktop tem (leitor de PDF, importação de documentos, OCR) ficam em `data/src/desktopMain`; o que é comum às duas JVMs fica em `data/src/jvmShared` (arquivos, backup, sincronização). [src: data/src]
- Escrita protegida: uma pasta de dados só é gravada depois de marcada (`.mind-kmp-data`) com confirmação na tela; sem a marca, abre somente leitura. [src: core/store/FolderGuard.kt]
- Rede: só o provedor de modelos, a importação de páginas, o aviso de versão e, com a sincronização ligada, a rede local (TLS 1.3 com certificado fixado). [mem: M-38; src: docs/sync-protocol.md]
