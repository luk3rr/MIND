# Requisitos — kmp-packaging

## Original request
Seguir até poder aposentar o TypeScript. Fatia: os instaladores do app novo (M-26, M-28).

## Requisitos
- FR-1: o Gradle gera um pacote .deb (Linux) e um .msi (Windows) com o runtime Java, as bibliotecas nativas e o OCR embutidos. Enquanto o app em Electron existir, o pacote do Linux se chama `mind-kmp` e não o substitui.
- FR-2: o app empacotado se verifica sem janela (`--self-test <pasta fixtures>`): importa PDF, PDF escaneado, Word e Markdown, desenha uma página, exporta um backup e pareia dois aparelhos pelo loopback.
- FR-3: quem não tem dados começa do zero numa pasta vazia ou inexistente; o app cria o `app.db` com as migrations do núcleo e marca a pasta. Uma pasta com qualquer conteúdo nunca é preparada, e a pasta protegida do Electron também não.
- NFR-1: o `app.db` criado do zero abre com o núcleo do Electron.

## Fora desta intent
Publicação de release a partir de tags, troca do nome do pacote e remoção do Electron (corte, R8).
