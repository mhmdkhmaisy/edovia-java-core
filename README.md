# edovia-java-core

The Java client library for the [Edovia](https://github.com/mhmdkhmaisy/edovia-app) API.

Game server owners add it to their server (an RSPS, a Minecraft plugin, or any Java-based server) to connect it to Edovia. Typical uses are reporting status and player counts, claiming store purchases and vote rewards, and confirming delivery. The Edovia launcher will also use it to fetch public server configuration and client manifests.

> **Status:** pre-development. The API contracts are defined in `edovia-app` and come first. This library follows them.

## Planned scope

| Area | Calls |
|---|---|
| Server status | Send a heartbeat, the online player count and maintenance status |
| Store delivery | Fetch pending deliveries for a player or the whole server, then mark them delivered or failed (idempotent) |
| Voting | Fetch unclaimed votes and confirm reward delivery |
| Players | Register or link player accounts, push stats and highscores |
| Launcher (public) | Server config, client list, signed manifests |

## Design goals

- **Small and dependency-light.** Uses Java 17+ and `java.net.http.HttpClient`, with only one JSON library.
- **Game-agnostic.** It knows nothing about RuneScape or Minecraft. Game-specific glue lives in the server's own code or in separate adapter modules.
- **Safe by default.** The server API key is read from config or the environment, never hardcoded, and never shipped to players. Launcher endpoints need only the public server ID.
- **Non-blocking.** Has async variants of calls so the game loop never waits on the network. Retries use backoff, and idempotency keys are sent on delivery confirmations.

## Usage (planned)

```java
EdoviaClient edovia = EdoviaClient.builder()
        .serverKey(System.getenv("EDOVIA_SERVER_KEY"))
        .build();

edovia.status().heartbeat(onlinePlayers);

for (Delivery d : edovia.store().pendingDeliveries(playerName)) {
    // give the reward in-game, then:
    edovia.store().markDelivered(d.id());
}
```

## Requirements

- Java 17 or newer
- Gradle (the wrapper will be included)

## License

Proprietary. All rights reserved.
