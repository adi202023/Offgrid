<div align="center">

# Offgrid Studio

**Say it, scan it, and the phone builds the app. No internet, no cloud, no AI subscription.**

Offgrid Studio turns a shopkeeper's spoken words, or the notebook they already keep, into a working Android app,
built entirely on the phone, in English, Hindi or Kannada.

![Android 8+](https://img.shields.io/badge/Android-8.0%2B-2E6B4F)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-2E6B4F)
![Internet permission](https://img.shields.io/badge/INTERNET%20permission-none-2E6B4F)
![Languages](https://img.shields.io/badge/languages-English%20%C2%B7%20%E0%A4%B9%E0%A4%BF%E0%A4%82%E0%A4%A6%E0%A5%80%20%C2%B7%20%E0%B2%95%E0%B2%A8%E0%B3%8D%E0%B2%A8%E0%B2%A1-2E6B4F)
![Tests](https://img.shields.io/badge/unit%20tests-188%20passing-2E6B4F)

Team **NovaRise** · iQOO Builders Cup 2026, India Edition · Open Innovation

**[⬇ Download the Android app (APK)](https://github.com/adi202023/Offgrid/releases/latest/download/Offgrid-Studio.apk)** · [Download page](https://adi202023.github.io/Offgrid/)

<sub>A security warning while installing is expected: see <a href="#installing-the-apk">Installing the APK</a>.</sub>

</div>

---

## The problem

Millions of small businesses in India run on a notebook: a tailor's orders, a kirana shop's credit, a tuition
teacher's fees, a bakery's daily stock. App builders exist, but they assume a laptop, English, a steady
connection and a cloud account. The people who would gain most from their own app have none of those.

## What Offgrid Studio does

| | |
|---|---|
| **Say it or type it** | "App for tuition fees with parent phone, remind me 2 days before" becomes an app with Name, Class, Fee, Due, Paid and Parent phone, plus reminders. Spoken or typed, in English, Hindi, Kannada or Hinglish. Options you list become a dropdown ("species dog cat bird"), and sums you describe are worked out ("savings which is income minus expenses"). Before anything is built you see the plan, can fix the words and can rename the app. |
| **Scan your register** | Photograph a page of the notebook. The columns, the old entries and the written total come in, and the app checks that the entries add up to that total. Cells it was unsure about are marked for checking. |
| **Change it by voice** | "Add a phone number column", "फ़ोन नंबर का कॉलम जोड़ो". Old entries are kept, and **Undo last change** takes it back. |
| **Update stock from a photo** | Photograph a supplier's bill, a shelf count or a list of what sold. Each line is matched to an item ("Bred" still finds Bread) and nothing changes until you press **Update**. |
| **Put online** | One tap gives an https link and a QR code that open the list as a web page, with Call and WhatsApp buttons. Cost, profit and customers' numbers start hidden. |
| **Get app** | Any app you built can be installed as its own Android app, made on the phone. |

Every built app also gets:
- worked-out columns (Remaining, Profit, Balance, Units used, Share per person) and totals, shown live while an entry is being written
- an entry form that fits the keyboard: the Next key walks through the fields, counts have − and + buttons
- due-date and monthly reminders
- fingerprint lock and NFC tags
- a sound it can learn and listen for
- read-aloud
- export to PDF, CSV and HTML

## Why it is different

- **Fully offline, provably.** The app does not ask Android for internet permission, so it *cannot* go online.
  Speech, text reading, voices and app building all run on the phone.
- **No LLM and no API keys.** Building is done by our own planner: rule-based and predictable. It answers at once, even on a
  budget phone, and it explains what it understood and what it left out.
- **Three languages, end to end.** Every screen, the read-aloud voice, speaking and scanning work in English,
  Hindi and Kannada. A column called "Phone" shows as "फ़ोन" or "ಫೋನ್", and numbers use the language's own digits (₹२,२४०, ₹೨,೨೪೦).
  Tests check that every app name and column name the planner makes has all three languages.
- **Built apps are checked before you see them.** Every new app runs 10 automatic checks, and the report shows
  the plan, the parts used and the results.
- **Private by design.** Data stays in the app's private storage. Put online never uploads anything (see below).

## How it works

```mermaid
flowchart LR
    A["Words<br/>spoken or typed"] --> P
    B["Register photo<br/>notebook page"] --> R["Register reader<br/>on-device OCR"]
    R --> P["Planner<br/>rules, no LLM"]
    P --> F["Factory<br/>ready-made parts"]
    F --> T["App tester<br/>10 checks"]
    T --> APP["Working app<br/>on the phone"]
    APP --> S["Stock sync<br/>bill photo"]
    APP --> W["Put online<br/>https link + QR"]
```

| Stage | What it does | Code |
|---|---|---|
| Planner | Turns a request into an app plan: columns, types, worked-out fields, reminders, totals. | `engine/Planner.kt` |
| Register reader | Rebuilds a notebook page's table from the text reader's words and checks it against the written total. | `engine/RegisterReader.kt` |
| Factory and app tester | Assemble the app from ready-made parts, then test it. | `engine/Factory.kt`, `engine/AppTester.kt` |
| Stock sync | Reads bill lines (`Bread 12 x 20 = 240`), matches names allowing spelling slips, and moves the counts. | `engine/StockSync.kt` |
| Publish | Packs the ticked entries into a link for the viewer page. | `engine/Publish.kt`, `web/viewer/index.html` |
| Languages | English, Hindi and Kannada for every string, including the ones with numbers in them. | `i18n/I18n.kt` |

### How Put online works without uploading

One fixed page, [`web/viewer/index.html`](web/viewer/index.html), is hosted once on GitHub Pages at
`https://adi202023.github.io/Offgrid/web/viewer/`. The app compresses the entries
the owner ticked and packs them into the part of the link after `#`. Browsers never send that part to any
server, so the host never sees a shop's data, and the app itself still has no internet permission.

The viewer has no outside scripts, fonts or images, and it has a strict Content-Security-Policy. Every value is
shown as plain text. After new entries, sharing again gives the new page: the link *is* the page.

## Installing the APK

Android shows a standard warning for **any** app installed from outside the Play Store. This is expected:

1. If Chrome says the file may be harmful, tap **Download anyway**.
2. Open the file and allow **Install unknown apps** for your browser or file manager.
3. If Play Protect asks to scan or says the app is unrecognised, tap **More details → Install anyway**.

Offgrid Studio has **no internet permission** (see `app/src/main/AndroidManifest.xml`), so it cannot send
any data off the phone. Needs Android 8 or newer on a 64-bit phone.

## Try it in five minutes

1. Install the APK on an Android 8+ phone and allow the camera, microphone and notifications.
2. **Scan your register** → pick `test-material/tailor-register-page.png`. You'll see six orders, and the
   banner confirms they add up to the written ₹4,050.
3. **Build app** → **Open the app**. Change a balance to `abc`: the app refuses it and says why.
4. In the app, say **"Add a phone number column"**. The column appears, and the old entries are kept.
5. Back on the home screen, say **"Make an app for my bakery with item name, made, sold, cost price, selling price and profit"**.
   Then **Update stock from a photo** → **Type the list** → `Bread 12`.
6. Menu → **Put online**. Scan the QR code with another phone.
7. Tap **Type** and try: `Electricity meter readings with previous reading, current reading, units and bill at 8 rupees per unit`.
   Units used and Bill are worked out by themselves as you write each entry.

<details>
<summary><b>More to try</b></summary>

| Try | What happens |
|---|---|
| "Make me an app for my flower shop orders", "app for my pottery classes", "मेरी किराना दुकान का स्टॉक" | An app named from your words, with columns that fit. Features that need the internet, such as UPI payments, are listed as left out rather than refused. |
| "Build me an app" | The app asks what to keep track of and offers one-tap choices. |
| "Lock it with fingerprint" | The app opens only after a fingerprint check or the screen lock. |
| Menu → **Teach a sound** | Record a sound five times, such as a counter bell. The app then listens for it and speaks your message when it hears it. |
| **I counted the shelf** / **These were sold** | Remaining becomes exactly the counted number, or Sold goes up. **Undo** puts everything back. |
| Tap **EN / हि / ಕ** | Every screen, voice and built app switches language. |
| "Pet clinic with pet name, owner, species dog cat bird, vaccine date and next vaccine reminder" | Species becomes a dropdown, and a reminder is set one day before the next vaccine. |
| "Laundry shop with customer name, phone, clothes count, service wash iron dry clean, amount, paid and delivery date" | A laundry book with a Service dropdown, a Paid tick box and a reminder before the ready date. |
| "Split bill with date, item, amount and number of people" | Each bill's share per person is worked out. Just "split bill" opens the bill-splitter calculator instead. |
| "Track my savings with month, income, expenses and savings which is income minus expenses" | Savings is worked out from what you said. |
| Menu → **Report** | The plan, the parts and the checks, which you can run again. |

</details>

## Build from source

```bash
./gradlew assembleRelease      # APKs in app/build/outputs/apk/release/ (arm64-v8a and armeabi-v7a)
./gradlew testDebugUnitTest    # 188 engine tests
```

The tests cover the planner (including a corpus of 234 real-world requests in three languages), the register
reader, stock sync, the web page link, reminders, a set of spoken requests that once built the wrong app, and
checks that every interface string, app name and column name has all three languages.

Put online links open the viewer on this repo's GitHub Pages. A fork that hosts its own copy sets the address in
`Publish.VIEWER_URL`.

## Project layout

```
app/src/main/java/com/novarise/offgridstudio/
├── engine/     planner, register reader, factory, app tester, stock sync, publish, formulas, sound matching
├── platform/   OCR, speech, reminders, export, photos, standalone app packaging
├── i18n/       English / हिंदी / ಕನ್ನಡ
├── data/       app plans and entries, private on-phone storage
└── ui/         Jetpack Compose screens and components
web/viewer/     the static page behind Put online
licenses/       font and bundled model licences
```

## Built with

Kotlin · Jetpack Compose · ML Kit text recognition (bundled Latin and Devanagari models) · Tesseract (bundled
Kannada model) · sherpa-onnx with Shruti hearing models and MMS voices · ZXing (QR) · Android's on-device
speech recogniser.

## Team

Built by **Team NovaRise** for the iQOO Builders Cup 2026, India Edition.

Team members on GitHub: [@adi202023](https://github.com/adi202023) · [@Tarunthegeek](https://github.com/Tarunthegeek) · [@sumukhanirudh7-cmyk](https://github.com/sumukhanirudh7-cmyk)

## Licences

- **Fonts:** Plus Jakarta Sans, Anek Latin, Anek Devanagari, Anek Kannada and Kalam are under the SIL Open Font License 1.1.
- **Bundled models:** listed with their sources in [`licenses/BUNDLED-MODELS.md`](licenses/BUNDLED-MODELS.md).
  The MMS read-aloud voices are **CC-BY-NC-4.0 (non-commercial)**. A commercial release would replace them or
  use the phone's own voices.

---

<div align="center">
Made by Team NovaRise for the iQOO Builders Cup 2026.
</div>
