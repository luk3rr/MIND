/*
 * Filename: importing.ts
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

import { crc32, deflateRawSync } from "node:zlib";
import { mkdirSync, rmSync, writeFileSync } from "node:fs";
import { join } from "node:path";
import writeXlsxFile from "write-excel-file/node";
import { AppError } from "../../src/core/contracts/errors.js";
import { templateCsv } from "../../src/core/importing/templates.js";
import { templateXlsx } from "../../src/core/importing/service.js";
import type { ImportKind } from "../../src/core/importing/templates.js";
import { PICTURE_PNG } from "./review.js";
import { scenario } from "./study.js";
import { writeJson } from "./json.js";

const BOM = String.fromCharCode(0xfeff);
const REVIEW_FOLDER = "study";

/** A zip with the entries stored or deflated, written here so the fixtures need no library. */
function zip(entries: { name: string; data: Buffer; deflate?: boolean }[]): Buffer {
  const locals: Buffer[] = [];
  const central: Buffer[] = [];
  let offset = 0;
  for (const entry of entries) {
    const name = Buffer.from(entry.name, "utf8");
    const body = entry.deflate ? deflateRawSync(entry.data) : entry.data;
    const local = Buffer.alloc(30);
    local.writeUInt32LE(0x04034b50, 0);
    local.writeUInt16LE(20, 4);
    local.writeUInt16LE(0x0800, 6);
    local.writeUInt16LE(entry.deflate ? 8 : 0, 8);
    local.writeUInt32LE(crc32(entry.data), 14);
    local.writeUInt32LE(body.length, 18);
    local.writeUInt32LE(entry.data.length, 22);
    local.writeUInt16LE(name.length, 26);
    locals.push(local, name, body);
    const head = Buffer.alloc(46);
    head.writeUInt32LE(0x02014b50, 0);
    head.writeUInt16LE(20, 4);
    head.writeUInt16LE(20, 6);
    head.writeUInt16LE(0x0800, 8);
    head.writeUInt16LE(entry.deflate ? 8 : 0, 10);
    head.writeUInt32LE(crc32(entry.data), 16);
    head.writeUInt32LE(body.length, 20);
    head.writeUInt32LE(entry.data.length, 24);
    head.writeUInt16LE(name.length, 28);
    head.writeUInt32LE(offset, 42);
    central.push(head, name);
    offset += 30 + name.length + body.length;
  }
  const directory = Buffer.concat(central);
  const end = Buffer.alloc(22);
  end.writeUInt32LE(0x06054b50, 0);
  end.writeUInt16LE(entries.length, 8);
  end.writeUInt16LE(entries.length, 10);
  end.writeUInt32LE(directory.length, 12);
  end.writeUInt32LE(offset, 16);
  return Buffer.concat([...locals, directory, end]);
}

const CARD_HEADER = "subtipo,frente,verso,topico";
const QUESTION_HEADER =
  "subtipo,enunciado,alternativa_a,alternativa_b,alternativa_c,alternativa_d,alternativa_e," +
  "motivo_a,motivo_b,motivo_c,motivo_d,motivo_e,gabarito,explicacao,topico";

interface Case {
  name: string;
  kind: ImportKind;
  file: string;
  /** Duplicate lines to import anyway. */
  include?: number[];
}

const text = (lines: string[]) => Buffer.from(lines.join("\n") + "\n", "utf8");

async function sheet(rows: (string | number | Date)[][]): Promise<Buffer> {
  return writeXlsxFile([
    {
      sheet: "Dados",
      data: rows.map((row) =>
        row.map((value) =>
          value instanceof Date
            ? { value, type: Date, format: "yyyy-mm-dd" }
            : typeof value === "number"
              ? { value, type: Number }
              : { value, type: String },
        ),
      ),
    },
  ]).toBuffer();
}

