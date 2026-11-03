#!/usr/bin/env bash
# SonarQube analysis on a local server (podman container "pallino-sonar", http://127.0.0.1:9000), summed up in a
# few lines: quality gate, measures, issues by rule and by file. Usage: scripts/sonar.sh [--issues N]  (N per list, 15)
# The token is in ~/.sonar/pallino-token, the web login in ~/.sonar/pallino-admin; both stay out of the repo.
set -uo pipefail
cd "$(dirname "$0")/.."
: "${JAVA_HOME:=$HOME/.local/share/JetBrains/Toolbox/apps/android-studio/jbr}"
export JAVA_HOME
URL=${SONAR_HOST_URL:-http://127.0.0.1:9000}
TOKEN=$(cat "$HOME/.sonar/pallino-token") || { echo "no token in ~/.sonar/pallino-token"; exit 1; }
N=15; [[ "${1:-}" == "--issues" ]] && N=${2:-15}

# the server: started if it is stopped, then waited for
podman start pallino-sonar >/dev/null 2>&1
for _ in $(seq 1 60); do
  [[ $(curl -s "$URL/api/system/status") == *'"UP"'* ]] && break
  sleep 3
done

# tests with coverage, lint, analysis
out=$(SONAR_TOKEN=$TOKEN ./gradlew -q -Pcoverage :app:testPlayDebugUnitTest :app:createPlayDebugUnitTestCoverageReport :app:lintPlayDebug sonar 2>&1) \
  || { grep -E "^e: |FAILED|error|Error" <<<"$out" | head -20; exit 1; }

# the server works on the report in the background: wait for it
task=$(sed -n 's/^ceTaskId=//p' build/sonar/report-task.txt 2>/dev/null)
for _ in $(seq 1 60); do
  st=$(curl -s -u "$TOKEN:" "$URL/api/ce/task?id=$task" | python3 -c "import json,sys; print(json.load(sys.stdin)['task']['status'])" 2>/dev/null)
  [[ $st == SUCCESS || $st == FAILED || $st == CANCELED ]] && break
  sleep 2
done
[[ $st == SUCCESS ]] || { echo "analysis $st"; exit 1; }

URL=$URL TOKEN=$TOKEN N=$N python3 - <<'PY'
import json, os, urllib.request, base64, collections
url, n = os.environ['URL'], int(os.environ['N'])
auth = 'Basic ' + base64.b64encode((os.environ['TOKEN'] + ':').encode()).decode()
def get(path):
    return json.load(urllib.request.urlopen(urllib.request.Request(url + path, headers={'Authorization': auth})))
status = get('/api/qualitygates/project_status?projectKey=pallino')['projectStatus']
gate = status['status']
# which conditions fail (on new code: what changed since the first analysis)
failed = [f"{c['metricKey']} {c.get('actualValue')} (needs {c.get('comparator')} {c.get('errorThreshold')})" for c in status.get('conditions', []) if c['status'] == 'ERROR']
if failed: gate += ': ' + '; '.join(failed)
keys = 'ncloc,bugs,vulnerabilities,security_hotspots,code_smells,sqale_index,coverage,duplicated_lines_density,cognitive_complexity'
m = {x['metric']: x.get('value') for x in get(f'/api/measures/component?component=pallino&metricKeys={keys}')['component']['measures']}
print(f"gate {gate} | {m.get('ncloc')} lines | bugs {m.get('bugs')} · vulnerabilities {m.get('vulnerabilities')} · hotspots {m.get('security_hotspots')} · "
      f"smells {m.get('code_smells')} ({int(m.get('sqale_index') or 0) // 60} h) | coverage {m.get('coverage')}% | duplication {m.get('duplicated_lines_density')}%")
issues, page = [], 1
while True:
    r = get(f'/api/issues/search?componentKeys=pallino&resolved=false&ps=500&p={page}')
    issues += r['issues']
    if page * 500 >= r['paging']['total']: break
    page += 1
sev = collections.Counter(i.get('severity') for i in issues)
print('by severity:', ', '.join(f'{k} {v}' for k, v in sev.most_common()))
by_rule = collections.Counter(i['rule'] for i in issues)
example = {}
for i in issues: example.setdefault(i['rule'], i['message'])
print('top rules:')
for r, c in by_rule.most_common(n): print(f'  {c:4} {r}  {example[r][:110]}')
by_file = collections.Counter(i['component'].split(':', 1)[-1].split('/')[-1] for i in issues)
print('top files:', ', '.join(f'{f} {c}' for f, c in by_file.most_common(n)))
PY
