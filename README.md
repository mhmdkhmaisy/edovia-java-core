<p align="center"><img src=".github/edovia-icon.png" width="96" height="96" alt="Edovia"></p>

# edovia-java-core

The Java client library for the [Edovia](https://github.com/mhmdkhmaisy/edovia-app) API.

Add it to your game server (an RSPS, a Minecraft plugin, or any Java server) to connect it to Edovia. It reports your server's status and players, hands out rewards (store purchases, vote rewards and rewards your team sends), reads votes and donations for `::vote` commands and donator ranks, lists the store in game, and has everything a launcher needs.

- **Java 8 or newer.** One jar for every version, tested on Java 8, 11, 17, 21 and 25. On Java 8, use a recent update: old ones miss security fixes and newer website certificates.
- **No dependencies.** It's one small jar, so it never clashes with the libraries your server already uses.
- **Never blocks your game loop.** Heartbeats and rewards run on background threads, every call has an async version, and results can arrive straight on your game thread.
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
    implementation("com.github.mhmdkhmaisy:edovia-java-core:v0.9.0")
}
```

**Gradle (Groovy)**

```groovy
repositories {
    mavenCentral()
    maven { url 'https://jitpack.io' }
}

dependencies {
    implementation 'com.github.mhmdkhmaisy:edovia-java-core:v0.9.0'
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
    <version>v0.9.0</version>
</dependency>
```

Gradle and Maven download the sources and Javadoc jars for your IDE automatically.

## Usage

Create an API key on your server's **API keys** page in Edovia, and give it the abilities named below. Keep it in your server config or an environment variable. **Never put it in your client or launcher.**

### Connect your game server

This is all most servers need:

```java
import com.edovia.core.DeliveryItem;
import com.edovia.core.EdoviaGame;

// Once, after your server has finished loading:
EdoviaGame edovia = EdoviaGame.start(System.getenv("EDOVIA_SERVER_KEY"), (player, reward) -> {
    for (DeliveryItem item : reward.items()) {
        giveItem(player, item.idAsInt(), item.amount());   // your own code that adds an item
    }
    return true;    // false if they have no room: it's tried again later
});

edovia.login(name);     // in your login code
edovia.logout(name);    // in your logout code
edovia.tick();          // in your game loop, every tick
edovia.close();         // when the server shuts down
```

That covers your online status and player count, who is online, and handing out store purchases, vote rewards and rewards from your team. The key needs the "Report online status and player count", "Report player logins, logouts and who is online" and "Collect and confirm rewards to hand out in game" abilities.

Everything that talks to Edovia runs in the background. `tick()` only runs your reward code, because changing an inventory from another thread can lose or duplicate items. If your base has its own way to run code on the game thread, pass it as the `callbackExecutor` and leave `tick()` out:

```java
EdoviaGame.start(EdoviaClient.builder().serverKey(key).callbackExecutor(yourExecutor), rewards);
```

Optional extras:

```java
edovia.maxPlayers(2000).version("1.4.2");    // shown with your status
edovia.maintenance(true);                    // at any time

// Give one player what's waiting right now, at a reward chest or an NPC. The result arrives in tick().
edovia.check(name).thenAccept(result -> {
    if (result.isEmpty()) {
        // tell the player nothing is waiting
    }
});

edovia.client().votes();                     // votes, donations, the store and everything else
```

Rewards only go to players who are online, and each is given at most once. If your code throws, the reward is marked failed for your team to look at.

The rest of this page is for doing the same steps yourself.

### Report status automatically

Only the online status, with nothing else:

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

Each heartbeat reply says how many rewards are waiting to be claimed (Edovia 0.41 or newer):

```java
edovia.heartbeats()
        .onlinePlayers(() -> World.getPlayers().size())
        .onSuccess(status -> status.pending().ifPresent(pending -> {
            if (pending.total() > 0) {
                staff.notify(pending.total() + " rewards for " + pending.players() + " players are waiting"
                        + " (" + pending.votes() + " votes, " + pending.purchases() + " purchases)");
            }
        }))
        .start();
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
        .collect(Collectors.toList()));
