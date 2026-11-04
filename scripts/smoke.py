#!/usr/bin/env python3
"""End-to-end check of a deployed Pallino Cloud, through its public API, in about 3 minutes.

It only touches two throwaway accounts it makes itself, and deletes them at the end even when a check fails. It never
prints tokens or passwords, and paces the authentication calls under the 20 per minute limit, which real users share if
the proxy hides their addresses. Their credentials wait in a mode-600 file outside the repository until they are deleted.

$PALLINO_HOST is the server, by default the public one; HTTPS only. Exit status 1 if a check fails.
"""
import http.client
import json
import os
import queue
import re
import secrets
import socket
import statistics
import threading
import time
import urllib.error
import urllib.request
import uuid
from collections import defaultdict, namedtuple
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timedelta, timezone
from types import SimpleNamespace

HOST = os.environ.get("PALLINO_HOST", "pallino-cloud.onrender.com")
BASE = "https://" + HOST
UA = "pallino-smoke-test/1"
STATE = os.path.expanduser("~/.cache/pallino-test/smoke_state.json")
UUID_RE = re.compile(r"[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")

Resp = namedtuple("Resp", "status json raw headers ms")
results, infos, server_errors = [], [], []
latencies = defaultdict(list)
lock = threading.Lock()
rate_limited = 0
last_expensive = 0.0
C = SimpleNamespace(accounts={})


def now():
    return datetime.now(timezone.utc)


def iso(d):
    return d.isoformat().replace("+00:00", "Z")


def ago(seconds):
    return iso(now() - timedelta(seconds=seconds))


def parse_time(s):
    return datetime.fromisoformat(s.replace("Z", "+00:00"))


def err_code(r):
    try:
        return r.json["error"]["code"]
    except (TypeError, KeyError):
        return None


def call(method, path, body=None, token=None, raw_body=None, content_type="application/json"):
    data = raw_body if raw_body is not None else (json.dumps(body).encode() if body is not None else None)
    headers = {"User-Agent": UA, "Accept": "application/json"}
    if data is not None:
        headers["Content-Type"] = content_type
    if token:
        headers["Authorization"] = "Bearer " + token
    req = urllib.request.Request(BASE + path, data=data, method=method, headers=headers)
    start = time.monotonic()
    try:
        with urllib.request.urlopen(req, timeout=30) as resp:
            status, raw, hdrs = resp.status, resp.read(), resp.headers
    except urllib.error.HTTPError as e:
        status, raw, hdrs = e.code, e.read(), e.headers
    ms = (time.monotonic() - start) * 1000
    try:
        parsed = json.loads(raw) if raw else None
    except ValueError:
        parsed = None
    r = Resp(status, parsed, raw, hdrs, ms)
    route = f"{method} {UUID_RE.sub('{id}', path)}"
    with lock:
        latencies[route].append(ms)
        if status >= 500 and err_code(r) != "push_disabled":
            server_errors.append(f"{route} -> {status} {err_code(r)}")
    return r


def expensive(method, path, body=None, token=None):
    global last_expensive, rate_limited
    wait = 4.0 - (time.monotonic() - last_expensive)
    if wait > 0:
        time.sleep(wait)
    last_expensive = time.monotonic()
    r = call(method, path, body, token)
    if r.status == 429:
        rate_limited += 1
        time.sleep(61)
        last_expensive = time.monotonic()
        r = call(method, path, body, token)
    return r


def check(name, ok, detail=""):
    results.append((name, bool(ok), detail))
    suffix = f"  [{detail}]" if detail and not ok else ""
    print(f"{'PASS' if ok else 'FAIL'}  {name}{suffix}", flush=True)
    return bool(ok)


def info(text):
    infos.append(text)
    print(f"INFO  {text}", flush=True)


def expect(name, r, status, code=None):
    ok = r.status == status and (code is None or err_code(r) == code)
    return check(name, ok, f"got {r.status} {err_code(r) or ''}".strip())


def section(title, fn):
    print(f"\n## {title}", flush=True)
    try:
        fn()
    except Exception as e:  # keep going so that cleanup always runs
        check(f"{title}: section aborted", False, f"{type(e).__name__}: {e}")


def save_state():
    os.makedirs(os.path.dirname(STATE), mode=0o700, exist_ok=True)
    with open(os.open(STATE, os.O_WRONLY | os.O_CREAT | os.O_TRUNC, 0o600), "w") as f:
        json.dump(C.accounts, f)


