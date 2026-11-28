# Roadmap: MIND multiplataforma (Kotlin Multiplatform)

Status: draft · Criado em 2026-11-27 · Revisar a cada intent concluída

Este arquivo é o mapa do objetivo final. Cada linha da seção "Intents" vira um item `BL-n` em `backlog.md` (M-16) e depois uma intent própria em `.aidlc/<YYMMDD>-<label>/`. Se uma intent mudar o plano, atualize este arquivo antes de abrir a próxima.

## Objetivo final

O MIND vira uma **central de estudos multiplataforma** (Linux, Windows e tablet Android), com:

- núcleo em Kotlin Multiplatform rodando na JVM nos três alvos e interface em Compose Multiplatform;
- estudo offline em qualquer dispositivo, com **sincronização por rede local** entre vários dispositivos pareados (QR, TLS com certificado fixado, escolha da versão em caso de divergência);
- leitor de PDF e de livros nativo, com **anotação a caneta** no tablet;
- geração de cards e questões, importação de provas e assistente, no mesmo app;
- compatibilidade com os dados atuais (`workspace.db` do MIND em Electron abre no app novo).

### Fora de escopo (por ora)

iOS e web. O código comum evita bibliotecas só de JVM quando houver alternativa barata, para não fechar essa porta.

## Decisões já tomadas (da discussão que originou o roadmap)

| Tema | Decisão |
|---|---|
| Plataformas | Linux, Windows, Android. Sem iOS e sem web agora |
| Linguagem e UI | Kotlin Multiplatform (JVM nos três alvos) com Compose Multiplatform |
| Migração | Por partes; o MIND em Electron continua vivo até a paridade |
| Sincronização | Só LAN, os dois apps abertos; topologia em malha; vários dispositivos desde o início; vetor de versões por workspace |
| Unidade de troca | Snapshot por workspace (consistente via backup do SQLite) mais arquivos por hash |
| Conflito | O usuário escolhe qual versão de qual dispositivo manter; premissa de um dispositivo em uso por vez |
| Disparo | Automático com aviso, mais botão manual |
| Nunca sincroniza | Chave do provedor de IA, consentimento e configurações do dispositivo |
| Tablet | Estudo primeiro; gerar e importar podem ficar no PC no começo; caneta e leitor nativo são essenciais |
| Transporte | Camada trocável; protocolo e formato do snapshot especificados de forma neutra, com vetores de teste |

## Mapa

```mermaid
flowchart LR
  R1["R1 spike (descartada, vira walking skeleton da R2)"] -.-> R2["R2 fundação KMP"]
  R2 --> R3["R3 sincronização LAN"]
  R2 --> R4["R4 estudo: núcleo e UI"]
  R3 --> M1(("M1 estudar no tablet com sync"))
  R4 --> M1
  R4 --> R5["R5 leitor com caneta"]
  R5 --> M2(("M2 leitor e anotações"))
  R4 --> R6["R6 ingestão e geração"]
  R6 --> R7["R7 assistente"]
  R7 --> R8["R8 paridade e cutover"]
  M2 --> R8
```

Setas indicam dependência. M1 e M2 são marcos em que o app já é útil no dia a dia.

## Intents

| ID | Label sugerido | O que entrega | Depende de | Marco |
|---|---|---|---|---|
| R1 | `kmp-feasibility-spike` | **Descartada em 2026-11-27** por decisão do autor (GO já tomado). Os três riscos que ela validaria passam a ser os primeiros Units do walking skeleton da R2: LaTeX e Markdown no Compose (desktop e Android), PDF mais tinta com a caneta, abrir um `workspace.db` real com SQLDelight e rodar uma revisão FSRS (portar `ts-fsrs` ou JNI para `fsrs-rs`) | nada | |
| R2 | `kmp-foundation` | **Primeira intent, em Construction (UNITs 1 a 7 verificados).** Repositório e módulos Gradle, walking skeleton que valida os três riscos acima (com ADRs das escolhas de biblioteca), `commonMain` com o contrato do núcleo (esquemas exportáveis), schema e migrações compatíveis com o atual, decisão do período com dois apps, CI e empacotamento (.deb, instalador Windows, APK), memórias M-4/M-5 emendadas para o app novo. Se um risco reprovar, a intent para e o roadmap é revisto | nada | |
| R3 | `kmp-lan-sync` | Especificação neutra do protocolo e do snapshot com vetores de teste, vetor de versões, pareamento por QR, TLS fixado, mDNS com IP manual, tela de conflito, emenda da M-9. Primeiro entre dois desktops, depois com o Android | R2 | M1 |
| R4 | `kmp-study-core-ui` | Cards (FSRS), prática, revisão, estatísticas, tempo e "hoje" no desktop e no Android, offline, em Compose | R2 | M1 |
| R5 | `kmp-reader-ink` | Leitor de PDF e de livros (EPUB), destaques, anotação a caneta, âncoras para cards, anotações no snapshot sincronizado | R4 | M2 |
| R6 | `kmp-ingestion-generation` | Importar materiais (PDF, Word, Markdown, web), OCR, chunks e busca, geração e verificação com o provedor de IA, importar provas (BL-7), imagens (BL-12), planilhas | R4 | |
| R7 | `kmp-assistant` | Assistente e chat sobre os materiais, com recuperação | R6 | |
| R8 | `kmp-parity-cutover` | Lista de paridade fechada, migração dos dados do Electron, aposentar o Electron, documentação e releases | R5, R7 | |

M1 ("estudar no tablet com sync") é o primeiro ponto em que o objetivo vira uso real, por isso R3 e R4 vêm antes do leitor e da geração.

## Riscos que atravessam as intents

- **Período com dois apps.** Até a R6, gerar e importar continuam no Electron. É preciso definir como o app novo abre os dados do atual sem dois escritores ao mesmo tempo (decisão do R2).
- **Interface sem web.** KaTeX, Markdown rico e CSS saem. O R1 valida a substituição.
- **FSRS em Kotlin.** Sem implementação oficial; o R1 escolhe entre portar e JNI.
- **Tamanho da reescrita.** Cerca de 33 mil linhas de TypeScript entre núcleo e interface. Estimativa grosseira de 6 a 12 meses parciais, a revisar após o R1.
- **Licença.** O projeto é AGPL-3.0; toda dependência nova precisa ser compatível (M-6).

## Como o objetivo não se perde

1. Este roadmap é revisado no fim de cada intent (retrospectiva), com a situação de cada R-n.
2. A **matriz de paridade** (área do app atual contra o app novo, com destino e situação) está em `.aidlc/parity-matrix.md`, criada na R2; cada intent a atualiza e a R8 só fecha com todas as linhas prontas.
3. Cada intent cita o ID R-n de origem em `requirements.md` (`## Original request`).
