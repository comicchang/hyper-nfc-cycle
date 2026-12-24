# Changelog

## v2.1.0 (2026-12-24)

- Replaced in-field timed burst cycling with **hold-in-field + explicit lift-to-advance** (`CardRingRouter.ContactSwitchStateMachine`, 13 JVM tests): touching a reader always holds the current card without interruption, merging pulsed-reader RF gaps and micro-jitters within the removal confirmation window (`650 ms` + native `150 ms` ≈ `800 ms`).
- Removed reflection/SE/disk work from `RF_ON` so badge authentication runs with zero interference; advances to the next door card only after confirmed removal.
- Added process-scoped `rf_sender_id` + monotonic `rf_seq` ordering (preventing out-of-order replay and NFC restart lockups), `RF_OFF` cold-start idempotent retry, and dynamic WakeLock sizing for `remove_confirm_ms`.
- Updated `ConfigActivity` controls to configure `离场确认 (ms)` and `切卡冷却 (ms)`.

## v2.0.0 (2026-12-11)

- Upgraded from fixed 2-card A/B toggle to **door-access-only N-card cyclic rotation** (`CardRingRouter` + 5 JVM unit tests) supporting 2, 3, 4+ ordered MIFARE access cards.
- Strictly excludes transit, bank, car-key, and eID cards at both discovery and switching layers.
- Rebuilt `ConfigActivity` with multi-card door checklist, `↑` / `↓` ordering buttons, live rotation preview bar, and automatic migration from legacy A/B config.
- Adopted unified `hyper-nfc-cycle` branding with bilingual plain-language `README.md` / `README.en.md`.

## v1.2.0 (2026-12-11)

- Added screen-off `PARTIAL_WAKE_LOCK` in `NfcService.onRemoteFieldDeactivated()` and `com.miui.tsmclient` receiver to prevent CPU suspend stalling rotation.
- Added side-effect-free `WAKE_UP_DAEMON` unfreeze + `FLAG_RECEIVER_FOREGROUND | FLAG_INCLUDE_STOPPED_PACKAGES` delivery.
- Removed duplicate native `RF_FIELD_OFF_DETECTED` listener and redundant 40 ms duration filter; tuned defaults to `settle_ms=80` and `cooldown_ms=900`.
- Added persistent rolling event log (`nfctoggle_events.log`) and live log viewer in `ConfigActivity`.
- Packaged repository to open-source standards (Apache-2.0, self-contained stubs, `.envs` config decoupling, offline hygiene CI).

## v1.0.0 (2026-12-10)

- Initial dual-IC access card automatic rotation module and card picker UI.
