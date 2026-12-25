> [!NOTE]
> This module has been consolidated into **[HyperTweaks](https://github.com/comicchang/hyper-tweaks)** (a single modular HyperOS Xposed APK combining CarWith unlock, Search Plus, and NFC Cycle). Ongoing maintenance continues in `hyper-tweaks`. Do not run both modules simultaneously.

<div align="center">

<img src="docs/assets/icon.svg" width="84" height="84" alt="HyperNfcCycle Icon" />

# hyper-nfc-cycle

**Door-access-only multi-card cyclic NFC rotation for Xiaomi HyperOS — tap through 2, 3, or N ordered access cards automatically, even with the screen off.**

[简体中文](README.md) | **English**

[![License: Apache-2.0](https://img.shields.io/badge/License-Apache--2.0-blue.svg)](LICENSE)
[![Java 11](https://img.shields.io/badge/Java-11-orange.svg)](build.sh)
[![Offline CI](https://img.shields.io/badge/CI-Java%20%2B%20Hygiene-brightgreen.svg)](.github/workflows/ci.yml)

[Why This Exists](#why-this-exists) · [3-Step Quickstart](#3-step-quickstart) · [Offline Build](#offline-verification--build)

</div>

---

## Why This Exists

Swiping through 2, 3, or more MIFARE door/access cards (building gate, elevator, office badge) forces repeated screen unlocks and manual card switching in Xiaomi Wallet.

**hyper-nfc-cycle** (package `com.ooxxcc.nfctoggle`) automates cyclic rotation across any `N >= 2` door cards:
- **Strictly door/access cards only**: filters out transit cards, bank cards, car keys, and eID at both discovery and switching time.
- **Ordered N-card ring**: tap to add/remove door cards and reorder (`↑`/`↓`) to match your physical path (`#1 → #2 → #3 → #1`). Unselected cards are never touched.
- **Hold current card while in field**: keeps the active card locked for the entire contact session (no mid-read switching), merging pulsed-reader RF gaps within the removal confirmation window (`650 ms` + native `150 ms` ≈ `800 ms`).
- **Explicit lift-to-advance**: rotates to the next ordered door card only after the phone is explicitly lifted away from the reader, so placing it back immediately presents the next card.
- **Screen-off reliable**: holds a `PARTIAL_WAKE_LOCK` covering the removal confirmation window and unfreezes `com.miui.tsmclient` with monotonic per-process sequence deduplication.

## Architecture

<p align="center">
  <img src="docs/assets/architecture-overview.svg" alt="hyper-nfc-cycle Architecture" width="100%" />
</p>

## 3-Step Quickstart

1. Install `NfcCardToggle.apk`, enable it in Vector/LSPosed with scope **`com.android.nfc` + `com.miui.tsmclient`**, and reboot once.
2. Open **hyper-nfc-cycle**, select 2 or more door cards, arrange their order with `↑` / `↓`, and tap **Save**.
3. Tap **Manual Next Card Test** to verify the cycle and inspect the built-in event log (`RF_ON / RF_OFF / CYCLE / SKIP`).

## Offline Verification & Build

```bash
make check
mkdir -p .envs/config && cp .env.example .envs/config/build.env
chmod 600 .envs/config/build.env
ALLOW_NEW_KEYSTORE=1 ./build.sh
```

## License & Disclaimer

Licensed under [Apache-2.0](LICENSE); see [NOTICE](NOTICE). Does not distribute OEM APKs, card keys, or personal data.
