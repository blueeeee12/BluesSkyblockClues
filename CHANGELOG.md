# Changelog

## 1.0.6 (2026-12-15)

### New
- Slayer: times how long your boss takes to spawn and to kill, with your best and average, for all four slayers. Outlines the slayer bosses through walls
- Dungeon map: draws Hypixel's own dungeon map where you want it on screen, and you can resize it
- Recipe menu: look up how to make any SkyBlock item, and what an item is used in (recipes come from the NotEnoughUpdates repo, downloaded the first time you open it). Forge items show their ingredients and how long they take, you can click any ingredient to jump to its recipe, and mobs no longer clutter the list

## 1.0.5 (2026-12-14)

### New
- Forge reminder: tells you when the items in your Forge are done (big text, chat and a sound, each optional). Open the Forge after putting something in so it can read the time
- Drill fuel: shows the fuel left in the drill you're holding and warns you when it runs low (you pick how low)
- Mayor: shows the current mayor, their perks, the minister, and whether the Mining Fiesta perk is on
- Pet: shows which pet you have out and tells you if you start mining without one
- Bazaar orders: keeps a list of your open Bazaar orders and tells you when one fills
- Fetchur: shows what item (and how many) he wants as soon as he gives you the hint
- Puzzler: marks the block to mine for the daily puzzle
- Sky Mall: shows today's Sky Mall buff on screen
- Mob highlights: look at a mob and press a key to add it to your list, and every mob with that name is outlined through walls
- Pristine tracker: counts your pristine procs, the gems they gave and procs per hour
- Automatic route through the possible corpse spots when you enter a Glacite Mineshaft
- Mine-out route through the gemstone and ore veins in a mineshaft (off by default, ban risk), with /wp skip
- Profit tracker: a timer next to the hourly rate, with pause and resume
- Menu reorganized: new Cosmetics and Media tabs, party and sounds share a tab, and settings sit with what they belong to
- Profit tracker: only counts items while you are mining, items that leave and come back no longer count twice, and bazaar tax is taken off
- Profit tracker: optional idle timer of 5 to 15 minutes that stops the clock or starts over when profit stops
- Item tracker: counts everything you gain and lose
- Price tooltips: NPC, Bazaar, lowest BIN, 24 hour average and estimated value (auction prices by SkyCofl)
- Powder spent and needed on Heart of the Mountain perk tooltips
- Powder goals count the powder you are holding as soon as you join, and it can be read from the HOTM menu. Optionally counts powder spent in HOTM too
- Waypointer mineshaft routes now load in the matching shaft type
- Mineshaft announcer, and an option to list the shaft's corpses, in party chat when you're in a party
- Commission display: option to hide event commissions (off by default)
- Commission display: shows every commission in the tab list, including ones it has no tip for

### Performance
- Less work every frame and tick, so the mod costs less FPS. Features work the same as before.
- Picture in picture: lower video resolution in the small corner view and a cap on how many frames are sent, so it asks less of your PC

### Fixed
- Profit tracker: items leaving your sacks are now taken off, so compacting no longer counts the same items twice
- Heart of the Mountain presets: only shows which perks to turn on or off, without asking you to unlock or level perks
- Hide all particles: no longer crashes the game when a firework goes off
- Item search: one item that can't be saved no longer stops the rest of your items from being saved

## 1.0.4 (2026-12-13)

### New
- The auto updater also picks up fixes published under the version you already have

## 1.0.3 (2026-12-13)

### New

**Picture in picture**
- Watch videos inside the game, in a corner or full view, including in fullscreen
- Buttons for YouTube, Netflix, Crunchyroll or a copied link
- Browse the web with an address bar, back, forward and reload
- Quality options: 360p, 480p, 720p and 1080p, plus a smoother frame rate setting
- Press J to go back to the player without restarting it
- Brave and Firefox support

**Music**
- Spotify overlay with playback controls and a volume slider

**HUD**
- Inventory HUD with custom colors and an optional hotbar row

**Mining helpers**
- Corpse ESP for mineshafts (can get you banned on Hypixel)
- Mining orb radius display
- Precision Miner overlay
- Powder chest look helper for players without the max perk

**Waypoints**
- Reorder the waypoints in a route
- Import and export Waypointer route codes

**Keybinds**
- Pick wardrobe, equipment and loadout sets with keys

**Cosmetics**
- Cat ears, dog ears and thigh highs, with custom sizes and colors

### Fixed
- YouTube videos stopping partway with "Something went wrong" in the in-game player

### Removed
- Drop roulette, including its win card, chest reward spins and price lookups
