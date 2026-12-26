# Security

## Supported versions

Pallino is in beta: security fixes only go into the latest version of the app (`vX.Y.Z`) and of the server
(`cloud-vX.Y.Z`) published in the [Releases](../../releases). Always update to the latest one.

## Reporting a vulnerability

**Please don't open a public issue.** Use GitHub's private reporting instead: the repository's **Security** tab →
**Report a vulnerability**. Only the maintainer sees the report.

Please include:

- the Pallino version and flavor (`foss` or `play`), your phone and Android version; on the web, the browser and the
  address;
- what an attacker could do, and the steps to reproduce it;
- if it concerns Pallino Cloud, whether it happens with the official server, a self-hosted one, or both.

I'll reply as soon as I can, usually within a week, and keep you updated until the issue is fixed. Once the fix is
released, I can credit you in the CHANGELOG if you like.

## Scope

- the Android app in this repository: data on the phone, backups and exports, `.pallino` files, stored tokens and keys
  (encrypted with the Android Keystore), permissions, links and intents;
- Pallino Web (`web/`): data in the browser, the service worker, what a note or a shared space can make a page do;
- the Pallino Cloud server (`cloud/`): accounts, sessions and API keys, who can read or change a space, the images it
  runs from and its Compose files;
- the sync protocol between them.

Vulnerabilities in third-party libraries should also be reported to their projects.
