// A regular web build verifies the committed export without Gradle or an Android checkout.
import { execFileSync } from 'node:child_process';
import { createHash } from 'node:crypto';
import { existsSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = fileURLToPath(new URL('..', import.meta.url));
const target = join(root, 'core');
const manifest = join(target, 'manifest.json');
const files = ['dist/add.mjs', 'dist/add.d.mts', 'contracts/add.json', 'contracts/recurrence.json', 'contracts/reminders.json', 'LICENSE'];
const hash = (data) => createHash('sha256').update(data).digest('hex');

function build() {
	if (process.env.PALLINO_CORE_EXPORT) {
		return { dir: resolve(process.env.PALLINO_CORE_EXPORT), revision: process.env.PALLINO_CORE_REVISION || null };
	}
	const cwd = resolve(process.env.PALLINO_ROOT || join(root, '../pallino'));
	if (!existsSync(join(cwd, 'core/build.gradle.kts'))) {
		throw new Error('Set PALLINO_ROOT to a Pallino checkout or PALLINO_CORE_EXPORT to a completed export.');
	}
	const studio = join(process.env.HOME || '', '.local/share/JetBrains/Toolbox/apps/android-studio/jbr');
	const env = { ...process.env };
	if (!env.JAVA_HOME && existsSync(join(studio, 'bin/java'))) env.JAVA_HOME = studio;
	execFileSync('./gradlew', ['-q', ':core:exportAdd'], { cwd, env, stdio: 'inherit' });
	// Never attribute a locally edited parser to the last commit.
	const git = (...args) => execFileSync('git', args, { cwd, encoding: 'utf8' }).trim();
	const dirty = git('status', '--porcelain', '--', 'core', 'LICENSE', 'gradle.properties', 'gradle/libs.versions.toml');
	return { dir: join(cwd, 'core/build/web'), revision: dirty ? null : git('rev-parse', 'HEAD') };
}

if (process.argv.includes('--check')) {
	const { sha256 } = JSON.parse(readFileSync(manifest, 'utf8'));
	for (const file of files) {
		if (hash(readFileSync(join(target, file))) !== sha256[file]) {
			throw new Error(`core/${file} differs from the recorded export. Run npm run build:core to update it.`);
		}
	}
} else {
	const { dir, revision } = build();
	const exported = files.map((file) => {
		const data = readFileSync(join(dir, file));
		if (!data.length) throw new Error(`Empty export: ${file}`);
		return { file, data };
	});
	const sha256 = {};
	for (const { file, data } of exported) {
		mkdirSync(dirname(join(target, file)), { recursive: true });
		writeFileSync(join(target, file), data);
		sha256[file] = hash(data);
	}
	writeFileSync(manifest, JSON.stringify({ revision, sha256 }, null, 2) + '\n');
	if (!revision) console.warn('Local export without a source revision. Rebuild from a clean commit before merging.');
}
