#!/usr/bin/env python3
"""A second device on a Pallino Cloud account, through the API: what "another phone" does to the app under test.

It makes its own throwaway account and keeps it in a mode-600 file outside the repository, with its password and tokens,
which it never prints (except `field`, to type them into the app). $PALLINO_SERVER is the server, by default the public one.

  second_device.py register                    a new account on @example.invalid
  second_device.py field email|password        to sign in with on the device: device.py type "$(second_device.py field email)"
  second_device.py state                       the account as the server has it: spaces, projects, tombstones
  second_device.py space-add NAME | space-rename ID NAME | space-prompt ID TEXT | space-del ID
  second_device.py project-add SPACE NAME | project-bulk SPACE COUNT | project-rename ID NAME | project-del ID
  second_device.py password-change             ends every session of the account, the app's too
  second_device.py exists                      whether the account can still sign in
  second_device.py delete-account              the end of a check: it takes everything on the server with it
"""
import json
import os
import secrets
import sys
import urllib.error
import urllib.request
import uuid
from datetime import datetime, timedelta, timezone

BASE = os.environ.get("PALLINO_SERVER", "https://pallino-cloud.onrender.com").rstrip("/")
UA = "pallino-device-test/1"
STATE = os.path.expanduser("~/.cache/pallino-test/second_device.json")


def load():
    return json.load(open(STATE)) if os.path.exists(STATE) else {}


def save(state):
    os.makedirs(os.path.dirname(STATE), mode=0o700, exist_ok=True)
    with open(os.open(STATE, os.O_WRONLY | os.O_CREAT | os.O_TRUNC, 0o600), "w") as f:
        json.dump(state, f)


def now():
    return datetime.now(timezone.utc).isoformat().replace("+00:00", "Z")


def call(method, path, body=None, token=None):
    data = json.dumps(body).encode() if body is not None else None
    headers = {"User-Agent": UA, "Accept": "application/json"}
    if data is not None:
        headers["Content-Type"] = "application/json"
    if token:
        headers["Authorization"] = "Bearer " + token
    req = urllib.request.Request(BASE + path, data=data, method=method, headers=headers)
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            raw, status = r.read(), r.status
    except urllib.error.HTTPError as e:
        raw, status = e.read(), e.code
    return status, (json.loads(raw) if raw else None)


def login(state):
    status, body = call("POST", "/v1/auth/login", {"email": state["email"], "password": state["password"]})
    if status != 200:
        sys.exit(f"login failed: {status} {body}")
    state["access"], state["refresh"], state["user_id"] = body["access_token"], body["refresh_token"], body["user"]["id"]
    save(state)
    return state


def authed(state, method, path, body=None):
    status, out = call(method, path, body, state.get("access"))
    if status == 401:
        status2, tokens = call("POST", "/v1/auth/refresh", {"refresh_token": state.get("refresh", "x")})
        if status2 == 200:
            state["access"], state["refresh"] = tokens["access_token"], tokens["refresh_token"]
        else:
            login(state)
        save(state)
        status, out = call(method, path, body, state["access"])
    return status, out


def pull(state):
    """Whole account state as this device sees it, from the first page on."""
    since, projects, deleted = 0, {}, {}
    while True:
        status, d = authed(state, "POST", "/v1/sync", {"since": since, "projects": [], "deleted": []})
        if status != 200:
            sys.exit(f"sync failed: {status} {d}")
        for p in d["projects"]:
            projects[p["id"]] = p
            deleted.pop(p["id"], None)
        for x in d["deleted"]:
            deleted[x["id"]] = x
            projects.pop(x["id"], None)
        since = d["next_since"]
        if not d["more"]:
            return d, projects, deleted