def new_account(tag):
    run = C.run
    return {"email": f"pallino-smoke-{run}-{tag}@example.invalid", "username": f"smoke_{run}_{tag}",
            "password": secrets.token_urlsafe(24), "exists": False}


def register(acc):
    r = expensive("POST", "/v1/auth/register", {"email": acc["email"], "username": acc["username"], "first_name": "Smoke",
                                                "last_name": "Test", "password": acc["password"]})
    if r.status == 201:
        acc["exists"] = True
        acc["id"] = r.json["id"]
        save_state()
    return r


def login(acc, by="email", password=None):
    return expensive("POST", "/v1/auth/login", {by: acc[by], "password": password or acc["password"]})


def sync(token, since=0, projects=None, deleted=None, **extra):
    body = {"since": since, "projects": projects or [], "deleted": deleted or []}
    body.update(extra)
    return call("POST", "/v1/sync", body, token)


def ssync(token, spaces=None, deleted=None):
    return call("POST", "/v1/spaces/sync", {"spaces": spaces or [], "deleted": deleted or []}, token)


def find(items, ident):
    return next((x for x in items if x["id"] == ident), None)


def new_space(token, name):
    r = call("POST", "/v1/spaces", {"name": name, "palette": 1, "prompt": ""}, token)
    if r.status != 201:
        raise RuntimeError(f"cannot create space: {r.status} {err_code(r)}")
    return r.json


def project(ident, space, name, at, base=0):
    return {"id": ident, "space_id": space, "name": name, "updated_at": at, "base_revision": base}


class Stream:
    """One SSE connection, read line by line on a background thread."""

    def __init__(self, token):
        self.q = queue.Queue()
        self.opened = time.monotonic()
        self.conn = http.client.HTTPSConnection(HOST, timeout=90)
        self.conn.request("GET", "/v1/events", headers={"Authorization": "Bearer " + token, "Accept": "text/event-stream", "User-Agent": UA})
        self.resp = self.conn.getresponse()
        self.status = self.resp.status
        self.content_type = self.resp.getheader("Content-Type", "")
        threading.Thread(target=self._run, daemon=True).start()

    def _run(self):
        try:
            while True:
                line = self.resp.readline()
                if not line:
                    break
                self.q.put((time.monotonic(), line.decode().rstrip()))
        except Exception:
            pass
        self.q.put((time.monotonic(), None))

    def wait(self, pred, timeout):
        end = time.monotonic() + timeout
        while True:
            left = end - time.monotonic()
            if left <= 0:
                return None
            try:
                item = self.q.get(timeout=left)
            except queue.Empty:
                return None
            if pred(item):
                return item

    def drain(self):
        items = []
        while True:
            try:
                items.append(self.q.get_nowait())
            except queue.Empty:
                return items

    def close(self):
        try:
            if self.conn.sock:
                self.conn.sock.shutdown(socket.SHUT_RDWR)
            self.conn.close()
        except OSError:
            pass


def is_data(item):
    return item[1] is not None and item[1].startswith("data:")


def is_heartbeat(item):
    return item[1] is not None and item[1].startswith(":")


def is_closed(item):
    return item[1] is None


def revision_of(item):
    return json.loads(item[1][len("data:"):])["revision"]


# ---------------------------------------------------------------- sections


def infra():
    expect("GET /health/live", call("GET", "/health/live"), 200)
    r = call("GET", "/health/ready")
    expect("GET /health/ready", r, 200)
    check("Cache-Control: no-store", r.headers.get("Cache-Control") == "no-store")
    check("X-Content-Type-Options: nosniff", r.headers.get("X-Content-Type-Options") == "nosniff")
    caps = call("GET", "/v1/capabilities")
    expect("GET /v1/capabilities", caps, 200)
    C.push_project = caps.json["push_project_id"]
    info(f"push_project_id = {C.push_project!r}")
    expect("unknown route gives 404", call("GET", "/v1/nope"), 404)
    plain = http.client.HTTPConnection(HOST, 80, timeout=20)
    plain.request("GET", "/health/live", headers={"User-Agent": UA})
    resp = plain.getresponse()
    check("plain HTTP redirects to HTTPS", resp.status in (301, 302, 307, 308) and resp.getheader("Location", "").startswith("https://"), f"got {resp.status}")
    plain.close()


