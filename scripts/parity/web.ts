/*
 * Filename: web.ts
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

import { sanitizeFilename } from "../../src/core/ingestion/service.js";
import { validateUrl } from "../../src/core/ingestion/web.js";
import { recordImports } from "./ingest.js";
import type { Page } from "./ingest.js";
import type { Step } from "./study.js";

const HTML = "text/html; charset=utf-8";

const ARTICLE = `<!doctype html><html><head><title>Fotossíntese — Wiki</title></head><body>
<nav><a href="/">Início</a></nav>
<article><h1>Fotossíntese</h1>
<p>A fotossíntese é o processo pelo qual as plantas convertem luz em energia química, usando clorofila nos cloroplastos das folhas.</p>
<h2>Etapas</h2>
<p>A fase clara ocorre nos tilacoides e a fase escura no estroma, onde o carbono é fixado em açúcares pelo ciclo de Calvin.</p>
<table><tr><th>Fase</th><th>Local</th></tr><tr><td>Clara</td><td>Tilacoide</td></tr></table>
</article><footer>rodapé que deve sumir</footer></body></html>`;

const sentence = (n: number): string =>
  `O parágrafo ${n} explica, com calma e alguns detalhes, como a célula obtém energia, ` +
  "produz proteínas e se divide ao longo do tempo.";

const BLOG = `<!doctype html><html><head><title>  A célula  </title></head><body>
<header><div class="menu"><a href="/a">Um</a> <a href="/b">Dois</a></div></header>
<div id="sidebar" class="sidebar"><ul><li><a href="/c">Propaganda</a></li></ul></div>
<main><div class="post-content">
<h2>Energia</h2><p>${sentence(1)}</p><p>${sentence(2)}</p>
<ul><li>Mitocôndria produz ATP, a moeda de energia da célula.</li><li>Cloroplasto capta a luz do sol nas plantas.</li></ul>
<h3>Proteínas</h3><p>${sentence(3)}</p><blockquote><p>${sentence(4)}</p></blockquote>
<h2>Divisão</h2><p>${sentence(5)}</p><script>track()</script></div></main>
<div class="comments"><p>comentário, comentário</p></div></body></html>`;

const page = (body: string, type = HTML): Page => ({ type, body });

const redirect = (location: string, status = 302): Page => ({ status, location });

/** Records `material:importUrl` against scripted pages. */
export async function buildWeb(reviewDir: string): Promise<Step[]> {
  return recordImports(reviewDir, [], async ({ importUrl, chunksOf }) => {
    await importUrl("  https://exemplo.com/wiki/fotossintese ", "an article", {
      "https://exemplo.com/wiki/fotossintese": page(ARTICLE),
    });
    await importUrl("http://Blog.Exemplo.com:8080/a%20c%C3%A9lula/?p=1#x", "a blog post", {
      "http://Blog.Exemplo.com:8080/a%20c%C3%A9lula/?p=1#x": redirect("../novo/", 301),
      "http://blog.exemplo.com:8080/novo/": page(BLOG, "application/xhtml+xml"),
    });
    await importUrl("exemplo.com", "an address without a scheme");
    await importUrl("ftp://exemplo.com/a", "an address of another kind");
    await importUrl("https://u:p@exemplo.com/", "an address with a password");
    await importUrl("https://exemplo.com/sumiu", "a page that is not there", {
      "https://exemplo.com/sumiu": { status: 404, type: HTML, body: "x" },
    });
    await importUrl("https://exemplo.com/doc", "an address that is not a page", {
      "https://exemplo.com/doc": page("%PDF", "application/pdf"),
    });
    await importUrl("https://exemplo.com/sem-tipo", "an answer without a type", {
      "https://exemplo.com/sem-tipo": { body: "x" },
    });
    await importUrl("https://exemplo.com/voltas", "a redirect loop", {
      "https://exemplo.com/voltas": redirect("/voltas"),
    });
    await importUrl("https://exemplo.com/sem-destino", "a redirect without a target", {
      "https://exemplo.com/sem-destino": { status: 302 },
    });
    await importUrl("https://exemplo.com/fora", "a redirect to a file", {
      "https://exemplo.com/fora": redirect("file:///etc/passwd"),
    });
    await importUrl("https://exemplo.com/caiu", "no network");
    await importUrl("https://exemplo.com/lenta", "a page that takes too long", {
      "https://exemplo.com/lenta": { error: "timeout" },
    });
    await importUrl("https://exemplo.com/app", "a page that needs JavaScript", {
      "https://exemplo.com/app": page("<html><body><script>app()</script></body></html>"),
    });
    for (const id of [10, 11]) await chunksOf(id);
  });
}

const ADDRESSES = [
  "https://exemplo.com",
  "https://EXEMPLO.com:443/A/b/",
  "http://exemplo.com:80//a//",
  "https://café.com.br/ação?x=1",
  "http://127.0.0.1:8080/x",
  "https://exemplo.com/a b/c.html#topo",
  "https://exemplo.com/a/./b/../c",
  "https://exemplo.com/wiki/Célula_(biologia).html",
];

/** The title and the file name a page gets from its address. */
export function webAddresses(): { url: string; host: string; filename: string }[] {
  return ADDRESSES.map((url) => {
    const parts = new URL(validateUrl(url));
    const label = sanitizeFilename(`${parts.host}${parts.pathname}`.replace(/\/+$/, "")).slice(
      0,
      120,
    );
    return { url, host: parts.host, filename: label || parts.host };
  });
}
