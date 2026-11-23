#!/usr/bin/env node
/*
 * The test dataset (docs/WEB.md §2): demo/pallino-demo.json multiplied up to 10,000 tasks and 2,000 notes, with the
 * slow cases of the Android docs/MARKDOWN.md (50 KB of "[", 5,000 comments on one line, 154 KB of nested styles) and a
 * note of 150 KB to type in. A backup with relative dates, so "today" is always the day it is imported.
 *
 * Beside it, realistic.json: the same tasks with the notes of someone who writes, 3,000 of them from 0.5 to 30 KB
 * (about 15 MB of text) and the note of 150 KB. The demo's notes, repeated, make 0.7 MB in all: they hide what a list
 * costs when it reads every text.
 *
 *   node scripts/gen-dataset.mjs [out]      (default tests/.cache/dataset.json)
 */
import { mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = join(dirname(fileURLToPath(import.meta.url)), '..');
const out = process.argv[2] ?? join(root, 'tests', '.cache', 'dataset.json');
const demo = JSON.parse(readFileSync(join(root, 'demo', 'pallino-demo.json'), 'utf8'));

const TASKS = 10_000;
const NOTES = 2_000;
// deterministic: the same file every time, so the measures compare
let seed = 42;
const rand = () => ((seed = (seed * 1103515245 + 12345) % 2147483648) / 2147483648);
const pick = (list) => list[Math.floor(rand() * list.length)];
const uuid = (prefix, n) => `${prefix}-0000-4000-8000-${String(n).padStart(12, '0')}`;

const spaces = demo.spaces;
const projects = demo.projects;
const VERBS = ['Call', 'Write', 'Review', 'Plan', 'Buy', 'Send', 'Read', 'Fix', 'Book', 'Prepare', 'Check', 'Finish'];
const THINGS = ['the report', 'the slides', 'chapter 3', 'the venue', 'groceries', 'the invoice', 'the dataset', 'the minutes', 'a gift', 'the form', 'the paper', 'the budget'];
const TAGS = ['exam', 'ml', 'dinner', 'docs', 'home', 'thesis', 'meetings', 'health'];
const TIMES = ['', '', '9:00 AM', '10:30 AM', '2:00 PM', '5:30 PM', '9:00 PM'];

const tasks = [];
for (let i = 0; i < TASKS; i++) {
	const base = demo.tasks[i % demo.tasks.length];
	const space = pick(spaces);
	const spaceProjects = projects.filter((p) => p.space === space.id);
	const subtask = i > 0 && rand() < 0.12;
	const parent = subtask ? tasks[Math.max(0, tasks.length - 1 - Math.floor(rand() * 20))] : null;
	const dated = rand() < 0.8;
	tasks.push({
		...base,
		id: uuid('7a5c0000', i),
		space: parent && !parent.parentId ? parent.space : space.id,
		title: i < demo.tasks.length ? base.title : `${pick(VERBS)} ${pick(THINGS)} ${i}`,
		desc: rand() < 0.3 ? 'Some details about it, on one line' : '',
		due: dated ? Math.floor(rand() * 70) - 10 : null,
		time: dated ? pick(TIMES) : '',
		deadline: rand() < 0.15 ? Math.floor(rand() * 30) : null,
		deadlineTime: '',
		prio: 1 + Math.floor(rand() * 4),
		tags: rand() < 0.5 ? [pick(TAGS)] : [],
		who: rand() < 0.1 ? 'me' : '',
		done: rand() < 0.25,
		noteId: null,
		parentId: parent && !parent.parentId ? parent.id : null,
		projectId: spaceProjects.length && rand() < 0.5 ? pick(spaceProjects).id : null,
		reminders: [],
		recurrence: null,
		source: undefined
	});
}

const notes = [];
const BIG_NOTE_ID = uuid('6f1c0000', 999_999);
for (let i = 0; i < NOTES - 5; i++) {
	const base = demo.notes[i % demo.notes.length];
	notes.push({ ...base, id: uuid('6f1c0000', i), title: i < demo.notes.length ? base.title : `${base.title} ${i}`, pinned: base.pinned && i < 20 });
}

// the slow cases of docs/MARKDOWN.md, each a note of its own
const space = spaces[0].id;
const slow = (n, title, body) => notes.push({ id: uuid('6f1c0000', 900_000 + n), space, title, body, pinned: false, tags: [], projectId: null, type: 'note', archived: false });
slow(1, 'Slow: 50 KB of brackets', '['.repeat(50_000));
slow(2, 'Slow: 5,000 comments on a line', '<!-- a --> '.repeat(5000));
slow(3, 'Slow: 154 KB of nested styles', Array.from({ length: 5000 }, (_, i) => `line ${i} **bold *it ==hl== it* bold** _u_ ~~s~~ #tag`).join('\n'));
slow(4, 'Slow: 48 KB of bold', '**a** '.repeat(8000));

// a note of about 150 KB, with every construct, to open and to type in
const section = (n) => `## Section ${n}

Some **bold**, some *italic*, a [link](https://example.org/${n}), \`code\`, ==highlight== and #tag${n % 7}.

- An item with ~~strike~~
- [ ] A to-do ${n}
- [x] One done
  - A nested item

> A quote that goes on
> for two lines

| Col A | Col B |
|---|--:|
| ${n} | ${n * 2} |

\`\`\`js
const x${n} = ${n};
\`\`\`
`;
let big = '# The big note\n\n';
for (let n = 1; big.length < 150 * 1024; n++) big += section(n) + '\n';
notes.push({ id: BIG_NOTE_ID, space, title: 'The big note', body: big, pinned: true, tags: [], projectId: null, type: 'note', archived: false });

const backup = {
	format: 'pallino-backup',
	version: 8,
	exportedAt: new Date(0).toISOString(),
	relativeDates: true,
	spaces,
	projects,
	places: demo.places,
	tasks,
	notes
};
mkdirSync(dirname(out), { recursive: true });
writeFileSync(out, JSON.stringify(backup));

// the heavy notes alone, for the test of a long note's preview (restored in a moment)
const heavy = { ...backup, tasks: [], notes: notes.filter((n) => n.id === BIG_NOTE_ID || n.title.startsWith('Slow:')) };
writeFileSync(join(dirname(out), 'heavy-notes.json'), JSON.stringify(heavy));
console.log(`${tasks.length} tasks, ${notes.length} notes (big note ${Math.round(big.length / 1024)} KB) → ${out}`);

// ---- realistic.json: notes as long as a note-taker's ----
const WORDS = (
	'meeting notes project idea research draft review plan budget thesis chapter data model result method client deadline ' +
	'design feedback summary analysis question answer reference source code system user interface performance storage ' +
	'network lecture exam paper experiment figure table proof theorem dinner recipe trip garden invoice contract'
).split(' ');
const word = () => pick(WORDS);
const sentence = (n) => Array.from({ length: n }, word).join(' ');
const paragraph = () => sentence(30 + Math.floor(rand() * 60)).replace(/(\w+) (\w+) (\w+)/, '**$1** $2 *$3*');
const longBody = (target, i) => {
	let b = `# ${sentence(4)} ${i}\n\n`;
	for (let n = 1; b.length < target; n++) {
		const k = n % 6;
		if (k === 0) b += `## ${sentence(3)}\n\n`;
		else if (k === 1) b += Array.from({ length: 4 }, () => `- ${sentence(8)}`).join('\n') + '\n\n';
		else if (k === 2) b += Array.from({ length: 3 }, (_, j) => `- [${j % 2 ? 'x' : ' '}] ${sentence(6)}`).join('\n') + '\n\n';
		else if (k === 3) b += `> ${sentence(14)}\n\n`;
		else if (k === 4) b += `A formula $e^{i\\pi}+1=0$ and a [link](https://example.org/${i}) with \`code\` and #tag${i % 40}.\n\n`;
		else b += paragraph() + '\n\n';
	}
	return b;
};
const written = [notes.find((n) => n.id === BIG_NOTE_ID)];
for (let i = 0; i < 3000; i++) {
	const r = rand();
	const size = r < 0.5 ? 500 + rand() * 2500 : r < 0.9 ? 3000 + rand() * 5000 : 8000 + rand() * 22000;
	const body = longBody(size, i);
	written.push({
		id: uuid('6f1c0001', i),
		space: spaces[i % spaces.length].id,
		title: body.split('\n')[0].replace(/^# /, ''),
		body,
		pinned: i < 6,
		tags: [`tag${i % 40}`],
		projectId: null,
		type: 'note',
		archived: false
	});
}
writeFileSync(join(dirname(out), 'realistic.json'), JSON.stringify({ ...backup, notes: written }));
const text = written.reduce((sum, n) => sum + n.body.length, 0);
console.log(`realistic: ${written.length} notes, ${(text / 1024 / 1024).toFixed(1)} MB of text → ${join(dirname(out), 'realistic.json')}`);