def accounts():
    a, b = C.accounts["A"], C.accounts["B"]
    r = register(a)
    if not expect("register account A", r, 201):
        raise RuntimeError(f"registration unavailable: {r.status} {err_code(r)}")
    check("register does not expose the password or its hash", b"password" not in r.raw.lower() and b"hash" not in r.raw.lower())
    check("register returns the profile", r.json.get("email") == a["email"] and r.json.get("username") == a["username"])
    expect("short password refused", expensive("POST", "/v1/auth/register", {"email": f"pallino-smoke-{C.run}-x@example.invalid", "first_name": "S", "last_name": "T", "password": "short"}), 400, "invalid_input")
    expect("duplicate email refused", expensive("POST", "/v1/auth/register", {"email": a["email"], "first_name": "S", "last_name": "T", "password": a["password"]}), 409, "email_exists")
    expect("duplicate username refused", expensive("POST", "/v1/auth/register", {"email": f"pallino-smoke-{C.run}-y@example.invalid", "username": a["username"], "first_name": "S", "last_name": "T", "password": a["password"]}), 409, "username_exists")
    expect("register account B", register(b), 201)

    expect("wrong password refused", login(a, password="definitely-the-wrong-password"), 401, "invalid_credentials")
    r = login(a)
    expect("login by email", r, 200)
    C.s1 = r.json
    check("login token type Bearer", r.json["token_type"] == "Bearer")
    access_left = parse_time(r.json["expires_at"]) - now()
    refresh_left = parse_time(r.json["refresh_expires_at"]) - now()
    check("access token lasts about 15 minutes", timedelta(minutes=13) < access_left < timedelta(minutes=17), str(access_left))
    check("refresh token lasts about 90 days", timedelta(days=89) < refresh_left < timedelta(days=91), str(refresh_left))
    check("login returns the user", r.json["user"]["id"] == a["id"])
    check("login does not expose the password or its hash", b"password" not in r.raw.lower() and b"hash" not in r.raw.lower())
    r = login(a, by="username")
    expect("login by username (second device)", r, 200)
    C.s2 = r.json
    r = login(b)
    expect("login account B", r, 200)
    C.b = r.json


def profile():
    t = C.s1["access_token"]
    r = call("GET", "/v1/users/me", token=t)
    expect("GET /v1/users/me", r, 200)
    check("profile belongs to A", r.json["email"] == C.accounts["A"]["email"])
    check("profile has no password or hash", b"password" not in r.raw.lower() and b"hash" not in r.raw.lower())
    expect("no token gives 401", call("GET", "/v1/users/me"), 401, "unauthorized")
    expect("made-up token gives 401", call("GET", "/v1/users/me", token="not-a-real-token"), 401, "unauthorized")
    r = call("PATCH", "/v1/users/me", {"first_name": "Renamed"}, t)
    expect("PATCH first_name", r, 200)
    check("omitted fields stay unchanged", r.json["first_name"] == "Renamed" and r.json["last_name"] == "Test")
    expect("username of another account refused", call("PATCH", "/v1/users/me", {"username": C.accounts["B"]["username"]}, t), 409, "username_exists")
    expect("invalid username refused", call("PATCH", "/v1/users/me", {"username": "No!"}, t), 400)


def validation():
    t = C.s1["access_token"]
    expect("wrong Content-Type gives 415", call("POST", "/v1/spaces", raw_body=b"{}", token=t, content_type="text/plain"), 415)
    expect("unknown field gives 400", call("POST", "/v1/spaces", {"name": "x", "palette": 0, "prompt": "", "nope": 1}, t), 400, "invalid_json")
    expect("body over 16 KiB gives 413", call("POST", "/v1/spaces", {"name": "x", "palette": 0, "prompt": "p" * (17 * 1024)}, t), 413, "body_too_large")
    expect("prompt over 10,000 characters refused", call("POST", "/v1/spaces", {"name": "x", "palette": 0, "prompt": "p" * 10001}, t), 400)
    expect("empty name refused", call("POST", "/v1/spaces", {"name": "  ", "palette": 0, "prompt": ""}, t), 400)
    expect("palette out of range refused", call("POST", "/v1/spaces", {"name": "x", "palette": 8, "prompt": ""}, t), 400)
    expect("invalid UUID in path gives 400", call("GET", "/v1/spaces/not-a-uuid", token=t), 400)
    expect("unknown space gives 404", call("GET", f"/v1/spaces/{uuid.uuid4()}", token=t), 404)