/** The files the import vectors read, by name. */
async function files(): Promise<Record<string, Buffer>> {
  const many = [CARD_HEADER];
  for (let n = 1; n <= 600; n += 1) many.push(`pergunta_resposta,Pergunta ${n},Resposta ${n},Lote`);
  const bundleCsv = [
    "subtipo,frente,verso,topico,imagem_frente,imagem_verso",
    "pergunta_resposta,Qual é a figura?,Um xadrez.,Figuras,xadrez.png,",
    "pergunta_resposta,Sem arquivo,Resposta,Figuras,ausente.png,",
    "pergunta_resposta,Só a figura,,Figuras,XADREZ.PNG;xadrez.png,xadrez.png",
    "pergunta_resposta,Texto sem imagem,Resposta,Figuras,,",
  ];
  return {
    "cards-comma.csv": text([
      CARD_HEADER,
      "pergunta_resposta,Qual é a capital da França?,Paris.,Geografia",
      "lacuna,A capital da Itália é {{c1::Roma}}.,,Geografia",
      "comparar,Compare mitose e meiose,Mitose gera células iguais.,",
      "verdadeiro_falso,O sol é uma estrela,Verdadeiro. É uma estrela.,Astronomia",
      "pergunta_resposta,Qual é a capital da França?,Paris de novo.,Geografia",
      "pergunta_resposta,O que é uma célula?,Repetida do workspace.,Biology",
      ",Sem subtipo,Vale como pergunta e resposta,  Tópico   com  espaços ",
    ]),
    "cards-semicolon-bom.csv": Buffer.from(
      `${BOM}subtipo;frente;verso;topico\r\n` +
        'pergunta_resposta;"Frente com ; e ""aspas""";"Verso com\nquebra";Mistura\r\n' +
        "cloze;A {{c1::mitocôndria}} produz ATP.;;Biologia\r\n",
      "utf8",
    ),
    "cards-tab.csv": Buffer.from(
      "Frente\tVerso\tSubtipo\tTópico\nA\tB\tpergunta_resposta\tTab\nC\tD\t\t\n",
      "utf8",
    ),
    "cards-errors.csv": text([
      "Subtipo,Frente,Verso,Tópico",
      "desconhecido,Frente,Verso,",
      "pergunta_resposta,,Verso sem frente,",
      "pergunta_resposta,Frente sem verso,,",
      "lacuna,Sem lacuna aqui,,",
      "verdadeiro_falso,Afirmação,Talvez,",
      `pergunta_resposta,Tópico longo,Verso,${"t".repeat(201)}`,
      "pergunta_resposta,Linha boa,Verso bom,Ok",
      ",,,",
    ]),
    "cards-missing-column.csv": text(["frente,topico", "A,B"]),
    "cards-empty.csv": Buffer.from("", "utf8"),
    "cards-many.csv": text(many),
    "questions.csv": text([
      QUESTION_HEADER,
      "multipla_escolha,Qual organela produz energia?,Mitocôndria,Ribossomo,Lisossomo,,,Produz ATP.,Faz proteínas.,Digere.,,,A,Respiração celular.,Biologia",
      ",Qual a função do núcleo?,Guardar o DNA,Fazer ATP,,,,Guarda.,Não faz.,,,,a,Controla a célula.,",
      "certo_errado,A célula é a unidade da vida.,,,,,,,,,,,CERTO,É sim.,Biologia",
      "certo_errado,O núcleo faz respiração.,,,,,,,,,,,errado,Não faz.,",
      "multipla_escolha,Pulando letras,Um,,Três,,,a,,c,,,A,Explicação,",
      "multipla_escolha,Resposta fora,Um,Dois,,,,a,b,,,,D,Explicação,",
      "multipla_escolha,Repetidas,Igual,igual,,,,a,b,,,,A,Explicação,",
      "multipla_escolha,Sem motivo,Um,Dois,,,,a,,,,,A,Explicação,",
      "outro,Subtipo ruim,Um,Dois,,,,a,b,,,,A,Explicação,",
      "multipla_escolha,Sem explicação,Um,Dois,,,,a,b,,,,A,,",
      "certo_errado,Qual a função do núcleo?,,,,,,,,,,,C,Repetida de outra linha do arquivo.,",
    ]),
    "cards.xlsx": await sheet([
      ["subtipo", "frente", "verso", "topico"],
      ["pergunta_resposta", "Pergunta do Excel", "Resposta", "Planilha"],
      ["pergunta_resposta", 42, 3.5, "Números"],
      ["lacuna", "A {{c1::água}} ferve a 100 °C.", "", "Planilha"],
      ["pergunta_resposta", "Data", new Date(Date.UTC(2026, 2, 10)), ""],
    ]),
    "template-cards.xlsx": await templateXlsx("card"),
    "template-questions.xlsx": await templateXlsx("question"),
    "template-cards.csv": Buffer.from(templateCsv("card"), "utf8"),
    "template-questions.csv": Buffer.from(templateCsv("question"), "utf8"),
    "not-a-sheet.xlsx": Buffer.from("isto não é uma planilha", "utf8"),
    "wrong.txt": Buffer.from("subtipo,frente,verso\n", "utf8"),
    "bundle.zip": zip([
      { name: "dados/cartoes.csv", data: text(bundleCsv), deflate: true },
      { name: "imagens/xadrez.png", data: PICTURE_PNG },
      { name: "imagens/leia.txt", data: Buffer.from("não é imagem") },
      { name: "__MACOSX/dados/._cartoes.csv", data: Buffer.from("ruído") },
    ]),
    "bundle-two-sheets.zip": zip([
      { name: "a.csv", data: text([CARD_HEADER]) },
      { name: "b.csv", data: text([CARD_HEADER]) },
    ]),
    "bundle-unsafe.zip": zip([{ name: "../fora.csv", data: text([CARD_HEADER]) }]),
    "bundle-no-sheet.zip": zip([{ name: "imagens/xadrez.png", data: PICTURE_PNG }]),
  };
}

