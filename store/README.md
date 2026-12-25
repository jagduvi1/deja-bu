# What Google Play asks for

The pictures in this folder are made from the app's own test pictures. The words are below. If you put your own app in a
shop, you need your own.

| What | Where |
|---|---|
| Icon, 512 x 512 | `icon.png` |
| The picture on top, 1024 x 500 | `feature.png` |
| Screenshots, 1080 x 1920 | `1-yes.png` to `5-ai.png` |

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

| Data | Leaves the phone? | Why | Must it? |
|---|---|---|---|
| Name of the account | Yes, from Cellarion | To show who is connected | Yes |
| Photos | Only when the member adds one to a wine they tell Cellarion about, or has given the app an AI key | To check the wine, or to read the label | No |
| Other content: the text on the label, wishes, bottles, prices | Yes, to Cellarion | That is what the app does | Yes |
| Technical figures about the text reader | Yes, to Google (ML Kit) | Google's own use: see [its page](https://developers.google.com/ml-kit/android-data-disclosure) | Yes |

Everything is encrypted on the way, except to a server at the member's own home that has no https. The member can delete
it: "Remove the connection" in the app, and the rest in Cellarion.

## Before the first upload: the key

Google signs what it hands out. **Give it our own key** (Play app signing, *Change key*, *Provide a copy of your app signing
key*), before the app goes to an open test or to production, because later it cannot be chosen any more. Then the app from
Google Play and the one from our own page are the same app: each can update the other, and the way back from the browser
works at once.

If Google signs with a key of its own instead, that key must stand in `/.well-known/assetlinks.json` of
scan.cellarion.app, beside the one that is there. Until then the member has to press a button on the page in between.
Its SHA-256 is in Play Console, where the key is chosen.

## The order

1. An internal test can start before anything else is filled in, and needs no check by Google.
2. Production only when add-ons are open to members at cellarion.app. Before that, neither the people who check the app nor
   anybody who installs it can connect.