def refresh():
    a = C.accounts["A"]
    r = login(a)
    expect("login for the refresh test", r, 200)
    first = r.json
    r = call("POST", "/v1/auth/refresh", {"refresh_token": first["refresh_token"]})
    expect("refresh", r, 200)
    second = r.json
    check("refresh rotates both tokens", second["access_token"] != first["access_token"] and second["refresh_token"] != first["refresh_token"])
    expect("new access token works", call("GET", "/v1/users/me", token=second["access_token"]), 200)
    expect("made-up refresh token gives 401", call("POST", "/v1/auth/refresh", {"refresh_token": "nope"}), 401)
    expect("reusing a consumed refresh token gives 401", call("POST", "/v1/auth/refresh", {"refresh_token": first["refresh_token"]}), 401)
    expect("reuse revokes that session: access", call("GET", "/v1/users/me", token=second["access_token"]), 401)
    expect("reuse revokes that session: refresh", call("POST", "/v1/auth/refresh", {"refresh_token": second["refresh_token"]}), 401)
    expect("other sessions of the account survive", call("GET", "/v1/users/me", token=C.s1["access_token"]), 200)


def spaces():
    t, tb = C.s1["access_token"], C.b["access_token"]
    r = call("POST", "/v1/spaces", {"name": "  Work  ", "palette": 3, "prompt": "hello"}, t)
    expect("create space", r, 201)
    s = r.json
    check("name trimmed, version 1, role owner", s["name"] == "Work" and s["version"] == 1 and s["role"] == "owner" and s["membership_id"])
    r = call("GET", "/v1/spaces", token=t)
    expect("list spaces", r, 200)
    check("space in the list", find(r.json, s["id"]) is not None)
    expect("get space", call("GET", f"/v1/spaces/{s['id']}", token=t), 200)
    r = call("PATCH", f"/v1/spaces/{s['id']}", {"name": "Work 2", "palette": 4, "prompt": "", "version": 1}, t)
    expect("update with the current version", r, 200)
    check("version becomes 2", r.json["version"] == 2 and r.json["name"] == "Work 2")
    expect("stale version gives 409", call("PATCH", f"/v1/spaces/{s['id']}", {"name": "Stale", "palette": 0, "prompt": "", "version": 1}, t), 409, "conflict")
    C.bspace = new_space(tb, "B private")
    expect("B cannot read A's space", call("GET", f"/v1/spaces/{s['id']}", token=tb), 404)
    expect("B cannot edit A's space", call("PATCH", f"/v1/spaces/{s['id']}", {"name": "Hacked", "palette": 0, "prompt": "", "version": 2}, tb), 404)
    expect("B cannot delete A's space", call("DELETE", f"/v1/spaces/{s['id']}", token=tb), 404)
    r = call("GET", "/v1/spaces", token=tb)
    check("B's list holds only B's space", [x["id"] for x in r.json] == [C.bspace["id"]])
    expect("delete space", call("DELETE", f"/v1/spaces/{s['id']}", token=t), 204)
    expect("deleted space gives 404", call("GET", f"/v1/spaces/{s['id']}", token=t), 404)
    r = ssync(t)
    check("deletion leaves a tombstone", find(r.json["deleted"], s["id"]) is not None)


