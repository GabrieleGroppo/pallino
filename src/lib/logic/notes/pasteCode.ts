/*
 * Code pasted in a note, indented as it was where it comes from. In a code block the lines keep to each other, also
 * when the cursor is already some way in, or when the code was selected from the first letter of a line. Outside one,
 * several lines copied from an editor become a code block in their language. Pure.
 */

const indentOf = (line: string) => /^[ \t]*/.exec(line)![0];
const closerRe = /^[ \t]*(?:[}\])]|<\/|end\b)/u;

/** The indent every line of [lines] that has words starts with. */
function commonIndent(lines: string[]): string {
	let common: string | null = null;
	for (const l of lines) {
		if (l.trim() === '') continue;
		const own = indentOf(l);
		if (common == null) common = own;
		else {
			let i = 0;
			while (i < common.length && common[i] === own[i]) i++;
			common = common.slice(0, i);
		}
	}
	return common ?? '';
}

/**
 * How far in the first line was, when the copy started from its first letter and left its indent behind: what closes the
 * block it opens says it ("fun a() {", "        b()", "    }"). Empty when it can't be told, and nothing is moved then.
 */
function lostIndent(lines: string[]): string {
	if (/^[ \t]/.test(lines[0]) || lines[0].trim() === '') return '';
	const rest = lines.slice(1).filter((l) => l.trim() !== '');
	const last = rest.at(-1);
	if (!last || !closerRe.test(last)) return '';
	const lost = indentOf(last);
	return lost !== '' && commonIndent(rest) === lost && rest.some((l) => indentOf(l).length > lost.length) ? lost : '';
}

const without = (line: string, indent: string) => (line.startsWith(indent) ? line.slice(indent.length) : line.trimStart());

/**
 * [text] pasted in a code block, with [lead] before the cursor on its line. With only spaces there, the whole of it goes
 * as far in as the cursor; at the start of a line it is as it was copied.
 */
export function pastedInCode(text: string, lead: string): string {
	const lines = text.replace(/\r\n?/g, '\n').split('\n');
	if (lines.length === 1 || lead.trim() !== '') return lines.join('\n');
	const lost = lostIndent(lines);
	if (lost !== '') return lines.map((l, i) => (i === 0 || l.trim() === '' ? l : lead + without(l, lost))).join('\n');
	if (lead === '') return lines.join('\n');
	const common = commonIndent(lines);
	return lines.map((l, i) => (l.trim() === '' ? (i === 0 ? '' : l.trim()) : (i === 0 ? '' : lead) + without(l, common))).join('\n');
}

/** What was on the clipboard with the words: what VS Code says of them ("vscode-editor-data"), and them as a page. */
export interface CodeSource {
	editor: string;
	html: string;
}

/** The languages that aren't code, and VS Code's names for those the blocks call another way. */
const NOT_CODE = new Set(['markdown', 'plaintext', 'text', 'txt', 'md', 'log', 'scminput', 'search-result', 'code-text-binary']);
const NAMES: Readonly<Record<string, string>> = { typescriptreact: 'tsx', javascriptreact: 'jsx', shellscript: 'bash', 'objective-c': 'objc', dockercompose: 'yaml', jsonc: 'json' };

/** The language of code copied from an editor or from a code block of a page; '' when it isn't said, null for no code. */
function languageOf({ editor, html }: CodeSource): string | null {
	if (editor !== '') {
		try {
			const mode: unknown = (JSON.parse(editor) as { mode?: unknown } | null)?.mode;
			if (typeof mode !== 'string' || mode === '' || NOT_CODE.has(mode)) return null;
			return /^[\w#+.-]{1,40}$/.test(mode) ? (NAMES[mode] ?? mode) : '';
		} catch {
			return null;
		}
	}
	// the whole of it is one <pre>, as IntelliJ and Android Studio write what they copy
	const pre = /^\s*(?:<!--StartFragment-->)?\s*<pre\b([^>]*)>([\s\S]*)<\/pre>\s*(?:<!--EndFragment-->)?\s*$/iu.exec(
		html.replace(/^[\s\S]*?<body\b[^>]*>/iu, '').replace(/<\/body>[\s\S]*$/iu, '').replace(/^\s*<meta\b[^>]*>/iu, '')
	);
	if (!pre || /<pre\b/iu.test(pre[2])) return null;
	const said = /\b(?:language|lang)-([\w#+.-]{1,40})/iu.exec(`${pre[1]} ${/^\s*<code\b[^>]*>/iu.exec(pre[2])?.[0] ?? ''}`)?.[1].toLowerCase() ?? '';
	return NOT_CODE.has(said) ? null : (NAMES[said] ?? said);
}

/** The code block [text] becomes when it is several lines of code from an editor; null when it is to be pasted as words. */
export function pastedBlock(text: string, source: CodeSource): string | null {
	if (!text.trim().includes('\n')) return null;
	const language = languageOf(source);
	if (language == null) return null;
	const code = pastedInCode(text, '').replace(/^(?:[ \t]*\n)+/, '').trimEnd();
	// a fence longer than any in the code, or the code would end the block
	const longest = Math.max(2, ...[...code.matchAll(/^[ \t]*(`{3,})/gmu)].map((m) => m[1].length));
	const fence = '`'.repeat(longest + 1);
	return `${fence}${language}\n${code}\n${fence}`;
}
