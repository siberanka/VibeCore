# Security policy

VibeCore is under active development; 0.1.0 is the first release candidate. Fixes go into the latest version and no production support guarantee is offered.

## Reporting a vulnerability

Report suspected vulnerabilities privately to **siberanka** through [GitHub private vulnerability reporting](https://github.com/siberanka/VibeCore/security/advisories/new) or a [confidential issue on GitLab](https://gitlab.com/siberanka/vibecore/-/issues/new?issue[confidential]=true). Do not post exploit details, credentials, player records or server backups in public issues.

Include the affected version, exact Paper build and Java version, the relevant configuration with secrets removed, a minimal reproduction using dummy data and the observed security impact. Local evidence is sufficient; do not test against other operators' servers.

## Operator guidance

Administrative commands require the `vibecore.admin.*` permissions, which default to operators. Grant them only to trusted staff. The built-in pack host is off by default. Public servers should prefer an external host for the pack (`pack.url`) or a reverse proxy with connection limits in front of the built-in host: it bounds resource use, but cannot tell clients apart before their request arrives, so a connection flood can keep players from downloading. When you enable it, prefer a TLS proxy and open only its port. Treat resource packs, menu files and other configuration you download from others as untrusted: read what they run (`emit: command`, `link`, `connect`) before enabling them. The planned editor and remote media features must complete their authentication, authorization, file access and resource limit reviews before they are enabled.
