# Requisitos: outros formatos de livro no Acervo

## Pedido original (reescrito)

Hoje o Acervo só mostra os PDFs; livros que só existem em outro formato não aparecem. O pedido: ver todos os livros e
abri-los dentro do MIND, no computador, no tablet e no celular. Busca de metadados e envio para o Kindle continuam no
Calibre; substituir o Calibre é um objetivo futuro, que o desenho não deve fechar, mas que não se constrói agora.

## 1.1 Intent & stakeholders

- **Problema:** na biblioteca de referência (padrão do Calibre), 163 de 383 livros não têm PDF e ficam fora do Acervo.
  [src: contagem de nomes autorizada em 2026-12-31]
- **Usuário e decisor:** o dono do projeto, que lê no computador, no tablet e no celular.
- **Sucesso:** (a) os 383 livros aparecem no Acervo, um cartão por livro; (b) os livros sem PDF abrem dentro do MIND
  nos três aparelhos, menos o único que só existe em DJVU; (c) fechar e reabrir volta ao mesmo trecho.
- **Restrições:** não depender do Calibre (a pasta pode ter arquivos soltos); os arquivos da pasta só são lidos;
  funciona sem rede; licença compatível com AGPL-3.0. [mem: M-37]

Formatos na biblioteca de referência, por livro:

| Situação | Livros |
|---|---|
| Têm PDF (aparecem hoje) | 220 |
| Só EPUB, ou EPUB e MOBI | 143 |
| Só MOBI ou AZW3 (um também com DJVU) | 19 |
| Só DJVU | 1 |

Não há FB2, CBZ, CBR nem LIT. Os arquivos não têm DRM. [src: resposta do dono]

### Assumptions & open questions

- A-1: as contagens valem como referência de prioridade; a pasta de outra pessoa pode ter outra mistura.

## 1.4 Scope

### Dentro

1. Todos os livros aparecem, qualquer que seja o formato; um livro com vários formatos é **um** cartão.
2. Agrupamento: pasta com `metadata.opf` é um livro; fora disso, arquivos da mesma pasta com o mesmo nome.
3. Formato que abre ao tocar: PDF, depois EPUB, depois MOBI/AZW3; o menu do cartão escolhe outro e o app lembra.
4. Ler **EPUB** (primeiro) e **MOBI/AZW3 sem DRM** (depois) nos três aparelhos: sumário, busca no livro, tamanho da
   letra, tema, continuar de onde parou e marca de lido.
5. Posição e marca de lido sincronizadas, e a cópia de livros entre aparelhos para os novos formatos.
6. DJVU e arquivos que não abrem aparecem na lista, com o motivo dito no cartão.

### Fora (vai para o backlog)

Selecionar trecho e mandar ao estudo, destaques e notas, caneta, cards ou questões com origem nesses formatos; abrir
DJVU; busca de metadados, edição de metadados, conversão e envio ao Kindle.

### Assumptions & open questions

- A-2: CBZ, CBR, FB2 e LIT ficam fora; aparecem na lista como os demais formatos ainda não abertos.

## 2.3 Requirements

### Funcionais

