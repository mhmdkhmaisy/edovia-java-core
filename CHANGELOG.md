# Changelog

All notable changes to edovia-java-core are recorded here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and versions follow [Semantic Versioning](https://semver.org/). The release notes on GitHub are taken from this file.

## [Unreleased]

## [0.5.0] - 2026-12-15

### Added
- `ClientInstaller.javaHome(Path)`: start the client with a bundled Java (for example the one a Windows launcher ships with) instead of the Java the caller runs on.

## [0.4.0] - 2026-12-15

Works with Edovia API v1 (Edovia 0.17).

### Added
- `LauncherBranding.theme()`: the server's website theme (`nightfall`, `arena` or `daybreak`), so a launcher can match the website. With an older Edovia it is worked out from the template.
- `LauncherBranding.compact()`: whether to use the compact layout.

### Changed
- `LauncherBranding.template()` is now the layout, `full` or `compact`. Older values still read correctly through `compact()`. The record has a new `theme` component, so code that calls its constructor needs the extra argument.

## [0.3.0] - 2026-12-14

Works with Edovia API v1 (Edovia 0.14).

### Added
- `launcher()` returns launcher calls that need no key:
  - `info(serverId)` returns `LauncherInfo` with the server, its status, `LauncherBranding`, `LauncherClient`s and `NewsItem`s;
  - `manifest(serverId, clientId, TrustedKey)` returns a checked `ClientManifest`. Each has an async version.
- `TrustedKey`: the Ed25519 public key built into a launcher, using the JDK's own Ed25519 support, so there are still no dependencies.
- Manifest checks: the signature over the exact payload, the format version, that the manifest is for the requested server and client, safe relative paths, the Java option allowlist, SHA-256 and size shapes, and that the main file is present. Any failure throws `EdoviaManifestException`.
- `ClientInstaller`:
  - downloads only changed files and checks each download's size and SHA-256 before an atomic move into place;
  - retries a failed download, reports progress (`InstallProgress`) and returns an `InstallResult`;
  - removes leftovers it installed itself, offers `verifyAll` for repairs, plus `isUpToDate`, `launchCommand` and `launch`.
- `EdoviaApiException.UNAVAILABLE`.

## [0.2.0] - 2026-12-14

Works with Edovia API v1 (Edovia 0.11).

### Added
- `players()`: `login`, `logout` and `sync`, each with an async version. `login` and `logout` take your game's player ID (text or number) and name, or a name alone. `sync` sends everyone online and returns a `SyncResult`. New types: `Player` and `OnlinePlayer`. Needs the `players:write` ability.
- `deliveries()`: `claim` for one player, `claimAny(limit)`, `confirm` and `fail(reason, retry)`, each with an async version. `Delivery` carries its ID, player, label, items (`DeliveryItem` with `idAsInt()`), source, status and claim deadline. Confirming is safe to repeat. Needs the `deliveries:write` ability.
- `EdoviaApiException.CONFLICT` for the API's new `conflict` error (409).
- Player IDs, names, delivery IDs and limits are checked before any request.

## [0.1.0] - 2026-12-14

First release. Works with Edovia API v1 (Edovia 0.3).

### Added
- `EdoviaClient` with `create(key)`, `createPublic()` and a builder (timeout, retries, base URL, custom `HttpClient`).
- Heartbeats: `heartbeat(int)`, `heartbeat(Heartbeat)` and async versions. `Heartbeat` carries the player count, player cap, version and maintenance flag, and checks them against the API's limits.
- Automatic heartbeats on a daemon thread: `startHeartbeats(IntSupplier)` and `heartbeats()` (interval, error and success handlers). `close()` stops them.
- Server info: `server()` for the key's server and `publicServer(id)` for any server without a key, with async versions.
- Typed errors: `EdoviaException`, `EdoviaApiException` (status, error code, validation details), `EdoviaAuthException` and `EdoviaRateLimitException` (`retryAfter()`).
- Retries with backoff on network errors, timeouts, HTTP 5xx and short rate limits. Redirects are never followed, so the key can't be sent to another host.
- No runtime dependencies (a small built-in JSON parser). Java 17+.
- Javadoc on the whole public API, checked strictly in the build.
- Releases: the jar, sources jar and javadoc jar on GitHub Releases, and JitPack for Gradle and Maven.
- MIT license.

[Unreleased]: https://github.com/mhmdkhmaisy/edovia-java-core/compare/v0.5.0...HEAD
[0.5.0]: https://github.com/mhmdkhmaisy/edovia-java-core/compare/v0.4.0...v0.5.0
[0.4.0]: https://github.com/mhmdkhmaisy/edovia-java-core/compare/v0.3.0...v0.4.0
[0.3.0]: https://github.com/mhmdkhmaisy/edovia-java-core/compare/v0.2.0...v0.3.0
[0.2.0]: https://github.com/mhmdkhmaisy/edovia-java-core/compare/v0.1.0...v0.2.0
[0.1.0]: https://github.com/mhmdkhmaisy/edovia-java-core/releases/tag/v0.1.0