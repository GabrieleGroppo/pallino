import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { StateFlow } from '$lib/data/Flow';
import type { ProjectRepository } from '$lib/data/projects/ProjectRepository';
import type { SettingsRepository } from '$lib/data/settings/SettingsRepository';
import { DEFAULT_SETTINGS } from '$lib/data/settings/AppSettings';
import type { SpaceRepository } from '$lib/data/spaces/SpaceRepository';
import type { SpaceId } from '$lib/data/ids';
import type { Clock } from '$lib/data/time/Clock';
import { taskCore } from '$lib/logic/core/sharedCore';
import { SYSTEM } from '$lib/logic/tasks/TaskTidyProtocol';
import { parseIsoDateTime } from '$lib/logic/time';
import { BrowserAiKeyStore } from './AiKey';
import type { CloudAi } from './CloudAi';
import { cloudAiApis } from './cloudAiApis';
import { TidyTask } from './TidyTask';
import { TOLD_ON_SAVE, tidyProblemMessage } from './tidyProblems';

/*
 * AI in the cloud on each service: what is sent, and what each answer becomes. Mistral's answers are as in its API
 * reference, with the cases of the phone's MistralAiProviderTest.kt.
 */

const written = 'devo ritirare il pane domani alle 7';
const tidy = { version: 2, title: 'Ritira il pane', day: '2026-12-11', time: '07:00', deadline: null, deadlineTime: null, priority: null, space: null, project: null };

const mistralChoice = (content: unknown, finish = 'stop') =>
	JSON.stringify({ object: 'chat.completion', choices: [{ index: 0, message: { role: 'assistant', content }, finish_reason: finish }] });
const geminiCandidate = (text: string) => JSON.stringify({ candidates: [{ finishReason: 'STOP', content: { parts: [{ text }] } }] });

/** The service, answering each request with [answer]; what it was asked. */
function answering(answer: () => Response | Promise<Response>) {
	const requests: { url: string; method: string; headers: Headers; body: string | null; credentials?: RequestCredentials }[] = [];
	vi.stubGlobal('fetch', async (url: string, init: RequestInit) => {
		requests.push({ url, method: init.method!, headers: new Headers(init.headers), body: (init.body as string) ?? null, credentials: init.credentials });
		return answer();
	});
	return requests;
}

function tidyOn(cloudAi: CloudAi, keys: Partial<Record<CloudAi, string>>) {
	const store = new BrowserAiKeyStore();
	for (const [service, key] of Object.entries(keys)) store.save(service as CloudAi, key);
	const now = parseIsoDateTime('2026-12-10T10:49')!;
	const task = new TidyTask(
		store,
		{ observeSettings: () => new StateFlow({ ...DEFAULT_SETTINGS, aiMode: 'Cloud', tidyOnSave: true, cloudAi }) } as unknown as SettingsRepository,
		{ observeSpaces: () => new StateFlow([]) } as unknown as SpaceRepository,
		{ observeProjects: () => new StateFlow([]) } as unknown as ProjectRepository,
		{ now: () => now } as unknown as Clock
	);
	return { task, run: () => task.run(written, taskCore().parse(written, now).toTask('s' as SpaceId), null) };
}

beforeEach(() => {
	const kept = new Map<string, string>();
	vi.stubGlobal('localStorage', {
		getItem: (k: string) => kept.get(k) ?? null,
		setItem: (k: string, v: string) => void kept.set(k, v),
		removeItem: (k: string) => void kept.delete(k)
	});
});
afterEach(() => vi.unstubAllGlobals());

