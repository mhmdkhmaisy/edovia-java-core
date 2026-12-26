# Changelog

All notable changes to edovia-java-core are recorded here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and versions follow [Semantic Versioning](https://semver.org/). The release notes on GitHub are taken from this file.

## [Unreleased]

## [0.9.0] - 2026-12-24

Runs on Java 8 and newer (was 17). Works with Edovia API v1, like 0.8.0.

### Added
- `EdoviaGame`: connects a game server with a few lines. Start it with your key and the code that gives a reward, then call `login`, `logout`, `tick` and `close`. It keeps the online list, sends heartbeats, hands out rewards on the game thread and repairs the online list after a crash or a lost connection. `check(name)` gives one player their rewards now, and `client()` has everything else.
- Java 8 to 16 support, with the same jar for every version. Launcher manifests are verified on Java 8 to 14 too, which have no Ed25519 of their own.
- `EdoviaClient.Builder.connectionFactory(...)` and `new ClientInstaller(folder, connectionFactory)`: open connections your own way, for a proxy or your own TLS settings.

### Changed
- Calls use `HttpURLConnection` instead of `java.net.http.HttpClient`, which Java 8 doesn't have, so they use HTTP/1.1 instead of HTTP/2. At most 8 calls run at once and the rest wait their turn in the background.
- `timeout` limits the whole attempt, including reading the reply. A download that stalls for 60 seconds is tried again.
- Results such as `Delivery` and `Player` are ordinary final classes instead of records. Their constructors, methods, `equals` and `toString` are the same. Only record patterns (Java 21) no longer work on them.
- On Java 8, logging goes through `java.util.logging`. Newer versions still use `System.Logger`.

### Removed
- `EdoviaClient.Builder.httpClient(HttpClient)` and `new ClientInstaller(folder, httpClient)`. Use a connection factory. For a proxy: `.connectionFactory(url -> (HttpURLConnection) url.openConnection(proxy))`.

### Security
- Certificate checks can't be switched off by other code in the same Java that changes the `HttpsURLConnection` defaults.
- A key with a space or line break in it is refused when the client is built, without showing the key.

## [0.8.0] - 2026-12-24

Works with Edovia API v1 (Edovia 0.65). Giving rewards with `DeliveryPoller` or `giveAsync` needs Edovia 0.65; everything else still works with older versions.

### Added
- `deliveries().giveAsync(id, name, handler)`: gives one player everything waiting for them with a single call. The `GiveResult` says how many were given, put back or failed, and whether nothing was waiting.

### Changed
- Nothing is given twice, without storing anything in the game: Edovia marks deliveries as being given right before the handler runs, and never hands those out again by itself. If the server crashes before reporting, the team settles the delivery on the dashboard.
- `DeliveryPoller` reports a whole claim's results in one request, so up to 100 rewards take three requests instead of one each. Results that don't get through are sent again in the background.
- With a callback executor, one claim's deliveries are given in one task instead of one task each.

### Removed
- `GivenDeliveries` and `DeliveryPoller.Builder.remember(...)`. Delete those lines from your code, along with the file it wrote.

## [0.7.0] - 2026-12-17

Works with Edovia API v1 (Edovia 0.41). The new calls need Edovia 0.41; everything else still works with older versions.

### Added
- `store()`: `catalog()` returns the `StoreCatalog` (open, currency, notice, categories, products) to show the store in game. Each `StoreProduct` has its price, the running `Sale` with its price and end, its items, and a `url` that opens the website store on that product. `catalog(maxAge)` reuses the last catalog while it is fresh and shares one request between callers. Any key of the server works.
- `ServerStatus.pending()`: the heartbeat reply's `PendingDeliveries` (total, players, and counts per source with `votes()`, `purchases()` and `manual()`).

### Changed
- `ServerStatus` has a new `pendingDeliveries` component. The old six-argument constructor still works.

## [0.6.0] - 2026-12-17

Works with Edovia API v1 (Edovia 0.34). The new calls need Edovia 0.34; everything else still works with older versions.

### Added
- `DeliveryPoller` (`deliveries().poller()`): claims rewards for the players online every 30 seconds on a background thread, hands each one to a `DeliveryHandler`, and confirms it or puts it back (`DeliveryOutcome.delivered()`, `retryLater(reason)`, `failed(reason)`). A handler that throws marks the delivery failed. `pollNow()` checks right away, for example on `::claim`. `anyPlayer()` claims for everyone, for games that deliver offline.
- `GivenDeliveries`: remembers deliveries given but not yet confirmed, so a reward is never given twice, even when a confirm fails. `inMemory()` by default, or `file(Path)` to survive restarts.
- `deliveries().claimFor(players)`: one claim for everyone online.
- `EdoviaClient.Builder.callbackExecutor(Executor)`: async results, delivery handlers and online-player lists run on your game thread. Blocking calls ignore it, so they never wait on themselves.
- `votes()`: `player(name)` returns `VoteStatus` (totals, each site's link with the name filled in, and when they can vote again) and `top(Period, limit)` returns `TopVoter`s. Needs the `votes:read` ability.
- `purchases()`: `player(name)` returns `PlayerPurchases` (spent per currency, `totalSpent()`, latest orders) and `topDonors(Period, limit)` returns `TopDonor`s. Needs the `purchases:read` ability. New `Money` and `Period` types.
- `Delivery.ref()` (the order ID for a store purchase, the vote ID for a vote reward), `isPurchase()` and `isVoteReward()`.
- Retries are logged at debug level through `System.Logger` (`com.edovia.core`), without the key.

### Changed
- Every claim sends an `Idempotency-Key` that stays the same across its retries, so a claim retried after a lost response returns the same deliveries instead of leaving them held for 10 minutes.
- The default base URL is now `https://edovia.app`, Edovia's real domain. Before, it pointed at `edovia.com`, which isn't Edovia's, so clients without `baseUrl(...)` should update.
- `Delivery` has a new `ref` component, so code that calls its constructor needs the extra argument.
- CI also builds on Java 25.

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

[Unreleased]: https://github.com/mhmdkhmaisy/edovia-java-core/compare/v0.6.0...HEAD
[0.6.0]: https://github.com/mhmdkhmaisy/edovia-java-core/compare/v0.5.0...v0.6.0
[0.5.0]: https://github.com/mhmdkhmaisy/edovia-java-core/compare/v0.4.0...v0.5.0
[0.4.0]: https://github.com/mhmdkhmaisy/edovia-java-core/compare/v0.3.0...v0.4.0
[0.3.0]: https://github.com/mhmdkhmaisy/edovia-java-core/compare/v0.2.0...v0.3.0
[0.2.0]: https://github.com/mhmdkhmaisy/edovia-java-core/compare/v0.1.0...v0.2.0
[0.1.0]: https://github.com/mhmdkhmaisy/edovia-java-core/releases/tag/v0.1.0