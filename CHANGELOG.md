# Changelog

## 0.1.0

First stable release.

- Fix: on 1.21.1 every per-chunk plot command answered "You are not standing on a plot".
  The plot key used `ResourceKey[minecraft:dimension / minecraft:overworld]` instead of the raw
  dimension ID (`minecraft:overworld`) that the stored rows use. All versions now use the raw ID.

## 0.1.0-alpha.1

- Plots split out of the Wallet mod as an addon.