def space_sync():
    t, tb = C.s1["access_token"], C.b["access_token"]
    x = str(uuid.uuid4())
    base = now() - timedelta(hours=2)
    copy = lambda name, at: {"id": x, "name": name, "palette": 2, "prompt": "", "updated_at": iso(at)}
    r = ssync(t, [copy("Client", base)])
    expect("sync creates a client-only space", r, 200)
    s = find(r.json["spaces"], x)
    check("the client's ID is kept", s is not None and s["name"] == "Client" and s["version"] == 1)
    r = ssync(t, [copy("Older", base - timedelta(hours=1))])
    s = find(r.json["spaces"], x)
    check("older copy does not overwrite", s["name"] == "Client" and s["version"] == 1)
    r = ssync(t, [copy("Newer", base + timedelta(minutes=10))])
    s = find(r.json["spaces"], x)
    check("newer copy wins and version rises", s["name"] == "Newer" and s["version"] == 2)
    rev = r.json["revision"]
    r = ssync(t, [copy("Newer", base + timedelta(minutes=10))])
    check("unchanged sync does not move the revision", r.json["revision"] == rev)
    r = ssync(tb, [copy("Stolen", now())])
    check("another account's space ID is rejected", x in r.json["rejected"] and find(r.json["spaces"], x) is None)
    r = ssync(tb, deleted=[{"id": x, "deleted_at": iso(now())}])
    check("another account's deletion is rejected", x in r.json["rejected"])
    r = ssync(t)
    check("A's space survived both attempts", find(r.json["spaces"], x)["name"] == "Newer")
    r = ssync(t, deleted=[{"id": x, "deleted_at": iso(base)}])
    check("deletion older than the last edit is ignored", find(r.json["spaces"], x) is not None)
    r = ssync(t, deleted=[{"id": x, "deleted_at": iso(now() - timedelta(minutes=30))}])
    check("newer deletion removes the space", find(r.json["spaces"], x) is None and find(r.json["deleted"], x) is not None)
    r = ssync(t, [copy("Zombie", now() - timedelta(minutes=40))])
    check("copy older than the tombstone does not come back", find(r.json["spaces"], x) is None)
    r = ssync(t, [copy("Restored", now() - timedelta(minutes=1))])
    s = find(r.json["spaces"], x)
    check("copy newer than the tombstone comes back with the same ID", s is not None and s["name"] == "Restored")
    expect("invalid sync body refused", call("POST", "/v1/spaces/sync", {"spaces": [copy("A", now()), copy("B", now())], "deleted": []}, t), 400)


