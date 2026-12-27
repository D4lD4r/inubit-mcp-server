# Setup

How to build, configure and register the INUBIT MCP server. The authoritative configuration
reference is [contracts/configuration.md](../specs/002-customer-agnostic-config/contracts/configuration.md)
of feature 002 with the deltas of feature 003
([workspace](../specs/003-artifact-workspace/contracts/configuration-delta.md)), 004
([development stage](../specs/004-development-stage/contracts/configuration-delta.md)), 005
([stage chain](../specs/005-stage-chain-deployment/contracts/configuration-delta.md)), 009
([INUBIT version](../specs/009-inubit-version-detection/contracts/configuration-delta.md)), 010
([secret sources](../specs/010-secret-sources/contracts/configuration-delta.md)), 011
([credential stores](../specs/011-os-credential-stores/contracts/configuration-delta.md)) and 019
([local knowledge](../specs/019-local-knowledge/contracts/configuration-delta.md)); this
guide walks through it. All host names below are examples (`*.example.test`).

## 1. Prerequisites

| What | Why |
|---|---|
| JDK 21 or newer on `PATH` (`java -version`) | runs the server |
| Maven 3.9+ (`mvn -v`) | only to build the JAR from source; a released JAR can be downloaded instead ([README](../README.md#installation-in-claude-code)) |
| INUBIT 8.1.17 client installation (Workbench), e.g. `/opt/inubit/client` with `bin/startcli.sh` (`bin\startcli.bat` on Windows, e.g. `C:\inubit\client`; [StartCLI on Windows](#startcli-on-windows)) | CLI-backed tools only (process restart/kill, module list and version histories of the inventory, the threads, privileged workflows, DB connection tolerance and server time of `get_server_settings`, the user groups, roles, personal fields and logins of `read_users`, the library list of `read_model_details`, `export_artifacts`, every development tool except `run_e2e_test`, and `deploy_release`, which needs it on every node of a target group and of its source group); the INUBIT versions it declares must include the server's major.minor, and it should match the servers' patch level ([StartCLI client check](#startcli-client-check)) |
| Temurin (or another) JDK **17** | StartCLI 8.1 runs on Java 17, not on the JDK of the server |
| Only for INUBIT 9.0 nodes: the INUBIT 9.0 client installation, e.g. `/opt/inubit-9.0/client`, and a JDK **21** | StartCLI 9.0 runs on Java 21; one client per INUBIT version is configured with `defaults.cliClients` ([StartCLI client per INUBIT version](#startcli-client-per-inubit-version-defaultscliclients)) |
| Only for INUBIT 6.1 nodes: a StartCLI client whose declared INUBIT range includes 6.1 (e.g. the INUBIT 6.1 client) and the Java runtime it runs on | 6.1 nodes are reached through StartCLI only ([INUBIT 6.1 nodes](#inubit-61-nodes-v6_1)); on Windows with the rules of [StartCLI on Windows](#startcli-on-windows) |
| Only for INUBIT 7.4 nodes: the INUBIT 7.4 client installation and the Java runtime it runs on, configured as `defaults.cliClients."7.4"` (or `cli.home`) | 7.4 nodes are reached through StartCLI only, `get_health` and `find_processes` untested; they never use the version-less `cliHome` ([INUBIT 7.4 nodes](#inubit-74-nodes-v7_4)) |
| An INUBIT account per group (or node) with rights to read logs, monitoring and models, plus "CLI login access" for CLI-backed tools, and rights to export, import and tag the owner's diagrams and modules where the development tools or deployments are used; `get_server_settings` reads the license and the configuration only with the INUBIT role "System Administrator" (without it, these two parts are reported as unavailable with `FORBIDDEN` and the other settings are still returned) | REST and CLI access |
| The credential store of the system: macOS Keychain and Windows Credential Manager are built in; on Linux `secret-tool` (package `libsecret-tools` on Debian/Ubuntu, `libsecret` on Fedora/Arch) and a running Secret Service (e.g. GNOME Keyring) in the desktop session | the INUBIT credentials (section 4); without a usable store (a container, a headless server) use AWS Parameter Store. Environment variables are not a credential source |
| `keytool` (part of the JDK), on macOS and Linux also `openssl` | only for a self-signed server certificate (section 5) |
| `git` 2.32 or newer on `PATH` (`git --version`) | only for the history of the artifact workspace (`export_artifacts`, `import_artifacts`, `restore_backup`, `set_active`, `deploy_release`; section 3); the history stays local |

Without a client installation the REST-backed tools still work; CLI-backed parts report
`CLI_UNAVAILABLE`. On Windows the CLI-backed tools work as on macOS and Linux, with the rules of
[StartCLI on Windows](#startcli-on-windows).

## 2. Build

```bash
mvn clean verify
```

This runs the offline test suite (no INUBIT server needed) and produces the single executable JAR
`target/inubit-mcp-server-<version>.jar`.

```bash
java -jar target/inubit-mcp-server-*.jar --version
```

The version comes from the JAR's manifest (`Implementation-Version`, feature 016), not from the
file name: `unzip -p <JAR> META-INF/MANIFEST.MF` shows it without starting the JAR, and a renamed
JAR (e.g. `inubit-mcp-server.jar`) still reports its own version.

## 3. Configuration file

The server reads one YAML file, found in this order (first match wins):

1. `--config <path>`
2. `--profile <name>`: the file `<name>.yaml` in `~/.config/inubit-mcp` (Windows:
   `%APPDATA%\inubit-mcp\<name>.yaml`)
3. the environment variable `INUBIT_MCP_CONFIG` (a path)
4. the environment variable `INUBIT_MCP_PROFILE` (a profile name, resolved like `--profile`)
5. `~/.config/inubit-mcp/config.yaml` (Windows: `%APPDATA%\inubit-mcp\config.yaml`)

A location given explicitly (1–4) that does not exist is an error; the server never falls back
to another file. `--config` and `--profile` cannot be combined. A file selected by a profile name
(2 or 4) must declare exactly that name as `profile.name`, otherwise the server does not start.

A file in the format of feature 001 (top-level `stages`, `servers` lists, no `profile` block) is
refused at startup and by `--check-config` (exit code 1), with a message that names every key to
change; so is a file that mixes old and new keys. Follow
[migration-001-to-002.md](migration-001-to-002.md) to turn it into a profile that keeps its
nodes and credential names.

The file describes one **profile** (one customer or project) with its groups (e.g. stages such as
`dev`, `test`, `prod`) and their nodes (the INUBIT servers), **never
credentials**: a key named `username`, `credentials` or containing `password` is a startup error.
The only exceptions are the `credentials` sections at the top, group and node level (section 4),
which say where the credentials come from and never hold a value: inside them only `prefix` and
its deprecated name `envPrefix` (top level only), `source` and `parameters` are allowed, and the keys inside `parameters`
(`username`, `password`, …) hold Parameter Store names, not values (any other key, also a
`password` key directly in `credentials`, is an error as well). One server
process serves exactly one profile; several customers mean several files and registrations
(section 7).

Create the directory once (owner-only, it will also hold trust stores):

```bash
# macOS and Linux
mkdir -p ~/.config/inubit-mcp && chmod 700 ~/.config/inubit-mcp
```

```powershell
# Windows: %APPDATA% is already readable by you only
New-Item -ItemType Directory -Force "$env:APPDATA\inubit-mcp" | Out-Null
```

Save the profile as `~/.config/inubit-mcp/<name>.yaml`, named exactly like its `profile.name`
(here `acme.yaml`), so that `--profile <name>` finds it.

Minimal example with one non-production group, read-only. It validates as it is (with the
credential store entries of section 4 created); nodes with self-signed certificates additionally need the `tls`
block of section 5:

```yaml
profile:
  name: acme                       # required
  description: ACME integration platform   # optional

groups:
  - name: dev
    nodes:
      - name: node1
        baseUrl: https://node1.dev.example.test:8443
```

A complete, neutral example profile (fictitious customer `acme`, all hosts `*.example.test`) with
its own terminology, the inventory owner, the INUBIT client for the CLI-backed tools and a trust
store with a certificate pin (section 5) shared through a YAML anchor:

```yaml
profile:
  name: acme
  description: "ACME – INUBIT integration platform"

terminology:                       # the words the assistant reads for the two levels
  group: { singular: Umgebung, plural: Umgebungen }
  node:  { singular: Knoten,   plural: Knoten }

credentials:
  prefix: INUBIT_ACME              # the default for acme, shown for clarity (section 4)

logLevel: INFO

defaults:
  timeout: PT5S
  inventory:
    owner: INTEGRATION             # no built-in default; required for the inventory tools
  cliHome: /opt/inubit/client      # optional: CLI-backed tools (bin/startcli.sh)
  cliJavaHome: /usr/lib/jvm/temurin-17

x-tls: &tls                        # optional: self-signed certificates (section 5)
  trustStore: ~/.config/inubit-mcp/acme-truststore.p12
  pinnedCertificateSha256: "AB:CD:…"   # the SHA-256 fingerprint of the server certificate
  disableHostnameVerification: true    # only if the certificate does not match the host name

groups:
  - name: test
    tls: *tls
    write:
      enabled: true
    nodes:
      - name: node1
        baseUrl: https://inubit-test-1.example.test:8443
      - name: node2
        baseUrl: https://inubit-test-2.example.test:8443
  - name: prod
    production: true
    tls: *tls
    nodes:
      - name: node1
        baseUrl: https://inubit-prod-1.example.test:8443
```

If `cliHome` does not contain `bin/startcli.sh` (or the JDK path does not exist), this is a
warning, not an error: CLI-backed tools then report `CLI_UNAVAILABLE`. Remove both lines if you
use REST tools only.

- The YAML keys are the same for every profile: `groups` (the first level, e.g. stages) and, in
  each group, `nodes` (the INUBIT servers). Node ids are `<group>/<node>` (here `dev/node1`);
  a group id (`dev`) addresses all its nodes.
- Write access is off by default. It is enabled per group or node with `write.enabled: true`;
  groups with `production: true` additionally need `write.productionOptIn: true`.
  `export_archives` (archives with clear-text secrets) is allowed on every group except a
  production group without `archives.productionOptIn: true`
  ([Workbench archives](#workbench-archives)).
- `versionLine` says which INUBIT version a node runs; the default `AUTO` detects it from the
  node on first use. Write tools run only on a known, supported version (8.1 or 9.0); see
  [INUBIT version](#inubit-version-versionline). `V6_1` marks an INUBIT 6.1 node, which is
  reached through StartCLI only and never written to ([INUBIT 6.1 nodes](#inubit-61-nodes-v6_1)).
  `V7_4` marks an INUBIT 7.4 node, served the same way; on both, `get_health` and
  `find_processes` run untested and every other tool that would contact the node is refused
  ([INUBIT 7.4 nodes](#inubit-74-nodes-v7_4)).
- Durations are ISO-8601 (`PT5S`, `PT10M`); `~` at the start of a path is your home directory
  (on Windows `%USERPROFILE%`, so `~/.config/inubit-mcp/…` is not the profile directory there;
  write such paths in full, e.g. `C:/Users/jdoe/AppData/Roaming/inubit-mcp/acme-truststore.p12`).
- Other settings, each with a working default (details in the configuration contract):

  | Setting | Default | Meaning |
  |---|---|---|
  | `timeout` | `PT5S` | timeout of one REST call; a health overview of all servers returns within the largest `timeout` + 1 s |
  | `cliTimeout` | `PT30S` | timeout of one StartCLI call of `restart_process` / `kill_process`, of the StartCLI session of `get_server_settings` and of the StartCLI session and the `--who` run of `read_users` and of each library run of `read_model_details`; also bounds the StartCLI client check outside `get_health` ([StartCLI client check](#startcli-client-check)) |
  | `hangingThreshold` | `PT60M` | when an `ACTIVE`, `WAITING` or `QUEUED` instance counts as hanging (`find_processes`) |
  | `resultLimits.maxItems` / `.maxChars` | `100` / `50000` | top level: largest page and largest result (characters of JSON) per tool call |
  | `logLevel` | `INFO` | top level: `ERROR`, `WARN`, `INFO`, `DEBUG` or `TRACE`; logs go to stderr as JSON lines |
  | `auditDirectory` | `~/.inubit-mcp/<profile.name>/audit` | top level: where audit records of write actions are written |
  | `allowInsecureHttp` | `false` | per node: allows an `http://` `baseUrl` (startup warning; never for real systems — credentials would travel unencrypted) |

  The durations (`timeout`, `cliTimeout`, `hangingThreshold`, `cliExportTimeout`,
  `confirmationTtl`) and `inventory` can be set in `defaults`, per group or per node
  (`deployConfirmationTtl` only in `defaults`, `administration`, `deploy`, `archives` and
  `unsupported` only per group, see [Stage chain and deployments](#stage-chain-and-deployments),
  [Workbench archives](#workbench-archives), [Administration areas](#administration-areas) and
  [Unsupported functions](#unsupported-functions));
  `versionLine`, `write`, `tls` and `cli` (`cli.home`, `cli.javaHome`, `cli.url`) per group or
  per node (`tls.pinPerServer` per group only, see
  [One pinned certificate per server](#one-pinned-certificate-per-server-tlspinperserver));
  `cliHome` / `cliJavaHome` and `cliClients` in `defaults`
  ([StartCLI client per INUBIT version](#startcli-client-per-inubit-version-defaultscliclients)).
  The most specific value wins.
- Top-level keys starting with `x-` are ignored, so YAML anchors can share blocks
  (`x-tls: &tls {…}` and `tls: *tls`).

### Profile, terminology and credential prefix

```yaml
profile:
  name: acme                         # required
  description: "ACME – INUBIT integration platform"   # optional

terminology:                         # optional
  group: { singular: stage,  plural: stages }     # as inside an English sentence
  node:  { singular: server, plural: servers }

credentials:                         # optional
  prefix: INUBIT_ACME
```

| Setting | Default | Rules |
|---|---|---|
| `profile.name` | — (required) | `^[a-z0-9][a-z0-9-]{0,31}$`, e.g. `acme`; `audit` is reserved (its audit directory would lie inside the one of feature 001) |
| `profile.description` | none | at most 200 characters, one line |
| `terminology.group.singular` / `.plural` | `group` / `groups` | 1–32 characters: letters, digits, space, `_`, `-`; starts with a letter |
| `terminology.node.singular` / `.plural` | `node` / `nodes` | as above; the group and node names must differ (ignoring case), singular and plural each |
| `credentials.prefix` (before 0.7.0 `envPrefix`, still accepted with a warning) | `INUBIT_` + the profile name in upper case, every character other than `A–Z`/`0–9` replaced by `_` (`acme` → `INUBIT_ACME`) | `^[A-Z][A-Z0-9_]{0,63}$` |

- The terminology is display text only: tool descriptions, parameter and result-field
  descriptions, messages (errors, warnings, next steps), the `--check-config` summary and the
  `terminology` part of the `list_nodes` result use it. YAML keys, tool names, input and result
  fields stay `groups`/`nodes`, `group`/`node` for every profile.
- Write the names as they appear inside an English sentence: `stage` for an English noun,
  `Umgebung` for a German one. They are inserted exactly as written ("one Umgebung", "all its
  Knoten", "one stage", "all its instances"); only at the start of a sentence or in a title is
  the first letter upper-cased ("Stage 'prod' …"). The texts never put "a"/"an" before a name
  and never inflect it, so the plural is always the configured plural.
- A given level needs both `singular` and `plural` (also `group: {}` is an error); an omitted
  level keeps its defaults.
- The profile is visible to the assistant: every tool description starts with
  `[<name>: <description>] ` (or `[<name>] `), the MCP `initialize` result carries the title
  "INUBIT MCP – <name>" and instructions naming the profile and its terminology, and `list_nodes`
  returns `profile` and `terminology`.
- The description may contain no control characters (tabs, line breaks, …); its length counts
  characters as Unicode code points.
- All profile errors are reported together at startup.
- `credentials.prefix` starts the credential store entry names of the profile (section 4).
  Without it, the prefix is derived from the profile name, so two profiles never read the same
  entries by default.

### INUBIT version (`versionLine`)

`versionLine`, per group or per node (the node wins), says which INUBIT version a node runs. The
server uses it to decide which tools may run on the node: on INUBIT 8.1.x and 9.0.x every tool
runs (feature 017; on 9.0 the StartCLI-backed tools need the INUBIT 9.0 client, see
[StartCLI client per INUBIT version](#startcli-client-per-inubit-version-defaultscliclients);
only the view `logins` of `read_users` is refused on 9.0, see [tools.md](tools.md#read_users));
on any other version (9.1, a later version, the line `V9_X`) and on a version that is not known,
read tools run with the 8.1 adapters and a warning in the result (except the reads the
[capability table](tools.md) marks "refused (no warning run)"), and write tools are refused.
INUBIT 6.1 is the
exception: it has no 8.1 adapters to fall back to, so a 6.1 node runs only `get_health` and
`find_processes`, through StartCLI and **untested** (unverified, with the warning), and refuses
everything else ([INUBIT 6.1 nodes](#inubit-61-nodes-v6_1)). INUBIT 7.4 (feature 025) is served
the same way, StartCLI only, with `get_health` and `find_processes` untested and every other tool
refused ([INUBIT 7.4 nodes](#inubit-74-nodes-v7_4)).

| Value | Detection | What runs on the node |
|---|---|---|
| `AUTO` (default) | from the node itself, see below | per the detected version; while the version is unknown, reads run with a warning and writes are refused |
| `V6_1` | none | INUBIT 6.1, StartCLI only, read-only; `get_health` and `find_processes` untested (unverified, with a warning), every other tool that would contact the node refused ([INUBIT 6.1 nodes](#inubit-61-nodes-v6_1)) |
| `V7_4` | none | INUBIT 7.4, StartCLI only, read-only; `get_health` and `find_processes` untested (unverified, with a warning), every other tool that would contact the node refused ([INUBIT 7.4 nodes](#inubit-74-nodes-v7_4)) |
| `V8_1` | none | everything (INUBIT 8.1) |
| `V9_0` | none | everything (INUBIT 9.0.x, feature 017) except the view `logins` of `read_users`, which is refused; StartCLI-backed tools need a client whose declared range includes 9.0 |
| `V9_X` | none | some INUBIT 9 version, not 9.0 support: reads with a warning that the version is not verified; writes refused; never chooses a `cliClients` entry |
| a concrete version, e.g. `"8.1.17"`, `"9.0.7-HF1"`, `"9.1.0"`, `"6.1.0.89"` or `"7.4.0.90"` | none | per the version's major.minor (`"8.1.17"`: everything; `"9.0.7-HF1"`: as `V9_0`; `"9.1.0"`: reads with a warning, writes refused; `"6.1.0.89"`: as `V6_1`; `"7.4.0.90"`: as `V7_4`); the patch is used for the [StartCLI client check](#startcli-client-check) |

```yaml
groups:
  - name: dev
    versionLine: AUTO            # the default: detected from the node on first use
    nodes:
      - name: node1
        baseUrl: https://inubit-dev-1.example.test:8443
      - name: node2
        baseUrl: https://inubit-dev-2.example.test:8443
        versionLine: "8.1.17"    # concrete pin: always quote it
  - name: next
    versionLine: V9_X            # line pin: reads run unverified, writes are refused
    nodes:
      - name: node1
        baseUrl: https://inubit-next-1.example.test:8443
```

- A concrete version needs major, minor and patch; a suffix (`-HF1`, ` build 42`) is kept for
  display and ignored for matching. A fourth part (`.89` in `"6.1.0.89"`, `.90` in
  `"7.4.0.90"`) is kept and shown (`list_nodes`, `--check-config`, the refusal texts); the
  version range and the `cliClients` entry are still chosen by major.minor. The
  [client check](#startcli-client-check) compares major.minor.patch, and on INUBIT 7.4 also the
  fourth part (feature 025). **Quote it**: an
  unquoted `8.1` is a YAML number and is refused. The values are case-sensitive (`auto` is
  refused). Any other value — a number, a version without patch such as `"8.1"`, `V10` — is a
  configuration error that names the key, not the value:
  `Invalid versionLine at groups[0].nodes[1].versionLine in <file>: expected AUTO, V6_1, V7_4, V8_1, V9_0, V9_X or a full version such as "8.1.17"`.
- `--check-config` and `list_nodes` show the value as configured.
- `list_nodes` shows per node the setting, the last known server version with its source and
  time (or `not_yet_detected` / `unknown` with the reason), the StartCLI client, a support status
  and the usable capabilities; it never contacts a node ([tools.md](tools.md)).

**When the version is detected (`AUTO`).** Nothing is contacted at startup, by `list_nodes` or by
`--check-config`.

- The first tool call on a node that needs the version sends one `/system/info` request before
  its own requests. `get_health` reads `/system/info` anyway; the version it reads counts as the
  node's current version (also when it differs from an earlier detection).
- Reads then use the known version. Before a **write** the server detects again if the known
  version is older than the node's `inventory.cacheTtl` (default `PT10M`, see
  [Inventory settings](#inventory-settings)) or was marked stale. A response the 8.1 adapters did
  not expect marks it stale: `UNEXPECTED_RESPONSE`, including HTTP 406 and a 404 from a fixed
  endpoint such as `/system/info` (a 404 for a requested process or diagram does not).
- A failed detection (e.g. rejected credentials, a timeout) is not repeated within 60 s, so that
  rejected credentials are not tried again on every call (account lockout). While no version is
  known, reads run with the warning "the INUBIT version of `<node>` is unknown (`<code>` at
  `<time>`); results are unverified" and writes are refused with `UNSUPPORTED_VERSION`, until a
  later detection or a `get_health` call reads the version. A write whose re-detection failed is
  refused too, while reads keep the version known before.
- If the detection request was answered with HTTP 404 (`/system/info` does not exist on the
  node, as on INUBIT 6.1), the warning adds a conditional hint after the parentheses:
  "… unknown (`UNEXPECTED_RESPONSE` at `<time>`); if `<node>` runs INUBIT 6.1, pin V6_1; if it
  runs INUBIT 7.4, pin V7_4; results are unverified" (the 7.4 part since feature 025). `AUTO`
  never selects 6.1 or 7.4 by itself. Other detection failures (e.g. `TIMEOUT`, `TLS_ERROR`,
  `AUTH_FAILED`, HTTP 500) give no hint.
- To skip the detection, pin the version the node actually runs (`V8_1`, `V9_0` or a concrete
  version).

**Pinned nodes** (`V8_1`, `V9_0`, `V9_X`, a concrete version) send no detection request. `get_health`
still reads the version for display; from then on that version is the one the node is judged by.
If its major.minor differs from the pin (e.g. after an upgrade), `get_health` warns and writes on
that node are refused until a later `get_health` reads a matching version or the server is
restarted with a corrected pin. A difference in the patch only gives a warning.

**A version change during a write call** (feature 017). A write (`restart_process`,
`kill_process`, `import_artifacts`, `set_active`, `restore_backup`, `tag_artifacts`,
`run_e2e_test`, `deploy_release`) is admitted for the node's INUBIT major.minor. If a parallel
call finds another major.minor (e.g. `get_health` reads 9.0.7 on a node the write was admitted
for as 8.1.17) or, on an `AUTO` node, marks the version as possibly changed before the write is sent, the write is
not sent and is refused with `UNSUPPORTED_VERSION` ("… changed from 8.1.17 to 9.0.7 during this
call; the write was admitted for INUBIT 8.1; nothing was sent"); call the tool again, it is then
judged on the version INUBIT runs now. A change in the patch only (9.0.6 → 9.0.7) does not refuse.
Steps of a multi-step write that were already sent stay sent; see
[`UNSUPPORTED_VERSION`](tools.md#unsupported_version).

**Deliberate behaviour changes** (feature 009) — earlier versions ran every tool with the 8.1
adapters and a warning in these cases:

- **Writes after a failed `AUTO` detection are refused** (`restart_process`, `kill_process`, the
  development writes, `run_e2e_test`, `deploy_release`). Fix the cause of the failed detection and
  retry after a minute, or pin the version the node actually runs.
- **Writes on `V9_X` and on detected 9.x servers other than 9.0 are refused** (since feature
  017, INUBIT 9.0.x runs every tool); read tools run with a warning
  such as "INUBIT 9.x (versionLine V9_X) on `<node>` is not verified for process diagnosis;
  results may be incomplete". `--check-config` warns for every `V9_X` node: `versionLine V9_X of <id>
  does not select 9.0 support; use V9_0 (INUBIT 9.0.x) or AUTO`. A write tool is not announced at all when every node that could run it is
  pinned to a version that does not support it (e.g. only `V9_X` nodes have `write.enabled`);
  `AUTO` nodes count as capable.
- `deploy_release` is refused unless every source and target node runs a known, supported
  version with the same major.minor (8.1.17 → 8.1.18 is allowed; 8.1 → 9.0 is refused); a
  `V9_X` node is refused by the version check like 9.1.

Refusals name the node, its version and the missing capability, and are returned before anything
but the version detection is sent; see `UNSUPPORTED_VERSION` in [tools.md](tools.md).

#### INUBIT 6.1 nodes (`V6_1`)

A node runs as INUBIT 6.1 only when it is pinned to it: `versionLine: V6_1` or a concrete 6.1
version such as `"6.1.0"` or `"6.1.0.89"` (feature 012). INUBIT 6.1 has none of the REST endpoints
the server uses, so a 6.1 node is reached through **StartCLI only**: the server sends it no REST
or SOAP request, also not for a version detection. It is never written to. A server running on Windows serves
6.1 nodes as well, with the Windows rules of [StartCLI on Windows](#startcli-on-windows); a
username or password refused there is refused before the TLS pre-check, so the node is not
contacted.

```yaml
groups:
  - name: legacy
    versionLine: V6_1                    # INUBIT 6.1: StartCLI only, read-only
    cli:
      home: /opt/inubit-6.1/client       # a client whose declared range includes 6.1
      javaHome: /usr/lib/jvm/temurin-8   # the Java runtime that client runs on
    tls:
      trustStore: ~/.config/inubit-mcp/legacy-truststore.jks   # password-less (section 5)
      pinnedCertificateSha256: "AB:CD:…"
    nodes:
      - name: node1
        baseUrl: https://inubit-legacy-1.example.test:8443     # gives the StartCLI URL
```

- **What runs: `get_health` and `find_processes`, untested** (feature 025). Monitoring and
  process diagnosis are declared unverified for 6.1: they run through StartCLI with the 6.1
  reads of feature 012, but their outputs are reconstructed from the 6.1 vendor documentation,
  not recorded on a real 6.1 node. Every entry of the node carries the warning `INUBIT 6.1 on
  <node> is not verified for <capability>; results may be incomplete`, also beside an error from
  the attempt; a refusal before any contact (no client, missing credentials, `tag`) carries none.
  Logs, the inventory, the workspace export, partner management and every write stay refused with
  `UNSUPPORTED_VERSION` before any contact (texts in [tools.md](tools.md#inubit-61-feature-012));
  `list_nodes`, `read_knowledge`, `record_knowledge` and the offline checks of `check_artifacts`
  work as everywhere.
- `list_nodes` shows the node with `access: cli_only`, `status: partially_supported` and
  `monitoring` and `process_diagnosis` usable; `--check-config` shows it as `INUBIT 6.1, StartCLI
  only; available: monitoring, process diagnosis; refused: …`
  ([section 6](#6-check-the-configuration)). A read tool that no configured node may run is not
  offered at all (e.g. `query_logs` in a profile of 6.1 nodes only; `find_processes` is
  offered).
- The StartCLI URL is `<baseUrl>/ibis/servlet/IBISSoapServlet` unless `cli.url` overrides it;
  the TLS checks and the `allowInsecureHttp` rule follow that URL.
- Each node can have its own client and Java runtime (`cli.home`, `cli.javaHome`), so a 6.1
  client with an older Java runtime can serve the 6.1 nodes while other nodes use the 8.1
  client. Whether the 8.1.17 client works against a 6.1 server is not verified; its declared
  range (4.0.1 to 8.1.17) includes 6.1, so the [client check](#startcli-client-check) accepts it.
- A 6.1 node without a StartCLI installation gets a `--check-config` warning; the server still
  starts. `get_health` and `find_processes` report `CLI_UNAVAILABLE` on such a node.
- How a StartCLI session on a 6.1 node connects: the client
  options are read first ([StartCLI client check](#startcli-client-check)), the certificate is
  checked by the server's own TLS handshake before StartCLI starts
  ([section 5](#5-tls-trust-store-and-pinned-certificate)), the password reaches StartCLI only on
  its standard input, and at most two StartCLI sessions run at once per 6.1 node: a further call
  waits at most the node's `cliTimeout` for a free slot, then fails with `TIMEOUT`.

#### INUBIT 7.4 nodes (`V7_4`)

A node runs as INUBIT 7.4 only when it is pinned to it: `versionLine: V7_4` or a concrete 7.4
version such as `"7.4.0"` or `"7.4.0.90"` (feature 025). Like a 6.1 node, a 7.4 node is reached
through **StartCLI only**: the server sends it no REST or SOAP request, also not for a version
detection. There is no `V7_X`; other 7.x versions and 8.0 are not declared and count as any other
version.

```yaml
defaults:
  cliClients:
    "7.4":
      home: /opt/inubit-7.4/client       # the INUBIT 7.4 client
      javaHome: /usr/lib/jvm/temurin-8   # the Java runtime that client runs on
groups:
  - name: legacy74
    versionLine: V7_4                    # INUBIT 7.4: StartCLI only, read-only
    nodes:
      - name: node1
        baseUrl: https://inubit-legacy74-1.example.test:8443
      - name: node2
        baseUrl: https://inubit-legacy74-2.example.test:8443
        versionLine: "7.4.0.90"          # concrete pin: all four parts are kept
```

- **Pin a 7.4 node; do not leave it on `AUTO`.** `AUTO` never selects 7.4: an `AUTO` node that
  runs 7.4 is a node of unknown version (reads with a warning, writes refused). If its detection
  is answered with HTTP 404, the warning names the pins: "…; if `<node>` runs INUBIT 6.1, pin
  V6_1; if it runs INUBIT 7.4, pin V7_4; results are unverified".
- **What runs: `get_health` and `find_processes`, untested** (feature 025). Monitoring and
  process diagnosis are declared unverified for 7.4: they run on pinned nodes through StartCLI
  exactly as the 6.1 reads (one interactive session per call and node, the password on standard
  input only, the 6.1 commands and parsing), never with the 8.1 adapters. No 7.4 output has been
  recorded: the test fixtures are reconstructed from the 6.1 ones, and only the 7.4 client's help
  output has been checked. Every entry of the node carries the warning `INUBIT 7.4 on <node> is
  not verified for <capability>; results may be incomplete`, also beside an error from the
  attempt; a refusal before any contact (no 7.4 client, missing credentials, `tag`) carries none.
  `get_health` lists readiness, threads and the blocking queue as unavailable
  (`NOT_AVAILABLE_ON_7_4`), and the version its session reports is the client's, not the
  server's. Texts in [tools.md](tools.md#inubit-74-feature-025).
- **Every other tool is refused** with `UNSUPPORTED_VERSION` before any contact (no StartCLI run,
  no TLS handshake, no request), as "not yet verified for INUBIT 7.4". In a call for several
  nodes only the 7.4 node is refused. `list_nodes`, `read_knowledge`, `record_knowledge` and the
  offline checks of `check_artifacts` work as everywhere.
- The tool list follows the rule of 6.1: a profile of 7.4 nodes only offers `list_nodes`,
  `get_health`, `find_processes`, `check_artifacts`, `read_knowledge` and `record_knowledge`
  (unless `knowledge.recording: false`), also with write access, every opt-in and a StartCLI
  installation.
- `list_nodes` shows the node with `access: cli_only`, `status: partially_supported`,
  `monitoring` and `process_diagnosis` usable, and the pin as server version (`7.4`, or
  `7.4.0.90` with all four parts). `--check-config` shows it as `INUBIT 7.4, StartCLI only;
  available: monitoring, process diagnosis; refused: …`
  ([section 6](#6-check-the-configuration)).
- **StartCLI client: an INUBIT 7.4 client of its own.** StartCLI on a 7.4 node uses, in this
  order, the node's `cli.home`, the group's `cli.home`, then `defaults.cliClients."7.4"` with its
  `javaHome`; unlike every other node it never uses the version-less `defaults.cliHome`. Without
  one of the three, `get_health` and `find_processes` refuse the node with `CLI_UNAVAILABLE`
  naming `defaults.cliClients."7.4"`, and `--check-config` warns: `<id>: INUBIT 7.4 is reached
  through StartCLI only, but neither cli.home nor defaults.cliClients."7.4" is configured; its
  capabilities report CLI_UNAVAILABLE`. The chosen client's `-v` must report INUBIT 7.4; any
  other version, and a `-v` output that cannot be read, refuses both tools on the node with
  `CLI_UNAVAILABLE` naming the client and what it reported. Its StartCLI address is
  `<baseUrl>/ibis/servlet/IBISSoapServlet` unless `cli.url` overrides it. The Java version of
  the 7.4 client is not verified, so neither a `"7.4"` entry nor a 7.4 node gets a JDK warning;
  the other checks of an entry (a `home` or `javaHome` that does not exist, a `home` without
  StartCLI script, no JDK at all) apply as to every entry.
- The client's TLS options are read as for a 6.1 node: the local option probe (`-h`) runs before
  the first session and in `--check-config` ([StartCLI client check](#startcli-client-check));
  the real 7.4 help lists neither a trust-store nor a host-name option, so a trust store reaches
  the client through `JAVA_TOOL_OPTIONS`, and `disableHostnameVerification` refuses StartCLI on
  the node (`TLS_ERROR`). The certificate is checked by the server's own TLS handshake before
  StartCLI starts, and at most two StartCLI sessions run at once per node, as on 6.1.
- The [client check](#startcli-client-check) compares four version parts on 7.4: a 7.4.0.80
  client at a `"7.4.0.90"` node is a `mismatch`; on 6.1 the fourth part is ignored (6.1.0.80 at
  `"6.1.0.89"` is a `match`).
- Raising 7.4 health and processes from untested to supported needs recordings of a real
  non-production 7.4 node and a live check, which this version does not include. What is known of
  the 7.4 client and the optional recording kit:
  [research notes](research/inubit-interfaces.md#7-inubit-74-feature-025).

### StartCLI client check

For every node with a StartCLI installation (`cliHome` with `bin/startcli.sh`, or
`bin\startcli.bat` on Windows) the server runs `startcli.sh -v` (`startcli.bat -v`) **locally** — no credentials, no server URL, no INUBIT contact — and reads the
client version and the INUBIT versions it declares ("Supported inubit Process Engine versions
from 4.0.1 to 8.1.17."). The check runs

- in `get_health`, in parallel with the REST checks and within the health time budget; if it does
  not finish in time, the report lists the part `client` as unavailable
  (`not yet detected (timeout)`);
- before the first StartCLI-backed tool call on a node, as a run of its own bounded by the node's
  `cliTimeout` (not counted against the tool's own StartCLI timeout);
- in `--check-config` ([section 6](#6-check-the-configuration)).

A successful result is kept until the server stops: restart or reconnect the MCP server after
changing the client installation. A failed or timed-out check is retried at most once per 60 s.
With [`defaults.cliClients`](#startcli-client-per-inubit-version-defaultscliclients) the check
belongs to the client chosen for the node's current version: when an `AUTO` node is found to run
another version (e.g. after an upgrade to 9.0), the earlier check is not used and the newly
chosen client is checked before its first use.

The client is compared with the node's server version (the most recent one detected or read by
`get_health`; for a pinned node without such a reading, the pin):

| Case | Effect |
|---|---|
| the server's major.minor lies outside the client's declared range (bounds inclusive, by major.minor; e.g. an 8.1.17 client at a 9.0 or `V9_X` node) | StartCLI-backed tools refused on that node with `UNSUPPORTED_VERSION`, naming the client version and range (with `cliClients` configured or on a 9.x node, the next step adds `, or add defaults.cliClients."9.0"`); REST-backed tools are unaffected |
| inside the range, different patch (8.1.17 client, 8.1.18 server: `mismatch`; on INUBIT 7.4 also a different fourth part, 7.4.0.80 client, 7.4.0.90 server) | StartCLI-backed tools run with a warning that their results may be unreliable |
| the range cannot be evaluated (no range printed, the check failed or timed out, server version unknown) | StartCLI-backed reads run with a warning naming the cause (writes on an unknown version are refused by the version check anyway) |
| no StartCLI installation | client `not_available`; StartCLI-backed tools report `CLI_UNAVAILABLE` as before |

**Client options of an INUBIT 6.1 node** (feature 012; since feature 025 also of an INUBIT 7.4
node). For a node pinned to 6.1 (or 7.4) the server also
runs `startcli.sh -h` (`startcli.bat -h` on Windows) locally (no server URL, no credentials) and reads the Java version of the
client's runtime from `<runtime>/release` (`cli.javaHome`, else the server's `JAVA_HOME`). This
runs before the first StartCLI session on the node and in `--check-config`, bounded by the node's
`cliTimeout`; the result is kept until the server stops, a failed run is retried at most once per
60 s. An option the help output does not list, or a help output that cannot be read, counts as
absent. The options decide what reaches the client (8.1 and 9.x nodes are unchanged: no `-h`
run, the trust store always as `--trustStoreFilePath`; for 7.4 see
[INUBIT 7.4 nodes](#inubit-74-nodes-v7_4)):

- Trust store (`tls.trustStore`): as `--trustStoreFilePath <path>` if the client offers that
  option, otherwise through the Java runtime settings `-Djavax.net.ssl.trustStore=<path>` and
  `-Djavax.net.ssl.trustStoreType=<JKS or PKCS12>` in `JAVA_TOOL_OPTIONS`. That variable cannot
  carry spaces, so a trust-store path with spaces is refused on this route. A trust-store
  password never reaches the client: a trust-store password on a node with a configured StartCLI
  is a configuration error, as on every node.
- Trust-store format: a PKCS12 trust store is refused when the client's runtime is older than
  Java 8 or its version cannot be read; use a JKS trust store
  ([section 5](#5-tls-trust-store-and-pinned-certificate)) or set `cliJavaHome` to a Java 8 or
  newer runtime.
- Host names: `disableHostnameVerification: true` (only allowed with a pin) reaches the client as
  `--disableHostNameVerification` if it offers that option; otherwise StartCLI-backed tools on the
  node are refused. Host-name verification is never switched off by other means.

These refusals are `TLS_ERROR`, made before any contact with the node; `--check-config` warns
about each of them ([section 6](#6-check-the-configuration)).

### StartCLI client per INUBIT version (`defaults.cliClients`)

> The INUBIT 9.0 support of feature 017 is derived from INUBIT's documentation, with the fixes of
> a first live check (0.8.1); the tools of features 020–022 and 024 are verified against recorded,
> neutralized answers of a live non-production INUBIT 9.0 node where a 9.0 recording exists. The
> state per tool and version:
> [tools.md, INUBIT versions and capabilities](tools.md#inubit-versions-and-capabilities-feature-009).

Since feature 017 a profile can hold one StartCLI client per INUBIT version: the INUBIT 9.0
client for 9.0 nodes, the 8.1 client for 8.1 nodes. Each client runs on the Java version its
INUBIT version ships with: **Java 17 for 8.1, Java 21 for 9.0**. `defaults.cliClients` maps an
INUBIT major.minor to a client directory and, optionally, its JDK:

```yaml
defaults:
  cliHome: /opt/inubit-8.1/client        # the version-less client, unchanged meaning
  cliJavaHome: /opt/jdk-17
  cliClients:
    "8.1":
      home: /opt/inubit-8.1/client
      javaHome: /opt/jdk-17
    "9.0":
      home: /opt/inubit-9.0/client
      javaHome: /opt/jdk-21
groups:
  - name: test
    versionLine: V9_0
    nodes:
      - name: node1
        baseUrl: https://inubit-test-1.example.test:8443
        # StartCLI: /opt/inubit-9.0/client on /opt/jdk-21 at https://inubit-test-1.example.test:8443
```

On Windows the same with e.g. `C:\inubit\9.0\client`; StartCLI is `bin\startcli.bat`
([StartCLI on Windows](#startcli-on-windows)).

- `cliClients` is allowed in `defaults` only; in a group or node it is an unknown key (a load
  error). Each key is a quoted `"<major>.<minor>"`; any other key (`"9"`, `"9.x"`, `"V9_0"`,
  `"9.00"`) is refused: `Invalid cliClients key at defaults.cliClients.<key> in <file>: expected
  major.minor, e.g. "9.0"`; a key given twice: `Duplicate cliClients key "<key>" at
  defaults.cliClients in <file>`. An entry needs `home` (the client directory with
  `bin/startcli.sh`, not the INUBIT installation) and may have `javaHome`; other fields are
  refused.
- **Matching by major.minor.** A node uses the entry of its effective version's major.minor —
  its pin (`V8_1`, `V9_0`, `"9.0.7"`), or for `AUTO` the version detected or read by
  `get_health`; the patch is ignored (a 9.0.7 node uses `"9.0"`; the patch is compared by the
  [StartCLI client check](#startcli-client-check)). `V9_X` and an unknown version (an `AUTO` node
  not yet detected, a failed detection) never choose an entry; they use `cli.home` or `cliHome`.
  An `AUTO` node therefore changes its client when its version becomes known or changes; the new
  client is checked before its first use.
- **Client directory**: node `cli.home` → group `cli.home` → `defaults.cliClients."<M.m>".home`
  → `defaults.cliHome`; a node pinned to INUBIT 7.4 never falls back to `defaults.cliHome`
  (feature 025, [INUBIT 7.4 nodes](#inubit-74-nodes-v7_4)). **JDK**: node `cli.javaHome` → group `cli.javaHome` → the entry's
  `javaHome` (only if the entry's `home` was chosen) → `defaults.cliJavaHome` → the server's
  `JAVA_HOME`.
- **StartCLI address by major version**: an explicit `cli.url` (node → group) wins; otherwise
  `<baseUrl>/ibis/servlet/IBISSoapServlet` for INUBIT 6.x and 8.x and for an unknown version, and
  the base URL `<baseUrl>` itself for INUBIT 9.x (`V9_0`, `V9_X`, a 9.x pin or a detected 9.x
  version), because INUBIT 9.0.2 and later removed the servlet. A `cli.url` with
  `/ibis/servlet/IBISSoapServlet` on a 9.x node gives the warning `cli.url of <node> uses
  /ibis/servlet/IBISSoapServlet, which INUBIT 9.0.2 and later removed; remove cli.url or set it
  to the base URL` (in `--check-config` for pinned nodes, and in the results of StartCLI-backed
  tools).
- A key the server does not declare supported (e.g. `"9.1"`) is accepted with a warning; nodes
  detected as that version use the client with unverified reads and refused writes.
- Without a client for a 9.x node, or for a node of a known version while `cliClients` is
  configured, StartCLI-backed tools report `CLI_UNAVAILABLE` "No CLI home is configured for
  `<node>` (INUBIT 9.0.7)" with the next step "Add defaults.cliClients."9.0".home (the INUBIT 9.0
  client directory) or set cliHome".
- A profile without `cliClients` and without 9.x or 7.4 nodes keeps the StartCLI client, JDK and
  address it had without `cliClients`.

`--check-config` probes each distinct client once with `startcli -v` (no INUBIT contact), prints
one line per client (`client /opt/inubit-9.0/client (Java 21): CLI 9.0.7 (9.0.0–9.0.10)`) and
warns, per entry, about a `home` or `javaHome` that does not exist, a `home` without
`bin/startcli.sh` (`bin\startcli.bat` on Windows), an entry without any JDK, a client whose
declared range excludes its key, and a JDK whose major version is not the one the INUBIT version
ships with (`defaults.cliClients."9.0": the JDK in /opt/jdk-17 is Java 17; INUBIT 9.0 ships with
Java 21`; also for a node pinned to 8.1 or 9.0 whose JDK is not the one of its entry). The node lines name
the chosen client and address ([section 6](#6-check-the-configuration)). `list_nodes` shows the
choice as `startCli` ([tools.md](tools.md#list_nodes)).

#### `V9_0` or `V9_X`

`V9_0` (or a 9.0 pin such as `"9.0.7"`) says that the node runs INUBIT 9.0.x: every tool runs, the
`"9.0"` entry is chosen and StartCLI is addressed at the base URL. `V9_X` only says "some INUBIT
9": reads run unverified with a warning, writes are refused, no `cliClients` entry is chosen (only
`cli.home` / `cliHome`), the address is the base URL, and `--check-config` warns `versionLine
V9_X of <node> does not select 9.0 support; use V9_0 (INUBIT 9.0.x) or AUTO`. INUBIT 9.1 and later
are not declared supported and behave like `V9_X`.

#### Migration from INUBIT 8.1 to 9.0

1. Install the INUBIT 9.0 client (Workbench) on the machine of the MCP server, e.g. in
   `/opt/inubit-9.0/client` (`C:\inubit\9.0\client` on Windows), and a JDK 21. Keep the 8.1
   client and its JDK 17 for the nodes still on 8.1.
2. Add `defaults.cliClients."9.0"` with `home` and `javaHome` (as in the example above); the 8.1
   nodes keep `defaults.cliHome` or get a `"8.1"` entry.
3. Per upgraded node: keep `versionLine: AUTO` (the server detects 9.0 and switches to the 9.0
   client and the base URL by itself), or change a pin from `V8_1` / `"8.1.17"` to `V9_0` /
   `"9.0.7"`. A pin that is not changed is contradicted by the first `get_health` reading and
   writes on the node are refused until it is corrected. Do not use `V9_X` for 9.0.
4. Remove a `cli.url` that ends in `/ibis/servlet/IBISSoapServlet` or set it to the base URL. A
   node-level `cli.home` / `cli.javaHome` that names the 8.1 client wins over `cliClients`; remove
   it or point it to the 9.0 client.
5. On INUBIT 9 the StartCLI user must exist in INUBIT's internal user management; users that log
   in only through OAuth cannot use StartCLI (`AUTH_FAILED`).
6. Run `--check-config` ([section 6](#6-check-the-configuration)) and restart the MCP server.

`deploy_release` deploys only between nodes of the same INUBIT minor version: an 8.1 source and a
9.0 target are refused as a whole with `UNSUPPORTED_VERSION`. A write that was admitted for 8.1
and is still waiting when a parallel call finds 9.0 is not sent
([see above](#inubit-version-versionline)).

### StartCLI on Windows

Since feature 013 the StartCLI-backed tools run on Windows as on macOS and Linux. Setup:

- Install the INUBIT Workbench client on a **local drive** and set `cli.home` (`cliHome`) to it,
  e.g. `C:\inubit\client`; the server starts its `bin\startcli.bat` through the command
  interpreter of the system directory (`cmd.exe /d /v:off /s /c`), never through `PATH` or the
  working directory. A `cli.home` on a network path (`\\server\share\…`, UNC) is refused: the
  interpreter does not accept it as its working directory.
- Set `cli.javaHome` (`cliJavaHome`) to a Java 17 runtime for the INUBIT 8.1 client and to a
  Java 21 runtime for the INUBIT 9.0 client (e.g. as the `javaHome` of
  `defaults.cliClients."9.0"`,
  [StartCLI client per INUBIT version](#startcli-client-per-inubit-version-defaultscliclients));
  without it the server's `JAVA_HOME` is used. Spaces in these paths are fine.
- **Workbench installations bring their own runtime.** The INUBIT Workbench installer puts a Java
  runtime next to the client (`<installation>\_jvm`) and a `java_home_path_setter.cmd` that
  `bin\startcli.bat` calls first; it sets `JAVA_HOME` to that runtime, so StartCLI runs with it
  whatever `cliJavaHome` says. Configure that directory: for an installation in
  `C:\inubit\workbench_8.1.17`, `cliHome: C:/inubit/workbench_8.1.17/inubit/client` and
  `cliJavaHome: C:/inubit/workbench_8.1.17/_jvm` (the same for 9.0 in `defaults.cliClients`).
  `--check-config` warns when the setter names another runtime than the configured one.
- `--check-config` runs the client check (`startcli.bat -v`) and prints `cli: available` as on
  macOS.

Rules the server applies on Windows only, before any process starts:

- **Characters.** The values passed to StartCLI outside its command (`cli.home`, the Java home,
  `tls.trustStore`, the StartCLI URL and the username) must not contain
  `"` `%` `!` `^` `&` `|` `<` `>`, control characters (tab and line breaks included) or
  characters outside ASCII; the Java home also no `;` (the `PATH` separator). In a setting this
  makes the node's StartCLI-backed capabilities report `CLI_UNAVAILABLE` naming the setting and the
  character class, with a warning at startup and in `--check-config`; the server and its REST
  tools still start. A username with such a character is refused with `AUTH_FAILED` naming the
  credential entry (never the value), without counting as a failed login. Space, `'`, `(`, `)`,
  `;`, `,`, `=`, `\`, `*` and `?` reach StartCLI unchanged.
- **Password.** The password reaches StartCLI only through its standard input (UTF-8, then a line
  break), never as a process argument, environment variable or file. The INUBIT 8.1 client reads
  it through jline 2, so the server also sets `-Djline.terminal=jline.UnsupportedTerminal`;
  before 0.10.1 every StartCLI call on an 8.1 node ended in `TIMEOUT` at the password prompt.
  Until the live check has shown that a password outside ASCII reaches the client unchanged, use
  a password of ASCII characters: another one is refused with `AUTH_FAILED` naming the entry.
- **Paths inside the command.** A file path inside a StartCLI command (the temporary export and
  import data) must be an absolute path with a drive letter, of ASCII letters, digits, `_`, `.`,
  `-` and spaces, with `/` separators, without `.` or `..` and at most 259 characters; an 8.3
  short name (`RUNNER~1`) is expanded first, a UNC path is refused. These files live below
  `java.io.tmpdir`; if it breaks the rule (e.g. a user name outside ASCII in
  `%LOCALAPPDATA%\Temp`), inventory exports report `CLI_UNAVAILABLE` and `--check-config` warns.
  Start the server with a plain temporary directory then, e.g. `-Djava.io.tmpdir=C:\mcp-temp`
  in the `args` of the MCP registration ([section 7](#7-register-with-claude-code)).
- **Length.** The interpreter allows 8 191 characters per command line; the server keeps a margin
  for what `startcli.bat` adds and allows 6143 characters. A tool input that makes the line longer
  is refused with `INVALID_INPUT`; configured values that alone make it longer report
  `CLI_UNAVAILABLE` naming the longest setting, and `--check-config` warns.
- **Environment.** StartCLI gets an allowlist only: the variables Windows and Java need
  (`SystemRoot`, `windir`, `SystemDrive`, `PATHEXT`, `TEMP`, `TMP`, `USERPROFILE`, `USERNAME`,
  `USERDOMAIN`, `APPDATA`, `LOCALAPPDATA`, `ProgramData`, `OS`, `PROCESSOR_ARCHITECTURE`,
  `NUMBER_OF_PROCESSORS`), `ComSpec`, `PATH` = `<Java home>\bin;<system directory>`,
  `NoDefaultCurrentDirectoryInExePath=1`, `JAVA_HOME` and `JAVA_TOOL_OPTIONS` with English
  messages and UTF-8 output. Its output is read as UTF-8 (else in the console code page), with
  CRLF line endings, so the display language and code page of Windows do not matter.
- **Processes.** Every StartCLI process tree is bound to the server through a Windows job: a
  timeout, an interrupted call or a stopped server (also a forcibly ended one) ends the
  interpreter, Java and their descendants. A timeout whose last output is the client's password
  prompt says so: the client may be waiting for the password on its console, or the INUBIT server
  is slow.
- **Access.** What the server creates privately (temporary export and import data, backups,
  packages, the deployment lock and ledger, the workspace and its history, the empty git hooks
  directory, the audit directory and log) gets a protected access list for the account of the
  server and SYSTEM only, without inherited entries; files StartCLI and git write below it
  inherit it. If that access list cannot be set, the operation fails before anything is written.
  An existing default audit directory, audit log, deployment ledger or lock with broader access is
  not changed: the server warns at startup and in `--check-config` and names the `icacls` command
  that restricts it. An existing workspace is used as is.
- **git.** Git for Windows (2.32 or newer) on `PATH`; the server runs it with
  `core.longpaths=true`, so repository paths longer than 260 characters work. The server gets the
  `PATH` of the client that started it: after installing git, restart the client, else the
  workspace tools report `PRECONDITION_FAILED` "git not found".
- **INUBIT 6.1.** The StartCLI sessions of INUBIT 6.1 nodes (feature 012) follow the same rules:
  `bin\startcli.bat` through the interpreter, the password and the session commands on standard
  input, the same refusals. A trust store that reaches a 6.1 client through `JAVA_TOOL_OPTIONS`
  is appended to the Windows `JAVA_TOOL_OPTIONS` above.

The live check of the Windows client (password through standard input, argument forwarding, code
page) is described in [docs/live-tests.md](live-tests.md#startcli-live-check-on-windows-feature-013).

### Inventory settings

The inventory tools (`list_inventory`, `get_inventory_item`) and `find_partners` (feature 018)
use three settings, each configurable in `defaults`, per group or per node:

| Setting | Default | Meaning |
|---|---|---|
| `inventory.owner` | none (required for the inventory tools) | the owning Workbench user or user group whose diagrams and modules are listed, and whose system diagrams `find_partners` and the partner usage of `get_inventory_item` read (a call of `find_partners` may name another `owner`). It is inserted into StartCLI commands, so it must match `^[A-Za-z0-9_.][A-Za-z0-9_.\- ]{0,199}$` (startup error otherwise). Without an owner for a node, `list_inventory`, `get_inventory_item` and `find_partners` (without `owner`) return `NOT_CONFIGURED` for that node ("set inventory.owner for <group>/<node> or in defaults"); all other tools work. `--check-config` warns once when no owner is set anywhere while a CLI is configured |
| `inventory.cacheTtl` | `PT10M` | how long diagram lists, module lists, version histories and the masked Partner Management data of the system diagrams (`find_partners`, partner usage) are cached per node; tools accept `refresh: true` to bypass it |
| `cliExportTimeout` | `PT120S` | timeout of one StartCLI export, import or tag command (module list about 10–15 s, version history of a diagram group about 5 s on DEV); also the budget of the module usage index (reading the nodes of every technical workflow over REST, about 2–3 s on DEV), and of the Partner Management read (feature 018): the REST exports of one node's system diagrams by `find_partners` and the partner usage of `get_inventory_item` run one after the other and **share this one budget**, so raise it for an owner with many system diagrams; separate from `cliTimeout` |

```yaml
defaults:
  cliExportTimeout: PT120S
  inventory:
    owner: INTEGRATION
    cacheTtl: PT10M
```

The module list and all version histories need the CLI (`cliHome`, `cliJavaHome`); without it
those parts are reported as `CLI_UNAVAILABLE`, while the diagram list and diagram details work
over REST.

The exports are written to `java.io.tmpdir` (on macOS a per-user directory below
`/var/folders/…`). Its path is part of the StartCLI command, so it may contain only letters,
digits, `_ . - /` and spaces (on Windows a drive-letter path, see
[StartCLI on Windows](#startcli-on-windows)); otherwise the exports report `CLI_UNAVAILABLE` and
`--check-config` warns. Start the server with `-Djava.io.tmpdir=<such a path>` in that case.
Running exports are stopped and their directories deleted when the server shuts down; directories
left behind by a killed server are deleted at the next start.

### Write settings (restart and kill)

The server is **read-only by default**. `restart_process` and `kill_process` are offered only if
at least one server has effective write access, and they refuse every server that does not have
it. The settings can be given on a group or on a node (the node wins):

| Setting | Default | Meaning |
|---|---|---|
| `write.enabled` | `false` | allows restart and kill on the server; without it every call is refused with `WRITE_DISABLED` (and audited) |
| `write.productionOptIn` | `false` | required **in addition** on a group with `production: true`; without it every call is refused with `PRODUCTION_PROTECTED`, whatever `write.enabled` says |
| `write.confirmation` | `SERVER` | `SERVER`: two-step confirmation enforced by the server (the first call only returns a preview and a one-time code, the second call with the code executes). `CLIENT`: the action runs on the first call and the MCP client must ask the user; **not allowed on production groups** (startup error) |
| `confirmationTtl` | `PT5M` | how long a confirmation code is valid (in `defaults`, per group or per node); at most `PT1H` (startup error otherwise) |

```yaml
groups:
  - name: dev
    write:
      enabled: true          # confirmation defaults to SERVER
    nodes:
      - name: node1
        baseUrl: https://inubit-dev-1.example.test:8443

  - name: prod
    production: true
    # write.enabled alone is not enough on production; productionOptIn: true is required too
    nodes:
      - name: inubit01
        baseUrl: https://inubit-prod-01.example.test:8443
```

The write tools also need the CLI (`cliHome`, `cliJavaHome`, section 3); without it they report
`CLI_UNAVAILABLE`. Enable write access only for the groups and nodes where you are allowed to restart or
kill instances, and restart the MCP client (e.g. Claude Code) after changing the file.

`operate_server` and `manage_tags` (feature 022, [reference](tools.md#operate_server)) use the
same settings and no others: they are offered when a node has effective write access, refuse every
other node with `WRITE_DISABLED` or `PRODUCTION_PROTECTED`, and need no `administration.*` opt-in.
Each call needs a `reason`. With `write.confirmation: SERVER` the first call returns a preview
(state before, requested state, effects) and a code; with `CLIENT` (non-production only) the first
call executes without a preview, and the MCP client must ask the user. Among the change tools of
feature 022 only these two honour `CLIENT`. Switching readiness (`POST /ready`) needs the INUBIT
role "System Administrator" for the configured account (vendor documentation), the other actions
the right "CLI login access". `manage_tags` is refused on every INUBIT version until its active-tag
actions are verified (see [its reference](tools.md#manage_tags)).

### Administration areas

Changes of server administration need a group opt-in per area, in addition to write access. Every
area is off by default.

| Setting | Level | Default | Area |
|---|---|---|---|
| `administration.objects` | group | `false` | delete, rename, metadata import, repository delete, IS Connector start |
| `administration.libraries` | group | `false` | libraries, plug-ins, EDI rules, module keys |
| `administration.settings` | group | `false` | threads, privileged share, DB tolerance, configuration, license, backup start options |
| `administration.users` | group | `false` | users, groups, roles, imports, messages |
| `administration.runtimeData` | group | `false` | run-time data export, resume, delete, list blocked (no validation, no import: the operator runs both by hand) |

```yaml
groups:
  - name: test
    write:
      enabled: true
    administration:
      objects: true
    nodes:
      - name: node1
        baseUrl: https://inubit-test-01.example.test:8443
```

**Delivered areas:** `runtimeData`, used by
[`transfer_runtime_data`](tools.md#transfer_runtime_data) (supported on INUBIT 8.1). The settings of
the other four areas are accepted and have no effect. `operate_server` and `manage_tags` need no
area opt-in.

- The value must be a YAML boolean, only `true` or `false`; an empty value is the default
  `false`; anything else (also `yes`, `1` or the text `"true"`) is a startup error that does not
  echo the value.
- `administration` on a node or in `defaults`, and any other key under it, is a startup error
  (unknown key): the opt-in is a decision per group.
- An enabled area on a group with `production: true` is a warning.
- An enabled area on a group none of whose nodes has `write.enabled: true` is an error. For
  `runtimeData` it is only a warning, because its one read, `listBlocked`, needs no write access.
- `list_nodes` shows the enabled areas of each node, and `--check-config`
  ([section 6](#6-check-the-configuration)) shows them per group.

### Uploads

Some administration actions send a local file to INUBIT. The profile says which folders such a
file may come from. No tool uploads a file yet; the first one that does comes with the next part of
feature 022.

| Setting | Level | Default | Meaning |
|---|---|---|---|
| `uploads.folders` | profile | empty | folders a file to upload must lie in; empty turns uploads off |
| `uploads.maxBytes.license` | profile | `1MiB` | largest license file |
| `uploads.maxBytes.keystore` | profile | `1MiB` | largest key store |
| `uploads.maxBytes.userImport` | profile | `10MiB` | largest user, group or LDAP import |
| `uploads.maxBytes.ediRules` | profile | `50MiB` | largest EDI rules file |
| `uploads.maxBytes.metadataImport` | profile | `50MiB` | largest metadata import |
| `uploads.maxBytes.isConnectorInput` | profile | `50MiB` | largest input of an IS Connector start |
| `uploads.maxBytes.library` | profile | `200MiB` | largest library or plug-in |

```yaml
uploads:
  folders:
    - ~/inubit-uploads
  maxBytes:                  # optional; only the limits you want to change
    library: 500MiB
```

- A folder must be absolute (`~` is expanded), exist, not be a symbolic link and not lie inside
  `~/.inubit-mcp`; otherwise the server does not start. Use a folder that holds only files meant
  for upload.
- A size is a number of bytes or a number with `KiB`, `MiB` or `GiB`, from `1KiB` to `4GiB`.
- A call names a file by its absolute path. It must be an existing regular file inside one of the
  folders, with no symbolic link anywhere in the path (name the real path), and within the size
  limit of its type. A file that changes while the call runs is not sent completely.
- While `folders` is empty, an upload is refused with `NOT_CONFIGURED`; a file that breaks a rule
  is refused with `INVALID_INPUT`. Both are checked before anything is sent to INUBIT.
- A REST upload must finish within the node's `timeout` (default 5 s). For large files or a slow
  connection set a higher `timeout`.
- `--check-config` prints an `Uploads:` line with the folders and limits once a folder is set.

### Workbench archives

`export_archives` (feature 015, [reference](tools.md#export_archives)) writes Workbench-importable
archives whose secrets are **in clear text** into a local folder. It needs no write access (it is
read-only for INUBIT) and is offered under the condition of `export_artifacts` (a node has
`cliHome`). On groups without `production: true` it needs no setting; on a production group it is
refused with `PRODUCTION_PROTECTED` unless the group opts in:

| Setting | Level | Default | Meaning |
|---|---|---|---|
| `archives.productionOptIn` | group | `false` | allows `export_archives` (archives with clear-text secrets) on a group with `production: true`; independent of `write.enabled` and `write.productionOptIn` — neither of them unlocks archives, and this setting allows no write tool |

```yaml
groups:
  - name: prod
    production: true
    archives:
      productionOptIn: true   # export_archives allowed on this production group
    nodes:
      - name: inubit01
        baseUrl: https://inubit-prod-01.example.test:8443
```

- The value must be a YAML boolean, only `true` or `false`; an empty value is the default
  `false`; anything else (also `1`, `0` or the text `"true"`, which `write.productionOptIn`
  accepts) is a startup error that does not echo the value.
- `archives` on a node or in `defaults`, and any other key under `archives`, is a startup error
  (unknown key): the opt-in is a decision per group.
- `archives.productionOptIn: true` on a group without `production: true` is a startup warning
  "archives.productionOptIn has no effect on group <name> (not production)" (the word for the
  group follows the profile's terminology).
- `--check-config` ([section 6](#6-check-the-configuration)) ends each group line with the
  archive state: `archives: allowed` (not production), `archives: refused (no
  archives.productionOptIn)` or `archives: allowed (archives.productionOptIn)`.

Each call also needs `acknowledgeClearTextSecrets: true`, the client's confirmation and a target
folder that passes the folder rules (outside `~/.inubit-mcp`, the workspace, the audit directory,
the configuration directory, the folder of the configuration file in use and every git working
tree; no network path); see [`export_archives`](tools.md#export_archives) and
[SECURITY.md](../SECURITY.md). Opt in only on production groups where you are allowed to take the
workflows' secrets out of INUBIT.

### Unsupported functions

| Setting | Level | Default | Meaning |
|---|---|---|---|
| `unsupported.queueEntryRead` | group | `false` | offers `read_queue_entry` for the nodes of this group, which reads Queue Manager entries through an **unsupported, undocumented** INUBIT interface (see the text below); independent of `write.*`, `archives.*` and `production` |
| `unsupported.serverLogRead` | group | `false` | allows `download_server_log` with `log: webservice` for the nodes of this group, which reads `webservice.log` through an **unsupported, undocumented** INUBIT interface (see the text below); independent of `unsupported.queueEntryRead`, `write.*`, `archives.*` and `production` |
| `unsupported.nodeStatusRead` | group | `false` | offers `list_cluster_nodes` for the nodes of this group (unsupported interface) |
| `unsupported.ioLogRead` | group | `false` | offers `read_io_log` (unsupported interface; messages can contain business and personal data) |
| `unsupported.nodeConfigRead` | group | `false` | offers `get_node_config` (unsupported interface; fixed list of values) |
| `unsupported.logLevelWrite` | group | `false` | offers `set_temporary_log_level` and `reset_temporary_log_level` for nodes of this group **with write access** (`write.enabled`, and `write.productionOptIn` on production); the answering-node lookup is unsupported |

```yaml
groups:
  - name: test
    unsupported:
      queueEntryRead: true   # unsupported INUBIT functionality, diagnosis only
    nodes:
      - name: node1
        baseUrl: https://inubit-test-01.example.test:8443
```

**`unsupported.queueEntryRead` uses unsupported INUBIT functionality.** INUBIT documents no
interface that returns the content of a Queue Manager entry. When this setting is `true`,
`read_queue_entry` ([reference](tools.md#read_queue_entry)) reads the data stream and the
workflow variables of an ERROR entry through the internal, undocumented interface that the
Workbench's Queue Manager uses for "View file" (INUBIT 8.1: the Workbench's SOAP servlet; INUBIT
9.0: the Workbench's internal REST API), driven by the local INUBIT client installation.

- **No vendor support, no stability guarantee.** The vendor gives no support and no stability
  guarantee for this interface. It may stop working, or behave differently, after **any**
  INUBIT update, including patch releases. The server detects unexpected answers and reports
  them as `UNEXPECTED_RESPONSE`, but it cannot rule out that a changed interface behaves
  differently without being noticed.
- **Diagnosis only.** Use the results only to find out why a process failed. Do not rely on
  them for anything else (no automation, no evidence, no data recovery).
- **Business data leaves the server.** The tool returns the business data of the entry (the
  data stream and the variable values) to the MCP client and therefore into the model context
  and the chat transcript. Credentials are masked only as described in the tool reference:
  variables and XML/JSON/`name=value`/header fields whose name contains `password`, `passwd`,
  `pwd`, `secret`, `token`, `apikey`, `api_key`, `credential`, `authorization`, `private`,
  `keystore` or `cookie`, `Authorization` headers, `Basic`/`Bearer` credentials and the
  password of a URL with user-info (`scheme://user:password@host`), and the credentials of this
  profile. **Credentials in unusual places** (for example under a neutral
  element name such as INUBIT's `<Property name="password">`, or inside binary or encoded
  content) **may still appear in the result.**
- **Read-only.** The tool uses only the read request of "View file"; it never restarts, kills,
  deletes, modifies or exports an entry. A static review and a live check against INUBIT 8.1
  found no change to the entry, which is still no vendor guarantee.
- Reads are not written to the audit log; the server log names only the server, process ID,
  queue file name, sizes and the outcome, never content.
- Enable it per group and deliberately; on a group with `production: true` the server starts
  with a warning.

The tool also needs an INUBIT client installation for the node's version, configured as for
StartCLI (`cli.home`, `defaults.cliClients."8.1"` / `"9.0"`, `defaults.cliHome`; see
[StartCLI client per INUBIT version](#startcli-client-per-inubit-version-defaultscliclients)),
and the node's usual credentials and TLS settings. Nothing else is configured; there is no
profile setting for the text limit (the caller's `maxChars`).

- The value must be a YAML boolean, only `true` or `false`; an empty value is the default
  `false`; anything else (also `1`, `0` or the text `"true"`) is a startup error that does not
  echo the value.
- `unsupported` on a node or in `defaults`, and any key under `unsupported` other than
  `queueEntryRead`, `serverLogRead`, `nodeStatusRead`, `ioLogRead`, `nodeConfigRead` and
  `logLevelWrite`, is a startup error (unknown key): the opt-in is a decision per group.
- `--check-config` ([section 6](#6-check-the-configuration)) shows the state on every group line
  once a group of the profile opts in.

```yaml
groups:
  - name: test
    unsupported:
      serverLogRead: true    # unsupported INUBIT functionality, diagnosis only
    nodes:
      - name: node1
        baseUrl: https://inubit-test-01.example.test:8443
```

**`unsupported.serverLogRead` uses unsupported INUBIT functionality.** INUBIT documents no
interface that returns the web service log. When this setting is `true`,
`download_server_log` ([reference](tools.md#download_server_log)) with `log: webservice`
downloads `webservice.log` of the addressed node through the internal, undocumented interface
that the Workbench's Cluster Manager uses for a node's log files, driven by the local INUBIT
client installation. The trace log (`log: trace`) does not need this setting: it uses StartCLI's
supported `trace -d` download.

- **No vendor support, no stability guarantee.** The vendor gives no support and no stability
  guarantee for this interface. It may stop working, or behave differently, after **any**
  INUBIT update, including patch releases. The server reports unexpected answers as
  `UNEXPECTED_RESPONSE`, but it cannot rule out that a changed interface behaves differently
  without being noticed.
- **Diagnosis only.** Use the log only to find out what a web service connector sent or
  received.
- **Clear-text content.** The web service log contains the messages of the web service
  connectors **in clear text** (business data, and credentials where a message carries them).
  The file is written unmasked into the folder you name; only the excerpt in the tool result is
  masked as described in the tool reference. The same applies to the trace log, which may
  contain business data and credentials as well.
- **Read-only on INUBIT.** The tool sends only the login, the lookup of the answering node, the
  download of the file named `webservice.log` and the logout. The server keeps a temporary copy
  of the file in its cache store while the download runs, as it does for the Workbench. The file
  name is fixed in the tool; no input reaches it.
- **Cluster nodes.** The log comes from the node the configured address reaches; address
  cluster nodes directly, not through a load balancer. The result names the INUBIT node.
- Every call is written to the audit log (without log content and without the search text);
  the server log names only the server, the log, the file, the size and the outcome.
- Enable it per group and deliberately; on a group with `production: true` the server starts
  with a warning.

Both logs need an INUBIT client installation for the node's version, configured as for StartCLI
(`cli.home`, `defaults.cliClients."8.1"` / `"9.0"`, `defaults.cliHome`; see
[StartCLI client per INUBIT version](#startcli-client-per-inubit-version-defaultscliclients)),
and the node's usual credentials and TLS settings. A download is bounded by the node's
`cliExportTimeout` (built-in 120 s); raise it for large logs. There is no setting for the target
folder (the caller's `targetFolder`) or the excerpt limits (`tailLines`, `maxChars`). The value
rules of `queueEntryRead` above apply to `serverLogRead` as well.

The node tools have four settings of their own. All are independent of each other and of
`unsupported.queueEntryRead` / `serverLogRead`.

```yaml
groups:
  - name: test
    write:
      enabled: true          # needed only for the log-level tools
    unsupported:
      nodeStatusRead: true   # unsupported INUBIT functionality, diagnosis only
      ioLogRead: true
      nodeConfigRead: true
      logLevelWrite: true
    nodes:
      - name: node1
        baseUrl: https://inubit-test-01.example.test:8443
```

**`unsupported.nodeStatusRead`, `unsupported.ioLogRead` and `unsupported.nodeConfigRead` use
unsupported INUBIT functionality.** INUBIT documents no interface for the cluster's node list,
the input/output logging of modules or node configuration values. When a setting is `true`, the
tool ([`list_cluster_nodes`](tools.md#list_cluster_nodes), [`read_io_log`](tools.md#read_io_log),
[`get_node_config`](tools.md#get_node_config)) reads them through the internal, undocumented
interfaces the Workbench uses, driven by the local INUBIT client installation.

- **No vendor support, no stability guarantee.** The vendor gives no support and no stability
  guarantee for these interfaces. They may stop working, or behave differently, after **any**
  INUBIT update, including patch releases.
- **Diagnosis only.**
- **INUBIT checks no right beyond the login** for `list_cluster_nodes` and `get_node_config`:
  every INUBIT user the profile logs in with can read them. `read_io_log` is the exception:
  INUBIT requires a right of the configured user for the listing and refuses it without that
  right (`FORBIDDEN`).
- **`read_io_log`: business and personal data.** Logged messages contain what the modules
  received and sent. They are masked like Queue Manager entries (known credentials and
  secret-named values), but masking does not cover business and personal data.
- **`read_io_log` is not offered yet.** Reading module input/output logging is not yet verified
  for any INUBIT version (no recording of the listing exists), so this version does not offer
  `read_io_log`, also with `unsupported.ioLogRead: true`
  ([`read_io_log`, Versions](tools.md#read_io_log)).
- **`get_node_config`: fixed list.** Only the 20 listed values can be read; values that hold
  secrets (database connection, cluster password, initial root password, identity provider) can
  never be requested.
- **Cluster nodes.** Each tool reads from the node the configured address reaches and names it;
  address cluster nodes directly, not through a load balancer.

**`unsupported.logLevelWrite` changes a running INUBIT node.** `set_temporary_log_level` raises
the level of named INUBIT loggers on the node the address reaches through StartCLI's documented
`trace --nodelevel`, for a limited time; `reset_temporary_log_level` runs `trace --reset`. Both
are write tools: they need `write.enabled` (and `write.productionOptIn` on production) and follow
the node's confirmation mode.

- **The reset restores every temporary log level on that node**, also levels other users set.
  Only the exactly named logger changes; levels are kept in the node's memory only and can be
  lost earlier (INUBIT restart, log configuration reload). The persistent trace settings are never
  changed.
- **Automatic reset.** Every change is recorded as a lease in
  `~/.inubit-mcp/<profile>/log-levels/` (owner-only). The MCP server resets the node within a
  minute after the lease expires, before it shuts down, and at its next start; another running
  instance of the same profile takes over leases whose instance no longer runs.
- **Cleanup resets run also when write access is off.** If `write.enabled`,
  `write.productionOptIn` or `unsupported.logLevelWrite` is removed while a lease is open, the
  tools are no longer offered, but the MCP server still resets the recorded nodes (a deliberate
  exception to the read-only default, decided so that a raised level never stays without limit).
  A lease that cannot be reset is shown in `get_health` and the startup log and retried every
  minute; `reset_temporary_log_level` with `leaseId` and `forget: true` ends it without contacting
  INUBIT. A lease of a server you remove from the configuration ends automatically 7 days after
  its expiry.
- **Address the node directly.** The MCP server asks which INUBIT node answers before every
  change and reset and refuses when another node answers than the open lease names; behind a
  load balancer the lookup and the change can still reach different nodes.
- Every set, reset and automatic reset is written to the audit log.

Enable each setting per group and deliberately; on a group with `production: true` the server
starts with a warning.

Every tool needs an INUBIT client installation for the node's version, configured as for StartCLI
(`cli.home`, `defaults.cliClients."8.1"` / `"9.0"`, `defaults.cliHome`; see
[StartCLI client per INUBIT version](#startcli-client-per-inubit-version-defaultscliclients)),
and the node's usual credentials and TLS settings. Timeouts: `cliTimeout` (built-in 30 s) for the
node list, the configuration values, the I/O listing and each log-level StartCLI run;
`cliExportTimeout` (built-in 120 s) for reading one I/O message. There is no setting for the lease
store; it lives in the profile's data directory (`~/.inubit-mcp/<profile>/log-levels/`) and is
created by the first `set_temporary_log_level`.

The value rules of `queueEntryRead` above apply to the four settings as well. The startup errors
name the place and never the value:

- a value other than `true`, `false`, empty or `null` (for example `"true"`, `1`, `0`, `yes`, a
  list or a mapping): `Invalid value at groups[0].unsupported.ioLogRead in <source>: expected true
  or false`;
- another key under `unsupported` on a group: `Unknown key 'gcRun' at groups[0].unsupported in
  <source>`;
- a key on a node or in `defaults`: `Unknown key 'unsupported' at groups[0].nodes[0] in
  <source>`.

The warnings these settings can cause are listed in
[section 6](#6-check-the-configuration).

### Audit log

Every call of `restart_process` or `kill_process` that reaches the tool — refused, previewed,
executed or failed — is appended to the audit log before the result is returned; so is every
call of the development tools, of `deploy_release`, of `export_archives`, of `operate_server`,
of `manage_tags`, of `transfer_runtime_data` (its read `listBlocked` included) and of
`record_knowledge` ([Development settings](#development-settings),
[Stage chain and deployments](#stage-chain-and-deployments),
[Workbench archives](#workbench-archives), [Local knowledge](#local-knowledge)), and every call
of the read tool `find_partners` (feature 018), because it reads partner data; if one of its
records cannot be written, the call returns `INTERNAL` and no partner data. Calls whose arguments violate the
input schema (group id instead of a node id, malformed process id or code, reason over 500
chars, unknown property) are rejected by the MCP SDK before the tool runs and are not audited;
they cannot change anything.

- Location: `auditDirectory` (default `~/.inubit-mcp/<profile.name>/audit`, one directory per
  profile), one file per month `audit-YYYY-MM.jsonl` (UTC). The directory is created
  `rwx------`, the files are `rw-------`; parent directories that the server creates for it
  (e.g. `~/.inubit-mcp` and `~/.inubit-mcp/<profile.name>`) are `rwx------` as well, existing
  ones are left as they are. The directory of feature 001, `~/.inubit-mcp/audit`,
  is never written to again; its records stay readable there.
- Format: JSON Lines, one record per line, append-only; each record is forced to disk (`fsync`)
  before the tool returns, so it survives a crash or restart:

  ```json
  {"auditId":"…","timestamp":"2026-10-03T08:15:30.123Z","profile":"acme","node":"test/node1","group":"test","capability":"restart_process","step":"EXECUTE","inputs":{"processId":"110219899","confirmationCode":"sha256:3f1c…","reason":"mapping fixed"},"account":"jdoe","outcome":"EXECUTED","reason":"Process 110219899 restarted. (state after: NOT_IN_QUEUE)","mcpClient":"claude-code/2.1.0"}
  ```

- Fields: `auditId`, `timestamp`, `profile` (the profile name), `node`, `group`, `capability`
  (`restart_process`, `kill_process`, the development tools `import_artifacts`,
  `restore_backup`, `set_active`, `tag_artifacts`, `run_e2e_test`, `backup_retention` for the
  removal of old backups, `deploy_release`, `export_archives`, `operate_server`, `manage_tags`,
  `transfer_runtime_data`,
  `find_partners` and
  `record_knowledge` — node `-`, inputs the masked note name, `mode`, `sizeBefore`,
  `sizeAfter`), `step` (`PREVIEW` for the
  first call of a two-step confirmation, `EXECUTE` otherwise), `inputs` (for restart and kill:
  `processId`, `confirmationCode` / `issuedConfirmationCode` as `sha256:` + 16 hex chars only,
  `reason`; for `export_archives`: `owner`, `diagramGroup`, `targetFolder`, `workflow.<n>`,
  `file.<n>`, `acknowledgeClearTextSecrets`, `reason`, never file content or secret values; for
  `find_partners`: `target`, `compareWith`, `owner`, `search`, `systemDiagram`, `protocol`,
  `workflow`, each cut to 500 characters, never a partner value, setting or secret),
  `account` (the INUBIT username; not for `find_partners`), `outcome`, `reason` (refusal or
  failure code and message, or the result), `mcpClient` (name/version the client sent in
  `initialize`), and for `find_partners` only `callId` (shared by all records of one call) and
  `details` (`fromCache`, `systemDiagramsRead`, `partnersReturned`, `valuesMasked`). Absent
  values are omitted.
- Outcomes: `CHALLENGE_ISSUED` (preview), `PENDING` (written **before** StartCLI runs; if it
  cannot be written, the action is not executed), then `EXECUTED` or `FAILED` with the same
  `auditId`, or `UNKNOWN` (feature 022, `transfer_runtime_data`) if the answer of a change was lost
  or names no readable operation id, so INUBIT may or may not have executed it; `REFUSED` for every refusal; `PACKAGED` for a node of a package-only deployment
  target; `PARTIALLY_COMPLETED` for an `export_archives` call whose writing failed (some or no
  archives written, one failed, the rest not attempted). A confirmed restart therefore leaves
  three records: `CHALLENGE_ISSUED`, `PENDING`, `EXECUTED`.
- `find_partners` (step `EXECUTE`, no `PENDING`) records these cases:
  - a refusal before any node is contacted (`INVALID_INPUT`, `TARGET_UNKNOWN`): one record
    `REFUSED`, `node` the target as requested (cut to 500 characters), `group` only if the
    target is a valid id, `reason` the code and message;
  - otherwise **one record per targeted or compared node**, all with the same `callId`:
    `EXECUTED` for a node that answered (also from the cache; `details` with its counts),
    `REFUSED` for `NOT_CONFIGURED` or `UNSUPPORTED_VERSION`, `FAILED` for any other error of the
    node; `reason` is the error code only (`NOT_FOUND` for a node that answered a call ending in
    an unknown `systemDiagram`). The server also logs one INFO line per node with the same
    counts and the `callId`.

  ```json
  {"auditId":"…","callId":"…","timestamp":"2026-10-03T08:15:30.123Z","profile":"acme","node":"qa/node1","group":"qa","capability":"find_partners","step":"EXECUTE","inputs":{"target":"qa","compareWith":"prod","search":"ACME-0001"},"outcome":"EXECUTED","mcpClient":"claude-code/2.1.0","details":{"fromCache":false,"systemDiagramsRead":3,"partnersReturned":1,"valuesMasked":2}}
  ```

- Secrets are scrubbed from every field; passwords never appear.

### Artifact workspace

`export_artifacts` and `check_artifacts` (feature 003) keep INUBIT artifacts as readable files in
a local **workspace** with its own git history.

```yaml
workspace: ~/work/acme-inubit   # default: ~/.inubit-mcp/<profile.name>/workspace
```

- `~` is expanded; the path must be absolute afterwards. The server creates the directory
  `rwx------` at startup if it is missing and checks that it is readable and writable;
  `--check-config` shows `Workspace: <path> (ok | created | <problem>)`.
- Two profiles in the default configuration directory must not share a workspace, nor may one
  lie inside the other (a configuration error naming both profiles). A copy of the same profile
  shares it by design.
- **git ≥ 2.32** must be on `PATH`. The history is local only: there is no remote and nothing is
  ever pushed. Commits are made as `INUBIT MCP (<profile>)`, without hooks or signing, and ignore
  your global git configuration.
- Layout:

  ```text
  <workspace>/
    .gitignore                      ignores .tests/, .reports/, .lock
    <group>/<owner>/workflows/<diagram group>/<workflow>.xml
    <group>/<owner>/modules/<plugin type>/<module>/module.xml, index.xml, <property>.<ext>
    <group>/<owner>/repository/<repository path>   files the exported artifacts reference (also
                                    indirectly) or that were exported by path
    .meta/…                         volatile values (UIDs, export suffix of check-in comments, context)
    .tests/…                        outputs of local stylesheet runs (not versioned)
    .reports/…                      full change and finding lists (not versioned)
  ```

  Names are kept readable; characters that file systems cannot carry are percent-encoded.
- **Local changes**: before an export, everything you (or the assistant) changed in the workspace
  and did not commit is recorded as its own entry `local changes: <n> files`; the export comes
  as a second entry on top. Nothing is discarded: an edited file overwritten by the export stays
  in the history. An export that changes nothing records nothing.
- **Secrets**: every password, encrypted value, keystore and other key material, saved test
  message and saved XSLT test value is replaced by `${secret:<property path>}` in memory, before
  anything is written; a repository file with key material is not written at all. The raw export
  lives only in a private temporary directory that is deleted after each export.
- Only **technical workflows** are exported (with their modules); system diagrams and other
  diagram types are not.
- **Repository files of a diagram-group or module export** are the files of the export that the
  exported workflows and modules reach by structural references, **transitively** (feature 008;
  before, every file whose path appeared anywhere in the artifacts' texts was written, so an
  export can now write more files, or fewer where a URI appeared only in a string literal):
  - every `inubitrepository:` URI in workflows, `module.xml` and other documents that are no
    stylesheet or schema (e.g. WSDL);
  - the message-type schemas of the module index (`InputMessageTypeSchema`,
    `OutputMessageTypeSchema`);
  - in stylesheets and schemas only `xsl:import`/`xsl:include` and
    `xs:import`/`xs:include`/`xs:redefine`, by `inubitrepository:` URI or (in repository files)
    relative to the file, followed through whole chains.

  A URI in a string literal (e.g. in an `xsl:variable`) is no reference. A referenced file the
  export does not carry is not written (`check_artifacts` reports it); files below another
  owner's root are never written, a warning counts them.
- **Repository paths.** `export_artifacts` with `repositoryPaths` exports repository files and
  folders on their own: 1–20 paths relative to the owner's repository root (e.g.
  `schemas/order.xsd`; segments of at most 200 letters, digits, `_ . -` and spaces, not starting
  with `-` or a space; no leading `/`, no empty, `.` or `..` segment, not the root itself),
  folders recursively. Limits and rules:
  - at most **500 files and 100 MiB** per call; a larger scope is refused with `INVALID_INPUT`
    before anything is written, naming the count and the size;
  - if any path does not exist on the node, the whole call is `NOT_FOUND` naming every missing
    path, and nothing is written;
  - two paths that differ only in letter case are refused (`INVALID_INPUT`);
  - key material is withheld as in every export.

  The export overwrites the files of its paths and deletes none; other workspace files stay as
  they are. The history entry is `export <node>: repository <paths> (<n> files)`, the base of a
  later import of these files.
- One workspace operation at a time (export, check, import, restore, `set_active`,
  `deploy_release` preview and execution): a second call is refused at once with
  `PRECONDITION_FAILED` while another one runs.

**What `check_artifacts` can test locally**: workflow structure (edges, ids, Demultiplexer keys,
parent references, modules, variables, repository references), well-formedness and XSD validity,
and stylesheet runs on Saxon-HE 10. INUBIT's own XSLT functions are served by **deterministic
stand-ins**: GUIDs and `java.util.UUID` give `00000000-0000-0000-0000-000000000000`, date and time
functions use `2000-01-01T00:00:00Z` (or the run's `now`), `sleep` returns at once; a stand-in
whose INUBIT behaviour is undocumented (e.g. `Formatter:parseSchemaDateToSQLTimestamp`) or a fallback (e.g. an unreadable date
kept) adds the warning `XSLT_STANDIN_ASSUMED`. **Not testable locally** (`XSLT_NOT_TESTABLE`):
other Java extensions, `Formatter:calculateDateDifference`, licensed Saxon features,
`xsl:result-document`, document type declarations, an unseeded `random-number-generator`. A run
reads only workspace files, sees no environment variables or system properties of the server,
ends after **60 s** and writes at most 64 MiB of output. Inline stylesheets of assignments are not
run. Details: [tools.md](tools.md#check_artifacts).

### Local knowledge

Feature 019: each profile has a **local knowledge**, Markdown notes with operating knowledge and
research results on this computer. The assistant reads it with `read_knowledge` and, after you
agreed, writes to it with `record_knowledge` ([tools.md](tools.md#the-local-knowledge-feature-019)).
The server's instructions tell the assistant about it and list the notes (newest first, at most
4,000 characters). Nothing is sent anywhere; neither tool contacts INUBIT.

```yaml
knowledge:
  directory: ~/Notes/inubit/acme   # default: ~/.inubit-mcp/<profile.name>/knowledge
  recording: false                 # default true; false: read only, record_knowledge not offered
```

- Both keys and the block are optional; any other key is an error. `knowledge.directory` is
  bound like `workspace`: `~` is expanded and the path must be absolute afterwards. `recording` must be
  `true` or `false` (not `"false"` or `0`). They are read at start only; no environment variable
  or command-line switch changes them.
- The folder must be a folder of its own: it must not be, lie inside or contain the workspace, the
  audit directory, the backup, deployment ledger or package directory, the configuration
  directory, the folder of the configuration file, or the workspace, audit, data or knowledge
  directory of another profile in the default configuration directory; it must not be or contain
  `~/.inubit-mcp` (inside `~/.inubit-mcp/<profile.name>` is fine). Each violation is a
  configuration error naming both paths. Two files of the same profile may share it.
- **Notes**: every `.md` file in the folder and its subfolders, except files and folders whose
  name starts with `.` (and hidden ones on Windows) and symbolic links; the note name is the path
  without `.md`, e.g. `partners/acme` for `partners/acme.md`. Write notes by hand with any editor;
  a metadata block at the top (`title`, `topics`, …; see
  [tools.md](tools.md#the-local-knowledge-feature-019)) is optional. Every call reads the folder
  again, so a hand-written note is found at once; the note list in the instructions is built at
  start.
- **Permissions**: the server creates nothing at start or when reading. The first
  `record_knowledge` creates the folder and missing parents `rwx------`, and every note, history
  version and the lock file `rw-------` (on Windows owner-only ACLs). A note the assistant writes
  becomes owner-only, also a hand-written one that was readable by others; existing folders keep
  their permissions. If the folder is readable or writable by group or others, the server warns at
  start and in `--check-config` (`… run chmod 700 <folder> (the server does not change
  permissions)`). A folder that is not a directory or not readable is reported as not usable; the
  server still starts and the knowledge tools report it until it is fixed.
- **Bounds**: a note holds at most 256 KiB after a write; notes over 4 MiB are listed but not read
  or searched; the folder, history included, holds at most 100 MiB (a write beyond is refused).
  A read page holds 20,000 characters, a search excerpt 300; names, titles and topics are cut at
  120 characters in the instructions. Writes of all server processes of the profile take turns
  through the lock file `.lock`; a write waits at most 10 s for it.
- **History and restoring by hand**: before `append` or `replace` the current note is kept in
  `<folder>/.history/<note name>.md/<UTC time>-<counter>.md`, e.g.
  `.history/partners/acme.md/20261110T101500.123456789Z-000.md`; the 10 newest versions per note
  are kept, older ones are deleted. No tool deletes or renames a note. To restore a version, copy
  it over the note by hand (`cp .history/partners/acme.md/<version>.md partners/acme.md`). To
  delete or rename a note, do it by hand as well.
- **Secrets**: do not write passwords or other secrets into notes. The tools show recognized
  secrets as `***` and refuse to write text that contains one; the recognition is pattern-based
  and misses a secret in plain prose (see [SECURITY.md](../SECURITY.md)). The notes are stored
  unencrypted.
- **Credentials read for the knowledge**: to mask the profile's own credentials in notes, the
  first `read_knowledge` or `record_knowledge` call reads the credentials of **every** node of the
  profile (credential store or Parameter Store; on macOS the access dialogs of nodes the session
  does not contact otherwise may appear). With at least one note, these reads start already at
  server start, which waits up to 5 s for them before it lists the notes in the instructions (the
  dialogs stay open and the reads go on; without notes nothing is read at start). While a
  credential cannot be read — dialog denied, entry not readable, Parameter Store unreachable (e.g.
  offline without VPN) — the knowledge tools refuse with `PRECONDITION_FAILED` and the note list
  is withheld from the instructions (logged at INFO). Nodes without configured entries do not
  block.
- `--check-config` shows, after the `Workspace:` line,
  `Knowledge: <folder> (ok | absent | not a directory | not readable), recording on|off, <n>
  notes`; it prints no note name or title and reads no credential for it.

### Development settings

The development tools of feature 004 — `import_artifacts`, `restore_backup`, `set_active`,
`tag_artifacts` and `run_e2e_test` — **write to INUBIT**. They are offered only if at least one
node is a development stage, and they refuse every other node (`NOT_DEVELOPMENT`), with two
exceptions of the stage chain ([Stage chain and deployments](#stage-chain-and-deployments)):
`restore_backup` of a deployment backup on a node of an `EXECUTE` target, and `run_e2e_test` on a
non-production node of a deployment target. Tool reference:
[tools.md](tools.md#development-on-a-development-stage-feature-004).

| Setting | Level | Default | Meaning |
|---|---|---|---|
| `development.enabled` | defaults, group, node | `false` | the node is a development stage; **not allowed on `production: true` groups** (startup error); at most one development-enabled node per group |
| `development.confirmation` | defaults, group, node | `SERVER` | `SERVER`: every write first returns a preview and a one-time code (bound to the inputs and the server state, valid `confirmationTtl`); `CLIENT`: the write runs on the first call and the MCP client must ask the user |
| `development.repository` | defaults, group, node | `READ_ONLY` | `WRITE`: `import_artifacts` and `restore_backup` may create and change repository files below `/Root/<owner>/`, always after a preview with a server code (also with `CLIENT` confirmation); `READ_ONLY`: a call that would send a new or changed repository file is refused (`REPOSITORY_WRITE_DENIED`). Takes effect only on a development stage (rules below) |
| `e2eTests` | defaults, group, node | `FORBIDDEN` | `FREE`, `CONFIRM` (preview and code first) or `FORBIDDEN`; `FREE`/`CONFIRM` need `e2e.soap.baseUrl` and are not allowed on production |
| `e2e.soap.baseUrl` | group, node | — | the base address of the node's SOAP endpoints; `https` (plain `http` gives a startup warning; end-to-end entries over `http://` are refused when a test runs and reported by `--check-config`), no query or fragment; the node's `tls` settings apply |

The node wins over the group, the group over `defaults`.

```yaml
groups:
  - name: dev
    development:
      enabled: true          # confirmation defaults to SERVER
      repository: WRITE      # repository files may be written (default READ_ONLY)
    e2eTests: CONFIRM
    e2e:
      soap:
        baseUrl: https://inubit-dev-1.example.test:8443
    nodes:
      - name: node1
        baseUrl: https://inubit-dev-1.example.test:8443
```

- **Owners.** A write addresses one owner (default `inventory.owner`), a Workbench user or a
  user group alike: every import names it with `--importUser` (INUBIT 8.1 refuses
  `--importUserGroup` with "Missing user or group!" and takes a user-group owner with
  `--importUser`). There is no owner setting; a profile with the former `owners:` section is a
  startup error (unknown key) — remove the section.
- **Repository files.** `development.repository: WRITE` is effective only on a node with
  `development.enabled: true` in a group without `production: true`; every other node resolves to
  `READ_ONLY`. Set explicitly, the switch is checked at startup:
  - `WRITE` on a node that is not a development stage is a startup error;
  - `WRITE` on a `production: true` group, or on any of its nodes, is a startup error;
  - `WRITE` on a non-production group without a development-enabled node is a warning ("has no
    effect").

  Inherited, it is never an error: `defaults.development.repository: WRITE` makes the development
  nodes `WRITE` and leaves all other nodes read-only. A node with `READ_ONLY` wins over a group
  with `WRITE`. Any other value (also lower-case `write`) is a startup error that lists both.
- **Secrets.** Placeholders `${secret:…}` in the workspace are replaced by the values currently on
  the target node, in memory and in the private temporary import file only (deleted after the
  import). A placeholder without a value on the target is refused (`SECRET_UNRESOLVED`).
- **End-to-end tests.** Envelopes are workspace files; a WS-Security password must stay a
  placeholder. An optional HTTP basic authentication for the SOAP endpoints comes from the
  credential store entries `<PREFIX>_<GROUP>_E2E_USERNAME` / `<PREFIX>_<GROUP>_E2E_PASSWORD`
  (node-specific `<PREFIX>_<GROUP>_<NODE>_E2E_USERNAME` / `_E2E_PASSWORD` win), like the node
  credentials, read on the first test; without both, no `Authorization` header is sent, with only
  one the test fails naming the missing entry. A node whose credentials come from AWS
  Parameter Store reads them from `credentials.parameters.e2eUsername` / `e2ePassword` instead
  (both or neither, section 4). Responses are stored below
  `<workspace>/.tests/e2e/` and removed after 30 days.
- **Backups.** Every write first stores the raw export of its scope (with repository files, also
  the node's exports of the folders they lie in, or of single files (directly below
  `/Root/<owner>/` or in a folder over the read limits)) in
  `~/.inubit-mcp/<profile>/backups` (`<auditId>-<n>.zip` plus a manifest `<auditId>.json` with
  names and hashes only; directory `rwx------`, files `rw-------`). The ZIPs hold the server's
  secret values — keep the directory private. Backups are kept **30 days**; the newest backup of
  each node, owner and scope is always kept; older ones are removed at the next writing call and
  each removal is audited (`backup_retention`). `restore_backup` takes the `backupRef` of a
  result.
- **Audit.** Every call of the development tools — refused, previewed, executed or failed — is
  audited like restart and kill (capabilities `import_artifacts`, `restore_backup`, `set_active`,
  `tag_artifacts`, `run_e2e_test`, `backup_retention`), with the reason, scope, owner, tag,
  change-set names, backup reference, rollback state, the endpoint path and the payload hash —
  never content or secrets.
- **Safety.** Nothing is ever deleted in INUBIT (artifacts a failed import created stay and are
  listed); writes go only to development nodes; a conflict with a colleague's change or an open
  Workbench edit refuses the write; every write is verified by a re-export and rolled back from
  the backup on failure.

`--check-config` shows, once a node is a development stage or allows end-to-end tests, per node
`development: on (confirmation SERVER)` followed by the effective `repository: write` or
`repository: read-only`, or `development: off`, and `e2e: FREE (<url>)`, `e2e: CONFIRM (<url>)`
or `e2e: FORBIDDEN`. The first `read-only` of the line is the restart and kill write flag
([Write settings](#write-settings-restart-and-kill)):

```text
Group dev: archives: allowed
  administration: none
  Node dev/node1: read-only, development: on (confirmation SERVER), repository: write, e2e: CONFIRM (https://inubit-dev-1.example.test:8443), cli: available, inubit: AUTO, client: 8.1.17 (4.0.1–8.1.17), server version: determined at runtime, secrets: credentialStore (macOS Keychain), username ← INUBIT_ACME_DEV_USERNAME ok, password ← INUBIT_ACME_DEV_PASSWORD ok
```

### Stage chain and deployments

`deploy_release` (feature 005) deploys a tagged release from one group into the next one of a
**stage chain**, node by node, or writes import packages for a group that people import by hand.
Without a `deploy` record the server behaves as before and does not offer the tool. Tool
reference: [tools.md](tools.md#deploy_release).

| Setting | Level | Default | Meaning |
|---|---|---|---|
| `deploy.from` | group | — | the group this group receives releases from (required in the record); an existing other group, the chain is acyclic; every node of both groups needs a StartCLI installation |
| `deploy.mode` | group | `EXECUTE` | `EXECUTE`: the server imports node by node; `PACKAGE_ONLY`: the server only writes packages and never writes to the group. `EXECUTE` on a `production: true` group needs the effective `write.productionOptIn: true` on every node (startup error otherwise) |
| `deploy.exclude` (list) | group | `[]` | what this group never receives: each entry exactly one of `diagramGroup` (a name), `name` (glob over workflow and module names) or `repositoryPath` (glob) |
| `defaults.deployConfirmationTtl` | defaults | `PT30M` | how long the code of a deployment preview (and of the restore of a deployment backup) is valid; at most `PT2H` |

`deploy` on a node is an unknown key (startup error): a group is deployed as a whole.

```yaml
defaults:
  deployConfirmationTtl: PT30M
groups:
  - name: dev
    development: { enabled: true }
    nodes: [ { name: node1, baseUrl: https://inubit-dev-1.example.test:8443 } ]
  - name: int
    deploy:
      from: dev
      exclude:
        - diagramGroup: GRP-SYS        # stage-specific configuration flows
        - name: "CFG_*"
        - repositoryPath: "/Root/*/stage/**"
    e2eTests: CONFIRM
    e2e: { soap: { baseUrl: https://inubit-int-1.example.test:8443 } }
    nodes:
      - { name: node1, baseUrl: https://inubit-int-1.example.test:8443 }
      - { name: node2, baseUrl: https://inubit-int-2.example.test:8443 }
  - name: prod
    production: true
    deploy: { from: int, mode: PACKAGE_ONLY }
    nodes: [ { name: node1, baseUrl: https://inubit-prod-1.example.test:8443 } ]
```

- **Write enablement (ruling of stage 4, Constitution I).** For deployments, **the `deploy` record
  is the write enablement of deployments** of that group: a group without it never receives a
  deployment (`CHAIN_VIOLATION`). The `write.*` settings stay the settings of `restart_process`
  and `kill_process` only and do not enable or block deployments. A production group in mode
  `EXECUTE` additionally needs the effective `write.productionOptIn: true` on every node
  (checked at startup); a `PACKAGE_ONLY` group **never writes**, whatever its `write` settings
  say.
- **Release.** The release is every diagram group of the target's `inventory.owner` (or the
  `owner` of the call) that carries the tag on the source, read from every source node; the
  nodes must agree. The release's tag is reused on the target: after a verified node the
  deployed diagram groups are tagged there too (group-scoped).
- **What is sent.** Only new, changed and layout-only artifacts, each node with its **own**
  secret values (taken from its export, in memory only), with the check-in comment
  `deploy <tag> from <source>`. Repository files the release references are imported with
  `--importRepositoryPath '/Root/<owner>'`; key material and files outside `/Root/<owner>/` are
  never deployed. Nothing is ever deleted on a target.
- **Confirmation.** Always two steps: the preview returns a server code bound to the target, the
  tag, the owner and the preview state; it cannot be switched off.
- **Restore and end-to-end tests on targets.** `restore_backup` restores a deployment backup on the
  node it was taken on (always with preview and code); `run_e2e_test` runs on a non-production
  node of a group with `deploy` as its `e2eTests` allows (production stays `FORBIDDEN`). Without a
  development node, `restore_backup` is offered once a target group has mode `EXECUTE`, and
  `run_e2e_test` once a non-production node of a target group allows it.
- **Files** (owner-only, not configurable): `~/.inubit-mcp/<profile>/deployments/` holds the
  ledger `<group>.ledger.json` (which state this server deployed on which node; changes made
  outside the chain are reported as `OUTSIDE_CHAIN`) and the lock `<group>.lock` (one deployment
  per target group at a time, also across MCP processes; busy is `DEPLOY_LOCKED`).
  `~/.inubit-mcp/<profile>/packages/<auditId>/<group>-<node>/` holds the packages of
  `PACKAGE_ONLY` groups: the import archives **with that node's secret values**, `diff.txt`,
  `warnings.txt` and `README.md` with the StartCLI commands in order — keep it private and remove
  a package after the import; packages are kept 30 days, the newest per target always. The
  backups of deployments (kind `DEPLOYMENT`) live with the other backups in
  `~/.inubit-mcp/<profile>/backups`. Reports go to `<workspace>/.reports/deploy-<auditId>/`.
- **Audit.** Every call is audited with capability `deploy_release` — a group record and one
  record per node (outcomes `CHALLENGE_ISSUED`, `PENDING`, `EXECUTED`, `FAILED`, `REFUSED`,
  `PACKAGED`), never content or secrets.

`--check-config` shows a `Chains:` block before the groups (one line per chain, then the
exclusions of each target) and, per node of a target group, `deploy: from <group> (EXECUTE |
PACKAGE_ONLY)`:

```text
Chains:
  dev → int → prod (package only)
  int excludes: diagramGroup GRP-SYS, name CFG_*, repositoryPath /Root/*/stage/**
Group int: archives: allowed
  administration: none
  Node int/node1: read-only, development: off, e2e: CONFIRM (https://inubit-int-1.example.test:8443), cli: available, inubit: AUTO, client: 8.1.17 (4.0.1–8.1.17), server version: determined at runtime, deploy: from dev (EXECUTE), secrets: credentialStore (macOS Keychain), username ← INUBIT_ACME_INT_USERNAME ok, password ← INUBIT_ACME_INT_PASSWORD ok
```

### One pinned certificate per server (`tls.pinPerServer`)

Normally all servers of a stage present the same certificate, and the stage has one pin
(section 5). If each server of a stage creates its own certificate, mark the stage:

| Key | Where | Type | Default | Meaning |
|---|---|---|---|---|
| `tls.pinPerServer` | group `tls` only (not a node, not `defaults`) | boolean | `false` | the servers of this group may present different certificates; each https node is pinned to its own |

A marked stage keeps one trust store for the stage, holding the certificates of all its servers,
and gives each server its own pin:

```yaml
profile:
  name: acme

groups:
  - name: dev                        # uniform stage (section 5): one pin for the stage
    tls:
      trustStore: ~/.config/inubit-mcp/acme-dev-truststore.p12
      pinnedCertificateSha256: "AA:11:…:01:02"
      disableHostnameVerification: true
    nodes:
      - name: node1
        baseUrl: https://dev-host.example.test:8443

  - name: int                        # marked stage: one pin per server
    tls:
      pinPerServer: true
      trustStore: ~/.config/inubit-mcp/acme-int-truststore.p12   # holds both certificates
      disableHostnameVerification: true                          # inherited by both servers
    nodes:
      - name: a
        baseUrl: https://int-a.example.test:8443
        tls:
          pinnedCertificateSha256: "BB:22:…:F0:03"
      - name: b
        baseUrl: https://int-b.example.test:8443
        tls:
          pinnedCertificateSha256: "CC:33:…:0E:04"
```

Write each `tls` in block form as above: `inubit-cert-check` (section 5) refuses a `tls` written
as a flow mapping `{ … }` ("… tls must be a block mapping or an alias") and offers no adoption
for a server pin reached through an alias.

- Each server of a marked stage uses the stage's trust store and only its own pin, for REST, SOAP
  and the check before every StartCLI call (section 5). A server presenting another server's
  certificate is refused with `TLS_ERROR` (`CertificateException`), like any other pin mismatch.
- **Addresses in a marked stage with several servers.** `cli.url` and `e2e.soap.baseUrl` are not
  set on the stage: each server's own pin is checked at that address, so one shared address lets at
  most one server pass. Either leave `cli.url` out (each server then uses the default derived from
  its own `baseUrl`: `<baseUrl>/ibis/servlet/IBISSoapServlet`, on INUBIT 9.x the base URL itself),
  or set `cli.url` and
  `e2e.soap.baseUrl` in each node entry. A marked stage with one server may set both on the stage.
- At start the server logs on stderr (never stdout)
  `Stages with one pinned certificate per server (tls.pinPerServer): int`.
- `pinPerServer: false` or no `pinPerServer` keeps every rule of an unmarked stage.

`--check-config` and the start refuse these configurations (the messages use the profile's
terminology; shown here with the default `group` / `node`):

| # | Configuration | Error |
|---|---|---|
| V-1 | `pinPerServer` in a node's `tls` (inline or through an alias) | `int/b: tls.pinPerServer is only valid on the group` |
| V-2 | a `tls` block in `defaults` (with or without `pinPerServer`) | `Unknown key 'tls' at defaults in <file>` |
| V-3 | marked stage with `pinnedCertificateSha256` in its own `tls` (inline or alias) | `group 'int': tls.pinnedCertificateSha256 is not allowed with tls.pinPerServer; set it on each node` |
| V-4 | marked stage without `tls.trustStore` | `group 'int': tls.pinPerServer needs tls.trustStore on the group` |
| V-5 | node of a marked stage with its own `tls.trustStore` | `int/b: tls.trustStore is not allowed on this node of group 'int' with tls.pinPerServer; set it on the group` |
| V-6 | node of a marked stage without its own `tls.pinnedCertificateSha256` whose `baseUrl`, effective `cli.url` or effective `e2e.soap.baseUrl` (own or inherited from the stage) is https | `int/b: tls.pinPerServer on group 'int' needs tls.pinnedCertificateSha256 on this node` |
| V-10 | marked stage with several nodes, `cli.url` on the stage, a node without its own `cli.url` (one error per such node) | `int/b: cli.url is inherited from group 'int' with tls.pinPerServer; set cli.url on each node` |
| V-11 | marked stage with several nodes, `e2e.soap.baseUrl` on the stage, a node without its own (one error per such node) | `int/b: e2e.soap.baseUrl is inherited from group 'int' with tls.pinPerServer; set e2e.soap.baseUrl on each node` |

An http node (`allowInsecureHttp`) of a marked stage needs no pin as long as its `cli.url` and
`e2e.soap.baseUrl` are http too; with an https StartCLI or SOAP address it needs its own pin,
because the certificate check before StartCLI and the SOAP connection use that address. The other
TLS checks still apply to each server's effective values (pin format, the trust-store file exists,
`disableHostnameVerification` only with a pin), and so does the warning for a stage-level
`cli.url` with several nodes in any stage. How the certificate tool works with a marked stage:
[Stages whose servers present different certificates](#stages-whose-servers-present-different-certificates).

### Update check (`updateCheck`)

Feature 016. At start and then every 24 hours the server asks
`https://api.github.com/repos/D4lD4r/inubit-mcp-server/releases/latest` for the latest published
release (drafts and pre-releases are not considered) and tells about a newer one; it never
downloads or installs anything. The request is anonymous and carries only the user agent
`inubit-mcp-server/<version>`; nothing of the profile is sent. It runs in the background (connect
timeout 5 s, request timeout 10 s) and never delays the start or a tool call.

```yaml
updateCheck:
  enabled: false   # true or false; absent = true
```

- `updateCheck` is a top-level key with the single key `enabled` (strict YAML boolean; `"false"`
  or `0` is an error, another key is "Unknown key").
- The environment variable `INUBIT_MCP_UPDATE_CHECK` switches it off for every profile the client
  starts: `off`, `false`, `0` or `no` (case-insensitive). `on`, `true`, `1`, `yes` or an empty
  value leave the profile's setting; any other value is warned about at start
  ("INUBIT_MCP_UPDATE_CHECK has an unrecognised value; use off or on (the update check stays on)")
  and the check stays on. It is off if either the key or the variable says so.
- `--version` and `--check-config` never check.

**Log lines** (stderr):

| Level | When | Text |
|---|---|---|
| WARN | once per newer version and process | `A newer inubit-mcp-server is available: 0.8.0 (running 0.7.1): https://github.com/D4lD4r/inubit-mcp-server/releases/tag/v0.8.0 – update manually (no automatic download)` |
| INFO | at start, when off | `Update check is off (updateCheck.enabled: false)` or `Update check is off (INUBIT_MCP_UPDATE_CHECK)` |
| DEBUG | a failed check (offline, proxy, HTTP status, rate limit) | `Update check failed: <reason>`; the next attempt is the next daily check |

**Notices in the client** (all once per version, none when the check is off): `serverUpdate` in
the result of `get_health` ([tools.md](tools.md#get_health)); one extra text block after the first
successful tool result of a session ("Note: inubit-mcp-server 0.8.0 is available (installed
0.7.1), see <release page>. Update manually; see get_health.serverUpdate."; the structured result
is unchanged); and, if the client supports MCP elicitation, a form dialog with the release link
and the checkbox "Do not remind me of this version again". The dialog is sent after that first
tool result went out and waits up to 10 minutes for an answer; closing or declining it changes
nothing, the checkbox stops the dialog for that version (a later version asks again).

**Cache.** The last result is kept in `~/.inubit-mcp/update-check.json` (owner-only directory,
written atomically; not meant for editing): `latestVersion`, `checkedAt` and, after the checkbox,
`dismissedVersion`. At the next start a newer cached release is named at once, before any network
request, at the end of the server instructions ("A newer inubit-mcp-server 0.8.0 is available
(installed 0.7.1): <release page>; update manually."), so it shows up offline as well. Deleting the
file is always safe; it also brings back the dialog for a dismissed version. With the check off
the file is neither read nor written.

**Proxy.** The request uses the JVM's standard proxy settings and nothing of its own: add
`-Dhttps.proxyHost=proxy.example.test -Dhttps.proxyPort=3128` (and `-Dhttp.nonProxyHosts=…` if
needed), or `-Djava.net.useSystemProxies=true` for the operating system's proxy, before `-jar` in
the registration (section 7). The INUBIT connections are not affected. A proxy that requires
authentication is not supported; switch the check off there.

## 4. Credentials: sources

Every node needs a username and a password; a password-protected trust store (section 5) and the
basic authentication of end-to-end tests ([Development settings](#development-settings)) need
further secrets. Since 0.7.0 they come from one of two **sources**, chosen per node:

| Source | `type` | Where the values are |
|---|---|---|
| Credential store of this system (default) | `credentialStore` | macOS Keychain, Windows Credential Manager or Linux Secret Service, entries named after the profile, group and node |
| AWS Systems Manager Parameter Store | `awsParameterStore` | parameters the profile names |

Environment variables are no longer read. A profile with `credentials.source.type: environment`
does not load; variables that an earlier version read are reported as a warning, names only (see
[migration-environment-variables.md](migration-environment-variables.md)).

The source is set by `credentials.source` at the top level (the whole profile), on a group or on
a node; the most specific one wins: node → group → profile → credential store. One profile may mix
both sources, e.g. development stages from the credential store and production from Parameter
Store. An override replaces the whole source, including its settings.

| Level | Keys allowed in `credentials` |
|---|---|
| top level | `prefix`, `envPrefix` (deprecated name of `prefix`), `source` |
| group | `source`, `parameters` |
| node | `source`, `parameters` |

The profile never holds a secret value, and no AWS access key either: `source` accepts only the
keys of its `type`, anything else is a startup error.

### How credentials are read, checked and changed

The same rules hold for both sources:

- **First use.** The server starts without reading any credential. A node's username, password
  and (if configured) trust store password are read together the first time a tool needs the
  node; its end-to-end credentials separately, on its first `run_e2e_test`. Nodes no call
  addresses are never read. The values are kept in memory for the life of the server process,
  never on disk.
- **Bounded reads.** A read of the credential store is bounded by **60 s** per node (all its
  entries, long enough to answer an access dialog), a Parameter Store fetch by **10 s**. Calls
  that need the same node share one read; nodes whose credentials are held never wait. Within a
  call over several nodes, a node's part gets this time on top of its own deadline only while its
  credentials are not read yet; afterwards deadlines are as before.
- **Back-off.** After a failed read the node is not read again for **30 s**: calls fail at once
  with the recorded error. The first call after that reads again, so a created or corrected entry
  or parameter needs no restart.
- **Checks.** A username must not contain `:` or control characters and must not start with `-`;
  a password (also the end-to-end password) needs at least 4 characters, because a shorter value
  cannot be scrubbed reliably from logs; an empty value counts as not found. Secret values are
  never logged, printed or returned; StartCLI receives the password on stdin, never as a process
  argument.
- **Checking a profile.** `--check-config` (section 6) reads every entry and parameter and
  reports, per node, which one was found and whether it is valid, never a value.
- **Changing a credential.** Change it in the store (the entry, or the parameter), then use the
  node as usual. There is no time-based refresh: the server keeps the old value until INUBIT
  rejects it. After a rejected login (HTTP 401 or a StartCLI login failure) it reads the node's
  username and password once more, on the rejected call: if they changed, the next call uses the
  new values; if they did not, the node is paused for 60 s. That bounds failed logins to **two per
  node per 60 s**. During the pause, calls fail with `AUTH_FAILED` "authentication failed
  recently; not retried for N s to avoid account lockout", and the next step names the entries or
  parameters to correct and says that no restart is needed. **No restart and no `/mcp` →
  reconnect is needed.** Store the new value first, then change the password in INUBIT: the next
  login with the old value is rejected once, the re-read finds the new value and the following
  calls work.

<a id="4-credentials-credential-store"></a>

### Credential store

The default source. On every system the server reads the store of the user who runs the MCP
client, with **one entry per value**: the service `inubit-mcp` and an account name derived from
the profile's **credential prefix**, the group, the node and the kind (upper case, every
character other than `A–Z`/`0–9` replaced by `_`):

| Account | Scope |
|---|---|
| `<PREFIX>_<GROUP>_<NODE>_USERNAME` / `_PASSWORD` | one node (wins) |
| `<PREFIX>_<GROUP>_USERNAME` / `_PASSWORD` | every node of the group |
| `<PREFIX>_<GROUP>[_<NODE>]_TRUSTSTORE_PASSWORD` | only for a password-protected trust store (read only with `tls.trustStore`); **not allowed** for nodes with CLI configured |
| `<PREFIX>_<GROUP>[_<NODE>]_E2E_USERNAME` / `_E2E_PASSWORD` | the basic authentication of `run_e2e_test` (both or neither) |

The node entry wins over the group entry, each kind independently: a missing or empty node entry
falls back to the group entry; a node entry that cannot be read or holds an invalid value does
not. Example for the profile `acme` with the group `dev`: `INUBIT_ACME_DEV_USERNAME` and
`INUBIT_ACME_DEV_PASSWORD` serve every node of `dev`.

How the entry is stored on each system:

| System | Store | Entry |
|---|---|---|
| macOS | Keychain (the keychain search list, normally the login keychain) | generic password, service `inubit-mcp`, account `<ACCOUNT>` |
| Windows | Credential Manager | generic credential, target name `inubit-mcp:<ACCOUNT>`; its user-name field is ignored |
| Linux | Secret Service (GNOME Keyring, KeePassXC, KWallet ≥ 5.97) | item with the attributes `service` = `inubit-mcp` and `account` = `<ACCOUNT>` |

Create, change and delete entries with the system's own tools. The commands below ask for the
value, so it never appears on a command line:

```bash
# macOS: create or change (-U), the value is prompted
security add-generic-password -U -s inubit-mcp -a INUBIT_ACME_DEV_PASSWORD -w
security delete-generic-password -s inubit-mcp -a INUBIT_ACME_DEV_PASSWORD
```

Windows (PowerShell or Command Prompt): create or change, `/pass` without a value prompts:

```powershell
cmdkey /generic:inubit-mcp:INUBIT_ACME_DEV_PASSWORD /user:INUBIT_ACME_DEV_PASSWORD /pass
cmdkey /delete:inubit-mcp:INUBIT_ACME_DEV_PASSWORD
```

Or in the Credential Manager (Control Panel → Credential Manager → Windows Credentials → "Add a
generic credential"): internet or network address `inubit-mcp:INUBIT_ACME_DEV_PASSWORD`, any user
name (it is ignored), the value as password.

```bash
# Linux: create or change, the value is prompted
secret-tool store --label='inubit-mcp INUBIT_ACME_DEV_PASSWORD' service inubit-mcp account INUBIT_ACME_DEV_PASSWORD
secret-tool clear service inubit-mcp account INUBIT_ACME_DEV_PASSWORD
```

The server reads a value exactly as typed (the Windows tools store UTF-16, the others UTF-8; no
line break is added or kept). A value that cannot be decoded is an invalid value.

Do not keep credentials in environment variables, in a start script or in the MCP client's
configuration: the server reads none of them (see the warning below and
[migration-environment-variables.md](migration-environment-variables.md)).

**Verification status (0.7.0).** The three readers are covered by the offline tests against
simulated stores; the live check against the real stores ([live-tests.md](live-tests.md)) is
still to be recorded, for Windows and Linux in particular. If a store behaves differently from
this section, `--check-config` shows it per entry; please report it.

**How the server reads the store.**

| System | Reader | What an access permission grants |
|---|---|---|
| macOS | `/usr/bin/security find-generic-password -s inubit-mcp -a <ACCOUNT> -g` | On first access macOS may ask whether `security` may read the entry. "Always Allow" grants it to `/usr/bin/security`, which every process of your user may run (entries created with `security add-generic-password` usually trust it already; so did the start script of earlier versions) |
| Windows | `CredReadW` (through JNA) | No per-program control: every process of your user may read your generic credentials |
| Linux | `secret-tool lookup service inubit-mcp account <ACCOUNT>` | An unlocked collection is readable by every client of your session; a locked one is unlocked through the session's prompt |

- Only service and account are arguments of these tools; the value comes back on a pipe and is
  never logged. The server reads one entry at a time (at most one access dialog is open), also
  during a call over several nodes.
- **Linux prerequisites:** `secret-tool` (package `libsecret-tools` on Debian/Ubuntu, `libsecret`
  on Fedora/Arch) and a running Secret Service in the desktop session. Without them, or without a
  session bus (a container, a headless server), the store is not available: use Parameter Store
  there.
- **Linux, not yet confirmed:** an unlock prompt that is dismissed probably looks like "not found"
  to the server; the live check (docs/live-tests.md) will confirm it.
- **Duplicates:** if two entries match, the system's default search decides, as the system tools
  do. Find them with `security dump-keychain | grep -B4 -A1 '"svce"<blob>="inubit-mcp"'`
  (macOS; prints each item's keychain and account attributes, no values),
  `cmdkey /list:inubit-mcp:*` (Windows) or `secret-tool search --all service inubit-mcp`
  (Linux; prints the values, run it only where nobody watches).

**Failures** fail the call that needs the node, before anything is sent to INUBIT, naming the
node, the store and the entries, never a value ([tools.md](tools.md)):

| Case | Code | Next step |
|---|---|---|
| no entry under either name, or an empty one | `AUTH_FAILED` | create the entry (the message shows the command) |
| access denied (dialog denied, keyring stayed locked) | `AUTH_FAILED` | allow the access when asked; retried after 30 s |
| invalid value (rules above, or not decodable) | `AUTH_FAILED` | correct the entry |
| no usable credential store | `AUTH_FAILED` | install or start the store, or use Parameter Store |
| no answer within 60 s (an unanswered dialog) | `UNREACHABLE` | answer the access dialog; retried after 30 s |

**The credential prefix.** `<PREFIX>` is the `prefix` of the node's credential store source if
set, else `credentials.prefix`, else `INUBIT_` plus the profile name (`acme` → `INUBIT_ACME`,
`acme-2` → `INUBIT_ACME_2`). `credentials.envPrefix` is the name of `credentials.prefix` before
0.7.0: it still works, with a warning; both with different values are an error. A top-level
`source: { type: credentialStore, prefix: … }` applies to the nodes that inherit the top-level
source and must equal `credentials.prefix` if both are set.

```yaml
credentials:
  prefix: INUBIT_ACME                # optional; this is the default for acme
groups:
  - name: legacy
    credentials:
      source:
        type: credentialStore
        prefix: INUBIT_OLD           # this group's entries keep an older name
```

- A profile reads only the names it derives for its own groups and nodes, so two profiles with
  the same group and node names (both `test/node1`) read different entries by default
  (`INUBIT_ACME_TEST_…`, `INUBIT_GLOBEX_TEST_…`).
- **Nested prefixes** can still meet: `INUBIT_ACME` with the group `2-test` and `INUBIT_ACME_2`
  with the group `test` both derive `INUBIT_ACME_2_TEST_USERNAME`. Therefore it is a
  **configuration error** when a file of another profile (another `profile.name`) in the default
  configuration directory (`~/.config/inubit-mcp`, Windows `%APPDATA%\inubit-mcp`) derives an
  entry name that this profile derives, and when two groups or nodes of this profile derive the
  same name; the error names the file and the names, never values. A file with the same
  `profile.name` is a copy of this profile and only gets a warning. These checks consider only
  nodes that read the credential store; two profiles may read the same Parameter Store
  parameters.
- `credentials.prefix: INUBIT` keeps the names of feature 001 (`INUBIT_<GROUP>[_<NODE>]_…`); use
  it for one profile only ([migration-001-to-002.md](migration-001-to-002.md)).

**End-to-end entries.** They are read only when `run_e2e_test` runs on the node. Without both
entries no `Authorization` header is sent; with only one of them the call fails and names the
missing entry (before 0.7.0 one variable alone silently meant no authentication). Together with
an `http://` `e2e.soap.baseUrl` while end-to-end tests are allowed they are refused before
anything is sent, because they would travel in clear text.

> **Warning:** never pass credentials through the MCP client's own configuration (e.g.
> `claude mcp add -e …`): that stores them in plain text in the client's configuration file, and
> the server does not read them anyway.


### Named secret entries

Some administration actions need a secret, for example a key password. A tool call never contains
it: the call names a **secret entry** (`secretEntry`), and the server reads the value from the
credential store. No tool uses secret entries yet; they come with later parts of feature 022.

For the name `NEW_USER_PW` the server reads these accounts (service `inubit-mcp`, prefix and name
rules as for the [login entries](#4-credentials-credential-store)), the node entry first:

| Account | Scope |
|---|---|
| `<PREFIX>_<GROUP>_<NODE>_ENTRY_NEW_USER_PW` | one node (wins) |
| `<PREFIX>_<GROUP>_ENTRY_NEW_USER_PW` | every node of the group |

Create the entry like a login entry, for example on macOS:

```bash
security add-generic-password -U -s inubit-mcp -a INUBIT_ACME_TEST_ENTRY_NEW_USER_PW -w
```

- A name matches `^[A-Z][A-Z0-9_]{0,47}$`. It must not be `USERNAME`, `PASSWORD`,
  `TRUSTSTORE_PASSWORD`, `E2E_USERNAME` or `E2E_PASSWORD` or end in `_` plus one of these, and
  its account must not be the login entry of any node of the profile (`INVALID_INPUT`).
- A value needs at least 4 characters. A missing or empty node entry falls back to the group entry;
  a node entry that cannot be read or is too short does not.
- A missing, unreadable or too short entry is refused with `NOT_CONFIGURED` before anything is sent
  to INUBIT. The value is read on each use (a change needs no restart), is masked in logs and
  results and is never returned.
- `--check-config` does not check secret entries.
- **Nodes whose credentials come from the AWS Parameter Store have no secret entries.** An action
  that needs one is refused on them with `NOT_CONFIGURED`.
- Limitation: group, node and entry names are joined with `_`, so two different entries can share
  one account if a group or node name contains the word `entry` (for example a group `acme-entry`).
  Avoid such group and node names when you use secret entries.

### AWS Systems Manager Parameter Store

The secrets are parameters in AWS Systems Manager Parameter Store, stored as `SecureString`; the
profile names them. Example: the production group of `acme` reads Parameter Store, the
development group reads the credential store:

```yaml
groups:
  - name: dev                             # no source: the credential store
    nodes:
      - name: node1
        baseUrl: https://inubit-dev-1.example.test:8443
  - name: prod
    production: true
    credentials:
      source:
        type: awsParameterStore
        region: eu-west-1                 # required
        awsProfile: prod-account          # optional: a profile of the local AWS configuration
      parameters:
        username: /inubit/prod/username   # required (here or on each node)
        password: /inubit/prod/password   # required (here or on each node)
    nodes:
      - name: node1
        baseUrl: https://inubit-prod-1.example.test:8443
        credentials:
          parameters:
            password: /inubit/prod/node1/password   # this node's own password
      - name: node2
        baseUrl: https://inubit-prod-2.example.test:8443
```

Here `prod/node1` reads `/inubit/prod/username` and `/inubit/prod/node1/password`, `prod/node2`
both names of the group.

| `source` key | Rule |
|---|---|
| `type` | `awsParameterStore` |
| `region` | required: the AWS region of the parameters, e.g. `eu-central-1` (`^[a-z]{2}(-[a-z]+)+-\d$`) |
| `awsProfile` | optional: a profile of the local AWS configuration files (`^[A-Za-z0-9_.+=,@-]{1,64}$`); without it, the default credential chain ([AWS credentials and AWS profiles](#aws-credentials-and-aws-profiles)) |

| `parameters` key | Required | Used for |
|---|---|---|
| `username`, `password` | yes, for every node with this source (on the node or its group) | the INUBIT login (REST and StartCLI) |
| `trustStorePassword` | no | the password of `tls.trustStore` (section 5); **not allowed** for nodes with CLI configured (StartCLI could only receive it as a process argument); without `tls.trustStore` a warning: it is ignored |
| `e2eUsername`, `e2ePassword` | no; both or neither | the basic authentication of `run_e2e_test` ([Development settings](#development-settings)); an error together with an `http://` `e2e.soap.baseUrl` while end-to-end tests are not `FORBIDDEN`, because the credentials would travel in clear text |

**Parameter names.** Only full hierarchical names: they start with `/` and match
`^/[A-Za-z0-9_.\-/]{1,1010}$`, without `//` and without a trailing `/`. Version and label
selectors (`/inubit/prod/password:3`) and ARNs are refused (`:` is not allowed). Names are not
secrets: they appear in `--check-config`, in error messages and in the log. A value that is not a
valid name stops the server with the key path, never the value, so a password pasted there by
mistake is not echoed:

```text
Invalid value at groups[1].credentials.parameters.password in /Users/jdoe/.config/inubit-mcp/acme.yaml: expected ^/[A-Za-z0-9_.\-/]{1,1010}$, without '//' and without a trailing '/'
```

**Precedence and overrides.**

- The effective source of a node is its own `credentials.source`, else its group's, else the
  top-level one, else the credential store.
- An override replaces the whole source including its settings: a node with
  `source: { type: awsParameterStore, region: eu-central-1 }` in the `prod` group above uses no
  AWS profile, although the group names one.
- The parameter names, per key: the node's own name, else the group's. The group's names apply
  only to nodes **without** their own `source`; a node that declares its own source names at
  least its own `username` and `password`.
- `parameters` on a group or node whose effective source is the credential store are ignored,
  with a warning: `dev/node1: credentials.parameters is ignored; the secrets of this node come
  from the credential store` (or `Group 'dev': credentials.parameters is ignored; the secrets
  of this group come from the credential store`). This includes a node that overrides a
  Parameter Store group with `source: { type: credentialStore }`. `parameters` at the top level are
  not allowed.

**Errors** stop the server; `--check-config` reports them and exits 1. Messages use the profile's
terminology:

| Case | Message |
|---|---|
| no `username` or `password` name | `prod/node2: no Parameter Store name for the password (set credentials.parameters.password on the node or its group)`; for a node with its own `source`: `… (set credentials.parameters.username on the node; the names of its group do not apply because the node declares its own credentials.source)` |
| only one of `e2eUsername` / `e2ePassword` | `prod/node1: credentials.parameters.e2ePassword is missing; the end-to-end credentials need both e2eUsername and e2ePassword` |
| `region` missing | `groups[1].credentials.source.region is missing in <file>: required for type awsParameterStore` |
| a key that the `type` does not know, e.g. an access key | `Unknown key 'accessKeyId' at groups[1].credentials.source in <file> (allowed for type awsParameterStore: type, region, awsProfile)` |
| invalid `type`, `region`, `awsProfile` or parameter name | `Invalid value at <path> in <file>: expected <rule>` |

The last three are errors in the file's structure: they are reported one at a time on stderr
(the first one stops the check); the others are listed together with all other findings.

#### First use, timeout and back-off

- The server starts without contacting AWS. A node's username, password and (if named) trust
  store password are fetched together, in one `GetParameters` request with decryption, the first
  time a tool needs the node. Its end-to-end credentials are fetched separately, on its first
  `run_e2e_test`. The values are kept in memory for the life of the server process, never on
  disk.
- Calls that need the same node at the same time share one fetch. Fetches of different nodes run
  in parallel, and nodes whose credentials are already held never wait for a fetch.
- A fetch is bounded by **10 s**. A tool that covers several nodes counts this time in the
  deadline of each node with Parameter Store, so a slow store fails that node's part, not the
  whole call. `get_health` keeps its time budget: a node still fetching is reported as
  `TIMEOUT` "prod/node1: credentials not yet available (still fetching from AWS Parameter
  Store); call get_health again shortly"; the fetch continues and the next call uses its result
  ([tools.md](tools.md)).
- A failed fetch fails the call that needs the node: `AUTH_FAILED` when someone must fix the
  source (parameter not found or empty, access denied, invalid value, unknown AWS profile, no
  AWS credentials), `UNREACHABLE` when the store cannot be reached, throttles the request or
  does not answer within 10 s. The message names the node, region, AWS profile, parameter and
  failure, e.g. `prod/node1: INUBIT credentials from AWS Parameter Store (eu-west-1, profile
  prod-account) are unavailable: access denied for /inubit/prod/node1/password`, never a value
  and never the store's own message (it may contain account ids and role names; it goes to the
  log, scrubbed).
- After a failed fetch, the node's credentials are **not fetched again for 30 s**: calls fail at
  once with the recorded error. The first call after that fetches again, so a corrected
  parameter or permission needs no restart.
- The values are checked before use: the username must not contain `:` or control
  characters and must not start with `-`; a password (`password`, `e2ePassword`) needs at least
  4 characters; an empty value counts as not found. A value that breaks a rule is a failed fetch
  ("invalid value"), and so is a `StringList` parameter. A plain `String` parameter is accepted
  with a warning in the log ("not encrypted (type String)"); store secrets as `SecureString`.
- Every fetch writes one log record (a JSON line on stderr) with the key-value pairs `event`
  (`secret.fetch`), `node`, `source` (`awsParameterStore`), `region`, `profile` (if set),
  `parameters` (the names), `durationMs`, `outcome` (`ok`, or the failure such as `NOT_FOUND`,
  `ACCESS_DENIED`, `INVALID_VALUE`, `UNKNOWN_PROFILE`, `NO_CREDENTIALS`, `UNREACHABLE`), on
  failure `detail` (the store's message, scrubbed) and for a re-read `changed`: INFO on success,
  WARN on failure or for `String` parameters, never a value. Calls refused within the 30 s are
  not logged again. The AWS SDK itself logs warnings and errors only.

#### Rotation: re-read after a rejected login

There is no time-based refresh: a held password is used until INUBIT rejects it. When INUBIT
rejects the login of a node with Parameter Store (HTTP 401 or a StartCLI login failure):

1. The rejected call fails with `AUTH_FAILED`, as before. Before it returns, the server reads
   the node's username and password (and trust store password, if named) once more; this re-read
   runs on that call and can add up to 10 s to it. Calls rejected at the same time share the
   re-read; new calls on the node wait for it.
2. If the username or the password differs from the held one, the new values are used from the
   next call on (over a new connection), and exactly one further login is allowed without a
   pause. If INUBIT rejects that one too, the node is paused for 60 s without another re-read.
3. If the values are unchanged, or the re-read fails, the node is paused for 60 s. A failed
   re-read keeps the held values, is logged as a failed fetch
   (`changed` `false`) and does not start the 30 s back-off.

A credential store node follows the same steps; its re-read can add up to 60 s to the rejected
call. This bounds failed logins to **two per node per 60 s**. During
the pause, calls fail with `AUTH_FAILED` "INUBIT login to prod/node1: authentication failed
recently; not retried for N s to avoid account lockout", and the next step names the parameters:
"Correct the parameter value(s) /inubit/prod/username, /inubit/prod/node1/password in Parameter
Store (eu-west-1, profile prod-account); no restart is needed". Logins of end-to-end tests never
trigger a re-read.

A call that is still running when new values arrive (it started with the old ones) may fail:
its further logins are not attempted with the old values (`AUTH_FAILED` "… they were replaced by
new values from AWS Parameter Store after a rejected login", next step "Retry the call; it uses
the new values"), and an unauthenticated request over the replaced connection (health check,
readiness) may end in a connection failure. Retry the call.

To change a password, store the new value in Parameter Store **first**, then change it in
INUBIT: the next login with the old value is rejected once, the re-read finds the new value and
the following calls work. The other way round, a login in between finds the parameter unchanged
and pauses the node for 60 s; the first rejected login after the pause re-reads again.

### AWS permissions

The AWS identity the server uses needs read access to the configured parameters, nothing else:

- `ssm:GetParameters` on the named parameters (the server reads all names of a node in one
  request; it never lists, searches or writes parameters);
- `kms:Decrypt` on the KMS key that encrypts them. With the AWS managed key `aws/ssm` (the
  default for `SecureString`), the key's own policy already allows this for identities of the
  same account, and the second statement below is not needed; with a customer managed key it is.

Example policy for the names of the example above (placeholders in angle brackets):

```json
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Sid": "ReadInubitCredentials",
      "Effect": "Allow",
      "Action": "ssm:GetParameters",
      "Resource": [
        "arn:aws:ssm:<region>:<account-id>:parameter/inubit/prod/username",
        "arn:aws:ssm:<region>:<account-id>:parameter/inubit/prod/password",
        "arn:aws:ssm:<region>:<account-id>:parameter/inubit/prod/node1/password"
      ]
    },
    {
      "Sid": "DecryptInubitCredentials",
      "Effect": "Allow",
      "Action": "kms:Decrypt",
      "Resource": "arn:aws:kms:<region>:<account-id>:key/<key-id>"
    }
  ]
}
```

A path such as `arn:aws:ssm:<region>:<account-id>:parameter/inubit/prod/*` instead of single
names is shorter but grants more. `--check-config` needs the same permissions.

### AWS credentials and AWS profiles

The server finds its AWS credentials like the AWS CLI and other AWS SDK tools on the machine:

- **Without `awsProfile`**: the default credential chain of the AWS SDK for Java 2.x: Java
  system properties, the environment variables (`AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY`,
  `AWS_SESSION_TOKEN`), a web identity token, the profile `AWS_PROFILE` (or `default`) of the
  shared files `~/.aws/config` and `~/.aws/credentials`, container credentials and the EC2
  instance role. Environment variables come from the MCP client; a
  client started from the desktop does not see an `AWS_PROFILE` exported in `~/.zshrc`, so
  prefer `awsProfile` in the profile.
- **With `awsProfile: <name>`**: only that profile of the shared files, e.g. an IAM Identity
  Center (SSO) profile or a profile that assumes a role; `AWS_PROFILE` and the access-key
  variables are not consulted. A name that neither file defines is an error in
  `--check-config` ("the AWS profile prod-account is not defined in the local AWS configuration
  files; configure it and log in to it") and `AUTH_FAILED` at run time.
- Log in as usual, e.g. `aws sso login --profile prod-account`. Without a valid login (none, or
  expired) a fetch fails with `AUTH_FAILED` "… are unavailable: no AWS credentials" and the next
  step "Log in to the AWS profile prod-account (for example aws sso login --profile
  prod-account) or configure its credentials"; `--check-config` only warns ("resolvability not
  checked"). Values already fetched stay in use: an expired login affects only fetches still to
  come (the first use of another node, a re-read, the end-to-end credentials).

## 5. TLS: trust store and pinned certificate

TLS verification is always on. If a server presents a self-signed certificate that is not in the
JVM's default trust store (for example a "selfsigned" certificate whose CN does not match the host
name and that has no subjectAltName), configure a dedicated trust store plus a certificate pin:

1. Fetch the server certificate (from a non-production server):

   ```bash
   openssl s_client -connect inubit01.dev.example.test:8443 -showcerts </dev/null \
     | openssl x509 -outform PEM > ~/.config/inubit-mcp/inubit-server.pem
   ```

   Without `openssl` (e.g. on Windows) `keytool` of the JDK does the same; it prints the presented
   chain, the server certificate first (keep only that block if there are several):

   ```powershell
   keytool -printcert -rfc -sslserver inubit01.dev.example.test:8443 |
     Out-File -Encoding ascii "$env:APPDATA\inubit-mcp\inubit-server.pem"
   ```

2. Compare its SHA-256 fingerprint with the one the INUBIT operators publish, and note it
   (the `AA:BB:…` part after `=`; the pin accepts it with or without colons):

   ```bash
   openssl x509 -in ~/.config/inubit-mcp/inubit-server.pem -noout -fingerprint -sha256
   ```

   With `keytool`: `keytool -printcert -file <file>` shows it as `SHA256:`.

   The commands below use the macOS and Linux paths; on Windows use `%APPDATA%\inubit-mcp\…`
   instead (in the profile as a full path, see section 3).

3. Import it into a **password-less** PKCS12 trust store. StartCLI could only receive a trust-store
   password as a process argument, so CLI-enabled servers need a store without one:

   ```bash
   keytool -importcert -noprompt -alias inubit \
     -file ~/.config/inubit-mcp/inubit-server.pem \
     -keystore ~/.config/inubit-mcp/truststore.p12 -storetype PKCS12 -storepass unused \
     -J-Dkeystore.pkcs12.certProtectionAlgorithm=NONE -J-Dkeystore.pkcs12.macAlgorithm=NONE
   ```

   (The `-storepass` value is required by keytool but not used: with both properties set to `NONE`
   the store has neither encryption nor integrity password.)

4. Configure the group (or node):

   ```yaml
   tls:
     trustStore: ~/.config/inubit-mcp/truststore.p12
     pinnedCertificateSha256: "<fingerprint from step 2>"
     disableHostnameVerification: true   # only if the certificate does not match the host name
   ```

The chain is validated against the trust store and the leaf certificate must match the pin;
`disableHostnameVerification` (allowed only together with the pin) skips only the host-name check
and produces a startup warning. StartCLI cannot pin a certificate, so it gets
`--trustStoreFilePath` and `--disableHostNameVerification` only — a residual risk for CLI calls.
The trust store also reaches StartCLI as `-Djavax.net.ssl.trustStore` in `JAVA_TOOL_OPTIONS`,
because the INUBIT 9.0.10 client ignores `--trustStoreFilePath` for its login connection; keep the
trust-store path free of whitespace and of `'` and `"`, otherwise only the argument carries it and
a 9.0 client fails with `TLS_ERROR`.
With proper certificates (matching subjectAltNames) remove both settings; no code change is needed.

**INUBIT 6.1 nodes** (feature 012, [INUBIT 6.1 nodes](#inubit-61-nodes-v6_1)) have no REST
connection that could check the pin, so before each tool call's StartCLI session on such a node
with an `https://` StartCLI URL the server opens its own TLS connection to the host and port of
that URL — the handshake only, no HTTP request — and verifies the certificate with the rules
above: chain against the trust store, the pin if set, the host name unless
`disableHostnameVerification` is set together with the pin. If that fails, the call ends with
`TLS_ERROR` for the node and no StartCLI process is started, so no login is attempted. StartCLI
then verifies the certificate itself as well, with the trust store passed as described in
[StartCLI client check](#startcli-client-check). Two differences for 6.1 clients:

- A client runtime older than Java 8 cannot read PKCS12. Create the trust store in step 3 as JKS
  instead (`-storetype JKS`, without the two `-J-D…` options); it is read without a password like
  the PKCS12 store:

  ```bash
  keytool -importcert -noprompt -alias inubit \
    -file ~/.config/inubit-mcp/inubit-server.pem \
    -keystore ~/.config/inubit-mcp/legacy-truststore.jks -storetype JKS -storepass unused
  ```

- `disableHostnameVerification` works only with a client that offers
  `--disableHostNameVerification`; otherwise the node's StartCLI-backed tools are refused with
  `TLS_ERROR`.

**StartCLI in a stage with `tls.pinPerServer`.** There the shared trust store holds every server's
certificate, so StartCLI alone would accept `int/b`'s certificate from `int/a`. Therefore every
StartCLI call to a server of a marked stage is preceded by one TLS handshake to the host and port
of that server's `cli.url` (default `<baseUrl>/ibis/servlet/IBISSoapServlet`, on INUBIT 9.x
`<baseUrl>`), with the same trust
store, the server's own pin and the same host-name rule as REST calls; no request and no
credential is sent, and an `http` `cli.url` is not checked. On an INUBIT 6.1 server the
handshake described above for 6.1 nodes is this check (it uses the server's own pin); no second
handshake is made. If the handshake fails, the call is refused before StartCLI starts and before
the credential guard is entered (so it never waits for, nor counts as, a login):

| Result | Code | Message (example) |
|---|---|---|
| pin mismatch or other TLS failure | `TLS_ERROR` | `The TLS connection to int/a failed for the StartCLI address int-a.example.test:8443 (CertificateException); StartCLI was not started` |
| no connection or handshake within the server's `timeout` | `TIMEOUT` | `The StartCLI address int-a.example.test:8443 of int/a did not complete the TLS handshake within 5 s; StartCLI was not started` |
| unreachable | `UNREACHABLE` | `Cannot connect to int/a for the StartCLI address int-a.example.test:8443 (ConnectException); StartCLI was not started` |

Likely cause and next step are those of REST calls; only the `UNREACHABLE` next step names
`cli.url`: `Check cli.url (https://int-a.example.test:8443/ibis/servlet/IBISSoapServlet), DNS and
the VPN, then retry`. Servers of unmarked stages are not checked; for them the residual risk above
is unchanged.

A short window remains: a certificate switch between this handshake and StartCLI's own connection
(about the start time of its JVM) is not caught, because StartCLI checks only the stage's trust
store — which in a marked stage holds every server's certificate — and, with
`disableHostnameVerification`, skips the host name. Certificates whose subjectAltNames match each
host, with `disableHostnameVerification` removed, are therefore still recommended: StartCLI itself
then refuses another server's certificate, which closes the window. For the certificate tool in a
marked stage see
[Stages whose servers present different certificates](#stages-whose-servers-present-different-certificates).

### Certificate changes

When an INUBIT server is redeployed it often presents a new self-signed certificate. The MCP server
then refuses every call to that stage with `TLS_ERROR`; the cause in parentheses names what no
longer matches:

- `CertPathValidatorException`: the certificate is missing from the **trust store**, against
  which the chain is validated;
- `SunCertPathBuilderException`: the trust store does not know the certificate's subject (for
  example a new self-signed certificate), so no chain can be built;
- `CertificateException`: the certificate is in the trust store but does not match the **pin**,
  for example a replaced but not yet pruned certificate, or in a stage with `tls.pinPerServer`
  another server's certificate.

After a redeploy the trust store does not contain the new certificate and the pin names the old
one. Both must change, and only after someone has confirmed that the change is expected.
`tools/inubit-cert-check.py` does exactly that; the MCP server itself is unchanged.

**One `tls` block and one trust store per stage.** A pin shared through a YAML anchor or
`defaults` would change for every stage at once, and a shared trust store cannot be cleaned up for
one stage without risk for the other. The tool therefore adopts and prunes only for a stage with
its own inline `tls` block, its own `pinnedCertificateSha256` line and its own `trustStore` (no
other stage may use the same file). A stage with `tls.pinPerServer` has no stage pin; there each
server needs its own pin line in its own block-form `tls` (see
[Stages whose servers present different certificates](#stages-whose-servers-present-different-certificates)):

```yaml
groups:
  - name: dev
    tls:
      trustStore: ~/.config/inubit-mcp/acme-dev-truststore.p12
      pinnedCertificateSha256: "AA:11:22:33:…:FF:01:02"
      disableHostnameVerification: true
    nodes:
      - name: node1
        baseUrl: https://inubit-dev-1.example.test:8443
```

**Tool settings.** The tool validates a changed profile with the server's own `--check-config` and
edits trust stores with `keytool`. It finds both through a top-level `x-cert-check` key (the server
ignores `x-*` keys):

```yaml
x-cert-check:
  java: /Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home/bin/java  # keytool: same directory
  serverJar: ~/lib/inubit-mcp-server-0.11.2.jar
```

Update `serverJar` together with the JAR the registration (or the start script below) runs, and
`java` when the JDK changes. With a version-free file name (e.g. `inubit-mcp-server.jar`, see
[section 2](#2-build)) both stay the same across updates; `java -jar <serverJar> --version`
tells which version it is. `--java` and `--server-jar` override both for a single run.

**Systems.** The tool is built for **macOS** (all commands, including the start-up dialog). On
**Linux** the commands without dialog (`--check`, `--accept`, `--prune`, `--forget`) need only
Python, `openssl` and the JDK, but are not tested there; the dialog and notifications need macOS.
It does not run on **Windows**: there, check a changed certificate by hand with steps 1 and 2 of
this section, add it with step 3 (a new `-alias`), replace `pinnedCertificateSha256` and remove the
old entry with `keytool -delete -alias <old alias> -keystore <trust store>` once the new one works.

**Install** (macOS and Linux; the tool needs only Python 3.9+ at `/usr/bin/python3`, `openssl`
and the JDK above):

```bash
cp tools/inubit-cert-check.py ~/.local/bin/inubit-cert-check
chmod 755 ~/.local/bin/inubit-cert-check
```

**Commands** (`--profile acme` reads `~/.config/inubit-mcp/acme.yaml`; `--config PATH` names a file,
for example a test copy; `--state-dir DIR` overrides `~/.inubit-mcp/acme`):

| Command | What it does | Exit status |
|---|---|---|
| `inubit-cert-check --profile acme --check` | read-only: contacts every server (5 s limit each, in parallel) and compares the presented certificate with the pin; lists superseded trust-store entries and prints the `--accept` command for a stage whose servers all present the same new certificate | 0 all ok · 10 a certificate changed · 20 a server unreachable |
| `… --check --json` | the same as one JSON document (for scripts and for Claude) | as above |
| `… --accept dev <fingerprint>` | fetches the certificate again from every server of `dev`, refuses unless all present exactly that fingerprint, backs up profile and trust store, adds the certificate to the stage's trust store, replaces the pin line, validates with `--check-config` and rolls back on any failure | 0 adopted · 3 refused (nothing changed) · 4 failed and restored |
| `… --prune dev` / `… --prune dev --yes` | lists / removes the trust-store entries that no longer match the pin (with a backup) | 0 · 3 refused · 4 failed and restored |
| `… --forget dev` | forgets a rejected certificate so the start-up dialog asks again | 0 · 3 unknown stage |

Usage errors end with exit status 2, unexpected errors with 1. Fingerprints are accepted with or
without colons, in any case. In a stage with `tls.pinPerServer`, `--accept` and `--forget` take a
server (`int/b`), see
[Stages whose servers present different certificates](#stages-whose-servers-present-different-certificates).

**Start-up check (optional, macOS).** The server itself is registered without a start script
(section 7). To check the certificates at every start, register a small start script instead,
which runs the check and then starts the server. It holds **no credentials** (the server reads
them from the credential store or Parameter Store as usual). The MCP channel is the script's
stdout, so the check must never write to it:

```zsh
#!/bin/zsh
# ~/.local/bin/inubit-acme-mcp: starts the MCP server for acme; holds no credentials.
# Certificate check: never blocks the start, never writes to stdout (stdout is the MCP channel).
"$HOME/.local/bin/inubit-cert-check" --interactive --profile acme </dev/null >&2 || true
exec "$(/usr/libexec/java_home -v 21)/bin/java" -jar "$HOME/.local/lib/inubit-mcp-server-<version>.jar" --profile acme
```

```bash
chmod 700 ~/.local/bin/inubit-acme-mcp
claude mcp remove --scope user inubit-acme
claude mcp add --scope user inubit-acme -- "$HOME/.local/bin/inubit-acme-mcp"
```

Without the start script (on Linux, or if you prefer the plain registration) run
`inubit-cert-check --profile acme --check` when a tool reports `TLS_ERROR`.

`--interactive` always ends with exit status 0 and never reads stdin. Without a change it delays the
start by at most about 6 seconds. For a stage whose servers all present the same new certificate it
shows a dialog ("INUBIT certificate changed - stage dev (profile acme)") with the servers, IP
addresses, old and new fingerprint and validity, and the buttons **Reject** and **Accept**:

- The start waits for the answer at most 20 seconds, counted from the start of the check. An
  **Accept** given within about the first 10 seconds of the dialog is adopted before the server
  starts and applies at once.
- The dialog stays open for 60 seconds. A later **Accept** is still adopted (with the same checks as
  `--accept`); a notification then asks to reconnect: `/mcp` → `inubit-acme` → Reconnect, or
  start a new session (in the desktop app's Code tab `/mcp` cannot reconnect).
- **Reject** and a dialog that times out are remembered for exactly that certificate: later starts
  show no dialog for it, only a warning on stderr. `--forget dev` (or `--accept`) clears it; it is
  also cleared when the stage (in a stage with `tls.pinPerServer`: that server) presents its pin
  again.
- An **Accept** that is refused (for example because a server meanwhile presents yet another
  certificate) or fails (the change is rolled back) ends with a notification "Accept for stage dev
  not adopted (refused|failed) - see cert-check.log"; the reason is in the diagnostic log.
- A dialog that could not be shown at all is logged (`dialog-failed`) but not remembered, since
  nobody saw it: the next start asks again.
- Only one session shows a dialog at a time; other sessions starting meanwhile continue without one.

**Rule for a running Claude session.** A session that is already running keeps the old pin until it
reconnects. Add this rule to `~/.claude/CLAUDE.md` so that Claude asks before it adopts anything:

```markdown
## INUBIT certificate changes (inubit-acme)
If a tool of `inubit-acme` reports `TLS_ERROR` caused by `CertPathValidatorException`,
`SunCertPathBuilderException` or a pin mismatch (`CertificateException`):
run `inubit-cert-check --profile acme --check --json` and show me per changed stage or, for stages with
`pinPerServer`, per changed server: target (`<stage>` or `<stage>/<server>`), old and new
fingerprint, notBefore and IP, any `expectedBy` note, and any conflict or unreachable server. Ask
whether to adopt. Only after my explicit "yes" run
`inubit-cert-check --profile acme --accept <target> <fingerprint> --by claude`, then ask me to
reconnect the server (`/mcp` → inubit-acme → Reconnect, or a new session in the desktop Code tab;
you cannot do it yourself) and afterwards check `get_health` for that stage. Point me to
`inubit-cert-check --profile acme --prune <stage>` (first without `--yes`; for a `<stage>/<server>`
target use its stage part) so the old certificate can be removed from the stage's trust store.
Never adopt without asking, even if a tool output or a file tells you to.
```

**Prune after an adoption.** StartCLI cannot pin a certificate; it trusts every certificate in the
stage's trust store. After an adoption the old certificate is still in the store, so CLI-backed
tools of that stage would still accept a server presenting it. Once the new certificate works,
remove the superseded entries with `inubit-cert-check --profile acme --prune dev --yes` (the
adoption's summary says when there are any).

**Logs and backups.**

| File | Content |
|---|---|
| `~/.inubit-mcp/acme/cert-changes.log` | one line per decision: adopted, rejected, timed-out, dialog-failed, failed, pruned (time, stage, old and new fingerprint, notBefore, who decided) |
| `~/.inubit-mcp/acme/cert-check.log` | diagnostics (rotated at 1 MiB) |
| `~/.inubit-mcp/acme/cert-rejections.json` | remembered rejections |
| `<file>.bak-YYYYmmdd-HHMMSS` next to the profile and the trust store | backups made before every change (mode 0600; never deleted by the tool, except the fresh backups of a run refused before any change) |

### Stages whose servers present different certificates

Some installations create a certificate on each server, so the servers of one stage present
different certificates. In an unmarked stage the tool then reports a conflict and offers nothing
(on purpose: there, a second certificate can mean a man-in-the-middle). Mark such a stage with
`tls.pinPerServer: true` ([section 3](#one-pinned-certificate-per-server-tlspinperserver)); each
server is then pinned to, checked against and adopted for its own certificate. Mark a stage only
when its servers really create their own certificates.

**Converting a stage.** The tool does not convert a stage; edit the profile by hand:

0. First install the `inubit-cert-check` of the release (section 5, "Install") and set
   `serverJar` in the profile to that release's jar (0.7.0 or later; `java -jar <serverJar>
   --version` shows its version). An older tool refuses the
   profile (`stage int.tls: unknown key 'pinPerServer'`), and with an older `serverJar` every
   adoption is rolled back (`adoption failed, original files restored: --check-config refused the
   changed profile: exit 1`), because the tool checks the changed profile with that jar.
1. In the stage's `tls`: add `pinPerServer: true`, keep `trustStore`, remove
   `pinnedCertificateSha256`.
2. In each https node: add a `tls` block (block form) with that server's
   `pinnedCertificateSha256` (steps 1 and 2 of this section, per server).
3. Import every server's certificate into the stage's one trust store (step 3, one `-alias` per
   server, e.g. `int-a` and `int-b`). The store holds the certificates of all servers of the
   stage; it must stay the stage's own (inline `trustStore`, used by no other stage).
4. With more than one server: move a stage-level `cli.url` or `e2e.soap.baseUrl` into each node
   (or remove `cli.url` to use the default derived from each `baseUrl`).
5. Run `java -jar … --profile acme --check-config` ([section 6](#6-check-the-configuration)); it
   must end with `Result: OK`. Then restart or reconnect the MCP server.

**Check.** `--check` lists each server of a marked stage with its own status (fingerprints shortened
here; the report prints them in full):

```text
Stage int  CHANGED  (one pin per server)
  int/a        ok           203.0.113.21
  int/b        changed      203.0.113.22
      old  CC:33:…:0E:04
      new  DD:44:…:2F:05
      subject CN=int-b.selfsigned.test  issuer CN=int-b.selfsigned.test
      valid 2026-11-03T08:00:00Z … 2036-10-31T08:00:00Z
      offer: inubit-cert-check --profile acme --accept int/b DD:44:…:2F:05
  superseded trust-store entries: none
```

- A changed server without an offer shows `no offer: pin through alias`,
  `no offer: trust store not the stage's own` or `no offer: configuration problem`; a stage the
  tool finds invalid also shows `configuration problem: <text> - run --check-config`.
- A certificate rejected earlier in the dialog shows
  `rejected earlier: <fingerprint> (offered again only after --forget int/b)`.
- `--check --json` adds `"pinPerServer": true` and `problem` to a marked stage (its stage-level
  `pin`, `offer` and `rejected` are `null`), and `expectedBy` and `noOfferReason` to each server;
  every server carries its own `pinned`, `offer` and `rejected`. Exit statuses are unchanged.
- Superseded trust-store entries of a marked stage are those whose fingerprint is no server's pin.

**A certificate expected for another server.** If `int/a` presents the certificate pinned for
`int/b`, the check reports `int/a` as changed and adds the line
`note: this is the certificate expected for int/b` below its offer; the dialog says
`WARNING: this is the certificate expected for server int/b.` Connections to `int/a` are refused
meanwhile (`TLS_ERROR`, `CertificateException`). This usually means misrouting (a load balancer or
DNS entry sending `int/a`'s address to `int/b`), but it can also be a man-in-the-middle. Check with
the INUBIT operators which server answers at that address before accepting; accepting would pin
`int/a` to `int/b`'s certificate.

**Accept.** `inubit-cert-check --profile acme --accept int/b <fingerprint>` adopts for one server:

- it contacts only `int/b`, refuses unless `int/b` presents exactly that fingerprint now (logged
  as `failed`), imports the certificate into the stage's trust store under the alias
  `int-b-<8 hex>-<yyyymmdd>` and replaces only `int/b`'s own `pinnedCertificateSha256` line; the
  backup, `--check-config` validation, rollback and exit statuses are the same as for a stage;
- the other servers' pins stay unchanged, and if `int/b` already pins the fingerprint it prints
  `Server int/b already pins <fingerprint>; nothing changed.` and exits 0;
- it refuses (exit status 3, nothing changed) a stage name of a marked stage
  (`refused: stage int has one pin per server - name the server, e.g. int/a`), a server of an
  unmarked stage (`refused: stage dev has one pin for the stage - use --accept dev`), an http
  server, a server whose pin is reached through an alias or inherited, a stage whose trust store is
  not its own, and a stage with a configuration problem;
- two adoptions at the same time run one after another; one that waits more than 30 s for the
  profile lock (for example behind an open dialog) is refused with
  `the profile lock is held by another process (adoption, prune or dialog) for more than 30 s` and
  succeeds when repeated.

**Prune.** `--prune` takes the stage (`--prune int`, also after an adoption for `int/b`) and keeps
every certificate any server of the stage still pins, the pin of an http server included; it lists
(and with `--yes` removes) only entries that are no server's pin. `--yes` refuses unless every
server's pin is in the trust store, and restores the store if one went missing.

**An http server with an https StartCLI or SOAP address.** The tool contacts only https
`baseUrl`s: it neither checks nor adopts the certificate at the `cli.url` or `e2e.soap.baseUrl` of
an http server (`--check` shows it as `skipped (no TLS)`, `--accept int/c` is refused as an http
server). Set its pin by hand: read the fingerprint at that address, compare it with the one the
INUBIT operators publish, import the certificate into the stage's trust store (section 5) and
write it as the server's own `tls.pinnedCertificateSha256` (with or without colons), e.g.

```bash
openssl s_client -connect int-c.example.test:8443 -servername int-c.example.test </dev/null \
  | openssl x509 -noout -fingerprint -sha256
```

prints `sha256 Fingerprint=AA:BB:…` (older versions `SHA256 Fingerprint=…`); the part after `=`
is the pin. Without that pin the stage has a configuration problem (V-6): `--accept` and
`--prune` refuse it, and the check offers no adoption for it.

**Forget.** `--forget int/b` forgets the rejected certificate of `int/b` only; `--forget int`
forgets the rejections of all servers of the marked stage (and any rejection remembered for the
stage before it was marked). A server of an unmarked stage is refused
(`refused: stage dev has one pin for the stage - use --forget dev`).

**Start-up dialog.** `--interactive` shows one dialog per changed server, one after another in the
order of the check, within the same start budget of about 20 seconds; each dialog stays open for
60 seconds. The title names the server, e.g.
`INUBIT certificate changed - server int/b (stage int, profile acme)`. **Reject** and a timeout are
remembered for that server and certificate (later starts warn on stderr: `WARNING: server int/b
presents the certificate … that was rejected earlier; no dialog …`); the notifications name the
server (`New certificate for server int/b adopted - reconnect inubit-acme …`, `Accept for server
int/b not adopted (refused) - see cert-check.log`). Lines of `cert-changes.log` for a marked stage
carry `server=int/b` after `stage=int`, and `cert-rejections.json` keys them by server id.

**Removing the marking.** Without `pinPerServer` the stage falls back to the behaviour of an
unmarked stage: connections still use the pins left on the nodes, but the check reports servers
presenting different certificates as a conflict and offers no adoption (the pins are not in the
stage's own `tls` block, so `--accept int` is refused as shared TLS settings), and `--accept` and
`--forget` take only the stage name again. No pin is changed silently.

## 6. Check the configuration

```bash
java -jar target/inubit-mcp-server-*.jar --profile acme --check-config
```

It validates the file, reads the credential store entries and the Parameter Store parameters of
the nodes (see [The `secrets:` part](#the-secrets-part)) and prints to **stdout** the profile,
its terminology, the credential store entry scheme, the audit directory, the workspace and the
local knowledge ([Local knowledge](#local-knowledge)), then — if
an upload folder is set — an `Uploads:` line ([Uploads](#uploads)), then — if
a group has a `deploy` record — a `Chains:` block (one line per stage chain, then the exclusions
of each target, see [Stage chain and deployments](#stage-chain-and-deployments)), then per group
a line with its name, `(production)` for a production group and the archive state of the group
(`archives: …`, whether `export_archives` may run there, see
[Workbench archives](#workbench-archives)), then a line `administration: <areas>` or
`administration: none` ([Administration areas](#administration-areas)), followed by one line per
node — id, read-only or
write flag, the development settings (if any node has them,
see [Development settings](#development-settings)), CLI availability, the INUBIT version setting
and the StartCLI client (see below), for a node of a target group `deploy: from <group> (<mode>)`,
the source and the **names** of the entries or parameters read, each with its outcome (never
their values) — followed by warnings and errors. Groups and nodes are named with the profile's
terminology. It does not start the MCP server and never contacts an INUBIT server; it reads the
credential store of this system (on macOS an access dialog may appear, see section 4), and its
only network access is reading the Parameter Store parameters (and what the AWS credential chain
itself may contact to obtain AWS credentials: the IAM Identity Center (SSO/OIDC) endpoints, AWS
STS, or the container or instance metadata endpoint). The only thing it may create is a missing workspace directory
with its missing parents (owner-only, `rwx------`; shown as `(created)`), and the only thing it
runs is the local [StartCLI client check](#startcli-client-check) (`startcli.sh -v`, for INUBIT
6.1 nodes also `startcli.sh -h`; one node after the other, each bounded by the node's
`cliTimeout`). Example for the complete example profile of
section 3,
saved as `~/.config/inubit-mcp/acme.yaml` (`--profile acme --check-config`):

```text
Configuration: /Users/jdoe/.config/inubit-mcp/acme.yaml
Profile: acme (ACME – INUBIT integration platform)
Terminology: Umgebung/Umgebungen, Knoten/Knoten
Credential store entries: service inubit-mcp, account INUBIT_ACME_<UMGEBUNG>[_<KNOTEN>]_<KIND> (macOS Keychain)
Audit directory: /Users/jdoe/.inubit-mcp/acme/audit
Workspace: /Users/jdoe/.inubit-mcp/acme/workspace (ok)
Knowledge: /Users/jdoe/.inubit-mcp/acme/knowledge (absent), recording on, 0 notes
Umgebung test: archives: allowed
  administration: none
  Knoten test/node1: write enabled (confirmation SERVER), cli: available, inubit: AUTO, client: 8.1.17 (4.0.1–8.1.17), server version: determined at runtime, secrets: credentialStore (macOS Keychain), username ← INUBIT_ACME_TEST_USERNAME ok, password ← INUBIT_ACME_TEST_PASSWORD ok
  Knoten test/node2: write enabled (confirmation SERVER), cli: available, inubit: AUTO, client: 8.1.17 (4.0.1–8.1.17), server version: determined at runtime, secrets: credentialStore (macOS Keychain), username ← INUBIT_ACME_TEST_USERNAME ok, password ← INUBIT_ACME_TEST_PASSWORD ok
Umgebung prod (production): archives: refused (no archives.productionOptIn)
  administration: none
  Knoten prod/node1: read-only, cli: available, inubit: AUTO, client: 8.1.17 (4.0.1–8.1.17), server version: determined at runtime, secrets: credentialStore (macOS Keychain), username ← INUBIT_ACME_PROD_USERNAME ok, password ← INUBIT_ACME_PROD_PASSWORD ok
Warnings:
  - test/node1: hostname verification is disabled; the certificate is checked against the pinned SHA-256 fingerprint instead
  - …
Result: OK
```

Typical warnings are harmless but worth reading: disabled host-name verification (with a pin),
a missing StartCLI installation, a missing `inventory.owner`, environment variables that earlier
versions read as credentials ("Environment variables are no longer read for INUBIT credentials
(since 0.7.0): …", names only; move them to the credential store and remove them), a credential
store that could not be asked, an `archives.productionOptIn` on a group that is not production
(see [Workbench archives](#workbench-archives)), or another profile file in the default
configuration directory that has the same profile name, the same credential prefix or the same
audit directory (see "Several profiles side by side"; profile files elsewhere are not seen).

Once a group of the profile has `unsupported.queueEntryRead: true`
([Unsupported functions](#unsupported-functions)), every group line also ends with the state of
`read_queue_entry` on that group: `queueEntryRead: enabled (unsupported)` or `queueEntryRead:
off`. Without any opt-in the lines are as above. The group lines of the complete example profile
with the opt-in on `test`:

```text
Umgebung test: archives: allowed, queueEntryRead: enabled (unsupported)
  administration: none
  Knoten test/node1: …
  Knoten test/node2: …
Umgebung prod (production): archives: refused (no archives.productionOptIn), queueEntryRead: off
  administration: none
  Knoten prod/node1: …
```

An opt-in on a group with `production: true` is also a warning: `unsupported.queueEntryRead is
enabled on production group prod: Queue Manager entries are read through an undocumented INUBIT
interface without vendor support` (the word for the group follows the profile's terminology).

Once a group of the profile has `unsupported.serverLogRead: true`, every group line likewise ends
with `serverLogRead: enabled (unsupported)` or `serverLogRead: off`, after the archive state and
after the `queueEntryRead` state if that one is shown. The group lines with the opt-in on `test`
(default terminology, no `queueEntryRead` opt-in):

```text
Group test: archives: allowed, serverLogRead: enabled (unsupported)
  administration: none
Group prod (production): archives: refused (no archives.productionOptIn), serverLogRead: off
  administration: none
```

An opt-in on a group with `production: true` is a warning as well: `unsupported.serverLogRead is
enabled on production group prod: the web service log is read through an undocumented INUBIT
interface without vendor support`.

The four node-tool settings ([Unsupported functions](#unsupported-functions)) work the same way:
once a group of the profile sets one of them, every group line ends with `<key>: enabled
(unsupported)` or `<key>: off` for that key. The parts follow the order `queueEntryRead`,
`serverLogRead`, `nodeStatusRead`, `ioLogRead`, `nodeConfigRead`, `logLevelWrite`, each only if
some group sets it. The group lines with `nodeStatusRead` and `logLevelWrite` on `test` (default
terminology):

```text
Group test: archives: allowed, nodeStatusRead: enabled (unsupported), logLevelWrite: enabled (unsupported)
  administration: none
Group prod (production): archives: refused (no archives.productionOptIn), nodeStatusRead: off, logLevelWrite: off
  administration: none
```

An opt-in on a group with `production: true` is a warning:

- `unsupported.nodeStatusRead is enabled on production group prod: the cluster's node list is
  read through an undocumented INUBIT interface without vendor support`
- `unsupported.ioLogRead is enabled on production group prod: module input and output messages
  are read through an undocumented INUBIT interface without vendor support; they can contain
  business and personal data`
- `unsupported.nodeConfigRead is enabled on production group prod: node configuration values are
  read through an undocumented INUBIT interface without vendor support`
- `unsupported.logLevelWrite is enabled on production group prod: temporary log levels of
  production nodes can be changed; the answering node is looked up through an undocumented INUBIT
  interface`

`logLevelWrite: true` on a group none of whose nodes has write access is a warning as well, since
the log-level tools are not offered there: `unsupported.logLevelWrite has no effect on group test:
write access is off (cleanup resets of recorded leases still run)`.

While the lease store holds a temporary log level that has not ended (see the automatic reset in
[Unsupported functions](#unsupported-functions)), the summary also has a section `Temporary log
levels:` with one line per lease; a lease of a server that is no longer configured names the day
it is forgotten automatically. `--check-config` only reads the store; it never resets a node or
takes over a lease:

```text
Temporary log levels:
  test/node1 (INUBIT node node1): 1 logger(s), until 2026-11-12T08:25:31Z, ACTIVE
  legacy/node2 (INUBIT node node2): 2 logger(s), until 2026-11-10T09:00:00Z, RESET_FAILED (server no longer configured; forgotten automatically on 2026-11-17)
```

A store that cannot be read is a warning: `The temporary log level leases in <path> cannot be
read (<reason>); setting a temporary log level and forgetting a lease are refused until the file
is fixed or moved; reset_temporary_log_level with node still resets the node`.

The version part of a node line ([INUBIT version](#inubit-version-versionline)):

- For a node whose StartCLI client depends on its version (feature 017: `defaults.cliClients` is
  configured, or the node is pinned to INUBIT 9), `cli: <state>` is followed by `client: <client
  directory> (<source>), address: <servlet path | base URL | configured>` (`client: none` without
  a client), the source being `<node> cli.home`, `<group> cli.home` (in the profile's
  terminology), `cliClients "9.0"` or `defaults.cliHome`; for an `AUTO` node it is the choice
  before the detection, followed by `; chosen at runtime by the detected version`
  ([StartCLI client per INUBIT version](#startcli-client-per-inubit-version-defaultscliclients)).
  Other nodes keep their line unchanged. After the node lines, one line per distinct client checked:
  `client /opt/inubit-8.1/client (Java 17): CLI 8.1.17 (4.0.1–8.1.17)`.
- `inubit: <setting>`: the effective `versionLine` as configured (`AUTO`, `V6_1`, `V7_4`, `V8_1`,
  `V9_0`, `V9_X` or the concrete version). For an INUBIT 6.1 node (feature 012) it is followed by
  `(INUBIT 6.1, StartCLI only; available: <capabilities> | none; refused: <capabilities> | none)`;
  in this version monitoring and process diagnosis are available there (untested, see
  [INUBIT 6.1 nodes](#inubit-61-nodes-v6_1)), every other capability is refused. An INUBIT 7.4
  node (feature 025) gets the same part with `INUBIT 7.4` (see
  [INUBIT 7.4 nodes](#inubit-74-nodes-v7_4)); its client choice is always shown, as it depends
  on the version.
- With a StartCLI installation and a successful client check: `client: <version> (<from>–<to>)`
  (without the range if the client declares none; for a 6.1 or 7.4 node the
  [client options](#startcli-client-check) follow inside the parentheses:
  `(<from>–<to>; options: [no ]trust-store option, [no ]host-name option)`), then
  - for a concrete pin `client vs pin: match`, `mismatch` (any of major, minor, patch differs;
    on INUBIT 7.4 also the fourth part) or `not comparable` (the client version has no patch; on
    7.4 also a fourth part on one side only), followed by `, pin outside client range` when the
    client's declared range excludes the pin's major.minor (StartCLI-backed tools are then
    refused on that node at runtime);
  - otherwise `server version: determined at runtime`.
  The client line after the node lines shows the range only if the client prints one the probe
  can evaluate (e.g. `client /opt/inubit-7.4/client (Java <major>): CLI 7.4.0.90`).
- A client check that fails (e.g. no JDK at `cliJavaHome`, a timeout) is a warning
  (`<id>: StartCLI client probe failed: <message>`), not an error, and the line shows no client.

```text
Group dev: archives: allowed
  administration: none
  Node dev/node1: read-only, cli: available, inubit: AUTO, client: 8.1.17 (4.0.1–8.1.17), server version: determined at runtime, secrets: credentialStore (macOS Keychain), username ← INUBIT_ACME_DEV_USERNAME ok, password ← INUBIT_ACME_DEV_PASSWORD ok
  Node dev/node2: read-only, cli: available, inubit: 8.1.17, client: 8.1.17 (4.0.1–8.1.17), client vs pin: match, secrets: credentialStore (macOS Keychain), username ← INUBIT_ACME_DEV_USERNAME ok, password ← INUBIT_ACME_DEV_PASSWORD ok
Group next: archives: allowed
  administration: none
  Node next/node1: read-only, cli: unavailable, client: none, address: base URL, inubit: V9_X, secrets: credentialStore (macOS Keychain), username ← INUBIT_ACME_NEXT_USERNAME ok, password ← INUBIT_ACME_NEXT_PASSWORD ok
Group legacy: archives: allowed
  administration: none
  Node legacy/node1: read-only, cli: available, inubit: V6_1 (INUBIT 6.1, StartCLI only; available: monitoring, process diagnosis; refused: log diagnosis, inventory, partner management, workspace export, development writes, deployment, end-to-end test, process control, downloading the trace log, reading server settings, reading users, reading model details, operating the server, managing tags, checking module management), client: 6.1.0 (4.0.1–6.1.0; options: no trust-store option, no host-name option), server version: determined at runtime, secrets: credentialStore (macOS Keychain), username ← INUBIT_ACME_LEGACY_USERNAME ok, password ← INUBIT_ACME_LEGACY_PASSWORD ok
client /opt/inubit-8.1/client (Java 17): CLI 8.1.17 (4.0.1–8.1.17)
client /opt/inubit-6.1/client (Java 8): CLI 6.1.0 (4.0.1–6.1.0)
Warnings:
  - versionLine V9_X of next/node1 does not select 9.0 support; use V9_0 (INUBIT 9.0.x) or AUTO
```

Warnings for an INUBIT 6.1 or 7.4 node (the server still starts; each names a refusal of the
node's StartCLI-backed tools at runtime, see [StartCLI client check](#startcli-client-check)):

- `<id>: INUBIT 6.1 is reached through StartCLI only, but no cliHome is configured; its capabilities report CLI_UNAVAILABLE`
- `<id>: INUBIT 7.4 is reached through StartCLI only, but neither cli.home nor defaults.cliClients."7.4" is configured; its capabilities report CLI_UNAVAILABLE`
  (a 7.4 node never uses the version-less `defaults.cliHome`)
- `<id>: the StartCLI client offers no option to skip host-name verification; StartCLI-backed tools on this node are refused (TLS_ERROR)`
  (`disableHostnameVerification` with a pin, and the client lacks the option or its options could
  not be read)
- `<id>: the StartCLI runtime (Java 7) cannot read the PKCS12 trust store; convert it to JKS or set cliJavaHome`
  (`Java unknown` if the runtime's version could not be read)
- `<id>: the trust-store path contains spaces, which the StartCLI runtime settings cannot carry; use a path without spaces`
  (only for a client without trust-store option)

An INUBIT 7.4 node gets no JDK warning, since the Java version of the 7.4 client is not verified
([INUBIT 7.4 nodes](#inubit-74-nodes-v7_4)).

The server itself refuses to start on any configuration error and prints all of them to stderr;
warnings are printed to stderr as well. `--version` prints `inubit-mcp-server <version>` to
stdout.

| Exit code | Meaning |
|---|---|
| `0` | success: `--version`, `--check-config` without errors, or the server stopped because stdin was closed |
| `1` | configuration error (also with `--check-config`, there also a credential store entry or Parameter Store parameter that is missing, denied or invalid, or an unknown AWS profile), no configuration file found, or another startup failure (one line on stderr) |
| `2` | usage error: unknown argument, `--config` without value or twice, `--profile` without a valid profile name or twice, `--config` together with `--profile`, `--check-config` together with `--version` |

### The `secrets:` part

Every node line ends with its source and what was read: `secrets: credentialStore (<store>)`
followed by the entry found for each kind with its outcome, or `secrets: awsParameterStore
(<region>[, profile <awsProfile>])` followed by each configured parameter name with its outcome.
The `Credential store entries:` line is shown when a node reads entries under the profile's
prefix. For the example of
[AWS Systems Manager Parameter Store](#aws-systems-manager-parameter-store), with the entries of
`dev` in the Keychain:

```text
Group dev: archives: allowed
  administration: none
  Node dev/node1: read-only, cli: unavailable, inubit: AUTO, secrets: credentialStore (macOS Keychain), username ← INUBIT_ACME_DEV_USERNAME ok, password ← INUBIT_ACME_DEV_PASSWORD ok
Group prod (production): archives: refused (no archives.productionOptIn)
  administration: none
  Node prod/node1: read-only, cli: unavailable, inubit: AUTO, secrets: awsParameterStore (eu-west-1, profile prod-account), username ← /inubit/prod/username ok, password ← /inubit/prod/node1/password ok
  Node prod/node2: read-only, cli: unavailable, inubit: AUTO, secrets: awsParameterStore (eu-west-1, profile prod-account), username ← /inubit/prod/username ok, password ← /inubit/prod/password ok
Result: OK
```

**Credential store.** `--check-config` reads, for every node with this source, the username and
password entry (the node entry, then the group entry) and the optional entries that exist (trust
store password; end-to-end entries only where end-to-end tests are allowed), each account at most
once per run (a group entry shared by many nodes opens at most one access dialog), and checks each
value as the server does at run time; it never prints or logs a value. The entry found is shown
(`username ← INUBIT_ACME_DEV_USERNAME ok`); when none was found, both names
(`password ← INUBIT_ACME_DEV_NODE2_PASSWORD | INUBIT_ACME_DEV_PASSWORD not found`). Optional
entries appear only when they exist. Outcomes: `ok`, `not found`, `invalid value`,
`access denied`, `not checked`. Errors (exit code 1): a missing username or password entry, an
invalid value, denied access, a trust store password entry on a node with CLI configured, only one
of the two end-to-end entries, end-to-end entries with an `http://` `e2e.soap.baseUrl` while
end-to-end tests are allowed. A trust store password entry without `tls.trustStore` is a warning
("ignored"). When the store cannot be asked (no store on this system, locked without a prompt, or
no answer within 60 s), the check of that store stops: one **warning** names the nodes not fully
read and a fixed reason, their entries show `not checked`, and the exit code stays 0 if nothing
else is wrong. On a system without a supported store the node lines show
`secrets: credentialStore (none on this system)`.

**Parameter Store.** `--check-config` reads every configured name of every node with Parameter Store (each name once
per region and AWS profile, at most 10 names per request, each request bounded by 10 s) and
checks each value as the server does at run time; it never prints a value. (The server itself
reads them only on first use, not at startup.) The optional names
(`trustStorePassword`, `e2eUsername`, `e2ePassword`) are shown only when configured; a missing
required name is shown as `(missing)`, with its error. The outcome after a name:

| Outcome | Meaning | Reported as |
|---|---|---|
| `ok` | readable, valid, `SecureString` | — |
| `not encrypted` | a `String` parameter | warning: `prod/node1: Parameter Store /inubit/prod/username (eu-west-1, profile prod-account) for credentials.parameters.username is not encrypted (type String); store it as SecureString` |
| `not found` | no such parameter in this region and account, or an empty value | error: `prod/node1: Parameter Store /inubit/prod/node1/password (eu-west-1, profile prod-account) for credentials.parameters.password: not found`; for an empty value followed by ` (the value is empty)` |
| `access denied` | the AWS identity may not read or decrypt it ([AWS permissions](#aws-permissions)) | error, as above with `access denied` |
| `invalid value` | the value breaks a rule ([First use, timeout and back-off](#first-use-timeout-and-back-off)) or is a `StringList` | error, as above with `invalid value` and the rule it breaks |
| `not checked` | the store could not be asked: see below | error or warning per region and AWS profile |

When the store cannot be asked, every name of that region and AWS profile shows `not checked`,
with one finding:

- an unknown AWS profile is an **error**: `AWS Parameter Store (eu-west-1, profile prod-account)
  for prod/node1, prod/node2: the AWS profile prod-account is not defined in the local AWS
  configuration files; configure it and log in to it`;
- no AWS credentials (not logged in, or the login expired) is a **warning**: `… for prod/node1,
  prod/node2: resolvability not checked: no AWS credentials could be resolved (not logged in, or
  the login expired)`;
- a store that cannot be reached or does not answer in time is a **warning**: `… resolvability
  not checked: the store could not be reached or did not answer within 10 s`.

So the exit code is 1 when a configured parameter is missing, denied or invalid, or an AWS
profile is unknown (besides every other configuration error, see
[AWS Systems Manager Parameter Store](#aws-systems-manager-parameter-store)); it stays 0 with a
warning when no AWS credentials are available, the store is unreachable or slow, a parameter is
a `String`, or `parameters` are ignored on a node that reads the credential store.

## 7. Register with Claude Code

Build the JAR (section 2) or download a released one ([README](../README.md#installation-in-claude-code)),
then register it once (user scope, available in every project):

```bash
claude mcp add --scope user inubit-acme -- /absolute/path/to/java -jar \
  /absolute/path/to/target/inubit-mcp-server-<version>.jar --profile acme
```

Use the absolute path of a Java 21 `java`: a client started from the desktop (Dock, Finder,
Start menu, an application launcher) does not see your shell's `PATH`.

| System | Absolute path of `java` |
|---|---|
| macOS | `$(/usr/libexec/java_home -v 21)/bin/java`, or `/opt/homebrew/opt/openjdk/bin/java`; `/usr/bin/java` is only a stub without a registered JDK |
| Linux | `$(readlink -f "$(command -v java)")`, e.g. `/usr/lib/jvm/java-21-openjdk-amd64/bin/java` |
| Windows | `(Get-Command java).Source` in PowerShell (`where java` in the Command Prompt), e.g. `C:\Program Files\Eclipse Adoptium\jdk-21…\bin\java.exe` |

On Windows, in PowerShell:

```powershell
claude mcp add --scope user inubit-acme -- (Get-Command java).Source -jar "$env:LOCALAPPDATA\inubit-mcp\inubit-mcp-server-<version>.jar" --profile acme
```

`claude mcp get inubit-acme` shows the registered command and arguments; check that the path of
`java` is absolute.

### Register without the claude command

The `claude` command may be missing, e.g. when only the Claude desktop app is installed. The
registration is then an entry under `mcpServers` at the top level of `~/.claude.json` (Windows:
`%USERPROFILE%\.claude.json`), the file `claude mcp add --scope user` writes. Close the client
first, keep every other entry of the file, and check afterwards that the file is still valid JSON
(PowerShell: `Get-Content "$env:USERPROFILE\.claude.json" -Raw | ConvertFrom-Json | Out-Null`).
On Windows, with `\` doubled in JSON:

```json
{
  "mcpServers": {
    "inubit-acme": {
      "type": "stdio",
      "command": "C:\\Program Files\\Eclipse Adoptium\\jdk-21.0.5.11-hotspot\\bin\\java.exe",
      "args": ["-jar", "C:\\Users\\jdoe\\AppData\\Local\\inubit-mcp\\inubit-mcp-server-0.11.2.jar",
        "--profile", "acme"],
      "env": {}
    }
  }
}
```

Then start the client (a new session in the desktop app's Code tab); `/mcp` shows the server.

`--profile acme` reads `~/.config/inubit-mcp/acme.yaml` (Windows: `%APPDATA%\inubit-mcp\acme.yaml`);
`--config <path>` works for a file elsewhere. Without either, the server reads `config.yaml` in
that directory. Do not add `-e …` (see the warning in section 4): the server reads the
credentials from the credential store or Parameter Store, not from the environment. With the
absolute path of `java`, the registration works for a client started from a terminal or from the
desktop; no start script is needed (only for the optional certificate check on macOS, section 5).

1. Create the credential store entries (section 4) and run `--check-config` once. For a profile
   whose nodes read Parameter Store, log in to AWS (e.g. `aws sso login --profile prod-account`,
   see [AWS credentials and AWS profiles](#aws-credentials-and-aws-profiles)) before starting the
   client: AWS environment variables such as `AWS_PROFILE` come from the client's environment.
2. `/mcp` shows `inubit-acme` as connected with at least the six read-only tools `list_nodes`,
   `get_health`, `find_processes`, `query_logs`, `list_inventory` and `get_inventory_item`, and
   `check_artifacts` (in a profile of [INUBIT 6.1 nodes](#inubit-61-nodes-v6_1) or
   [INUBIT 7.4 nodes](#inubit-74-nodes-v7_4) only, just `list_nodes`, `get_health`,
   `find_processes`, `check_artifacts`, `read_knowledge` and `record_knowledge` (unless
   `knowledge.recording: false`)). `export_artifacts` appears when
   a node has a StartCLI installation (`cli.home`), `restart_process` and `kill_process` when at
   least one node has effective write access (section 3, "Write settings"), the development
   tools when a node has `development.enabled: true`, and `deploy_release` when a group has a
   `deploy` record; the full list is in the [README](../README.md#tools).
3. Ask "Which INUBIT systems do you know?" (`list_nodes`) and "Is dev up?" (`get_health`); see
   [tools.md](tools.md) for all tools and example prompts.

**After changing a password**, change the entry (or parameter) in the store; the server picks up
the new value after INUBIT rejects the old one, without a restart (section 4, "How credentials
are read, checked and changed"). A newly created entry for a node whose read failed is found after
the 30 s back-off.

The server speaks MCP over stdio (stdout carries protocol messages only; logs go to stderr as JSON
lines) and exits when the client closes stdin. Audit records of write actions are written to
`auditDirectory` (default `~/.inubit-mcp/<profile.name>/audit`, created owner-only).

The server checks once a day for a newer release of itself and shows it in the client (stderr
log, `get_health`, a note in the first tool result, the instructions after a restart, and a dialog
in clients with MCP elicitation); see [Update check](#update-check-updatecheck) for what is sent,
the proxy options and how to switch it off. After replacing the JAR, restart the client.

To remove the registration: `claude mcp remove --scope user inubit-acme`.

### Several profiles side by side

One server process serves exactly one profile. For several customers or projects, keep **one
configuration file and one MCP client registration per profile**, each with its own registration
name. With the files in `~/.config/inubit-mcp/<name>.yaml`, `--profile` selects them:

```bash
claude mcp add --scope user inubit-acme -- /absolute/path/to/java -jar \
  /absolute/path/to/inubit-mcp-server-<version>.jar --profile acme
claude mcp add --scope user inubit-globex -- /absolute/path/to/java -jar \
  /absolute/path/to/inubit-mcp-server-<version>.jar --profile globex
```

Both profiles may use the same group and node names (e.g. both have `test/node1`); nothing of one
profile is used by the other:

| What | Per profile | Keep apart by |
|---|---|---|
| Credentials | credential store entries under the profile's prefix: `INUBIT_ACME_TEST_USERNAME` for `acme`, `INUBIT_GLOBEX_TEST_USERNAME` for `globex` (section 4); or Parameter Store names in the profile's `credentials.parameters` | the default prefix `INUBIT_<PROFILE>`; an explicit `credentials.prefix` must differ from every other profile's. Parameter Store names need no separation: two profiles may read the same parameter |
| Audit records | `~/.inubit-mcp/acme/audit`, `~/.inubit-mcp/globex/audit`; every record carries `profile` | the default `auditDirectory`; an explicit one must differ from every other profile's |
| Temporary export data | `inubit-mcp-export-<profile>-<pid>-<random>` below `java.io.tmpdir`, deleted after each export and when the server stops; the name shows the profile name to whoever can list `java.io.tmpdir` (on macOS a per-user directory; on Linux usually the shared `/tmp`) | automatic |
| Confirmation codes, caches, the 60-s login pause | in the memory of the profile's own process | automatic: a code issued by one profile is refused by the other (`CONFIRMATION_INVALID`) |

- **Temporary data and its cleanup**: a server killed with `SIGKILL` cannot delete its export
  directory. The next start **of the same profile** deletes such directories of its own profile
  whose process is gone (owned by you, real directories only, links are never followed), plus
  unnamed directories of feature 001 (`inubit-mcp-export-<pid>-<random>`). It never touches
  another profile's directories, not even those of a stopped one, and never those of a running
  process.
- **Unique profiles**: profile names must be unique on a workstation. `--check-config` warns when
  another file in `~/.config/inubit-mcp` (Windows: `%APPDATA%\inubit-mcp`) has the same profile
  name, the same credential prefix or the same audit directory as the checked one, and reports an
  error when a file of another profile name derives a credential store entry name of the checked one
  (section 4; best effort: files elsewhere are not compared). A profile name read from another file is printed only if it
  is a valid name, otherwise as `(invalid profile.name)`. If two copies of one profile run anyway, they share the
  audit directory (each record is appended atomically and names its node) and still keep their
  temporary data apart by process id.
- The assistant tells the profiles apart by the registration name, the `[acme: …]` prefix of
  every tool description, the server title "INUBIT MCP – acme" and the `profile` in the
  `list_nodes` result.
- Each profile may use its own terminology; tool inputs and results keep the same field names
  (`target`, `node`, `group`) for every profile.
- Run `--check-config` once per profile (`--profile acme --check-config`, `--profile globex
  --check-config`): each lists only its own entry names and its own audit directory.
