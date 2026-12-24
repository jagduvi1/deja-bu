# Bottlepeek (working title)

Point your phone at a wine in a shop. See if you have it at home, how you rated it, and how close it is to your taste.
Put it on your wishlist or in your cellar with one tap.

This is an add-on for [Cellarion](https://cellarion.app). It is not finished: today there is only the part that talks to
Cellarion, and no app yet. It is also meant as an example. If you want to build an add-on of your own, copy what you need.

## What is where

| Folder | What |
|---|---|
| `client/` | Pure Kotlin, no Android: connecting to a member's account, keeping the keys, and the five calls. Copy this folder and you can start. |
| `client/src/testFixtures/` | `FakeCellarionApi` answers from memory, for building screens. `FakeServer` speaks real HTTP, for testing the client itself. |
| `app/` | The Android app. Empty for now. |

Start reading at [`CellarionApi.kt`](client/src/main/kotlin/app/cellarion/addon/CellarionApi.kt).

## How to run the tests

You need Java 17 or newer, and nothing else: no Android SDK, no Cellarion server and no account.

```
./gradlew :client:test
```

On Windows: `.\gradlew.bat :client:test`. The first run downloads Gradle and the libraries.

## How it fits together

```kotlin
val server = Server("https://cellarion.app", clientId = "the id Cellarion gave your add-on")
val endpoint = HttpTokenEndpoint(server)
val keeper = KeyKeeper(keyStore, endpoint)
val connection = Connection(server, returnAddress, attemptStore, endpoint, keeper)
val api = HttpCellarionApi(server, keeper)

// The member presses Connect: open this address in the browser.
val page = connection.start(setOf(Right.WINE_MATCH, Right.WISHLIST_ADD))

// The browser comes back with an address.
connection.finish(address)

// Ask.
when (val reply = api.checkWine(Label(lines = listOf("CANTINA ESEMPIO", "Barolo Cannubi", "2019")))) {
    is Reply.Ok -> show(reply.value)
    is Reply.Failed -> explain(reply.why)
}
```

`keyStore` and `attemptStore` are yours to write: two places to store something encrypted (`Store` in `Keys.kt`).

Things that are easy to get wrong, and are done here:

- **A refresh key works once.** All calls share one `KeyKeeper`, which renews one at a time. It also finishes when the
  screen that asked is closed.
- **An answer can get lost.** The server takes the old refresh key once more within a minute, and only once. `KeyKeeper`
  waits for the network before it uses that: tell it how, with `networkWithin`.
- **Nothing is added twice.** Every press of a button has a `RequestKey`. Send the same one again when no answer came.
- **Keys are never printed.** They are a `Secret`, which shows as `(hidden)` in every log line.
- **New things on the server break nothing.** Fields, values and rights that this version does not know are left out.

Do not give the client an `OkHttpClient` that logs requests: they hold the keys.

## Licence

[Apache-2.0](LICENSE). This project is not a part of Cellarion and has no code from it.
