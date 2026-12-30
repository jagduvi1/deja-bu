# What Google Play asks for

The pictures in this folder are made from the app's own test pictures. The words are below. If you put your own app in a
shop, you need your own.

| What | Where |
|---|---|
| Icon, 512 x 512 | `icon.png` |
| The picture on top, 1024 x 500 | `feature.png` |
| Screenshots, 1080 x 1920 | `1-yes.png` to `5-ai.png` |
| The same in French and German | [`fr-FR/`](fr-FR) and [`de-DE/`](de-DE) |

## Name (30 characters at most)

Déjà Bu: wine label lookup

## Short description (80 at most)

Point at a wine in the shop. See if you have it at home and how you rated it.

## Full description (4,000 at most)

You stand in the shop with a bottle in your hand. Do I have this one at home? Did I like it?

Point your phone at the label, and Déjà Bu tells you:

• Do I have it at home, and which years?
• How did I rate it?
• Is it on my wishlist?
• Is it close to my taste?
• Which of my own bottles are like it?
• What kind of wine is it?

One photo, or the barcode, and everything is on one page. One more tap puts the wine on your wishlist or in your cellar.

YOU NEED A CELLARION ACCOUNT
Déjà Bu looks into your wine cellar in Cellarion. An account is free at cellarion.app. It also works with a Cellarion that
you run yourself. You choose what the app may do, and you can remove it at any time.

YOUR PHOTOS
The app reads the label on your phone. The photo is not stored, and it is not sent unless you say so.

YOUR OWN AI KEY, IF YOU WANT ONE
You do not need it. If you have a key for Claude, OpenAI, Google Gemini, Mistral or OpenRouter, or an AI on your own
computer, it can look at the labels that are hard to read. You pay that company yourself, and the app
shows what each look-up took. The key stays on your phone.

A SHOWCASE
The people behind Cellarion made this app to show what anybody can build on top of it. It is free, it has no ads, and it
is open source: take the code and make your own app of it, also one that you sell.

For adults. Please drink responsibly.

In French and German: `texts.txt` in [`fr-FR/`](fr-FR) and [`de-DE/`](de-DE). The app speaks both languages, but what it tells about a wine is in English, and both texts say so.

## The questions in Play Console

| Question | Answer |
|---|---|
| Category | Food & Drink |
| Ads | None |
| Price, purchases in the app | Free, none |
| Who is it for | 18 and older. It is about wine, and it sells none. |
| Privacy policy | https://scan.cellarion.app/privacy |
| Access for the people who check it | It needs an account: give them one with a few bottles, and say "Connect to Cellarion, then Allow". |

**Data safety.** Google asks what leaves the phone, also when it goes to an account of the member's own:

| Question | Answer |
|---|---|
| Is all data encrypted on the way? | Yes: the app takes no address without https |
| How do people make an account? | User name and password, and OAuth (Google): the page where they sign in at cellarion.app can make one too |
| Page to delete the account | https://scan.cellarion.app/delete-account |
| Page to delete some of the data | https://scan.cellarion.app/privacy |

Everything below is collected, and nothing is shared: the AI provider is one the member chose and pays, and gets the photo
because the member asked for that.

| Data | What it is | Must it? | Why | Thrown away after use? |
|---|---|---|---|---|
| User IDs | The account in Cellarion | Yes | App functionality | No |
| Photos | Only when the member adds one to a wine they tell Cellarion about, or has given the app an AI key | No | App functionality | No |
| In-app search history | The text on the label, or the name that was typed | Yes | App functionality | Yes |
| Other user-generated content | Wishes, bottles, prices | No | App functionality | No |
| Diagnostics | Technical figures from the text reader, to Google: see [its page](https://developers.google.com/ml-kit/android-data-disclosure) | Yes | Analytics | No |
| Device or other IDs | The number that the text reader gives this installation, to Google | Yes | Analytics | No |

## The key

Google signs what it hands out, with a key it makes and keeps (Play app signing, *Let Google manage and protect your app
signing key*). The key we sign the upload with is then only the upload key: if it is ever lost, Google can give us a new one.

- **The app on our own page and on GitHub is Google's:** Play Console, *Latest releases and bundles*, the version,
  *Downloads*, *Signed, universal APK*. Then it is the same app as the one in Google Play.
- **Every fingerprint of Google's key stands in `/.well-known/assetlinks.json` of scan.cellarion.app** (Play Console, *App
  signing*). Without it the member has to press a button on the page on the way back from the browser. Only Google's: the
  key we upload with is not in the file, so an app that is signed with it alone is not taken for the one from Google Play.
- A phone that has an app signed with our own key must remove it before it can take the one from Google Play.

## The order

1. An internal test can start before anything else is filled in, and needs no check by Google.
2. Production only when add-ons are open to members at cellarion.app. Before that, neither the people who check the app nor
   anybody who installs it can connect.