def incremental():
    t, t2, tb = C.s1["access_token"], C.s2["access_token"], C.b["access_token"]
    work = new_space(t, "Projects")
    pid = str(uuid.uuid4())
    p = project(pid, work["id"], "Plan", ago(60))
    r = sync(t, 0, [p])
    expect("create project", r, 200)
    first = r.json
    check("outcome settled", first["outcomes"][0]["code"] == "settled" and first["outcomes"][0]["project"]["id"] == pid)
    check("cursor reaches the revision", first["next_since"] == first["revision"] and not first["more"])

    r = sync(t2, 0)
    check("second device pulls the project", find(r.json["projects"], pid) is not None)
    cursor = r.json["next_since"]
    r = sync(t2, cursor)
    check("nothing new past the cursor", r.json["projects"] == [] and r.json["deleted"] == [])

    r = sync(t, first["next_since"], [p])
    check("retry does not move the revision", r.json["revision"] == first["revision"] and r.json["projects"] == [] and r.json["outcomes"][0]["project"]["id"] == pid)

    rev = first["outcomes"][0]["project"]["revision"]
    r = sync(t, first["next_since"], [project(pid, work["id"], "Clock behind", ago(3600), rev)])
    check("causal edit wins even with the clock behind", r.json["outcomes"][0]["project"]["name"] == "Clock behind")
    rev = r.json["outcomes"][0]["project"]["revision"]
    after = r.json
    r = sync(t2, cursor)
    check("second device pulls only the edit", [x["name"] for x in r.json["projects"]] == ["Clock behind"])
    cursor = r.json["next_since"]

    r = sync(t, after["next_since"], [project(pid, work["id"], "Old", ago(7200), 0)])
    check("older concurrent edit loses", r.json["outcomes"][0]["project"]["name"] == "Clock behind" and r.json["revision"] == after["revision"])

    r = sync(t, after["next_since"], [project(pid, work["id"], "Future", iso(now() + timedelta(days=1)), rev)])
    check("clock in the future is clamped", parse_time(r.json["outcomes"][0]["project"]["updated_at"]) < now() + timedelta(minutes=2))
    rev = r.json["outcomes"][0]["project"]["revision"]

    original = str(uuid.uuid4())
    sync(t, 0, [project(original, work["id"], "Charity dinner", ago(60))])
    dup = project(str(uuid.uuid4()), work["id"], "CHARITY-dinner", ago(60))
    r = sync(t, 0, [dup])
    o = r.json["outcomes"][0]
    check("same normalized name joins the existing project", o["code"] == "joined" and o["project"]["id"] == original)
    revision = r.json["revision"]
    r = sync(t, 0, [dup])
    check("retry of the joined project keeps its identity", r.json["outcomes"][0]["project"]["id"] == original and r.json["revision"] == revision)

    other = str(uuid.uuid4())
    r = sync(t, 0, [project(other, work["id"], "Other project", ago(60))])
    orev = r.json["outcomes"][0]["project"]["revision"]
    r = sync(t, 0, [project(other, work["id"], "Future", iso(now()), orev)])
    o = r.json["outcomes"][0]
    check("rename onto an existing name gives name_taken", o["code"] == "name_taken" and o["project"]["name"] == "Other project")

    r = sync(tb, 0, [project(pid, C.bspace["id"], "Private", ago(60))])
    o = r.json["outcomes"][0]
    check("another account's project ID gives foreign_id, without leaking", o["code"] == "foreign_id" and o.get("project") is None and r.json["projects"] == [])
    r = sync(tb, 0, [project(str(uuid.uuid4()), work["id"], "Intruder", ago(60))])
    check("another account's space gives invalid_space", r.json["outcomes"][0]["code"] == "invalid_space")

    expect("negative cursor refused", sync(t, -1), 400)
    expect("cursor past the revision refused", sync(t, 10 ** 9), 400)
    expect("invalid project ID refused", sync(t, 0, [project("nope", work["id"], "x", ago(1))]), 400)
    many = [project(str(uuid.uuid4()), work["id"], f"p{i}", ago(1)) for i in range(201)]
    expect("more than 200 projects refused", sync(t, 0, many), 400)

    r = sync(t, cursor, deleted=[{"id": pid, "deleted_at": iso(now()), "base_revision": rev}])
    check("delete project", find(r.json["deleted"], pid) is not None and r.json["outcomes"][0].get("deleted") is not None)
    tombstone = find(r.json["deleted"], pid)["revision"]
    r = sync(t2, cursor)
    check("second device receives the deletion", find(r.json["deleted"], pid) is not None)
    cursor = r.json["next_since"]
    r = sync(t, cursor, [project(pid, work["id"], "Restored", ago(10800), tombstone)])
    check("causal restore after deletion", r.json["outcomes"][0]["project"]["name"] == "Restored")

    src, dst = new_space(t, "Source"), new_space(t, "Destination")
    moved = str(uuid.uuid4())
    r = sync(t, 0, [project(moved, src["id"], "To move", ago(60))])
    mrev = r.json["outcomes"][0]["project"]["revision"]
    mark = r.json["next_since"]
    r = sync(t, mark, [project(moved, dst["id"], "To move", iso(now()), mrev)], spaces=[], deleted_spaces=[{"id": src["id"], "deleted_at": iso(now())}])
    expect("move project and delete its old space in one request", r, 200)
    check("project moved, not cascaded", find(r.json["projects"], moved)["space_id"] == dst["id"] and find(r.json["deleted"], moved) is None)
    mark = r.json["next_since"]
    expect("delete the destination space", call("DELETE", f"/v1/spaces/{dst['id']}", token=t), 204)
    r = sync(t, mark)
    check("deleting a space leaves tombstones for its projects", find(r.json["deleted"], moved) is not None)


def concurrency():
    t, t2 = C.s1["access_token"], C.s2["access_token"]
    work = new_space(t, "Concurrent")
    with ThreadPoolExecutor(10) as pool:
        reads = list(pool.map(lambda i: call("GET", "/v1/spaces", token=t if i % 2 else t2), range(20)))
        check("20 parallel reads through the pooler", all(r.status == 200 for r in reads), str(sorted({r.status for r in reads})))
        creates = list(pool.map(lambda i: call("POST", "/v1/spaces", {"name": f"Parallel {i}", "palette": 0, "prompt": ""}, t if i % 2 else t2), range(10)))
        check("10 parallel space creations", all(r.status == 201 for r in creates) and len({r.json["id"] for r in creates}) == 10, str(sorted({r.status for r in creates})))
        racers = list(pool.map(lambda i: sync(t if i % 2 else t2, 0, [project(str(uuid.uuid4()), work["id"], "Shared name", ago(60))]), range(10)))
        ok = all(r.status == 200 for r in racers)
        check("10 parallel syncs answered", ok, str(sorted({r.status for r in racers})))
        if ok:
            outcomes = [r.json["outcomes"][0] for r in racers]
            codes = sorted(o["code"] for o in outcomes)
            check("the race has one winner, the others join it", codes.count("settled") == 1 and codes.count("joined") == 9, str(codes))
            check("all converge on one project", len({o["project"]["id"] for o in outcomes}) == 1)
        distinct = list(pool.map(lambda i: sync(t if i % 2 else t2, 0, [project(str(uuid.uuid4()), work["id"], f"Distinct {i}", ago(60))]), range(10)))
        revs = [r.json["outcomes"][0]["project"]["revision"] for r in distinct if r.status == 200]
        check("10 parallel project creations get distinct revisions", len(revs) == 10 and len(set(revs)) == 10)
    expect("still ready after the burst", call("GET", "/health/ready"), 200)


