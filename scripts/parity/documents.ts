/*
 * Filename: documents.ts
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

import { readFileSync } from "node:fs";
import { join } from "node:path";
import { reflowParagraphs } from "../../src/core/ingestion/text.js";
import { zip } from "./importing.js";
import { recordImports } from "./ingest.js";
import type { PickedFile } from "./ingest.js";
import type { Step } from "./study.js";

const FIXTURES = join(import.meta.dirname, "..", "..", "fixtures");

const W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
const R = "http://schemas.openxmlformats.org/officeDocument/2006/relationships";
const PACKAGE = "http://schemas.openxmlformats.org/package/2006";
const HEAD = '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>';

const run = (text: string): string => `<w:r><w:t xml:space="preserve">${text}</w:t></w:r>`;
const p = (content: string, style?: string, extra = ""): string =>
  `<w:p>${style || extra ? `<w:pPr>${style ? `<w:pStyle w:val="${style}"/>` : ""}${extra}</w:pPr>` : ""}${content}</w:p>`;
const cell = (text: string): string => `<w:tc>${p(text ? run(text) : "")}</w:tc>`;
const row = (...cells: string[]): string => `<w:tr>${cells.map(cell).join("")}</w:tr>`;
const listed = '<w:numPr><w:ilvl w:val="0"/><w:numId w:val="1"/></w:numPr>';

const BODY = [
  p(run("Texto antes de qualquer título.")),
  p(run("Parte única"), "Ttulo1"),
  p(run("Um ") + run("parágrafo ") + run("em vários trechos.")),
  p(""),
  p(`${run("Com")}<w:r><w:tab/></w:r>${run("tabulação.")}`),
  p(run("Subparte"), "Ttulo3"),
  p(run("Primeiro item"), undefined, listed),
  p(run("Segundo item"), undefined, listed),
  p(`<w:hyperlink w:anchor="x">${run("Um link")}</w:hyperlink>${run(" no meio.")}`),
  p(
    `${run("Texto ")}<w:ins w:id="1" w:author="a">${run("inserido")}</w:ins>` +
      '<w:del w:id="2" w:author="a"><w:r><w:delText>apagado</w:delText></w:r></w:del>' +
      run(" e revisado."),
  ),
  `<w:sdt><w:sdtContent>${p(run("Dentro de um controle de conteúdo."))}</w:sdtContent></w:sdt>`,
  `<w:tbl>${row("A", "B", "A")}${row("", "C", "")}${row("", "", "")}</w:tbl>`,
  p(run("Intermediário"), "Ttulo2"),
  p(run("Estilo próprio não é título."), "Destaque"),
  p(run("Outra parte"), "Ttulo1"),
  p(`${run("Fim.")}<w:r><w:footnoteReference w:id="2"/></w:r>`),
].join("");

const FOOTNOTES =
  `<w:footnotes xmlns:w="${W}"><w:footnote w:type="separator" w:id="0">${p("")}</w:footnote>` +
  `<w:footnote w:id="2">${p(run("Uma nota de rodapé."))}</w:footnote></w:footnotes>`;

const style = (id: string, name: string): string =>
  `<w:style w:type="paragraph" w:styleId="${id}"><w:name w:val="${name}"/></w:style>`;

/** A Word file as a Portuguese Word writes it: the heading styles have translated ids. */
function docx(body: string): Buffer {
  const parts: [string, string][] = [
    [
      "[Content_Types].xml",
      `<Types xmlns="${PACKAGE}/content-types"><Default Extension="rels" ` +
        'ContentType="application/vnd.openxmlformats-package.relationships+xml"/>' +
        '<Default Extension="xml" ContentType="application/xml"/><Override ' +
        'PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-' +
        'officedocument.wordprocessingml.document.main+xml"/></Types>',
    ],
    [
      "_rels/.rels",
      `<Relationships xmlns="${PACKAGE}/relationships"><Relationship Id="rId1" ` +
        `Type="${R}/officeDocument" Target="word/document.xml"/></Relationships>`,
    ],
    ["word/document.xml", `<w:document xmlns:w="${W}"><w:body>${body}</w:body></w:document>`],
    [
      "word/_rels/document.xml.rels",
      `<Relationships xmlns="${PACKAGE}/relationships">` +
        `<Relationship Id="rId1" Type="${R}/styles" Target="styles.xml"/>` +
        `<Relationship Id="rId2" Type="${R}/numbering" Target="numbering.xml"/>` +
        `<Relationship Id="rId3" Type="${R}/footnotes" Target="footnotes.xml"/></Relationships>`,
    ],
    [
      "word/styles.xml",
      `<w:styles xmlns:w="${W}">${style("Ttulo1", "heading 1")}${style("Ttulo2", "Heading 2")}` +
        `${style("Ttulo3", "heading 3")}${style("Destaque", "Destaque")}</w:styles>`,
    ],
    [
      "word/numbering.xml",
      `<w:numbering xmlns:w="${W}"><w:abstractNum w:abstractNumId="0"><w:lvl w:ilvl="0">` +
        '<w:numFmt w:val="bullet"/></w:lvl></w:abstractNum><w:num w:numId="1">' +
        '<w:abstractNumId w:val="0"/></w:num></w:numbering>',
    ],
    ["word/footnotes.xml", FOOTNOTES],
  ];
  // Stored, not deflated: compressed bytes change with the zlib version and these are recorded.
  return zip(parts.map(([name, xml]) => ({ name, data: Buffer.from(HEAD + xml) })));
}

