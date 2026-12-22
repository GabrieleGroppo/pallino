import type { Parser } from '@lezer/common';
import type { StreamParser } from '@codemirror/language';

/*
 * The languages a code block is coloured in, by the name after its "```" (Lezer's parsers, and CodeMirror's older modes
 * for the rest). Each one is a file of its own, read the first time a note has a block of it; the service worker keeps
 * them, so they are there without the network too. A name that isn't here is code in one colour, as it always was.
 */

/** One of CodeMirror's older modes, as a parser. */
async function mode(load: Promise<StreamParser<unknown>>): Promise<Parser> {
	const [{ StreamLanguage }, parser] = await Promise.all([import('@codemirror/language'), load]);
	return StreamLanguage.define(parser).parser;
}

const script = (dialect: string) => () => import('@lezer/javascript').then((m) => (dialect ? m.parser.configure({ dialect }) : m.parser));
const clike = (name: 'csharp' | 'kotlin' | 'scala' | 'dart' | 'objectiveC') => () => mode(import('@codemirror/legacy-modes/mode/clike').then((m) => m[name] as StreamParser<unknown>));
const sql = (name: 'StandardSQL' | 'PostgreSQL' | 'MySQL' | 'SQLite' | 'MSSQL') => () => import('@codemirror/lang-sql').then((m) => m[name].language.parser);
const html = () => import('@codemirror/lang-html').then((m) => m.htmlLanguage.parser);

/** The names each language goes by, and where it is. */
const LANGUAGES: [names: string, load: () => Promise<Parser>][] = [
	['js javascript mjs cjs node', script('')],
	['jsx javascriptreact', script('jsx')],
	['ts typescript mts cts', script('ts')],
	['tsx typescriptreact', script('jsx ts')],
	['json jsonc json5 webmanifest', () => import('@lezer/json').then((m) => m.parser)],
	['html htm xhtml vue svelte astro', html],
	['css', () => import('@lezer/css').then((m) => m.parser)],
	['scss less', () => import('@lezer/sass').then((m) => m.parser)],
	['sass', () => import('@lezer/sass').then((m) => m.parser.configure({ dialect: 'indented' }))],
	['py python python3 py3', () => import('@lezer/python').then((m) => m.parser)],
	['java', () => import('@lezer/java').then((m) => m.parser)],
	['kt kotlin kts', clike('kotlin')],
	['c h cpp c++ cc cxx hpp arduino ino', () => import('@lezer/cpp').then((m) => m.parser)],
	['cs csharp c#', clike('csharp')],
	['objc objectivec objective-c', clike('objectiveC')],
	['scala', clike('scala')],
	['dart', clike('dart')],
	['swift', () => mode(import('@codemirror/legacy-modes/mode/swift').then((m) => m.swift as StreamParser<unknown>))],
	['go golang', () => import('@lezer/go').then((m) => m.parser)],
	['rs rust', () => import('@lezer/rust').then((m) => m.parser)],
	['php', () => import('@lezer/php').then((m) => m.parser.configure({ top: 'Program' }))],
	['rb ruby', () => mode(import('@codemirror/legacy-modes/mode/ruby').then((m) => m.ruby as StreamParser<unknown>))],
	['sh bash zsh shell shellscript console', () => mode(import('@codemirror/legacy-modes/mode/shell').then((m) => m.shell as StreamParser<unknown>))],
	['ps1 powershell pwsh', () => mode(import('@codemirror/legacy-modes/mode/powershell').then((m) => m.powerShell as StreamParser<unknown>))],
	['sql', sql('StandardSQL')],
	['pgsql postgres postgresql', sql('PostgreSQL')],
	['mysql mariadb', sql('MySQL')],
	['sqlite', sql('SQLite')],
	['tsql mssql', sql('MSSQL')],
	['yaml yml', () => import('@lezer/yaml').then((m) => m.parser)],
	['toml', () => mode(import('@codemirror/legacy-modes/mode/toml').then((m) => m.toml as StreamParser<unknown>))],
	['ini properties conf env dotenv', () => mode(import('@codemirror/legacy-modes/mode/properties').then((m) => m.properties as StreamParser<unknown>))],
	['xml svg xsd xsl plist rss', () => import('@lezer/xml').then((m) => m.parser)],
	['dockerfile docker containerfile', () => mode(import('@codemirror/legacy-modes/mode/dockerfile').then((m) => m.dockerFile as StreamParser<unknown>))],
	['diff patch', () => mode(import('@codemirror/legacy-modes/mode/diff').then((m) => m.diff as StreamParser<unknown>))],
	['lua', () => mode(import('@codemirror/legacy-modes/mode/lua').then((m) => m.lua as StreamParser<unknown>))],
	['r', () => mode(import('@codemirror/legacy-modes/mode/r').then((m) => m.r as StreamParser<unknown>))],
	['perl pl', () => mode(import('@codemirror/legacy-modes/mode/perl').then((m) => m.perl as StreamParser<unknown>))],
	['julia jl', () => mode(import('@codemirror/legacy-modes/mode/julia').then((m) => m.julia as StreamParser<unknown>))],
	['haskell hs', () => mode(import('@codemirror/legacy-modes/mode/haskell').then((m) => m.haskell as StreamParser<unknown>))],
	['groovy gradle', () => mode(import('@codemirror/legacy-modes/mode/groovy').then((m) => m.groovy as StreamParser<unknown>))],
	['matlab octave', () => mode(import('@codemirror/legacy-modes/mode/octave').then((m) => m.octave as StreamParser<unknown>))],
	['latex tex', () => mode(import('@codemirror/legacy-modes/mode/stex').then((m) => m.stex as StreamParser<unknown>))],
	['nginx', () => mode(import('@codemirror/legacy-modes/mode/nginx').then((m) => m.nginx as StreamParser<unknown>))],
	['http', () => mode(import('@codemirror/legacy-modes/mode/http').then((m) => m.http as StreamParser<unknown>))],
	['protobuf proto', () => mode(import('@codemirror/legacy-modes/mode/protobuf').then((m) => m.protobuf as StreamParser<unknown>))],
	['md markdown', () => import('@codemirror/lang-markdown').then((m) => m.markdownLanguage.parser)]
];

