<p align="center">
  <img src="docs/img/icon.png" alt="Ícone do MIND: um cérebro roxo com circuitos" width="128" height="128">
</p>

<h1 align="center">MIND</h1>

<p align="center">
  Aplicativo de estudo que gera flashcards e questões a partir dos seus próprios materiais,
  sempre citando as referências.
</p>

---

Importe seus materiais (PDF, Word, Markdown, texto e páginas web) e o **MIND** gera flashcards e
questões no estilo de prova e estude tudo com [repetição espaçada](https://spacerep.me/pt/blog/o-que-e-fsrs-guia-simples-algoritmo-moderno-repeticao-espacada/) ([FSRS](https://pt.wikipedia.org/wiki/Repeti%C3%A7%C3%A3o_espa%C3%A7ada)).

- **Seu material, sua máquina.** Tudo fica guardado localmente no seu computador. Apenas trechos curtos vão ao provedor de
  IA que você configurar.
- **Todo item gerado cita a fonte.** Um card ou questão gerado só é mantido se a citação for encontrada no trecho
  de onde veio; as questões ainda passam por uma segunda verificação feita por outro modelo.
- **Crie ou importe os seus próprios itens.** Escreva cards e questões à mão (com ou sem referência a um material),
  selecione um trecho no leitor para gerar itens só dele, importe planilhas CSV ou XLSX e peça ao modelo para
  melhorar, corrigir ou ajustar o texto: você compara a proposta com o original e decide o que aceitar.
- **Estude offline.** Revisão, prática, estatísticas e biblioteca funcionam sem internet. Só geração,
  verificação e chat precisam dela.
- **Consulte o original e acompanhe o seu tempo.** Abra o PDF original no próprio app e vá direto à página citada por um card ou questão.
- **Leve para outro aparelho.** Dois aparelhos na mesma rede sincronizam os workspaces e o planejamento entre si, sem
  nuvem e sem conta (a troca ainda não é ao vivo).
- **Interface em português do Brasil** (os materiais podem estar em qualquer idioma).

## Fundamentação científica

O MIND se baseia nas práticas de estudo com respaldo em evidências científicas reunidas no livro
_Fixe o Conhecimento: a ciência da aprendizagem bem-sucedida_ (BROWN, P. C. et al.): repetição
espaçada, recuperação ativa (flashcards e questões) e revisão dos erros. Veja algumas [dicas de como estudar
bem com o MIND](docs/guides/study-guide.md).

<details>
<summary>Referência completa</summary>

> BROWN, Peter C.; ROEDIGER III, Henry L.; McDANIEL, Mark A. _Fixe o Conhecimento: a ciência da aprendizagem bem-sucedida_. Tradução de Cláudio de Moura Castro e Henrique de Oliveira Guerra. Original: _Make It Stick: The Science of Successful Learning_, 2014.

</details>

## Instalação

O MIND é escrito em Kotlin (Compose Multiplatform) e roda no **Linux** (Debian, Ubuntu e derivados), no
**Windows** (64 bits) e no **Android** (11 ou mais novo, pensado para tablet).

### Linux

Instale ou atualize com um comando, direto da última release:

```bash
curl -fL -o /tmp/mind.deb https://github.com/luk3rr/MIND/releases/latest/download/mind_amd64.deb && sudo apt install -y /tmp/mind.deb
```

O pacote se chama `mind` (instala em `/opt/mind`) e substitui a versão anterior. Instalar ou atualizar o pacote não
mexe nos seus dados em `~/.config/mind/`. Remover o pacote (`sudo apt remove mind`) também não apaga os seus dados.

### Windows

1. Se tiver a versão anterior, desinstale-a em **Configurações → Aplicativos** (os dados em `%APPDATA%\mind` ficam).
2. Baixe o `MIND-Setup.msi` da [última release](https://github.com/luk3rr/MIND/releases/latest) e execute-o.
3. Abra o **MIND** pelo Menu Iniciar.

> [!NOTE]
> O instalador ainda não é assinado digitalmente, então o Windows pode mostrar o aviso "O Windows
> protegeu seu computador" (SmartScreen). Clique em **Mais informações** e depois em **Executar
> assim mesmo**.

### Android

1. No aparelho, baixe o `MIND.apk` da [última release](https://github.com/luk3rr/MIND/releases/latest/download/MIND.apk).
2. Abra o arquivo baixado. Na primeira vez o Android pede para permitir a instalação de apps desconhecidos pelo
   navegador (ou pelo app de arquivos) que abriu o APK: permita e volte para instalar.
3. Para atualizar, baixe o `MIND.apk` da nova release e instale por cima: os seus dados ficam.

> [!IMPORTANT]
> Se você instalou antes um APK compilado do código ou baixado do CI (versão de depuração), o Android recusa a
> instalação por cima ("conflito com um pacote existente"), porque ele foi assinado com outra chave. Desinstale-o uma
> vez antes de instalar o da release. Isso apaga os dados do app no aparelho: exporte antes um backup de cada
> workspace (ou sincronize com o computador) e importe depois. Daí em diante as atualizações vão por cima.

O APK não vem da Play Store, então o Play Protect pode avisar que o app é desconhecido; ele é assinado sempre com a
mesma chave do projeto.

### Compilar do código

É preciso um JDK para rodar o Gradle e o Android SDK com a plataforma 37.0 (veja [docs/development.md](docs/development.md)).

```bash
make run          # abre o app sem instalar
make install-deb  # gera o .deb e o instala (pede a senha do sudo)
```

## Primeiros passos

1. Abra o MIND, confirme a pasta de dados em **Abrir** (numa pasta vazia, use **Começar do zero nesta pasta**) e crie
   um workspace (um por assunto ou prova). Numa pasta que o MIND ainda não grava, ele só lê até você liberar a
   gravação.
2. No aviso do topo (ou em **Configurações**) cole sua chave da [OpenRouter](https://openrouter.ai) e leia o aviso
   sobre o que é enviado.
   1. [Como gerar uma chave na OpenRouter?](https://youtu.be/cwg7jUJ7Xx4?si=-Nb_KhuYFJJCoF7H)
3. Em **Biblioteca**, adicione um arquivo ou uma página da web. `samples/fotossintese.md` é um texto curto para
   experimentar.
4. Em **Gerar**, escolha o material, o tipo (cards ou questões) e a quantidade; o custo estimado aparece antes de
   começar. Em **Revisão**, aprove os rascunhos que quiser.
5. Em **Itens**, use **Novo item** para escrever um card ou uma questão (a fonte é opcional) e **Importar planilha**
   para trazer itens de um CSV ou XLSX: baixe o template, preencha uma linha por item, confira a prévia, com os erros
   e as repetidas apontados linha a linha, e confirme. Nada é gravado antes da confirmação. Ao ler um PDF, use
   **Marcar trecho** e arraste sobre a página para criar um card com a fonte ou **Gerar com o modelo**. A **Ajuda do
   modelo** do editor propõe um texto melhor, sem alterar nada até você aceitar.
6. **Estude** a fila do dia e **Pratique** questões.
7. Acompanhe o progresso em **Estatísticas**, revise os erros em **Caderno**, treine os pontos fracos a partir de
   **Hoje** e pergunte ao **Chat** sobre o seu próprio material.

## Onde ficam os dados

Por usuário, na pasta de dados do aplicativo (`~/.config/mind` no Linux e `%APPDATA%\mind` no Windows): `app.db`
(configurações, custos e consentimento) e uma pasta por workspace com o `workspace.db` e os arquivos originais. A
chave de API vem da variável `OPENROUTER_API_KEY` ou fica cifrada em um arquivo na pasta `ai`; ela nunca é
sincronizada. Exporte um workspace para `.zip` (e importe em outra máquina) pela lista de workspaces.

## Licença

AGPL-3.0-or-later. Veja [LICENSE](LICENSE), [NOTICE](NOTICE) e as [licenças das dependências](LICENSES.md).

<sub><a href="docs/img/alien.jpg">Busque comer cimento</a></sub>
