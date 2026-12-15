# lueefr import: compatible fixes

Source: [lueefr/dragonminez](https://github.com/lueefr/dragonminez), Hotfix 37 (`9c41c0cf42508b616659332cf7133daddc35a4f4`). Original work by **lueefr**, reused under the repository GPL-3.0 license. Existing DragonMineZ and Ragnarok attribution remains intact.

This fixes branch starts at our `adfce6f8`; it does not merge the feature fork or alter workflow YAML.

| Source | Decision |
|---|---|
| `ea80f52a848acc95c71f56af8f7271e196d35fd8` | Adapt passenger seat anchors, mounted rendering and transactional dimension travel. Destination-ID lookup already fixed in our port. Exclude its workflow. |
| `10892d21f7147790d7b9ce7a2363ce572e5d17d7` | Keep Namek arrivals above terrain and the Y90 floor; validate world border and level bounds. |
| `e54144a00311d8e7de6700e1f6f8700d1bf7ddf5` | Preserve training readouts/pickup while preventing punch-machine health damage and restoring hidden protection effects. |
| `e48abc82bfcacb3d785cae2fddbcb1072c596f48` | Adapt skin/fur depth ordering to our existing derived render types. Retain other local render-state handling. |
| `a651c3f0b5747ee23c04363559feeaa3f2ae3df9` | Already addressed by our `UnblurredScreen`; retain our implementation. |
| `13cb8ccc638c655e7d1592078e5380bda7b31a9a` | Feature-only Oozaru defaults are absent here; evaluate on the full feature branch. |
| `df83c7a5fd1bbb73353212fc52b0e932c4ccea0e` | Defer auto-descent and the new StopPod packet to the feature branch. |
| Wish APIs, body/cape systems, runtime meters, Lua, configuration expansion | Feature branch only. Bugs depending on those systems are imported with their owning features. |

## Local quest correction

On quest load, replace only BIOME objects whose `biome` is exactly `#neoforge:is_snowy` with `#c:is_snowy`, regardless of filename or defaults version. Original bytes are saved in a sibling `.snowy-biome.bak` file before atomic replacement. Unknown fields, progression and version stamps are retained; unchanged and malformed files are not rewritten. Failed persistence is reported and repaired in memory only. Repeated loads do not create redundant backups.

## Verification

Regression coverage includes nested/current-version/custom quest files, exact backups, idempotence, unrelated tags and malformed JSON. Native GameTests cover punch machines and vehicle seating. Published build evidence and remaining runtime limits are recorded in the release notes after validation; upstream validation reports are not proof of this integration.

## Original port fixes

The [carry-forward audit](original-port-fix-coverage.md) tracks all 18 post-2.1.3 fixes and the eight distinct supplied v2.2/v2.2.1 commits. Our fixes remain part of both builds; lueefr gameplay additions remain exclusive to the feature branch.