const byName = new Map(LANGUAGES.flatMap(([names, load]) => names.split(' ').map((name) => [name, load] as const)));

/** The name a block's language is looked for by: "```JS", "```{.python}" and "```ts:main.ts" are js, python and ts. */
export function languageName(info: string): string {
	return info.toLowerCase().replace(/^\{?\.?(?:language-)?/, '').replace(/[:,;{}].*$/, '');
}

const parsers = new Map<() => Promise<Parser>, Parser | null>();
const waiting = new Set<() => void>();

/** Calls [then] each time a language has been read, until what it returns is called. */
export function onLanguage(then: () => void): () => void {
	waiting.add(then);
	return () => waiting.delete(then);
}

/** Whether a block whose fence says [info] has colours. */
export function hasLanguage(info: string): boolean {
	return byName.has(languageName(info));
}

/** The parser of [info]'s language; null while it is being read ([onLanguage] tells when it is here), or if there is none. */
export function parserOf(info: string): Parser | null {
	const load = byName.get(languageName(info));
	if (!load) return null;
	const known = parsers.get(load);
	if (known !== undefined) return known;
	parsers.set(load, null);
	void load().then(
		(parser) => {
			parsers.set(load, parser);
			for (const then of [...waiting]) then();
		},
		() => {
			// not in the cache and without the network: asked again by the next block of it
			parsers.delete(load);
		}
	);
	return null;
}

/** [info]'s language, read: what is drawn once (a print) waits for it. */
export async function languageReady(info: string): Promise<void> {
	const load = byName.get(languageName(info));
	if (!load || parsers.get(load)) return;
	try {
		parsers.set(load, await load());
	} catch {
		parsers.delete(load);
	}
}
