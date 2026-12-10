import { first } from '$lib/data/Flow';
import type { ProjectRepository } from '$lib/data/projects/ProjectRepository';
import { sameProjectName } from '$lib/data/projects/Project';
import type { SettingsRepository } from '$lib/data/settings/SettingsRepository';
import type { SpaceRepository } from '$lib/data/spaces/SpaceRepository';
import { sameSpaceName } from '$lib/data/spaces/Space';
import type { NewTask } from '$lib/data/tasks/Task';
import type { Clock } from '$lib/data/time/Clock';
import { MAX_INPUT_BYTES, SYSTEM, parseTidy, tidyInput, type TaskTidyRequest } from '$lib/logic/tasks/TaskTidyProtocol';
import { Tidied, readingOf } from '$lib/logic/tasks/Tidied';
import { dayOfMoment } from '$lib/logic/time';
import type { AiKeyStore } from './AiKey';
import { answerText, generateJson } from './gemini';
import type { TidyProblem, TidyResult } from './tidyProblems';

/** One task's reading, and a little thinking (GeminiAiProvider.MAX_TIDY_OUTPUT_TOKENS). */
const MAX_OUTPUT_TOKENS = 2048;

/**
 * Tidies a task written on Add with AI (logic/tasks/TidyTask.kt): in the cloud, with the user's key, as a computer has
 * no model of its own. The AI gets what was written, what the rules read in it and the user's spaces (their prompts and
 * projects), and gives its own reading back, with the space and project the task belongs in. Nothing is saved here:
 * [Tidied.applyTo] and [Tidied.textOnAdd] say what the task becomes.
 */
export class TidyTask {
	constructor(
		private readonly key: AiKeyStore,
		private readonly settings: SettingsRepository,
		private readonly spaces: SpaceRepository,
		private readonly projects: ProjectRepository,
		private readonly clock: Clock
	) {}


	/**
	 * [written] tidied, given [rules]: the task the rules of Add read in it (with its space and project).
	 * [projectToken] is the project written with "&"; [places] the known ones, which the AI may name.
	 */
	async run(written: string, rules: NewTask, places: string[], projectToken: string | null, signal?: AbortSignal): Promise<TidyResult> {
		const problem = (reason: TidyProblem): TidyResult => ({ kind: 'problem', reason });
		if (written.trim() === '') return problem('invalidResponse');
		if (new TextEncoder().encode(written).length > MAX_INPUT_BYTES) return problem('inputTooLong');
		const key = this.key.load();
		if (key == null) return problem('keyMissing');
		const [s, allSpaces, allProjects] = await Promise.all([first(this.settings.observeSettings()), first(this.spaces.observeSpaces()), first(this.projects.observeProjects())]);
		const now = this.clock.now();
		const rulesReading = {
			...readingOf(rules),
			space: allSpaces.find((x) => x.id === rules.space)?.name ?? null,
			project: projectToken ?? allProjects.find((p) => p.id === rules.projectId)?.name ?? null
		};
		const request: TaskTidyRequest = {
			written,
			rules: rulesReading,
			now,
			zone: Intl.DateTimeFormat().resolvedOptions().timeZone || 'UTC',
			places,
			morning: s.dayParts.morning,
			afternoon: s.dayParts.afternoon,
			evening: s.dayParts.evening,
			spaces: allSpaces.map((x) => ({ name: x.name, prompt: x.prompt, projects: allProjects.filter((p) => p.space === x.id).map((p) => p.name) }))
		};
		// one task: little to think about, and the answer is wanted while Add is still open
		const reply = await generateJson(key, SYSTEM, tidyInput(request), MAX_OUTPUT_TOKENS, 'LOW', signal);
		switch (reply.kind) {
			case 'keyRejected':
				return problem('keyRejected');
			case 'rateLimited':
				return problem('rateLimited');
			case 'offline':
				return problem('offline');
			case 'failed':
				return problem('failed');
		}
		const text = answerText(reply.body);
		let answer;
		try {
			if (text == null) throw new Error('No answer');
			answer = parseTidy(text, request);
		} catch {
			return problem('invalidResponse');
		}
		// as when it's written: a repeat starts on its first day, which the rules know; a time alone is today
		const day = answer.day ?? (rules.recurrence != null ? rules.day : null) ?? (answer.time != null ? dayOfMoment(now) : null);
		// the names it gave, as the space and project they are
		const space = answer.space == null ? undefined : allSpaces.find((x) => sameSpaceName(x.name, answer.space!));
		const project = space && answer.project != null ? allProjects.find((p) => p.space === space.id && sameProjectName(p.name, answer.project!)) : undefined;
		return { kind: 'done', tidied: new Tidied(written, rulesReading, { ...answer, day }, space?.id ?? null, project?.id ?? null) };
	}

	/** Whether tasks are tidied as they are saved, and the AI can do it now; and whether its reading wins then. */
	async onSave(): Promise<{ on: boolean; aiWins: boolean }> {
		const s = await first(this.settings.observeSettings());
		return { on: s.tidyOnSave && this.key.load() != null, aiWins: s.tidyAiWins };
	}
}

