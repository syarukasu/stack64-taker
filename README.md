# Stack64 Taker

Stack64 Taker adds configurable inventory shortcuts for Minecraft Forge 1.20.1.

Use the configured **Take amount** key over a slot to take the selected number of items. The default is 64, and the amount can be changed with the **Set take amount** key.

This is useful in modpacks that raise item stack limits with mods such as Bigger Stacks, while still wanting an easy way to create a vanilla-sized stack.

## Behavior

- A short press of **Take amount** takes the set amount when the key is released.
- Hold the key to choose the amount without opening the screen. The items appear at the cursor as they will be taken: scroll for `×2` / `÷2` up to all there is, Shift+scroll for `×10` / `÷10`, or type `5000` or `2^40`. Release to take, right click or Esc to cancel. The new amount is kept for the next press.
- Supports normal menu slots and AE2 storage-terminal virtual slots.
- Supports amounts from 1 through 9,223,372,036,854,775,807, typed as a number (`5000`, `5,000`) or as a power (`2^40`).
- Buttons for common amounts and powers of two; `÷2`, `×2`, `÷10` and `×10` step from there.
- The cursor holds at most 1,073,741,823 items. With [Bigger Stacks Long](https://github.com/syarukasu/biggerstacks-long) it holds as many as that mod allows for the item, up to the full amount.
- Merges into a compatible stack already carried by the cursor.
- Both shortcut actions are configurable in Minecraft's key bindings screen.
- Retains the complete behavior of the 1.2.4 baseline.
- Rejects stale custom requests after the player changes menus.
- Blocks out-of-range vanilla container clicks before they reach slot lookup.
- Performs server-side validation only on the server thread.
- Rate-limits recovery synchronization and warning logs.
- Requires both client and server installation.

## Why both sides?

The client detects the shortcut, but the server performs the actual inventory change. This avoids ghost items and keeps multiplayer inventories authoritative.

## Compatibility Notes

This mod is intentionally tiny. It does not change stack sizes by itself. Pair it with a stack-size mod such as Bigger Stacks.

The current implementation targets Forge 1.20.1 and uses runtime Minecraft method names, matching Forge's production environment.

## Building

```bash
gradle clean build --no-daemon
```

The built jar will be in:

```text
build/libs/
```

GitHub Actions runs the same Java 17 ForgeGradle build for pushes and pull requests.

## License

MIT
