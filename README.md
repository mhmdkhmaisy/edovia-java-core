# edovia-java-core

The Java client library for the [Edovia](https://github.com/mhmdkhmaisy/edovia-app) API.

Add it to your game server (an RSPS, a Minecraft plugin, or any Java server) to connect it to Edovia. Version 0.1 reports your server's status and player count, and reads server info. Store deliveries, votes and players come in later versions, as the Edovia API grows.

- **Java 17 or newer.**
- **No dependencies.** It's one small jar, so it never clashes with the libraries your server already uses.
- **Never blocks your game loop.** Heartbeats run on a background thread, and every call has an async version.
- **Retries for you.** Network errors, timeouts, server errors and short rate limits are retried with backoff.

## Install

Pick one of these.

### 1. Download the jar

Download from the [Releases page](https://github.com/mhmdkhmaisy/edovia-java-core/releases):

| File | What it is |
|---|---|
| `edovia-java-core-<version>.jar` | The library. This is the only one your server needs. |
| `edovia-java-core-<version>-sources.jar` | The source code. Attach it in your IDE to read and step through the code. |
| `edovia-java-core-<version>-javadoc.jar` | The Javadoc. Attach it in your IDE for docs on hover. |

Put the main jar in your server's `lib` folder, or wherever your other jars live, and add it to the classpath.

### 2. Gradle or Maven via JitPack

JitPack builds the library straight from this repo. Use the release tag (with the `v`) as the version.

**Gradle (Kotlin DSL)**

```kotlin
repositories {
    mavenCentral()
    maven("https://jitpack.io")
}

dependencies {
    implementation("com.github.mhmdkhmaisy:edovia-java-core:v0.3.0")
}
```

**Gradle (Groovy)**

```groovy
repositories {
    mavenCentral()
    maven { url 'https://jitpack.io' }
}

dependencies {
    implementation 'com.github.mhmdkhmaisy:edovia-java-core:v0.3.0'
}
```

**Maven**

```xml
<repositories>
    <repository>
        <id>jitpack.io</id>
        <url>https://jitpack.io</url>
    </repository>
</repositories>

<dependency>
    <groupId>com.github.mhmdkhmaisy</groupId>
    <artifactId>edovia-java-core</artifactId>
    <version>v0.3.0</version>
</dependency>
```

Gradle and Maven download the sources and Javadoc jars for your IDE automatically.

## Usage

Create an API key on your server's **API keys** page in Edovia, with the "Report online status and player count" ability. Keep it in your server config or an environment variable. **Never put it in your client or launcher.**

### Report status automatically

This is all most servers need. Add it once at startup:

```java
import com.edovia.core.EdoviaClient;

EdoviaClient edovia = EdoviaClient.create(System.getenv("EDOVIA_SERVER_KEY"));

// Sends the player count every 60 seconds on a background thread.
edovia.startHeartbeats(() -> World.getPlayers().size());

// On shutdown:
edovia.close();
```

Your dashboard shows the server as online with its live player count. If heartbeats stop for 5 minutes, Edovia shows it as offline.

For more control:

```java
HeartbeatTask task = edovia.heartbeats()
        .heartbeat(() -> Heartbeat.of(World.getPlayers().size())
                .withMaxPlayers(2000)
                .withVersion("1.4.2")
                .withMaintenance(updateInProgress))
        .every(Duration.ofSeconds(30))
        .onError(error -> logger.warn("Edovia heartbeat failed: {}", error.getMessage()))
        .start();

task.stop();
```

### Send a heartbeat yourself

```java
ServerStatus status = edovia.heartbeat(42);                      // blocking
edovia.heartbeatAsync(Heartbeat.of(42).withMaxPlayers(2000))     // async: use this on a game thread
        .thenAccept(s -> System.out.println("Online: " + s.onlinePlayers()));
```

### Read server info

```java
Server server = edovia.server();          // the server your key belongs to (needs "Read server information")
System.out.println(server.name() + " is " + (server.status().online() ? "online" : "offline"));

// Public info needs no key, so it's safe in a launcher or website:
EdoviaClient pub = EdoviaClient.createPublic();
Server info = pub.publicServer("01m9tn7kdztthj0zpnt5z3af5g"); // the public ID from the API keys page
```

### Track players

Needs the "Report player logins, logouts and who is online" ability. Pass your game's permanent player ID when it has one, so a name change keeps the same player.

```java
// On login and logout:
edovia.players().loginAsync(player.getId(), player.getName());
edovia.players().logoutAsync(player.getId(), player.getName());

// After a restart, or every few minutes, send everyone online. Anyone not in the list is logged out:
edovia.players().syncAsync(world.getPlayers().stream()
        .map(p -> OnlinePlayer.of(p.getId(), p.getName()))
        .toList());
```

### Hand out rewards

Needs the "Collect and confirm rewards to hand out in game" ability. Rewards sent from the dashboard and vote rewards wait in Edovia until your server claims them. Claim, give, then confirm:

```java
edovia.deliveries().claimAsync(player.getId(), player.getName()).thenAccept(deliveries ->
    World.submit(() -> {                     // back on the game thread, however your base does that
        for (Delivery delivery : deliveries) {
            delivery.items().forEach(item -> player.getInventory().add(item.idAsInt(), item.amount()));
            edovia.deliveries().confirmAsync(delivery.id());
        }
    }));

// If it can't be given now, put it back in the queue (or pass false to mark it failed for your team):
edovia.deliveries().failAsync(delivery.id(), "Inventory full", true);
```

A claim lasts 10 minutes. Anything not confirmed by then goes back to the queue, so a crash never loses a reward. Confirming is safe to repeat. To be sure a reward is never given twice, even if a confirm didn't get through, store `delivery.id()` with the player and skip IDs you've seen.

### Build a launcher

The launcher calls need no API key, so use a public client. Never put a server's API key in a launcher. Build in the Ed25519 public key that Edovia signs manifests with (`php artisan edovia:launcher:keygen` prints it on your Edovia) so the launcher can tell a manifest is genuine.

```java
EdoviaClient edovia = EdoviaClient.createPublic();
TrustedKey key = TrustedKey.of(EDOVIA_PUBLIC_KEY);

LauncherInfo info = edovia.launcher().info(SERVER_ID);   // look, status, clients, news
LauncherClient client = info.defaultClient();

ClientManifest manifest = edovia.launcher().manifest(SERVER_ID, client.id(), key);   // signature checked
ClientInstaller installer = new ClientInstaller(gameFolder.resolve(client.id()));
if (!installer.isUpToDate(manifest)) {
    installer.install(manifest, progress -> showProgress(progress.fraction()));
}
installer.launch(manifest);
```

`manifest()` refuses anything that doesn't verify. That covers a bad signature, a manifest for another server or client, a path that leaves the client folder, or a Java option other than `-Xmx`, `-Xms` and `-D`. It throws `EdoviaManifestException`, and you should install nothing then. `install()` downloads only changed files, and checks each one's size and SHA-256 before it replaces anything. It removes files from older versions that it installed itself, and leaves the player's own files alone.

### Errors

Failed calls throw an unchecked `EdoviaException`:

| Exception | When |
|---|---|
| `EdoviaAuthException` | The key is wrong, revoked or expired, or lacks the ability the call needs. |
| `EdoviaRateLimitException` | Too many requests, and waiting it out wasn't possible. Has `retryAfter()`. |
| `EdoviaApiException` | Any other API error. Has `statusCode()`, `errorCode()` and, for invalid data, `details()`. |
| `EdoviaManifestException` | A launcher manifest or download failed a check. Install nothing. |
| `EdoviaException` | Edovia couldn't be reached, even after retries. |

Async calls complete with the same exceptions. Messages never contain your API key.

### Settings

```java
EdoviaClient edovia = EdoviaClient.builder()
        .serverKey(System.getenv("EDOVIA_SERVER_KEY"))
        .timeout(Duration.ofSeconds(5))   // per attempt, default 10s
        .maxRetries(3)                    // default 2
        .baseUrl("http://edovia.localhost:8000") // only for local development
        .build();
```

## Javadoc

Every public class and method is documented. You get the docs:

- in your IDE, automatically with Gradle or Maven, or by attaching the `-javadoc.jar` from the release;
- as a browsable site, by unzipping the `-javadoc.jar` and opening `index.html`;
- by building them yourself with `./mvnw javadoc:javadoc` (output in `target/reports/apidocs`).

## Building from source

```bash
./mvnw verify      # compile, test, and build the jar, sources jar and javadoc jar into target/
./mvnw install     # also install into your local Maven repository (~/.m2)
```

Use `mvnw.cmd` on Windows. The wrapper downloads the right Maven version, so you only need a JDK (17+).

## Releasing

1. Move the `[Unreleased]` entries in `CHANGELOG.md` into a new version section, and set `<version>` in `pom.xml` to match.
2. Merge to `main`, then tag it: `git tag v0.1.0 && git push origin v0.1.0`.
3. The `release` workflow checks the tag matches `pom.xml`, builds, attaches the three jars to a GitHub release with the changelog section as notes, and JitPack builds the tag the first time someone asks for it.

## License

[MIT](LICENSE)