# Plano — virar o card

Verificação: `make quality && ./gradlew :ui:desktopTest`; `make check` no fim.

- [x] T-1 Testes que falham sem a mudança (`CardFlipTest`): frente antes da metade do giro e verso depois; nota por teclado durante o giro; próximo card entra deslizando; animações desligadas trocam na hora e a opção é lembrada.
- [x] T-2 Giro, verso e entrada do próximo card.
- [x] T-3 Opção em Aparência e seção no guia de estilo.
- [x] T-4 Provas: app empacotado do desktop (Dracula e Alucard) e emulador Android; `make quality` e `make check`.
- [x] T-5 Backlog, commit autorizado, push, CI, limpeza da branch.