describe('Mistral', () => {
	it('gets the task as data, with the key in a header, and its answer is checked', async () => {
		const requests = answering(() => new Response(mistralChoice(JSON.stringify(tidy))));
		const result = await tidyOn('Mistral', { Mistral: 'mistralKey0042', Google: 'googleKey' }).run();
		expect(result).toMatchObject({ kind: 'done', tidied: { ai: { title: 'Ritira il pane' } } });

		expect(requests).toHaveLength(1);
		const [r] = requests;
		expect([r.method, r.url, r.credentials]).toEqual(['POST', 'https://api.mistral.ai/v1/chat/completions', 'omit']);
		expect(r.headers.get('Authorization')).toBe('Bearer mistralKey0042');
		expect(r.headers.get('Content-Type')).toBe('application/json');
		expect(r.body).not.toContain('Key');
		const { messages, ...rest } = JSON.parse(r.body!);
		expect(rest).toEqual({ model: 'mistral-small-2603', max_tokens: 2048, temperature: 0, reasoning_effort: 'none', response_format: { type: 'json_object' } });
		expect(messages[0]).toEqual({ role: 'system', content: SYSTEM });
		expect(messages[1].role).toBe('user');
		expect(messages[1].content.endsWith(written)).toBe(true);
		// JSON mode is refused when the prompt doesn't name JSON
		expect(SYSTEM).toContain('JSON');
	});

	it('is read without its thoughts when it answers in chunks', async () => {
		const chunks = [{ type: 'thinking', thinking: [{ type: 'text', text: 'bread, tomorrow' }] }, { type: 'text', text: JSON.stringify(tidy) }];
		answering(() => new Response(mistralChoice(chunks)));
		expect(await tidyOn('Mistral', { Mistral: 'k' }).run()).toMatchObject({ kind: 'done', tidied: { ai: { title: 'Ritira il pane' } } });
	});

	it.each([
		[200, mistralChoice(JSON.stringify(tidy), 'length'), 'invalidResponse'],
		[200, mistralChoice('Sure! Here is your task.'), 'invalidResponse'],
		[200, mistralChoice(null), 'invalidResponse'],
		[200, '{"object":"chat.completion","choices":[]}', 'invalidResponse'],
		[200, '<html>captive portal</html>', 'failed'],
		[401, '{"detail":"Invalid API Key"}', 'keyRejected'],
		[402, '{"object":"error","message":"You need a subscription to access this API.","code":"2314"}', 'noCredit'],
		[429, '{"object":"error","message":"Rate limit exceeded","code":"1300"}', 'rateLimited'],
		[400, '{"object":"error","message":"API_KEY_INVALID is only Google\'s"}', 'failed'],
		[503, '', 'failed']
	] as const)('answering %i %s: %s', async (status, body, reason) => {
		answering(() => new Response(body, { status }));
		expect(await tidyOn('Mistral', { Mistral: 'k' }).run()).toEqual({ kind: 'problem', reason });
		expect(tidyProblemMessage(reason)).not.toMatch(/Google/);
	});

	it('out of reach, says so; stopped, it throws as before', async () => {
		answering(() => Promise.reject(new TypeError('Failed to fetch')));
		expect(await tidyOn('Mistral', { Mistral: 'k' }).run()).toEqual({ kind: 'problem', reason: 'offline' });
		answering(() => Promise.reject(new DOMException('Stopped', 'AbortError')));
		await expect(tidyOn('Mistral', { Mistral: 'k' }).run()).rejects.toThrow('Stopped');
	});

	it('is asked about a note with Mistral 5 Nano, and with GLM 5.3 Flash where Nano gives nothing', async () => {
		const ask = () => cloudAiApis.Mistral.askNote!('k', 'JSON', 'a note', 1000);
		const models = (requests: { body: string | null }[]) => requests.map((r) => JSON.parse(r.body!).model);
		let requests = answering(() => new Response(mistralChoice('{"markdown":"x"}')));
		expect(await ask()).toEqual({ kind: 'ok', text: '{"markdown":"x"}' });
		expect(models(requests)).toEqual(['mistral-5-nano']);
		const { messages, ...rest } = JSON.parse(requests[0].body!);
		expect(rest).toEqual({ model: 'mistral-5-nano', max_tokens: 9192, temperature: 0, response_format: { type: 'json_object' } });
		expect(messages).toHaveLength(2);
		for (const first of [new Response('{}', { status: 404 }), new Response(mistralChoice('{"mark', 'length'))]) {
			let n = 0;
			requests = answering(() => (n++ ? new Response(mistralChoice('{"markdown":"y"}')) : first));
			expect(await ask()).toEqual({ kind: 'ok', text: '{"markdown":"y"}' });
			expect(models(requests)).toEqual(['mistral-5-nano', 'zai-glm-5-3-flash']);
			expect(JSON.parse(requests[1].body!).reasoning_effort).toBe('low');
		}
		requests = answering(() => new Response('{}', { status: 401 }));
		expect(await ask()).toEqual({ kind: 'keyRejected' });
		expect(requests).toHaveLength(1);
	});

	it('is asked for its model, and nothing else, to check a key', async () => {
		const requests = answering(() => new Response('{"id":"mistral-small-2603","object":"model"}'));
		expect((await cloudAiApis.Mistral.checkKey('mistralKey0042')).kind).toBe('ok');
		expect([requests[0].method, requests[0].url, requests[0].body]).toEqual(['GET', 'https://api.mistral.ai/v1/models/mistral-small-2603', null]);
		expect(requests[0].headers.get('Authorization')).toBe('Bearer mistralKey0042');
	});
});