def push():
    t = C.s2["access_token"]
    if C.push_project == "":
        expect("device registration says push is off", call("PUT", "/v1/devices/me", {"token": "fake"}, t), 503, "push_disabled")
    else:
        info("FCM is configured: skipped registering a fake device token")
    expect("device removal needs a token", call("DELETE", "/v1/devices/me"), 401)
    expect("device removal", call("DELETE", "/v1/devices/me", token=t), 204)


def sse():
    t1, t2 = C.s1["access_token"], C.s2["access_token"]
    expect("stream without a token gives 401", call("GET", "/v1/events"), 401)
    a = Stream(t1)
    check("stream opens", a.status == 200, f"got {a.status}")
    check("stream is text/event-stream", a.content_type.startswith("text/event-stream"), a.content_type)
    first = a.wait(is_data, 10)
    if not check("stream sends the initial event", first is not None):
        raise RuntimeError("no initial event")
    info(f"first SSE event after {first[0] - a.opened:.2f}s")
    rev = revision_of(first)
    b = Stream(C.b["access_token"])
    check("B's stream sends its initial event", b.wait(is_data, 10) is not None)

    samples = []
    for i in range(3):
        start = time.monotonic()
        w = call("POST", "/v1/spaces", {"name": f"Live {i}", "palette": 0, "prompt": ""}, t2)
        event = a.wait(is_data, 10)
        ok = w.status == 201 and event is not None and revision_of(event) > rev
        check(f"edit from another device reaches the stream ({i + 1}/3)", ok)
        if event:
            rev = revision_of(event)
            samples.append((event[0] - start) * 1000)
    if samples:
        info(f"edit to SSE event, write included: {', '.join(f'{s:.0f} ms' for s in samples)}")

    expect("no-op sync", ssync(t2), 200)
    check("no-op sync wakes nobody", a.wait(is_data, 3) is None)
    check("B's stream hears nothing about A", not [x for x in b.drain() if is_data(x)])

    beat = a.wait(is_heartbeat, 32)
    check("heartbeat comes through the proxies", beat is not None)
    second = a.wait(is_heartbeat, 32)
    check("stream still alive after another heartbeat", second is not None)
    info(f"stream open for {time.monotonic() - a.opened:.0f}s through Render and Cloudflare")

    start = time.monotonic()
    expect("logout", call("POST", "/v1/auth/logout", token=t1), 204)
    closed = a.wait(is_closed, 35)
    check("logout closes the stream", closed is not None)
    if closed:
        info(f"stream closed {closed[0] - start:.2f}s after logout")
    expect("logged-out access token gives 401", call("GET", "/v1/users/me", token=t1), 401)
    expect("logged-out refresh token gives 401", call("POST", "/v1/auth/refresh", {"refresh_token": C.s1["refresh_token"]}), 401)
    expect("logout without a token gives 401", call("POST", "/v1/auth/logout"), 401)
    expect("other device stays logged in", call("GET", "/v1/users/me", token=t2), 200)
    a.close()
    b.close()


def password():
    a = C.accounts["A"]
    t = C.s2["access_token"]
    new = secrets.token_urlsafe(24)
    expect("password change with a wrong current password", expensive("POST", "/v1/users/me/password", {"current_password": "definitely-the-wrong-password", "new_password": new}, t), 401)
    expect("password change with a short new password", expensive("POST", "/v1/users/me/password", {"current_password": a["password"], "new_password": "short"}, t), 400)
    expect("password change", expensive("POST", "/v1/users/me/password", {"current_password": a["password"], "new_password": new}, t), 204)
    old = a["password"]
    a["password"] = new
    save_state()
    expect("password change revokes access tokens", call("GET", "/v1/users/me", token=t), 401)
    expect("password change revokes refresh tokens", call("POST", "/v1/auth/refresh", {"refresh_token": C.s2["refresh_token"]}), 401)
    expect("old password no longer works", login(a, password=old), 401, "invalid_credentials")
    r = login(a)
    expect("new password works", r, 200)
    C.s3 = r.json