const stored = (folder: string, name: string): PickedFile => ({
  name,
  bytes: readFileSync(join(FIXTURES, folder, name)),
});

function files(): PickedFile[] {
  return [
    stored("docx", "sample.docx"),
    stored("docx", "broken.docx"),
    { name: "portugues.docx", bytes: docx(BODY) },
    { name: "vazio.docx", bytes: docx(p("")) },
    { name: "planilha.docx", bytes: zip([{ name: "nada.txt", data: Buffer.from("x") }]) },
    stored("pdfs", "three-pages.pdf"),
    stored("pdfs", "long.pdf"),
    stored("pdfs", "blank.pdf"),
    stored("pdfs", "locked.pdf"),
    { name: "quebrado.pdf", bytes: Buffer.from("%PDF-1.4 this is not a real pdf") },
    { name: "nada.pdf", bytes: Buffer.alloc(0) },
  ];
}

/** Records `material:import` for Word and PDF files, without an OCR engine. */
export async function buildDocuments(reviewDir: string): Promise<Step[]> {
  return recordImports(reviewDir, files(), async ({ importFiles, chunksOf }) => {
    await importFiles(["sample.docx"], "a Word file with headings and a table");
    await importFiles(["portugues.docx"], "translated styles, lists, links and revisions");
    await importFiles(
      ["broken.docx", "vazio.docx", "planilha.docx"],
      "Word files that cannot be read",
    );
    await importFiles(["three-pages.pdf"], "a PDF with pages that have no text");
    await importFiles(["long.pdf"], "a PDF with paragraphs, hyphenation and accents");
    await importFiles(["blank.pdf"], "a PDF that would need the OCR");
    await importFiles(
      ["locked.pdf", "quebrado.pdf", "nada.pdf"],
      "PDF files that cannot be opened",
    );
    for (const id of [10, 11, 15, 16]) await chunksOf(id);
  });
}

const REFLOW = [
  "",
  "   \n\n  ",
  "um\n\ndois\n",
  "inde-\npendente e auto-\nÉtico\r\nfim",
  "Uma linha bastante comprida que segue adiante.\nCurta.\nOutra linha bastante comprida aqui também\n" +
    "e mais uma linha bastante comprida no fim.",
  "a:\nbb\ncccccccccccccccccccc\ndddddddddddddddddddd",
  "  com espaços \n \t \n e outro bloco - \n solto",
];

/** What the paragraphs of line-broken text become. */
export function reflowVectors(): { input: string; output: string }[] {
  const golden = JSON.parse(readFileSync(join(FIXTURES, "extractors.json"), "utf8")) as {
    reflow: { input: string }[];
  };
  return [...golden.reflow.map((entry) => entry.input), ...REFLOW].map((input) => ({
    input,
    output: reflowParagraphs(input),
  }));
}
