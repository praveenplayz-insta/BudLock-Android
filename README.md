# BudLock-Android

A demo of [BudLock](https://github.com/praveenplayz-insta/Budlock) on Android phones.
Before a new phone can take over the "buds", the buds **speak** a one-time 6-digit code.
The code is never shown on any screen.

**Status: experimental demo. Not tested on a real phone yet. It does not lock real earbuds.**

## How it works
- A small background listener runs only while Bluetooth is on. It starts again after a restart.
- Every phone can be the "buds" or the "new phone".
- **Buds phone:** speaks the code with text-to-speech. If real earbuds are connected to this phone, the code plays in the earbuds.
- **New phone:** pull down the BudLock notification, tap **Find buds**, listen to the buds, then tap **Enter code** and type the 6 digits.
- Rules (same as the C core): 30 seconds, single use, 3 tries then a 10 minute block, 5 codes per 10 minutes. A phone that never asked for a code is ignored.

## Try it with two phones
1. Install the APK on both phones (see below). Open the app once, tap **Allow and start**, accept everything, then tap **Battery settings** and allow unrestricted use.
2. Turn Bluetooth on in both phones. You will see a BudLock notification.
3. Phone A (the buds): connect your earbuds to it and wear them.
4. Phone B: pull down the notification, tap **Find buds**. Phone A speaks the code in the earbuds.
5. Phone B: tap **Enter code**, type the 6 digits, send. It should say Connected.

## Get the APK
Open the **Actions** tab, open the latest run, and download `BudLock-debug-apk` at the bottom. Unzip it, send `app-debug.apk` to your phone and install it (allow installs from unknown sources).

## Limits (read these)
- A phone app **cannot** stop other phones from pairing normally with real earbuds. This only demonstrates the BudLock rules. Real protection needs the earbud firmware.
- The demo link between phones is not encrypted or paired, and a phone's identity is its Bluetooth address, which can be faked.
- Blocks and counters reset when Bluetooth is switched off and on.
- The waiting listener uses very little battery, but Android requires an always-visible notification, and some phone brands kill background apps.
- Anyone who hears the code can use it, so only the person near the buds should hear it.

License: MIT.