def deletion():
    a = C.accounts["A"]
    t = C.s3["access_token"]
    old_id = a["id"]
    r = sync(t, 0)
    info(f"before deletion, A holds {len(r.json['spaces']['spaces'])} spaces and {len(r.json['projects'])} projects")
    expect("deletion with a wrong password refused", expensive("POST", "/v1/users/me/delete", {"password": "definitely-the-wrong-password"}, t), 401, "invalid_credentials")
    expect("account untouched after the refusal", call("GET", "/v1/users/me", token=t), 200)
    expect("delete account A", expensive("POST", "/v1/users/me/delete", {"password": a["password"]}, t), 204)
    a["exists"] = False
    save_state()
    expect("deleted account's token gives 401", call("GET", "/v1/users/me", token=t), 401)
    expect("deleted account cannot log in", login(a), 401, "invalid_credentials")
    r = call("GET", "/v1/spaces", token=C.b["access_token"])
    check("B's data survives A's deletion", find(r.json, C.bspace["id"]) is not None)

    r = register(a)
    expect("email and username can be reused", r, 201)
    check("the new account has a new ID", r.json["id"] != old_id)
    r = login(a)
    expect("login to the new account", r, 200)
    t = r.json["access_token"]
    r = sync(t, 0)
    check("the new account inherits nothing", r.json["projects"] == [] and r.json["deleted"] == [] and r.json["spaces"]["spaces"] == [] and r.json["spaces"]["deleted"] == [])
    expect("delete the new account", expensive("POST", "/v1/users/me/delete", {"password": a["password"]}, t), 204)
    a["exists"] = False
    save_state()


def cleanup():
    print("\n## Cleanup", flush=True)
    for tag, acc in C.accounts.items():
        if not acc.get("exists"):
            continue
        r = login(acc)
        d = expensive("POST", "/v1/users/me/delete", {"password": acc["password"]}, r.json["access_token"]) if r.status == 200 else None
        if d is not None and d.status == 204:
            acc["exists"] = False
            save_state()
            print(f"deleted test account {tag}", flush=True)
        else:
            check(f"cleanup of test account {tag}", False, f"login {r.status}, delete {d.status if d is not None else '-'}")
    leftovers = [a["email"] for a in C.accounts.values() if a.get("exists")]
    if leftovers:
        print("LEFTOVER ACCOUNTS (credentials kept in the state file):", leftovers, flush=True)
    else:
        print("no test accounts left", flush=True)
        if os.path.exists(STATE):
            os.remove(STATE)


def main():
    C.run = secrets.token_hex(4)
    C.accounts = {"A": new_account("a"), "B": new_account("b")}
    save_state()
    started = time.monotonic()
    try:
        section("Infrastructure", infra)
        section("Registration and login", accounts)
        section("Profile", profile)
        section("Request validation", validation)
        section("Refresh tokens", refresh)
        section("Spaces and isolation", spaces)
        section("Space sync", space_sync)
        section("Incremental project sync", incremental)
        section("Concurrency through the Neon pooler", concurrency)
        section("Push routes", push)
        section("SSE through Render and Cloudflare", sse)
        section("Password change", password)
        section("Account deletion", deletion)
    finally:
        cleanup()

    failed = [r for r in results if not r[1]]
    print(f"\n## Summary\n{len(results) - len(failed)}/{len(results)} checks passed in {time.monotonic() - started:.0f}s")
    print(f"server errors (5xx): {len(server_errors)}", *server_errors[:20], sep="\n  ")
    print(f"unexpected rate limits: {rate_limited}")
    for name, _, detail in failed:
        print(f"FAILED: {name}  [{detail}]")
    print("\nLatency by route (ms): n, median, max")
    for route, values in sorted(latencies.items(), key=lambda kv: -statistics.median(kv[1])):
        print(f"  {route:<36} {len(values):>3} {statistics.median(values):>7.0f} {max(values):>7.0f}")
    return 1 if failed else 0


if __name__ == "__main__":
    raise SystemExit(main())