| ID | Requisito | Aceite | Prioridade |
|---|---|---|---|
| FR-1 | A varredura reconhece PDF, EPUB, MOBI, AZW, AZW3, DJVU, FB2, CBZ, CBR e LIT como arquivos de livro | A contagem de "outros formatos ignorados" some; todo livro da pasta tem cartão | Must |
| FR-2 | Um cartão por livro: pasta com `metadata.opf` é um livro; sem ele, arquivos da mesma pasta e mesmo nome. Um segundo arquivo do mesmo formato continua sendo um livro à parte | Livro com EPUB e MOBI aparece uma vez | Must |
| FR-3 | Livros já catalogados mantêm identidade, progresso, desenhos, marca de lido, nome dado e ocultação ao ganhar formatos | Depois de atualizar e reescanear, nada disso muda | Must |
| FR-4 | O cartão diz quais formatos o livro tem, sem mudar de tamanho | Todos os cartões com a mesma altura e largura | Must |
| FR-5 | Tocar abre PDF, senão EPUB, senão MOBI/AZW3; o menu "Abrir como…" escolhe outro formato e o aparelho lembra a escolha por livro | A escolha vale na próxima abertura | Must |
| FR-6 | O reescaneamento acompanha formato adicionado, removido, editado ou movido | Um EPUB convertido depois no Calibre entra no mesmo cartão | Must |
| FR-7 | Título, autor e capa: `metadata.opf` e `cover.jpg`, senão os dados de dentro do arquivo, senão o nome do arquivo | Livro solto com metadados mostra título e capa | Must |
| FR-8 | EPUB abre dentro do MIND em páginas (e no modo contínuo), no computador, tablet e celular, com abas, modo leitura e, no computador, janela própria | Os três aparelhos abrem o mesmo livro | Must |
| FR-9 | Sumário e navegação por capítulo | Tocar num capítulo vai até ele | Must |
| FR-10 | Busca no texto do livro, com salto ao resultado | Um termo do livro é achado | Must |
| FR-11 | Tamanho da letra e tema (claro e escuro) do livro, guardados no aparelho; mudar não perde o trecho em que se está | O mesmo parágrafo continua visível | Must |
| FR-12 | Continuar de onde parou, também depois de mudar a letra, a tela ou o aparelho | Reabre no mesmo trecho | Must |
| FR-13 | O progresso desses formatos aparece em porcentagem (o número de páginas depende da tela); o PDF continua em páginas | Cartão mostra "42%" | Should |
| FR-14 | A marca de lido é do livro: automática ao chegar ao fim e manual, como hoje | Terminar o EPUB marca o livro | Must |
| FR-15 | MOBI sem DRM abre como o EPUB (FR-8 a FR-14); o sumário só existe se o motor o extrair. AZW3 cai na FR-16 (revisto no desenho, ADR-1) | Um MOBI de teste abre | Should |
| FR-16 | Arquivo que não abre (DJVU, CBR, LIT, DRM, corrompido) tem cartão com o motivo escrito; nunca uma tela vazia | O cartão diz "Formato ainda não aberto", "Protegido (DRM)" ou "Não foi possível abrir" | Must |
| FR-17 | A cópia entre aparelhos leva o formato que abre; os outros podem ser pedidos um a um; "Remover deste aparelho" diz o que remove | Baixar no celular traz um arquivo | Must |
| FR-18 | Formatos, posição por formato e marca de lido sincronizam entre os aparelhos pareados | Ler no celular e continuar no computador | Must |

### Não funcionais

| ID | Requisito | Aceite |
|---|---|---|
| NFR-1 | Nenhum script ou conteúdo ativo do livro é executado, nenhum recurso de rede é buscado, e um livro malformado não derruba o app | Testes com livro fictício hostil (script, URL remota, zip-bomba, caminho com `..`) |
| NFR-2 | Primeira página de um livro de 5 MB em até 3 s no computador e 6 s no celular; virar página sem espera perceptível (≤300 ms) | Medido nos testes e no emulador |
| NFR-3 | Abrir livros grandes não estoura a memória do celular (arquivo nunca inteiro na memória; poucas páginas em cache) | Teste com heap limitado, como o do PDF |
| NFR-4 | Os arquivos da pasta nunca são alterados | Hash igual antes e depois |
| NFR-5 | Funciona sem rede; dependência nova com licença compatível com AGPL-3.0; o tamanho dos instaladores e do APK é medido e informado | `LICENSES.md` atualizado; tamanhos no relatório |
| NFR-6 | A migração do `acervo.db` guarda antes uma cópia e é testada com interrupção | Cópia criada; repetir a migração é seguro [mem: M-45] |
| NFR-7 | A sincronização passa do protocolo 10 ao 11: aparelhos desatualizados recusam com a mensagem de versão até atualizar, sem perder dados | Teste de recusa e de conversão |
| NFR-8 | Testes só com livros fictícios gerados no próprio teste | Nenhum livro real no repositório [mem: M-21] |

### Fora do escopo

Ver 1.4; os itens futuros estão em `.aidlc/backlog.md` (BL-123 a BL-126).

### Glossário

- **Livro:** a entrada do catálogo. **Formato:** cada arquivo dele. **Trecho:** posição no texto, que não muda com o
  tamanho da letra (diferente de página).

### Assumptions & open questions

- A-3: os AZW3 da biblioteca (2) podem usar recursos que o motor não lê; se não abrirem, ficam como FR-16.
- A-4: os limites de tempo do NFR-2 são metas; a prova de viabilidade do desenho os confirma ou corrige.