def main():
    cmd = sys.argv[1]
    state = load()
    if cmd == "register":
        if state.get("exists"):
            sys.exit(f"already registered: {state['email']}")
        run = secrets.token_hex(4)
        state = {"email": f"pallino-device-{run}@example.invalid", "username": f"device_{run}", "password": secrets.token_urlsafe(24), "exists": False}
        status, body = call("POST", "/v1/auth/register", {"email": state["email"], "username": state["username"], "first_name": "Device", "last_name": "Test", "password": state["password"]})
        if status != 201:
            sys.exit(f"register failed: {status} {body}")
        state["exists"] = True
        save(state)
        login(state)
        print("registered", state["email"])
    elif cmd == "state":
        d, projects, deleted = pull(state)
        print(f"revision={d['revision']}")
        print("spaces:")
        for s in sorted(d["spaces"]["spaces"], key=lambda x: x["name"]):
            print(f"  {s['id']}  v{s['version']}  {s['name']!r}  palette={s['palette']}  prompt={s['prompt']!r}  updated={s['updated_at']}")
        print(f"space tombstones: {[x['id'] for x in d['spaces']['deleted']]}")
        print("projects:")
        for p in sorted(projects.values(), key=lambda x: x["name"]):
            print(f"  {p['id']}  r{p['revision']}  {p['name']!r}  space={p['space_id']}")
        print(f"project tombstones: {list(deleted)}")
    elif cmd == "space-add":
        status, s = authed(state, "POST", "/v1/spaces", {"name": sys.argv[2], "palette": 2, "prompt": ""})
        print(status, s["id"] if status == 201 else s)
    elif cmd == "space-rename":
        status, s = authed(state, "GET", f"/v1/spaces/{sys.argv[2]}")
        if status != 200:
            sys.exit(f"get failed: {status} {s}")
        status, s = authed(state, "PATCH", f"/v1/spaces/{sys.argv[2]}", {"name": sys.argv[3], "palette": s["palette"], "prompt": s["prompt"], "version": s["version"]})
        print(status, s.get("name") if status == 200 else s)
    elif cmd == "space-prompt":
        status, s = authed(state, "GET", f"/v1/spaces/{sys.argv[2]}")
        status, s = authed(state, "PATCH", f"/v1/spaces/{sys.argv[2]}", {"name": s["name"], "palette": s["palette"], "prompt": sys.argv[3], "version": s["version"]})
        print(status, s.get("prompt") if status == 200 else s)
    elif cmd == "space-del":
        status, out = authed(state, "DELETE", f"/v1/spaces/{sys.argv[2]}")
        print(status, out or "")
    elif cmd == "project-add":
        pid = str(uuid.uuid4())
        status, d = authed(state, "POST", "/v1/sync", {"since": 0, "projects": [{"id": pid, "space_id": sys.argv[2], "name": sys.argv[3], "updated_at": now(), "base_revision": 0}], "deleted": []})
        print(status, d["outcomes"][0]["code"], d["outcomes"][0].get("project", {}).get("id") if status == 200 else d)
    elif cmd == "project-bulk":
        space, total, done = sys.argv[2], int(sys.argv[3]), 0
        while done < total:
            size = min(200, total - done)
            batch = [{"id": str(uuid.uuid4()), "space_id": space, "name": f"Bulk {done + i:04d}", "updated_at": now(), "base_revision": 0} for i in range(size)]
            status, d = authed(state, "POST", "/v1/sync", {"since": 0, "projects": batch, "deleted": []})
            if status != 200:
                sys.exit(f"bulk failed: {status} {d}")
            done += size
        print("created", done)
    elif cmd == "project-rename":
        _, projects, _ = pull(state)
        p = projects[sys.argv[2]]
        status, d = authed(state, "POST", "/v1/sync", {"since": 0, "projects": [{"id": p["id"], "space_id": p["space_id"], "name": sys.argv[3], "updated_at": now(), "base_revision": p["revision"]}], "deleted": []})
        print(status, d["outcomes"][0]["code"], d["outcomes"][0].get("project", {}).get("name"))
    elif cmd == "project-del":
        _, projects, _ = pull(state)
        p = projects[sys.argv[2]]
        status, d = authed(state, "POST", "/v1/sync", {"since": 0, "projects": [], "deleted": [{"id": p["id"], "deleted_at": now(), "base_revision": p["revision"]}]})
        print(status, d["outcomes"][0]["code"])
    elif cmd == "password-change":
        new = secrets.token_urlsafe(24)
        status, out = authed(state, "POST", "/v1/users/me/password", {"current_password": state["password"], "new_password": new})
        if status != 204:
            sys.exit(f"password change failed: {status} {out}")
        state["password"] = new
        state.pop("access", None)
        state.pop("refresh", None)
        save(state)
        print("password changed")
    elif cmd == "field":
        # only to be typed into the app: this is a throwaway test account
        print(state[sys.argv[2]], end="")
    elif cmd == "exists":
        status, body = call("POST", "/v1/auth/login", {"email": state["email"], "password": state["password"]})
        print("account exists" if status == 200 else f"account gone ({status} {body['error']['code']})")
    elif cmd == "delete-account":
        status, out = authed(state, "POST", "/v1/users/me/delete", {"password": state["password"]})
        if status == 204:
            os.remove(STATE)
        print(status, out or "")
    else:
        sys.exit(__doc__)


if __name__ == "__main__":
    main()
