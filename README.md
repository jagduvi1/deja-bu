# Déjà Bu

Point your phone at a wine in a shop. One photo of the label, or its barcode, and one page tells you everything: if you
have it at home, how you rated it, if it is on your wishlist, how close it is to your taste, which of your own bottles are
like it, and what kind of wine it is. Put it on your wishlist or in your cellar with one tap.

This is an add-on for [Cellarion](https://cellarion.app), made by the people behind Cellarion as a showcase of what an
add-on can be. It is free and it has no ads. We want it to be good, but it does not have to be the best one.

**Take the code and do what you want with it.** Change it, put it in a shop under your own name, charge for it, keep your
version closed. You do not have to ask us or name us. If you build a better app of this kind, we are glad.

We repair what breaks. We do not plan new features, so please take it further yourself instead of waiting for us. If
something does not work, open an issue.

It works with your account at cellarion.app, and with a Cellarion that you run yourself once add-ons are open there.
**[Get it on Google Play](https://play.google.com/store/apps/details?id=app.cellarion.scan).**

What has been tried: the app has run on an emulator with Android 16, against a real Cellarion server, from connecting to
adding a bottle and telling it about a wine it did not know. Its text reader has read several hundred real photos of
whole bottles, and for about two of three the right wine came first. On one real phone, a Samsung, it has read labels in
use, with cellarion.app and with an AI key and without one.

The five AI providers have been asked with a made-up key, and the app understood what they answered. Not each of them has
read a label with a real key yet.

| Point at a label | Cellarion is not sure | What you know about it already |
|---|---|---|
| ![The camera screen](docs/pictures/camera.webp) | ![The likeliest wine, and the other one under it](docs/pictures/wine_probably.webp) | ![One wine](docs/pictures/wine.webp) |

## What is where

| Folder | What |
|---|---|
| `client/` | Pure Kotlin, no Android: connecting to a member's account, keeping the keys, the calls, and the pictures of bottles. Copy this folder and you can start. |
| `client/…/ai/` | The member's own AI key, if they have one: Claude, OpenAI, Google Gemini, Mistral, OpenRouter, or a program at home. |
| `client/src/testFixtures/` | `FakeCellarionApi` answers from memory, for building screens. `FakeServer` speaks real HTTP, for testing the client itself. |
| `app/src/main/` | The Android app: Kotlin and Jetpack Compose, and nothing else that has to be learned first. |
| `app/src/main/…/phone/` | What only a phone has: the network, the encrypted keys, the certificates that count. |
| `app/src/debug/` | A made-up Cellarion, a drawn label and a page that stands in for the browser. |

Start reading at [`CellarionApi.kt`](client/src/main/kotlin/app/cellarion/addon/CellarionApi.kt) for the calls, and at
[`AppModel.kt`](app/src/main/kotlin/app/cellarion/scan/AppModel.kt) for the app.

## Try the app without an account

You need Java 21 and the Android SDK. The Java inside Android Studio (its folder `jbr`) will do. Then:

```
./gradlew :app:assembleDebug
```

Install `app/build/outputs/apk/debug/app-debug.apk` on a phone with Android 8 or newer. Press Connect: a page in the app
stands in for Cellarion's own. Then "Try out" in the camera picture decides which label the camera sees, and what goes
wrong. "The real one: use the camera" reads real labels. The made-up Cellarion knows only five wines, so press "Describe
the wine" to see what the phone has read. In this build cellarion.app is always the made-up one.

## Use it with your own Cellarion

Both builds can do this, the debug build and the release build. The debug build uses the real camera as soon as it is
connected to a real server.

Every Cellarion newer than 1.353.0 knows this app, so you do not register it. On the server, once:

1. `FRONTEND_URL` must be the address that you type in the app.
2. Sign in as super admin and set *SuperAdmin → Feature flags → Add-ons* to "Everyone".

Then press "Use your own server" in the app and type the address. The app looks at the server first, and says what is
missing there.

**The way back from the browser.** After you press Allow, Android has to open this app for `scan.cellarion.app`. That
site names the key that the app is signed with, so an app that is signed by us gets the address by itself. The site is in
[`site/`](site).

A build of your own is signed with another key. Tell your phone once, on Android 12 or newer, in one of the two ways
below. Take the other builds of the app off the phone first: Android gives the address to one app.

- In the settings of the phone: *Apps → Déjà Bu → Open by default → Add link*. You may have to press Allow twice.
- With a cable. For the release build, leave out `.debug`:

```
adb shell pm set-app-links --package app.cellarion.scan.debug 2 scan.cellarion.app
```

Android 8 to 11 has another command for it. We have not tried it on a phone yet:

```
adb shell pm set-app-link app.cellarion.scan.debug always
```

**A certificate of your own.** Install your authority on the phone, in its settings under *Security*, as a "CA
certificate". The app then trusts it for your own server and for the address you type as *My own address* for an AI, and
never for cellarion.app or for an AI provider from the list. The app cannot know what stands behind an address you type:
type the address of a public AI service there, and your authority counts for it too. There is no way to switch the check
off.

**Only https.** The app takes no address that starts with `http://`, on a home network neither: it sends its key as soon
as it opens, and in a shop another device can have the same address. A server or an AI at home, such as Ollama, needs a
program in front of it that speaks https, for example Caddy.

A small server knows few wines, so many labels end with "Your server does not know this wine."

The bottles at home that are like a wine need Cellarion 1.356.0 or newer. An older server leaves that part out.

**Languages.** The app speaks English, French and German, and follows the phone. What it tells about a wine comes from
Cellarion in English. For another language, translate [`strings.xml`](app/src/main/res/values/strings.xml) into a folder
such as `values-sv`: the build fails when a text is missing.

## Make it your own

To build another add-on from this one, change these places:

| What | Where |
|---|---|
| The name of the app | `app_name` in [`strings.xml`](app/src/main/res/values/strings.xml) |
| `applicationId` and `namespace` | [`app/build.gradle.kts`](app/build.gradle.kts) |
| The two return addresses and the privacy page | [`Links.kt`](app/src/main/kotlin/app/cellarion/scan/Links.kt) |
| The same host and paths, as an App Link | [`AndroidManifest.xml`](app/src/main/AndroidManifest.xml) |
| `CLIENT_ID`, the id you get when you register your app | [`Cellarion.kt`](app/src/main/kotlin/app/cellarion/scan/Cellarion.kt) |

**Your app needs its own registration and its own id.** `addon_deja_bu` belongs to Déjà Bu, and Cellarion sends the
answer for it only to the addresses of Déjà Bu. Register yours in *Settings → AI & connections → Build an add-on*.

Only Déjà Bu has the same id on every server. Yours has one where you registered it, and is not known anywhere else. So
leave out "Your own server", or let the member type the id they got there in
[`OwnServerScreen.kt`](app/src/main/kotlin/app/cellarion/scan/connect/OwnServerScreen.kt) too.

The return addresses must be https addresses of a website that is yours. Android opens your app for them when that website
has a file that names your app:
[Android's guide to App Links](https://developer.android.com/training/app-links) says how. Register only the first one at
cellarion.app, never the one for members' own servers: [`Links.kt`](app/src/main/kotlin/app/cellarion/scan/Links.kt) says
why.

Every call, what it answers and the rules for add-ons are described on each Cellarion server that has add-ons: open the
page `/developers` there and read "Build an add-on".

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

Gradle checks every library against `gradle/verification-metadata.xml`. After you change a version, write it anew:
`./gradlew --write-verification-metadata sha256 :client:test :app:lintDebug :app:testDebugUnitTest :app:assembleRelease`.
One tool, `aapt2`, is another file on each system, so its lines for the others have to be added by hand.

Not tested there, because it needs a phone: what the camera sees, how large its photos are, when the text reader is
loaded, how well labels are read, the phone's Keystore, and the browser. `./gradlew :app:assembleRelease` builds the app
without any made-up part. It is not signed.

## How the app is built

- **One model for each thing that happens**, not for each screen: [`AskModel`](app/src/main/kotlin/app/cellarion/scan/find/AskModel.kt)
  asks about a wine, through slow networks and none. [`AppModel`](app/src/main/kotlin/app/cellarion/scan/AppModel.kt)
  decides which screen comes next. They are plain classes, so their tests need no phone.
- **One photo, one page.** Cellarion is sure about few labels, and nobody wants to choose from a list in a shop. So the
  page of the likeliest wine opens at once and says "Probably". The other wines it can be are cards under the answer, with
  pictures to recognise the bottle: see [`OrIsIt`](app/src/main/kotlin/app/cellarion/scan/wine/OrIsIt.kt).
- **What everybody can read is read without the key.** The words about a wine and its grapes come from the address that
  Cellarion has for everyone: `about` in [`CellarionApi`](client/src/main/kotlin/app/cellarion/addon/CellarionApi.kt).
- **What is read is what is seen.** The camera sees more than the screen shows: in a shop, the bottles beside yours.
  [`seenPart`](app/src/main/kotlin/app/cellarion/scan/camera/SeenPart.kt) leaves them out.
- **Each photo is read twice**, at two sizes, because each finds lines that the other one misses: see
  [`TwoSizes`](app/src/main/kotlin/app/cellarion/scan/camera/TwoSizes.kt).
- **The app says only what Cellarion said.** A year nobody read is "not known", never "no year". Bottles on order are not
  at home. Closeness to a taste is not a rating, and the screen says so.
- **A photo that is read never leaves the phone**, unless the member gave the app an AI key.
  [`PhoneCamera`](app/src/main/kotlin/app/cellarion/scan/camera/PhoneCamera.kt) holds it in memory until the text is
  read. The text reader sends technical figures to Google, and Settings says so.
- **An AI is asked last, and only with the member's own key.** The app works without one. With one, the phone and Cellarion
  still try first, because that costs nothing. When the phone finds no text or Cellarion is not sure, the AI reads the same
  photo and Cellarion is asked once more: see [`SecondLook`](app/src/main/kotlin/app/cellarion/scan/ai/SecondLook.kt). The key and the photo go to the
  provider and never to Cellarion. The key stays when a connection ends by itself, and is used again only when Cellarion
  has said that the same member is back. What the AI says about a wine is shown with its name on it, and is saved nowhere.
- **The member sees what their AI cost.** The tokens are what the provider counted. OpenRouter also says the price. For the
  recommended models of the others the app works it out with a price list: see
  [`AiUse`](client/src/main/kotlin/app/cellarion/ai/AiUse.kt). Lists change, so the page says from which month it is. For
  any other model it shows only the tokens.
- **Nothing is told by itself.** Looking up a wine that Cellarion does not know leaves nothing there. The member can
  [tell Cellarion about it](app/src/main/kotlin/app/cellarion/scan/wine/TellCellarion.kt) with one tap, so that somebody
  checks it and adds it. They can add a photo of the label. That one is taken only for this, they see it before it is
  sent, and [it does not say where or when it was taken](app/src/main/kotlin/app/cellarion/scan/camera/PhotoToSend.kt).
- **The keys are worth nothing without the phone.** They are encrypted with a key that stays in its Keystore, and never
  go into a backup: see [`EncryptedStore`](app/src/main/kotlin/app/cellarion/scan/phone/EncryptedStore.kt).
- **The page where the member allows the app opens in their own browser**, always one that is named:
  [`SignInTab`](app/src/main/kotlin/app/cellarion/scan/connect/SignInTab.kt) says why.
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

- **A server that cannot prove who it is gets nothing.** `NotTrusted` is a failure of its own, not "no network".
- **An address that somebody typed is looked at first.** `Server.check()` tells a Cellarion from a router's page, a
  certificate problem from a server that is switched off, and one that does not know the add-on from a good one, before
  the browser opens.
- **Not every server is honest.** An answer has a limit in size and in time, and a page counts only when it is one of the
  same server.
- **A refresh key works once.** All calls share one `KeyKeeper`, which renews one at a time. It also finishes when the
  screen that asked is closed.
- **An answer can get lost.** The server takes the old refresh key again until one of the new keys has been used, also
  days later. An older Cellarion takes it once more, within a minute. `KeyKeeper` waits for the network before it uses
  that: tell it how, with `networkWithin`.
- **The answer names its server.** A member can change between servers, and a code of one is never sent to another: see
  `iss` in `Connection`.
- **The page opens in the member's own browser,** or in one that came with the phone. They type their password there, so
  an app that only says it is a browser does not get it.
- **Only `invalid_grant` ends a connection.** A member who has asked to delete their account gets `401` for every key, and
  can still change their mind. `NotLetIn` keeps the keys.
- **A picture needs no key, so it gets none.** It is loaded from the member's own server or not at all, whatever address
  an answer names.
- **Nothing is added twice.** Every press of a button has a `RequestKey`. Send the same one again when no answer came.
- **Keys are never printed.** They are a `Secret`, which shows as `(hidden)` in every log line.
- **New things on the server break nothing.** Fields, values and rights that this version does not know are left out.
- **An older server breaks nothing either.** It leaves out a right that it does not know, without a word, and gives the
  others. The answer to the call then tells who can help: `RightMissing` is a member who has not allowed it,
  `AddOnsOff` a server that does not have the call. Asking for the right again helps only the first.

Do not give the client an `OkHttpClient` that logs requests: they hold the keys.

## Licence

[MIT No Attribution](LICENSE) (MIT-0): do anything with the code, also in a closed or a paid app, without a condition. It
comes without a warranty. The app has no code from Cellarion itself, which has another licence.

Give your app a name, an icon and a look of its own, so that people can tell the two apart. Cellarion takes no other add-on that
is called Déjà Bu.

What is not ours keeps its own licence. The small icons are from Google's Material Symbols, and most of the libraries
are Apache-2.0 too: see [`LICENSES/Apache-2.0.txt`](LICENSES/Apache-2.0.txt). The letters are
[Familjen Grotesk](https://github.com/Familjen-Sthlm/Familjen-Grotesk), under the SIL Open Font License:
[`LICENSES/OFL-1.1.txt`](LICENSES/OFL-1.1.txt).

The text reader is Google's ML Kit. It is not open source and has
[terms of its own](https://developers.google.com/ml-kit/terms). Another one can take its place behind `TextReader`.
