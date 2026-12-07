# Design — kmp-packaging

- O `jlink` leva só os módulos listados em `desktopApp/build.gradle.kts`; um módulo ausente só falha quando o código roda, por isso o `--self-test` (`desktopApp/.../SelfTest.kt`) roda sobre o app empacotado no CI do Linux e do Windows.
- `DataFolderApi` (`isEmpty`, `start`) no núcleo; a porta `DataFolderFiles` é implementada em `BundledStoreFactory`. `start` cria o banco e só então grava a marca `.mind-kmp-data`.
- A oferta "Começar do zero nesta pasta" vale só para o caminho que foi aberto; mudar o texto do campo a retira.
