#!/usr/bin/env node
/*
 * The shared Kotlin core, the :core module next to this folder (../core), compiled to JavaScript: Gradle writes the
 * module, its types and the shared test cases in core/build/web, where the app finds them as $core (vite.config.ts,
 * tsconfig.json). Nothing of it is committed: every command that needs the core runs this first, and Gradle does
 * nothing when the Kotlin sources haven't changed.
 *
 *   node scripts/core.mjs
 *
 * It needs a JDK (JAVA_HOME, Android Studio's, or the one on the PATH), and no Android SDK: only :core is configured.
 * With PALLINO_CORE_READY=1 it only checks that the build is there, for whoever got it from elsewhere (the image and
 * the CI jobs after the first).
 */
import { execFileSync } from 'node:child_process';
import { existsSync, statSync } from 'node:fs';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';

const repository = fileURLToPath(new URL('../..', import.meta.url));
const out = join(repository, 'core/build/web');
const files = ['dist/add.mjs', 'dist/add.d.mts', 'contracts/add.json', 'contracts/recurrence.json', 'contracts/reminders.json'];

if (process.env.PALLINO_CORE_READY !== '1') {
	const studio = join(process.env.HOME || '', '.local/share/JetBrains/Toolbox/apps/android-studio/jbr');
	const env = { ...process.env };
	if (!env.JAVA_HOME && existsSync(join(studio, 'bin/java'))) env.JAVA_HOME = studio;
	const gradle = process.platform === 'win32' ? 'gradlew.bat' : './gradlew';
	execFileSync(gradle, ['-q', '--configure-on-demand', ':core:exportAdd'], {
		cwd: repository,
		env,
		stdio: 'inherit',
		shell: process.platform === 'win32'
	});
}

for (const file of files) {
	const path = join(out, file);
	if (!existsSync(path) || statSync(path).size === 0) {
		console.error(`core/build/web/${file} is missing: run npm run core without PALLINO_CORE_READY`);
		process.exit(1);
	}
}
