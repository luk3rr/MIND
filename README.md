<p align="center">
  <img src="docs/img/icon.png" alt="Ícone do MIND: um cérebro roxo com circuitos" width="128" height="128">
</p>

<h1 align="center">MIND</h1>

<p align="center">
  Seu ambiente de estudo: leia, organize, planeje, revise e pratique com o seu próprio material,<br>
  no computador e no tablet, sem nuvem e sem conta.
</p>

---

O **MIND** junta num só lugar o que costuma ficar espalhado: os seus livros e materiais, o plano do que estudar, os
cards e as questões, a revisão espaçada e o registro do que você errou. A inteligência artificial é uma ajuda
**opcional**: gera cards e questões a partir do seu material, sempre citando a fonte.

### O que dá para fazer

- **Ler** PDFs, EPUBs e MOBIs e navegar pelos seus livros no **Acervo**, um cartão por livro com todos os formatos dele (AZW3, DJVU e os demais ainda não abrem no app).
- **Organizar** os materiais em workspaces e coleções, com pastas, tags e busca no texto.
- **Planejar** com um ciclo de estudos e quadros de tarefas.
- **Estudar** com cards e questões, repetição espaçada, caderno de erros e estatísticas.
- **Gerar com IA** cards e questões que citam a fonte, além de revisar textos e conversar sobre o material.
- **Conectar uma IA** de sua confiança ao app por um servidor MCP local, no desktop (veja [docs/mcp.md](docs/mcp.md)).
- **Sincronizar** múltiplos aparelhos para que eles compartilhem os seus materiais e permita que você estude a partir de qualquer um deles.

### Seus materiais ficam apenas nos seus aparelhos

- Tudo fica guardado **nos seus aparelhos**. Não há conta nem servidor do MIND.
- Ler, organizar, planejar, revisar, praticar e sincronizar na rede local **funcionam sem internet**.
- A interface é em português do Brasil; os materiais podem estar em qualquer idioma.

## Instalação

O MIND roda no **Linux** (Debian, Ubuntu e derivados), no **Windows** (64 bits) e no **Android** (11 ou mais novo,
pensado para tablet). É escrito em Kotlin com Compose Multiplatform.

### Linux

Instale ou atualize com um comando, direto da última release:

```bash
curl -fL -o /tmp/mind.deb https://github.com/luk3rr/MIND/releases/latest/download/mind_amd64.deb && sudo apt install -y /tmp/mind.deb
```

O pacote se chama `mind` e instala em `/opt/mind`. Atualizar ou remover o pacote não apaga os seus dados.

### Windows

Baixe o `MIND-Setup.msi` da [última release](https://github.com/luk3rr/MIND/releases/latest), execute-o e abra o
**MIND** pelo Menu Iniciar. Se você ainda tem uma versão 0.x, desinstale-a antes (os dados ficam).

> [!NOTE]
> O instalador não é assinado digitalmente, então o Windows pode mostrar o aviso "O Windows protegeu seu computador"
> (SmartScreen). Clique em **Mais informações** e depois em **Executar assim mesmo**.

### Android

1. No aparelho, baixe o [`MIND.apk`](https://github.com/luk3rr/MIND/releases/latest/download/MIND.apk).
2. Abra o arquivo e permita a instalação de apps desconhecidos quando o Android pedir.
3. Para atualizar, instale o novo APK por cima: os seus dados ficam.

O APK não vem da Play Store, então o Play Protect pode avisar que o app é desconhecido.

## Compilar do código

Além do JDK 21 e do Android SDK, o build compila o [MuPDF](https://mupdf.com) na primeira vez
(`scripts/build-mupdf.sh`, com o resultado em `build/mupdf`): no Linux pede `git`, `gcc` e `make`; no Windows, o Git e
as ferramentas C++ do Visual Studio.

## Licença

AGPL-3.0-or-later. Veja [LICENSE](LICENSE), [NOTICE](NOTICE) e as [licenças das dependências](LICENSES.md).

<sub><a href="docs/img/alien.jpg">Busque comer cimento</a></sub>
