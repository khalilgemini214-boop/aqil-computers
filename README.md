# Asad Aqil Computers

Offline inventory, costing, sales and customer ledger for Asad Aqil Computers.
One self-contained HTML file, plus an Android app built with Capacitor.

- **Web app / PWA:** https://khalilgemini214-boop.github.io/aqil-computers/
- **Standalone file:** [`aqil-computers.html`](aqil-computers.html) — open it in any browser, fully offline
- **Android APK:** https://github.com/khalilgemini214-boop/aqil-computers/releases/latest/download/aqil-computers.apk

All data is stored on the device (`localStorage`). Cloud sync is optional and off until you connect it.

## Signing in

The app **asks for the shop account every time it starts** unless a device is
already signed in. That modal has no close button and cannot be dismissed with
Escape, the backdrop or a back-navigation — only a successful sign-in clears it.

- The stored session is checked first. A device that signed in before opens
  straight to the dashboard.
- If the session is gone (or the device never signed in), the sign-in modal
  appears on top of the app.
- **It never locks you out of your own data.** If the session cannot be checked
  at all — no connection and the Firebase SDK is not cached, or the project is
  misconfigured — the app opens normally instead. After a failed sign-in that is
  not a wrong password (provider disabled, no network, bad config), the modal
  offers **Continue without cloud** so the shop keeps working offline.

Records created while signed out are kept locally and upload on the next
successful sign-in.

## Cloud sync

Tap the **cloud button in the header** and sign in. The Firebase project is already
built into the app, so a device only needs the email and password of an account
created in the Firebase console. Once connected:

- **Every add / edit / delete uploads automatically** (about a second after the change).
- **The number on the cloud button** is how many records are still waiting to upload. It is `0`/hidden when everything is in.
- **Fetch** (in the cloud panel) pulls everything that changed on other devices since this device's last fetch. Nothing is pulled automatically, so a device never overwrites what you are doing.
- **Deletes travel too.** A deleted record becomes a tombstone in Firestore instead of disappearing, so a device that was offline still learns about the delete.

The first sign-in on a device **merges**: it pulls what is already in Firestore,
then uploads everything that device had saved locally. Nothing is thrown away.

The app keeps working offline. Changes queue up and upload when the connection comes back; the badge shows how many are waiting.

### Firebase setup (once)

The web config lives in `FIREBASE_CONFIG` at the top of the cloud sync section
(`online.js`, or search `apiKey` in `aqil-computers.html`). Change the project by
editing it there and rebuilding — there is no setup screen in the app.

1. Create a project at https://console.firebase.google.com (skip Analytics).
2. **Firestore Database** → Create database → production mode → pick a region (e.g. `asia-south1`). The region is permanent.
3. **Authentication** → Sign-in method → **Email/Password** → Enable.
4. **Authentication** → Users → **Add user** (email + password). There is no sign-up screen in the app — accounts are created here.
5. **Project settings** → Your apps → Web (`</>`) → copy the `firebaseConfig` values into `FIREBASE_CONFIG`.
6. **Firestore → Rules** → paste this and publish:

```
rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {
    match /shops/{shopId}/{collection}/{docId} {
      allow read, write: if request.auth != null && request.auth.uid == shopId;
    }
  }
}
```

The config object is a public identifier, not a password. These rules are what keep the data private: only the signed-in account can read or write its own shop.

### What is stored

```
shops/{uid}/items/{id}
shops/{uid}/sales/{id}
shops/{uid}/accounts/{id}
shops/{uid}/ledger/{id}
shops/{uid}/rateHistory/{id}
shops/{uid}/meta/rates
```

Each document carries:

| Field | Meaning |
| --- | --- |
| `updatedAt` | Client milliseconds when the record changed. Used to decide the winner when two devices edit the same record. |
| `serverUpdatedAt` | Firestore server time. Used only as the fetch cursor. |
| `deleted` | `true` on a tombstone. |
| `deviceId` | Which device wrote it; breaks exact timestamp ties. |

**Fetch cursor:** the last `serverUpdatedAt` seen, minus a five minute overlap. The overlap means a record written by another device *while* a fetch is running can never slip past the cursor. Re-applying a few recent documents is free and harmless.

**Conflicts:** last write wins per record, compared by `updatedAt`, ties broken by `deviceId`. A device that loses the comparison re-pushes its own copy, so both sides converge. Two devices editing the same record while offline means the later edit survives.

### Notes

- Sync is **not** a backup. Keep using **Backup & data → Export backup**.
- The cloud copy belongs to one Firebase account. If you sign in with a different account, that is a different shop and the device starts a fresh pull.
- Free tier: 20k writes and 50k reads per day. A busy day of a few hundred changes uses a small fraction of that.
- `file://` may not support sign-in; the GitHub Pages, Cloudflare and APK versions do.


## Stock out, adjustments and bills

### Walk-in customer name

The **Sell stock** form has an optional **Customer name** field for walk-in
buyers. It is a label only:

- It never creates an account and never touches the ledger.
- The name is saved with the sale and shown in the stock-out list, the search
  and the bill.
- Account sales show the account name instead; the walk-in field is hidden.

### Sell form order

The sell form opens with the **quantity** focused. Pressing **Enter** moves to
the **selling price**, then to the walk-in **customer name** (or the account
picker when a customer account is selected). The "Sold to" choice and the
customer field sit directly under the price.

### Stock adjustments