describe('Google', () => {
	it('is asked with its own key and format', async () => {
		const requests = answering(() => new Response(geminiCandidate(JSON.stringify(tidy))));
		expect((await tidyOn('Google', { Google: 'googleKey', Mistral: 'mistralKey' }).run()).kind).toBe('done');
		expect(requests).toHaveLength(1);
		expect(requests[0].url).toBe('https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent');
		expect(requests[0].headers.get('x-goog-api-key')).toBe('googleKey');
		expect(requests[0].headers.get('Authorization')).toBeNull();
	});

	it.each([
		[400, '{"error":{"details":[{"reason":"API_KEY_INVALID"}]}}', 'keyRejected'],
		[403, '{}', 'keyRejected'],
		[402, '{}', 'noCredit'],
		[429, '{}', 'rateLimited'],
		[400, '{}', 'failed'],
		[200, '<html>', 'failed'],
		[200, geminiCandidate(''), 'invalidResponse']
	] as const)('answering %i %s: %s', async (status, body, reason) => {
		answering(() => new Response(body, { status }));
		expect(await tidyOn('Google', { Google: 'k' }).run()).toEqual({ kind: 'problem', reason });
	});
});

describe('the keys', () => {
	it('of one service are never for the other: without its own, nothing is sent', async () => {
		const requests = answering(() => new Response('{}'));
		const { task, run } = tidyOn('Mistral', { Google: 'googleKey' });
		expect(await run()).toEqual({ kind: 'problem', reason: 'keyMissing' });
		expect((await task.onSave()).on).toBe(false);
		expect((await tidyOn('Mistral', { Mistral: 'k' }).task.onSave()).on).toBe(true);
		expect(requests).toEqual([]);
	});

	it("are kept apart, Google's where it was before there was another", () => {
		localStorage.setItem('pallino.aiKey', ' AIza-old ');
		const store = new BrowserAiKeyStore();
		expect([store.load('Google'), store.load('Mistral')]).toEqual(['AIza-old', null]);
		store.save('Mistral', ' new ');
		expect([localStorage.getItem('pallino.aiKey.mistral'), new BrowserAiKeyStore().load('Mistral')]).toEqual(['new', 'new']);
		store.clear('Google');
		expect([store.load('Google'), store.load('Mistral'), localStorage.getItem('pallino.aiKey')]).toEqual([null, 'new', null]);
	});

	it('without credit is told as a task is saved, as what the user can set right', () => {
		expect(TOLD_ON_SAVE).toContain('noCredit');
	});
});
