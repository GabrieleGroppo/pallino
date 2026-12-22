import { describe, expect, it } from 'vitest';
import { pastedBlock, pastedInCode } from './pasteCode';

describe('code pasted in a code block', () => {
	it('stays as it was copied at the start of a line', () => {
		const code = 'def fib(n):\n    if n < 2:\n\treturn n\n\n    return 1\n';
		expect(pastedInCode(code, '')).toBe(code);
		expect(pastedInCode('    a\n      b', '')).toBe('    a\n      b');
	});

	it('goes as far in as the cursor, all of it', () => {
		expect(pastedInCode('if (x) {\n    y();\n}', '    ')).toBe('if (x) {\n        y();\n    }');
		// already in where it comes from: once, not twice
		expect(pastedInCode('    if (x) {\n        y();\n\n    }', '    ')).toBe('if (x) {\n        y();\n\n    }');
		expect(pastedInCode('\tif (x) {\n\t\ty();\n\t}', '\t')).toBe('if (x) {\n\t\ty();\n\t}');
	});

	it('takes back the indent its first line was copied without', () => {
		const copied = 'fun a() {\n        b()\n    }';
		expect(pastedInCode(copied, '')).toBe('fun a() {\n    b()\n}');
		expect(pastedInCode(copied, '  ')).toBe('fun a() {\n      b()\n  }');
	});

	it('leaves alone what only looks so', () => {
		const python = 'def f():\n    return 1';
		expect(pastedInCode(python, '')).toBe(python);
		const gnu = 'x = f(\n    a\n    )';
		expect(pastedInCode(gnu, '')).toBe(gnu);
	});

	it('is as it is after words, and on one line', () => {
		expect(pastedInCode('a\n  b', 'val x = ')).toBe('a\n  b');
		expect(pastedInCode('  a', '    ')).toBe('  a');
		expect(pastedInCode('a\r\n  b', '')).toBe('a\n  b');
	});
});

describe('code pasted in the text', () => {
	const code = 'fun a() {\n    b()\n}\n';
	const vscode = (mode: string) => ({ editor: JSON.stringify({ version: 1, isFromEmptySelection: false, multicursorText: null, mode }), html: '' });

	it('from VS Code is a block in its language', () => {
		expect(pastedBlock(code, vscode('kotlin'))).toBe('```kotlin\nfun a() {\n    b()\n}\n```');
		expect(pastedBlock(code, vscode('typescriptreact'))).toMatch(/^```tsx\n/);
	});

	it('from an editor that writes a <pre>, or a page that says its language', () => {
		const idea = '<html><head><meta charset="UTF-8"></head><body><pre style="font-family:\'JetBrains Mono\'">fun <span>a</span>() {<br></pre></body></html>';
		expect(pastedBlock(code, { editor: '', html: idea })).toBe('```\nfun a() {\n    b()\n}\n```');
		expect(pastedBlock(code, { editor: '', html: '<meta charset="utf-8"><pre><code class="hljs language-kotlin">…</code></pre>' })).toMatch(/^```kotlin\n/);
	});

	it('is words when it is one line, a text, or nobody says it is code', () => {
		expect(pastedBlock('val a = 1\n', vscode('kotlin'))).toBeNull();
		expect(pastedBlock(code, vscode('markdown'))).toBeNull();
		expect(pastedBlock(code, vscode('plaintext'))).toBeNull();
		expect(pastedBlock(code, { editor: '', html: '' })).toBeNull();
		expect(pastedBlock(code, { editor: '', html: '<p>Hello</p><pre>x</pre>' })).toBeNull();
		expect(pastedBlock(code, { editor: 'not json', html: '' })).toBeNull();
	});

	it('has a fence longer than those in it', () => {
		expect(pastedBlock('/**\n```\nx\n```\n*/', vscode('java'))).toBe('````java\n/**\n```\nx\n```\n*/\n````');
	});
});