const CASES: Case[] = [
  { name: "cards-comma", kind: "card", file: "cards-comma.csv" },
  { name: "cards-comma-with-duplicates", kind: "card", file: "cards-comma.csv", include: [6, 7] },
  { name: "cards-semicolon", kind: "card", file: "cards-semicolon-bom.csv" },
  { name: "cards-tab", kind: "card", file: "cards-tab.csv" },
  { name: "cards-errors", kind: "card", file: "cards-errors.csv" },
  { name: "cards-missing-column", kind: "card", file: "cards-missing-column.csv" },
  { name: "cards-empty", kind: "card", file: "cards-empty.csv" },
  { name: "cards-many", kind: "card", file: "cards-many.csv" },
  { name: "questions", kind: "question", file: "questions.csv" },
  { name: "questions-as-cards", kind: "card", file: "questions.csv" },
  { name: "cards-xlsx", kind: "card", file: "cards.xlsx" },
  { name: "template-cards-xlsx", kind: "card", file: "template-cards.xlsx" },
  { name: "template-questions-xlsx", kind: "question", file: "template-questions.xlsx" },
  { name: "template-cards-csv", kind: "card", file: "template-cards.csv" },
  { name: "template-questions-csv", kind: "question", file: "template-questions.csv" },
  { name: "not-a-sheet", kind: "card", file: "not-a-sheet.xlsx" },
  { name: "wrong-extension", kind: "card", file: "wrong.txt" },
  { name: "bundle", kind: "card", file: "bundle.zip" },
  { name: "bundle-two-sheets", kind: "card", file: "bundle-two-sheets.zip" },
  { name: "bundle-unsafe", kind: "card", file: "bundle-unsafe.zip" },
  { name: "bundle-no-sheet", kind: "card", file: "bundle-no-sheet.zip" },
];

const failed = (error: unknown) =>
  error instanceof AppError
    ? { error: { code: error.code, message: error.message } }
    : (() => {
        throw error;
      })();

/** Records, for each file, what the TypeScript core says about it: the preview, the paging and the commit. */
export async function buildImporting(outDir: string, reviewDir: string): Promise<void> {
  const target = join(outDir, "importing");
  rmSync(target, { recursive: true, force: true });
  mkdirSync(join(target, "files"), { recursive: true });
  const made = await files();
  for (const [name, data] of Object.entries(made)) writeFileSync(join(target, "files", name), data);
  const vectors = [];
  for (const one of CASES) {
    const path = join(target, "files", one.file);
    const vector = await scenario(
      reviewDir,
      0,
      async (session, db) => {
        const importing = session.core.importing;
        try {
          const preview = await importing.preview(1, one.kind, path);
          const { token, ...shown } = preview;
          const all = importing.rows(1, token, "all", 0, 500);
          const valid = importing.rows(1, token, "valid", 500, 100);
          await importing.prepare(1, token, one.include ?? []);
          const outcome = importing.commit(1, token, one.include ?? []);
          const items = db
            .prepare(
              `SELECT id, kind, subtype, status, topic_id AS topicId, origin, chunk_id AS chunkId,
                      payload_json AS payloadJson FROM item WHERE origin = 'import' ORDER BY id`,
            )
            .all();
          const topics = db.prepare("SELECT id, name FROM topic ORDER BY id").all();
          const images = db.prepare("SELECT COUNT(*) AS n FROM image").get();
          return [
            {
              name: one.name,
              kind: one.kind,
              file: one.file,
              include: one.include ?? [],
              preview: shown,
              all,
              validPage: valid,
              outcome,
              items,
              topics,
              images,
            },
          ] as never;
        } catch (error) {
          return [{ name: one.name, kind: one.kind, file: one.file, ...failed(error) }] as never;
        }
      },
      REVIEW_FOLDER,
    );
    vectors.push(...(vector as unknown[]));
  }
  writeJson(join(target, "vectors.json"), vectors);
}
