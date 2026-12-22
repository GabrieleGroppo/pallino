import { describe, expect, it } from 'vitest';
import { codeColors } from './codeColors';
import { hasLanguage, languageName, languageReady } from './codeLanguages';

async function pieces(info: string, source: string): Promise<Record<string, string[]>> {
	await languageReady(info);
	const out: Record<string, string[]> = {};
	codeColors(source, info, (a, b, cls) => (out[cls.replace('code-', '')] ??= []).push(source.slice(a, b)));
	return out;
}

describe('the colours of a code block', () => {
	it('knows a language by its names', () => {
		expect(languageName('JS')).toBe('js');
		expect(languageName('{.python}')).toBe('python');
		expect(languageName('ts:main.ts')).toBe('ts');
		expect(languageName('c++')).toBe('c++');
		expect(languageName('c#')).toBe('c#');
		for (const name of ['kotlin', 'TypeScript', 'sh', 'yml', 'c#', 'Dockerfile']) expect(hasLanguage(name)).toBe(true);
		for (const name of ['', 'nothing', 'mermaid']) expect(hasLanguage(name)).toBe(false);
	});

	it('says what each piece is', async () => {
		const js = await pieces('js', 'const a = greet("hi", 42); // done');
		expect(js).toMatchObject({ keyword: ['const'], function: ['greet'], string: ['"hi"'], number: ['42'], comment: ['// done'] });
		const kt = await pieces('kotlin', 'fun main() {\n    val x = "a" // b\n}');
		expect(kt.keyword).toEqual(expect.arrayContaining(['fun', 'val']));
		expect(kt.string).toEqual(['"a"']);
		expect(kt.comment).toEqual(['// b']);
		const py = await pieces('py', 'def f(x):\n    return None');
		expect(py.keyword).toEqual(['def', 'return']);
	});

	it('reads every language it names', async () => {
		const some: Record<string, string> = {
			json: '{"a": 1}', html: '<p class="a">b</p>', css: 'a { color: red }', scss: '$a: 1px;', sass: '$a: 1px', java: 'class A {}', cpp: 'int a = 1;', cs: 'int a = 1;',
			objc: 'int a = 1;', scala: 'val a = 1', dart: 'var a = 1;', swift: 'let a = 1', go: 'func main() {}', rust: 'fn main() {}', php: 'echo "a";', rb: 'def a; end',
			bash: 'echo "a" # b', powershell: '$a = 1', sql: 'SELECT 1', postgres: 'SELECT 1', mysql: 'SELECT 1', sqlite: 'SELECT 1', tsql: 'SELECT 1', yaml: 'a: 1',
			toml: 'a = 1', ini: 'a=1', xml: '<a b="c"/>', dockerfile: 'FROM node', diff: '+a\n-b', lua: 'local a = 1', r: 'a <- 1', perl: 'my $a = 1;', julia: 'a = 1',
			haskell: 'a = 1', groovy: 'def a = 1', matlab: 'a = 1', latex: '\\section{a}', nginx: 'listen 80;', http: 'GET / HTTP/1.1', proto: 'message A {}', md: '# a', jsx: '<A b="c" />',
			tsx: 'const a: B = <C />'
		};
		for (const [info, source] of Object.entries(some)) expect(Object.keys(await pieces(info, source)), info).not.toHaveLength(0);
	});

	it('reads a block again as it is written', async () => {
		const long = Array.from({ length: 60 }, (_, i) => `const v${i} = "s${i}";`).join('\n');
		await pieces('js', long);
		const typed = long.replace('"s30"', '30 /* n */');
		const again = await pieces('js', typed);
		expect(again.number).toEqual(['30']);
		expect(again.comment).toEqual(['/* n */']);
		expect(again.keyword).toHaveLength(60);
		expect(again.string).toHaveLength(59);
	});

	it('leaves alone what has no language', async () => {
		expect(await pieces('', 'const a = 1')).toEqual({});
		expect(await pieces('nothing', 'const a = 1')).toEqual({});
	});
});
