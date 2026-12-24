# Déjà Bu

Point your phone at a wine in a shop. See if you have it at home, how you rated it, and how close it is to your taste.
Put it on your wishlist or in your cellar with one tap.

This is an add-on for [Cellarion](https://cellarion.app). It is not finished: all screens are there, but they run on
made-up answers and a drawn label. The camera and the real connection come next. It is also meant as an example. If you
want to build an add-on of your own, copy what you need.

| Point at a label | Cellarion is not sure | What you know about it already |
|---|---|---|
| ![The camera screen](docs/pictures/camera.webp) | ![Which one is it?](docs/pictures/which_two.webp) | ![One wine](docs/pictures/wine.webp) |

## What is where

| Folder | What |
|---|---|
| `client/` | Pure Kotlin, no Android: connecting to a member's account, keeping the keys, and the five calls. Copy this folder and you can start. |
| `client/src/testFixtures/` | `FakeCellarionApi` answers from memory, for building screens. `FakeServer` speaks real HTTP, for testing the client itself. |
| `app/src/main/` | The Android app: Kotlin and Jetpack Compose, and nothing else that has to be learned first. |
| `app/src/debug/` | What the debug build runs on instead of a server, a camera and a browser. |

Start reading at [`CellarionApi.kt`](client/src/main/kotlin/app/cellarion/addon/CellarionApi.kt) for the calls, and at
[`AppModel.kt`](app/src/main/kotlin/app/cellarion/scan/AppModel.kt) for the app.

## Try the app without an account

You need Java 21 and the Android SDK. The Java inside Android Studio (its folder `jbr`) will do. Then:

```
./gradlew :app:assembleDebug
```

Install `app/build/outputs/apk/debug/app-debug.apk` on a phone with Android 8 or newer. Press Connect: a page in the app
stands in for Cellarion's own. Then "Try out" in the camera picture decides which label the camera sees, and what goes
wrong. Nothing is sent anywhere.

## Run the tests

```
./gradlew :client:test              # Java 17 or newer, and nothing else
./gradlew :app:testDebugUnitTest    # Java 21 and the Android SDK, no phone
./gradlew :app:lintDebug
```

On Windows: `.\gradlew.bat`. The first run downloads Gradle, the libraries and Android itself.

The tests of the app also draw every screen in light, in dark, with the largest letters, with longer words and on its
side: look in `app/build/pictures`. The pictures are for people, and no test compares them. What needs no eyes is checked:
no words are cut, no two buttons are too close for a finger, and every text has enough contrast.

## How the app is built

- **One model for each thing that happens**, not for each screen: [`AskModel`](app/src/main/kotlin/app/cellarion/scan/find/AskModel.kt)
  asks about a wine, through slow networks and none. [`AppModel`](app/src/main/kotlin/app/cellarion/scan/AppModel.kt)
  decides which screen comes next. They are plain classes, so their tests need no phone.
- **"Which one is it?" is the normal case.** Cellarion is sure about every second label or so. The likeliest wine is
  large and one tap away, and "None of these" is always in reach.
- **The app says only what Cellarion said.** A year nobody read is "not known", never "no year". Bottles on order are not
  at home. Closeness to a taste is not a rating, and the screen says so.
- **An add that got no answer keeps its name**, even when Android closes the app: see
  [`Unfinished`](app/src/main/kotlin/app/cellarion/scan/Unfinished.kt). Pressing again cannot add it twice.
- **All words are in [`strings.xml`](app/src/main/res/values/strings.xml).** A translation is one more file.

## How the client fits together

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

[Apache-2.0](LICENSE). This project is not a part of Cellarion and has no code from it. The small icons are from Google's
Material Symbols, which have the same licence.
