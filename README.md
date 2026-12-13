# BudLock-Android

A demo of [BudLock](https://github.com/praveenplayz-insta/Budlock) on Android phones.
Before a new phone can take over the "buds", the phone holding them **speaks** a one-time 6-digit code.
The code is never shown on any screen.

**Status: experimental demo. It does not lock real earbuds. Anyone can still connect to them from Bluetooth settings.**

## How it works
- A small background listener runs only while Bluetooth is on. It starts again after a restart.
- **Phone A** holds the buds. It speaks the code with text-to-speech, so the code plays in the buds.
- **Phone B** is the new phone. Pull down the BudLock notification, tap **Find buds**, listen, tap **Enter code**, type the 6 digits.
- After a correct code, phone A turns its Bluetooth off (about 4 seconds later) so the buds are released. Then on phone B tap **Bluetooth** in the notification and tap the buds.
- Rules (same as the C core): 30 seconds, single use, 3 tries then a 10 minute block, 5 codes per 10 minutes. A phone that never asked for a code is ignored.

## Setup on phone A (the one holding the buds)
1. Install the APK. Open BudLock, tap **Allow and start**, accept everything.
2. Tap **Battery settings** and allow unrestricted use.
3. Tap **Bluetooth helper** and switch on **BudLock Bluetooth helper**. If the switch is greyed out: Settings, Apps, BudLock, three dots, **Allow restricted settings**, then try again.

Without the helper, phone A shows "Turn Bluetooth off yourself" after a correct code.

Phone B only needs steps 1 and 2.

## Get the APK
Open the **Actions** tab, open the latest run, and download `BudLock-debug-apk` at the bottom. Unzip it, send `app-debug.apk` to your phone and install it.

## Limits (read these)
- Android only. iPhones are not supported.
- Phone A's screen must be on and unlocked for the Bluetooth helper to work.
- The helper taps the Bluetooth tile in Quick Settings, and falls back to the Bluetooth settings page. It looks for the word "Bluetooth", so it may fail on some phones or after system updates.
- It does not lock real earbuds. Real protection needs the earbud firmware.
- The demo link between phones is not encrypted or paired, and a phone's identity is its Bluetooth address, which can be faked.
- Blocks and counters reset when Bluetooth is switched off and on.
- Anyone who hears the code can use it.

License: MIT.