```

### Hand out rewards

Needs the "Collect and confirm rewards to hand out in game" ability. Store purchases, vote rewards and rewards sent from the dashboard wait in Edovia until your server gives them. You only write the code that gives the items. A delivery poller does the rest: every 30 seconds it collects what's waiting for the players online, hands each delivery to your code, and reports how it went. Needs Edovia 0.65 or newer.

```java
EdoviaClient edovia = EdoviaClient.builder()
        .serverKey(System.getenv("EDOVIA_SERVER_KEY"))
        .callbackExecutor(task -> World.submit(task))   // your handler runs on the game thread
        .build();

DeliveryPoller poller = edovia.deliveries().poller()
        .onlinePlayers(() -> World.getPlayers().stream()
                .map(p -> OnlinePlayer.of(p.getId(), p.getName()))
                .collect(Collectors.toList()))
        .handler(delivery -> {
            Player player = World.findPlayer(delivery.playerName());
            if (player == null) {
                return DeliveryOutcome.retryLater("Logged out");
            }
            if (player.getInventory().freeSlots() < delivery.items().size()) {
                player.sendMessage("Make room in your inventory for: " + delivery.label());
                return DeliveryOutcome.retryLater("Inventory full");
            }
            delivery.items().forEach(item -> player.getInventory().add(item.idAsInt(), item.amount()));
            return DeliveryOutcome.delivered();
        })
        .start();

// When a player types ::claim, check now instead of waiting:
poller.pollNow();
```

Return `retryLater` to put a delivery back in the queue, or `failed` to show it as failed to your team. If your handler throws, the delivery is marked failed, so it's never given twice by accident. Use `.anyPlayer()` instead of `.onlinePlayers(...)` if your game can deliver to offline players, for example through a mailbox.

To check a single player, for example when they log in, talk to an NPC or open a reward chest, use `giveAsync` with the same kind of handler:

```java
edovia.deliveries().giveAsync(player.getId(), player.getName(), delivery -> give(player, delivery))
        .thenAccept(result -> {
            if (result.isEmpty()) {
                player.sendMessage("You have nothing waiting.");
            }
        });
```

The result has `given()`, `retryLater()` and `failed()` counts. If Edovia can't be reached, the future fails and nothing was given. It's safe to use beside the poller: a reward only ever goes to one of them.

**Nothing is given twice, and you don't store anything.** Right before your handler runs, the library asks Edovia to mark the rewards as being given. From then on Edovia never hands them out again by itself. The results go back in one call, and are sent again in the background if the connection drops.

**If your server crashes** between giving and reporting, nobody can know for sure whether the player got the items. After 10 minutes your team sees the reward as **Needs checking** on the Rewards page, and picks **Mark as delivered** or **Send again**.

The separate steps are still there for full control: `claimAsync`, `claimForAsync`, `claimAnyAsync`, `confirmAsync` and `failAsync`. With those, a claim that isn't confirmed in 10 minutes goes back to the queue, and remembering what you already gave is up to you.

`delivery.isPurchase()`, `delivery.isVoteReward()` and `delivery.ref()` (the order ID for a purchase) tell you where it came from.

### Votes

Needs the "Read players' votes and the top voters" ability. Toplists report only the player's name, so votes are matched by name.

```java
// ::vote
edovia.votes().playerAsync(player.getName()).thenAccept(status -> {
    if (!status.canVote()) {
        player.sendMessage("You've voted everywhere, thanks! Votes this month: " + status.thisMonth());
        return;
    }
    status.availableSites().forEach(site -> player.openUrl(site.voteUrl()));   // links have the name filled in
});

// Top voters this month, for a board or a monthly prize:
List<TopVoter> top = edovia.votes().top(Period.MONTH, 10);
```

Vote rewards themselves arrive as deliveries, as above.

### Donations

Needs the "Read players' store purchases and the top donors" ability. Only money kept counts: paid orders minus refunds.

```java
PlayerPurchases purchases = edovia.purchases().player(player.getName());
long cents = purchases.totalSpent().amount();          // in the store's currency
if (cents >= 100_00) player.setRank(Rank.SUPER_DONATOR);
else if (cents >= 10_00) player.setRank(Rank.DONATOR);

// Announce a purchase as it's given:
if (delivery.isPurchase()) {
    World.broadcast(delivery.playerName() + " just supported the server!");
}