Every stock-out row has an **adjust** button (a minus in a circle) next to edit
and delete. The same button is on the lot detail modal, which also works for a
lot that has never been sold and for a sold-out lot.

The adjustment modal lets you either:

- **Remove from stock** — the units leave the lot at price 0, no money comes in
  and no account is charged. Their landed cost is recorded as a **loss**.
- **Add to stock** — extra units (found, returned or missing from a count) go
  back into the lot at cost. No profit is booked; stock value rises.

Both kinds require a **label / reason**. They are saved as ordinary records and
can be edited, printed, deleted and synced. The **Sales** page has a filter for
**All / Sales / Adjustments**, so every adjustment and stock addition is listed
in one place with its reason. Deleting one reverses its effect on stock.

### Bills and PDF

Every stock-out row also has a **bill** button. It opens a bill showing the shop
name, bill number, date, customer (walk-in name or account), the item, quantity,
unit price, total, PKR equivalent, paid / on-credit status and, for account
sales, the account balance. Adjustments get an **adjustment note** instead of a
bill, with the reason and the loss at cost; stock additions get a **stock added
note** with the value added at cost.

**Download PDF** saves the bill to the device:

- In a browser it downloads `Asad-Aqil-Bill-AQ-XXXXXX.pdf`.
- In the Android app it is written to **Downloads** through a small native
  bridge (`window.AqilNative.savePdf`). That bridge lives in
  `android/.../MainActivity.java`, so it needs a new APK (`shell` bump + `v*`
  tag); the web build alone cannot add it to an already-installed phone.

The PDF is generated on the device with no library: the bill is drawn on a
canvas, encoded as a JPEG and embedded in a hand-written single-page A4 PDF.


## Stock types and filters

- New stock has an **item type**: Computer, RAM, Hard Disk or Other.
- The type appears on the lot card and in the lot detail badges.
- The Stock tab filters by **Handled** and **Loaded** (toggles, can be combined),
  by **item type**, and by All / In stock / Sold out.
- Every stock count reads **remaining / total**, e.g. `5 / 10 left`, so you can
  see how much of the lot is still there (stock additions raise the total).


## How updates work

Every build gets an automatic timestamp (`build` in `version.json`), so **you do not bump a version number to ship a change** — push the code and the app notices.

| What changed | What happens |
| --- | --- |
| HTML / CSS / JS (the app itself) | On start the app fetches `version.json`. If the build stamp is newer, the Android app downloads the new bundle in the background, verifies it and swaps it in on the **next restart**. No reinstall, no data loss. In a browser the service worker fetches the new build on reload. |
| Android shell (`android/`, permissions, icons, plugins) | It cannot replace itself, so it shows a **“New app version required”** modal with **Download APK** and **Release page** buttons. Data stays on the phone. |

A downloaded bundle that fails to start is automatically rolled back to the previous working one.

Versions:

- `APP_VERSION` in `aqil-computers.html` — human release number.
- `APP_BUILD` — stamped by `sync.js` on every build (do not edit).
- `shell` in `release.json` — the Android apk itself. Bump it only when `android/` or the loader changed, so phones are told to install a new APK.

## Releasing

```bash
# normal app change: no version bump needed
node sync.js
git add -A && git commit -m "Ledger tweaks" && git push   # phones update on next start

# new APK (only when native code / loader / icons change)
# 1. bump "shell" (and optionally "version") in release.json
# 2. bump APP_VERSION in aqil-computers.html if the number shown should change
node sync.js
git add -A && git commit -m "Release 1.1.0" && git push
git tag v1.1.0 && git push --tags
```

- Push to `main` → **Web app** workflow deploys `dist/` to GitHub Pages.
- Push tag `v*` → **Android APK** workflow builds `aqil-computers.apk` and attaches it to the release.

The APK is debug-signed: it installs and updates normally, but it is not meant for the Play Store.

## Deploying to Cloudflare (optional)

The repo ships `wrangler.jsonc`, so Cloudflare serves the generated `dist/` folder as static assets.
In **Workers & Pages → aqil-computers → Settings → Build** set:

| Setting | Value |
| --- | --- |
| Build command | `node sync.js` |
| Deploy command | `npx wrangler deploy` |
| Root directory | `/` |

Or deploy from this machine with `npm run deploy`.

Cloudflare is a **second copy** of the app with its own browser storage. Keep one URL as the main app (the GitHub Pages URL is what the APK uses for updates) and use the other only for testing.

## Local development

```bash
npm install
npm run preview        # http://127.0.0.1:4177 — the real Pages build with the service worker
npm run android:sync   # regenerate www/ and copy it into the Android project
npm run android:open   # open android/ in Android Studio
npm run android:apk    # build a debug APK (needs JDK 21 + Android SDK)
npm run deploy         # deploy dist/ to Cloudflare
```

Files:

```
aqil-computers.html      the whole app (source of truth)
release.json             repo, shell version, release notes
sync.js                  builds dist/ and www/, stamps the build, syncs the Android version code
static/                  service worker, manifest, icons
native/loader.html       Android update loader (downloads, verifies, swaps bundles, rolls back)
wrangler.jsonc           Cloudflare static-assets config
android/                 Capacitor Android project
.github/workflows/       Pages deploy + APK build
```

## Notes

- The Android app runs from local storage, so it opens instantly and works offline.
- Browser data is per-origin: the `file://` copy, GitHub Pages and Cloudflare each have separate storage. Use **Backup & data → Export backup** / **Import backup** to move records.
- The APK download opens in Chrome. Android may ask once for permission to install apps from the browser.
