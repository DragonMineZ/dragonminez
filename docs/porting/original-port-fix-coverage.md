# Original NeoForge port fix coverage

This audit covers all 18 fixes after the original 2.1.3 port (`7318093c7` through `2a3839a46`) and the eight distinct commits supplied for the v2.2/v2.2.1 port. Matching behavior matters: a renamed adapter or newer implementation is not treated as missing merely because its file changed.

The official PR contains the original DMZ v2.2/v2.2.1 update, our fixes and compatible lueefr bug fixes. Additional Hotfix 37 gameplay/API features remain on their separate branch.

| Source commit | Fix | Carry-forward decision |
|---|---|---|
| [`987499e4e`](https://github.com/LikeABulletTrain/dragonminez-1.21.1/commit/987499e4e) | Camera/Sable compatibility, render and projectile fixes | Retained with later camera freshness and projectile adaptations; weapon capture restored on feature branch. |
| [`2e03792ef`](https://github.com/LikeABulletTrain/dragonminez-1.21.1/commit/2e03792ef) | First-person hair visibility | Retained in fixes; restored preview/Aero-camera exceptions in features. |
| [`3b0d6ab87`](https://github.com/LikeABulletTrain/dragonminez-1.21.1/commit/3b0d6ab87) | 1.21 worldgen data and Space Pod travel | Retained with later destination bounds, terrain and rollback corrections. |
| [`658abc8fa`](https://github.com/LikeABulletTrain/dragonminez-1.21.1/commit/658abc8fa) | Master services and training machines | Retained with later NPC-service changes and protected machine damage/readout handling. |
| [`3e85cc4b8`](https://github.com/LikeABulletTrain/dragonminez-1.21.1/commit/3e85cc4b8) | Pixel-sharp NPC dialogue | Retained through ScaledScreen and dialogue overrides; unblurred feature menus restored. |
| [`84b4f2e98`](https://github.com/LikeABulletTrain/dragonminez-1.21.1/commit/84b4f2e98) | Remaining NeoForge runtime regressions | Retained via current registries, client screens and effects; later version-specific data retained. |
| [`0f41720c8`](https://github.com/LikeABulletTrain/dragonminez-1.21.1/commit/0f41720c8) | Youer server compatibility | Retained through unified in-place driver relocation, rather than the superseded separate artifact. |
| [`458e490df`](https://github.com/LikeABulletTrain/dragonminez-1.21.1/commit/458e490df) | Original lock-on marker pass | Retained with subsequent duplicate-marker suppression and close-range target projection; restored the single HUD marker on the feature branch. |
| [`5aca60676`](https://github.com/LikeABulletTrain/dragonminez-1.21.1/commit/5aca60676) | Relocated MariaDB driver | Retained in jar packaging and driver service metadata. |
| [`38f989451`](https://github.com/LikeABulletTrain/dragonminez-1.21.1/commit/38f989451) | Mob data packaging and deferred target effects | Retained with current resource paths and actual-view deferred render poses. |
| [`7ea7b2cb8`](https://github.com/LikeABulletTrain/dragonminez-1.21.1/commit/7ea7b2cb8) | Hair previews and duplicate lock marker | Retained in fixes; restored feature hair preview exceptions and Create-goggles allowance. |
| [`92b8cdea7`](https://github.com/LikeABulletTrain/dragonminez-1.21.1/commit/92b8cdea7) | 3D armor textures | Retained in fixes; feature equivalent uses ArmorGeoLayer/ClientHooks and item texture overrides; restored locale-independent armor resource paths. |
| [`243ece02e`](https://github.com/LikeABulletTrain/dragonminez-1.21.1/commit/243ece02e) | Inventory hair and DMZ armor geometry | Retained in fixes; feature previews restored, geometry supplied through NeoForge item extensions. |
| [`612559255`](https://github.com/LikeABulletTrain/dragonminez-1.21.1/commit/612559255) | Armor attachment rendering | Retained via bone mappings/inflation; feature GeckoLib model service calls item extensions. |
| [`7da8fcffa`](https://github.com/LikeABulletTrain/dragonminez-1.21.1/commit/7da8fcffa) | Client crashes, Namek clouds, armor stands | Retained in fixes; cloud shader and hair mask/preview checks restored in features. Feature caller already supplies cloud view pose. |
| [`eb09a1bb2`](https://github.com/LikeABulletTrain/dragonminez-1.21.1/commit/eb09a1bb2) | Stats persistence and login NPE | Retained field-backed NBT storage, safe attribute attachment and async-load protection. |
| [`bec0d98f4`](https://github.com/LikeABulletTrain/dragonminez-1.21.1/commit/bec0d98f4) | Large stat budgets and absolute assignment | Retained long total budgets and independent absolute stat clamp. |
| [`2a3839a46`](https://github.com/LikeABulletTrain/dragonminez-1.21.1/commit/2a3839a46) | Max-stat rejoin, health and pool restoration | Retained deferred health restoration, login/clone pool handling and precision helpers. |
| [`fa4bf3a4b`](https://github.com/LikeABulletTrain/dragonminez-1.21.1/commit/fa4bf3a4b) | Compatible lueefr bug fixes | Retained quest-tag backups, seat/landing fixes, punch-machine protection and overlay depth handling; no lueefr gameplay additions in the PR. |
| [`adfce6f80`](https://github.com/LikeABulletTrain/dragonminez-1.21.1/commit/adfce6f80) | Extended Forge adapters | Retained adapter classes, strict protocol checks and bidirectional legacy packets. |
| [`6184d9751`](https://github.com/LikeABulletTrain/dragonminez-1.21.1/commit/6184d9751) | Original crosshair smoothing | Retained capture invalidation, target projection and camera transition handling. |
| [`fa71e64b9`](https://github.com/LikeABulletTrain/dragonminez-1.21.1/commit/fa71e64b9) | 2.2.1 port and extra corrections | Restored custom-tab guard, original one-million new-config default, diagnostics, delta-sync toggle path and missing tests. Wide-number parsing restored in features. |
| [`1a73b0411`](https://github.com/LikeABulletTrain/dragonminez-1.21.1/commit/1a73b0411) | Broly Z helmet null guard | Retained in both builds. |
| [`be078c318`](https://github.com/LikeABulletTrain/dragonminez-1.21.1/commit/be078c318) | Realm of Light halo view transform | Retained in both builds. |
| [`9ff9bffb1`](https://github.com/LikeABulletTrain/dragonminez-1.21.1/commit/9ff9bffb1) | Scythe orientation and close-range aim | Retained in fixes; restored feature arm-relative scythe basis. Close-range camera behavior retained. |
| [`2ff95d3c1`](https://github.com/LikeABulletTrain/dragonminez-1.21.1/commit/2ff95d3c1) | NeoForge rendering corrections | Retained in fixes; restored feature weapon view capture, identity flush, final effect timing, outline/Ki Sense view and UV0 bindings. |

## Evidence and boundaries

- Production queue tests cover capture of the actual camera view including roll, copy isolation, and arm-relative scythe geometry across camera orbits. Shader tests check packaged vertex-format bindings.
- Configuration tests retain the one-million default, null fallback, existing custom values and lossless parsing of a 10-billion configured cap. Dynamic-growth delta coverage is retained from the original port.
- Existing serialization, registry/packet, respawn, quest migration and native server tests remain enabled. Unit/server results and fresh client validation are recorded in PR/release notes, not inferred from this table.
- Feature armor uses the existing NeoForge item model/texture extension path: GeckoLib's model service calls the item override. The original forced model path remains in the fixes-only build.
- Existing user configurations/worlds are not rewritten to prove a fix. The XenoPixels dependency remains unchanged during development. Fresh client/modpack visual checks remain pending and must use a disposable instance; passing unit/server tests does not prove visual correctness.

Validated locally on Java 21 / NeoForge 21.1.248: fixes build and 24 unit tests plus 5 native server GameTests; separate feature build and 98 unit tests plus 124 native server GameTests. Rendering regression tests exercise production matrix capture/scythe geometry without a graphics display.