List<TopDonor> donors = edovia.purchases().topDonors(Period.ALL, 10);
```

Amounts are whole numbers in the currency's smallest unit (cents). `Money.formatted()` is ready to show, such as `$24.99`, and `Money.toDecimal()` gives `24.99`.

### Store

Any key of the server works, because the catalog is what the website store shows anyway. Needs Edovia 0.41 or newer. Players still buy on the website, without an Edovia account: each product's link opens the website store on that product, and what they buy arrives as a delivery.

```java
// ::store. catalogAsync(maxAge) reads the catalog at most once a minute, however many players type it.
edovia.store().catalogAsync(Duration.ofMinutes(1)).thenAccept(store -> {
    if (!store.open()) {
        player.sendMessage("The store is closed right now.");
        return;
    }
    for (StoreProduct product : store.products()) {
        player.sendMessage(product.name() + ": " + product.currentPrice()
                + (product.onSale() ? " (" + product.sale().label() + ", was " + product.price() + ")" : ""));
    }
});

// ::buy bond opens the website store on that product.
edovia.store().catalogAsync(Duration.ofMinutes(1)).thenAccept(store -> store.product("bond")
        .flatMap(StoreProduct::link)
        .ifPresent(player::openUrl));
```

`StoreCatalog` also has `categories()`, `productsIn(category)`, `featured()`, `onSale()` and `notice()`. A `StoreProduct` has its `items()`, `maxQuantity()`, `imageUrl()` and `plainDescription()` (the description without Markdown).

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
| `EdoviaApiException` | Any other API error. Has `statusCode()`, `errorCode()` and, for invalid data, `details()`. A `NOT_FOUND` on votes or purchases means your Edovia is older than 0.34. |
| `EdoviaManifestException` | A launcher manifest or download failed a check. Install nothing. |
| `EdoviaException` | Edovia couldn't be reached, even after retries. |

Async calls complete with the same exceptions. Messages never contain your API key.

### Settings

```java
EdoviaClient edovia = EdoviaClient.builder()
        .serverKey(System.getenv("EDOVIA_SERVER_KEY"))
        .timeout(Duration.ofSeconds(5))   // per attempt, default 10s
        .maxRetries(3)                    // default 2
        .callbackExecutor(task -> World.submit(task))   // async results and delivery handlers on your game thread
        .baseUrl("http://edovia.localhost:8000") // only for local development
        .build();
```

Without `callbackExecutor`, async results arrive on an HTTP thread. Blocking calls ignore it, so they're safe from any thread.

Need a proxy, or your own trusted certificates? Open the connections yourself with `connectionFactory`. `ClientInstaller` takes one too.

```java
Proxy proxy = new Proxy(Proxy.Type.HTTP, new InetSocketAddress("10.0.0.5", 3128));

EdoviaClient edovia = EdoviaClient.builder()
        .serverKey(System.getenv("EDOVIA_SERVER_KEY"))
        .connectionFactory(url -> (HttpURLConnection) url.openConnection(proxy))
        .build();
```

Certificates are always checked. If other code in your server switches the checks off for all of Java, as some older bases do with `HttpsURLConnection.setDefaultHostnameVerifier`, calls to Edovia still check them.

### Logging

The library logs under the name `com.edovia.core`, through `System.Logger` on Java 9 and newer and `java.util.logging` on Java 8. Failed heartbeats and deliveries are warnings (unless you set your own `onError`), and retries are debug messages. It never logs your API key. SLF4J and Log4j can pick these up with their bridges for either one.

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

Use `mvnw.cmd` on Windows. The wrapper downloads the right Maven version, so you only need a JDK (17+). The jar it builds runs on Java 8 and newer.

The tests run on the JDK you build with. To run them on another Java, such as 8, point `test.jvm` at it:

```bash
./mvnw verify -Dtest.jvm=/path/to/java8/bin/java
```

## Releasing

1. Move the `[Unreleased]` entries in `CHANGELOG.md` into a new version section, and set `<version>` in `pom.xml` to match.
2. Merge to `main`, then tag it: `git tag v0.1.0 && git push origin v0.1.0`.
3. The `release` workflow checks the tag matches `pom.xml`, builds, attaches the three jars to a GitHub release with the changelog section as notes, and JitPack builds the tag the first time someone asks for it.

## License

[MIT](LICENSE)