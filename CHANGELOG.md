# Changelog

## 1.1.2 (2026-12-18)

- Croesus overlay, in place of the reward chest profit panel: in Croesus's page for a past run, and the chest picker after a dungeon or Kuudra run, every chest shows its profit (loot minus coins and key) and the best one gets a green border, with a list beside the menu. It reads each chest's tooltip, so it doesn't depend on the menu's title.
- Menu titles are matched without the hidden characters Hypixel puts in them, for the terminal helper and the Spirit Leap menu.
- Hide nearby players (Visuals, Players): other players within a distance you pick aren't drawn. NPCs stay, and it's off in dungeons.
- Chat filters (Chat): hide ability damage messages, 'blocks in the way' and cooldown spam, dungeon boss dialog, and lobby and warp messages.
- Coordinates posted in chat (x: 1, y: 2, z: 3) get a marker with the sender's name for a minute, or until you get there.
- The Nukekubi skull warning only goes off for real Nukekubi Fixation skulls, picked out by their skin, instead of any head near the Voidgloom Seraph for the whole fight.
- Dungeon score display: live score and grade (skill, exploration, speed, bonus), crypts and secrets against what the floor needs, each teammate's deaths, and an alert at 300.
- Party Finder: when someone joins, their class level and a link to their SkyCrypt stats.
- Floor 7 and Kuudra phase splits.
- Floor 7 devices: Simon Says order, Lights levers still off, Arrow Align clicks per arrow, and the Sharpshooter target.
- Master Mode floor 7: dragon spawn spots and an alert naming each dragon, plus relics and the right cauldron for the one you hold.
- Kuudra: supply crates, pre spots during supplies, and Kuudra's health.
- Boss health bar for the strongest mob near you, and damage per second.
- Ability cooldowns on screen, health and mana bars, and Booster Cookie and God Potion timers with a warning before they run out.
- Experimentation Table solvers (Chronomatron, Ultrasequencer, Superpairs) and Melody's Harp.
- Garden: what a visitor's request costs against the copper, pests alive and in which plots, pest outlines, and Jacob's contest timer.
- Rift: warning with a minute of Rift time left. Carnival: Zombie Shootout outlines by armor.
- Bazaar: a message when one of your orders is outbid or undercut.
- Diana: griffin burrows are boxed, and after you dig one and use your spade's echo, the spot where the two lines cross is marked as the next burrow (from Skyblocker).
- Hoppity's Hunt: hidden chocolate eggs near you are boxed by meal, and greyed out once found (egg skins from Skyblocker).
- Fossil Excavator: dirt tiles are colored by how likely they hide fossil, the likeliest in green, and the Fossil Muncher's riddle gets answered (from Skyblocker).
- Rift Mirrorverse: the safe blocks for the Lava Path, Upside Down Parkour and Turbulator Parkour (from Skyblocker).
- Reforge menus list every reforge that fits the item, what it gives at its rarity and what the stone costs (NEU repo data).
- Museum: an item's tooltip says when you haven't donated it yet, learned from your Museum's pages (NEU repo data).
- Minion menus show what the stored items sell for and what the next tier costs to craft.
- The debug file ('Save nearby names to a file') also saves the last menu you closed: its title and what was in it.

## 1.1.1 (2026-12-17)

- Spirit Leap menu: when you open a Spirit Leap or Infinileap, the dungeon map fills the middle of the screen with each teammate's head where they are on it, and every teammate in a row underneath. Click one to leap to them (it clicks them in Hypixel's own menu). Turn it off under Dungeons, Dungeon map.
- The dungeon map no longer shows secret dots.
- The HUD mover has ON/OFF switches on the dungeon map, the room and secret text, and the big NEXT. NEXT can now be moved and resized there too, and the dungeon map shows as a square at its real size.
- Wither and blood keys get a colored box through walls with a label (Dungeons, Doors).
- Secret routes and puzzle solvers load in rooms where they didn't before, like Quartz Knight. The mod found a room's rotation from the blue clay at the top of its middle column, so anything sticking up above the roof made it miss. It now looks a few blocks lower too.
- Rooms no longer say 'All secrets found' too early. The secret count from the room you just left is ignored, and so is any count that doesn't match the room's own number of secrets.
- The Ice Fill solver keeps looking until it has found all three floors, instead of checking once as you walk in (often before the floors had loaded).
- The starred mob outline moved to the Dungeons section and now also outlines the mobs that matter in boss fights: Thorn's Spirit Bear, Scarf and his four minions, Sadan's giants and the golems, and the Professor's four guardians on floor 3.
- The Quiz (the 3 questions room) also says the right answer in chat, and works from chat alone, so it answers even when the room isn't recognised.
- Reward chest profit calculator: next to a dungeon reward chest (Wood to Bedrock) or a Kuudra chest, it lists what each item sells for (bazaar sell price or lowest BIN, essence included), what the chest costs to open (coins plus the key), and the profit (Dungeons, Reward chests).
- Blood camp helper: in the blood room, every mob the Watcher throws out gets a box. While it flies, a line shows where it's heading; once it lands, the box turns green and says how long ago it landed (Dungeons, Blood room and Mimic).
- Door highlights only show the next door, the closest closed one. Turn off 'Only the next door' to see them all again.

## 1.0.11 (2026-12-17)

- Importing routes works with waypoint exports from Skytils, Skyblocker, SkyHanni, Coleweight, Soopy, Firmament and Odin again, not just Waypointer codes and plain lists. It also works when the export was copied along with a chat message, and it says which mod the export came from.
- The recipe menu has a Supercraft button for any item with a crafting recipe. It opens Hypixel's own recipe menu for that item (/viewrecipe), where you can supercraft it.
- Item tooltips show over the inventory buttons instead of under them. The command shown when you hover a button is now a normal tooltip too.
- Always sprint (General, and a hotkey): you sprint whenever you walk forward.
- The terminal helper only shows what you need to click: everything else in the terminal is hidden, and Click in order shows just the next pane. In Melody it shows only the column marker and the button to click, which says NOW when it's time. Turn this off with 'Only show what to click' to see everything again.
- A big NEXT shows in the middle of your screen when you find the last secret in a dungeon room (Dungeons, under Secret routes).
- Armor customizer looks now belong to each item (by its SkyBlock id), so every armor set and weapon keeps its own look and switching sets in your wardrobe switches looks, with no trip to the menu. Things without an id, and empty slots, use a look for the slot. Your old outfit carries over as slot looks.
- Rename any item you wear or hold. A name editor has bold, italic, underline, strikethrough, scrambled text, an animated rainbow (&z), the 16 colors, any hex color (&#ff8800) and a palette of symbols, with a live preview. The name shows in the item's tooltip and above your hotbar.
- Armor customizer: a color picker for dyes, armor types that turn any piece into leather, chainmail, iron, gold, diamond, netherite, copper or turtle armor, trims with every pattern and color, and glint you can turn on or off. Rename your held item (with & color codes) and give it another item's look, a dye or glint. "Wear it on me" shows the outfit and the held item changes on your own character, in first and third person. Only you see any of it.
- The stats overlay no longer shows its "No stats" line when you aren't on SkyBlock.

## 1.0.10 (2026-12-17)

- When an update has downloaded, a menu shows on the title screen or pause menu with what's new, a link to the release on GitHub, Ignore, and Restart game. With Prism Launcher the game starts again by itself with the new version; with other launchers it closes so you can start it again.

## 1.0.9 (2026-12-17)

- Fixed a crash from the recipe menu's Auction House page.
- Picture in picture now uses your own default browser. There's no browser to pick: Brave, Chrome and Edge show the video in the game, and other browsers like Firefox show it in a small window.
- Lighter: slayer helpers only look around during a slayer quest, starred mob outlines only in dungeons, corpse and lantern checks only on mining islands, and the scoreboard is read once for every feature.
- Fishing tracker: sea creatures nearby and how old the oldest is, catches per hour, how long your line has been out, and trophy fish. Alerts for Legendary and Mythic catches (with an optional party message), when too many sea creatures are out, and when one gets old.
- Low on air warning.
- Foraging tracker: tree gifts and Foraging XP, with hourly rates.
- Every tracker (powder, collections, Pristine, Scatha, fishing, foraging) shows the time you've spent and pauses by itself when you go idle; hourly rates only count active time. The idle time is one setting on the Trackers tab.
- Chat stacker: the same message several times in a row becomes one line with a count.
- Command keys: bind any command to a key (Chat & sound tab).
- Armor customizer: try on any armor, helmet skin, dye color and glint on a copy of yourself (Cosmetics tab).
- The mining stats overlay is now a stats overlay for every island: pick which stats show on each island. New Sweep overlay on the Foraging tab.
- The menu has its own section for Fishing and for Foraging. Corners and borders are drawn at your screen's full resolution, so the menu looks smooth instead of blocky, and on short windows only the section you're in stays open.

## 1.0.8 (2026-12-16)

- Slayer helpers only work for the slayer you're doing, so the Voidgloom and Blaze warnings no longer show during other bosses.
- Sven Packmaster tier 5: the real boss finder outlines the Alpha Chief the boss goes into (or, failing that, the first one to use an ability) and tells you to hit it.
- Outlines hug mobs, corpses, Nukekubi skulls and slayer bosses tightly, like SkyHanni, instead of boxes (can be switched back).
- The slayer timer is split into spawning and killing, with your last, best and average splits, and can tell you your splits in chat.
- The sidebar sections always open and close; the setting to turn them off is gone.
- The item tracker is gone.
- New "No weather" toggle turns off rain, snow and thunder on your screen.
- Item search: the item stops lighting up once you click it, and clicking a result now warps you there when it's somewhere else (your island's chests, the Museum, the Forge, the Rift, the Hub for the Personal Vault).
- The recipe menu is rebuilt in the style of REI: Info, Obtain and Uses tabs with a page for each way to get or use an item (crafting, the Forge, mob drops, NPC shops, the Auction House or Bazaar), back and forward, favorites, and every item in a searchable grid on the right.
- Hover an item in any inventory and press R to see how to get it, or U to see what it's used for (both keys can be changed in Controls).
- Recipe icons look right: old item ids are updated, heads show their skins, leather shows its color, and Hypixel's own textures are used when its resource pack is loaded.
- NPCs show where they stand, with a button to warp to their island; mobs show what they drop. The data comes from the NotEnoughUpdates item repository, and each item links to its wiki page.

## 1.0.7 (2026-12-16)

- Mining text (stats, profit, item, powder and collection trackers, commissions, drill fuel, pristine, Sky Mall, Fetchur) has an "Only on mining islands" switch, on by default.
- The mod is now called BluesSkyblockClues, and its GitHub page moved to github.com/blueeeee12/BluesSkyblockClues. Settings, routes and saved data carry over by themselves. If you had blueminingclues, download this version once by hand (your old copy can't update itself to the new name); the old file is removed the next time you close the game. `/bsc` opens the menu.

- Slayer helpers: big on-screen warnings for the Revenant Horror explosion, Tarantula egg sacs (with hit counts), Voidgloom beacon (highlight and optional line to it) and flying skulls, Blaze fire pillars, plus a Blaze dagger helper that shows the shield, which dagger to use and whether your dagger is in the right mode.
- Dungeons: wither and blood doors are outlined through walls. "Save nearby names to a file" writes what is around you to a file for fixing detection.
- Secret routes: the mod reads the blocks in the middle of the dungeon room to work out which room you are in and which way it is turned, then draws the Secret Routes route (path, etherwarps, blocks to mine or click, and the next secret). It moves on when you collect the secret, or with the Next / Previous secret keys. "Show all secrets" marks every secret in the room as well. Routes and room data are downloaded from the Secret Routes mod.
- Secret routes now show one route at a time and hide it once the room's secrets are all found. "Show all secrets" uses the full secret list (from Dungeon Rooms Mod, via Secret Routes), so it includes levers, items, bats and wither essence, each in its own color and without numbers.
- Dungeon map: players are arrows that point where they're looking, and secrets in the rooms you've been in show as colored dots (chests and levers separately).
- Mob highlights outline starred dungeon mobs by default.
- Puzzle solvers (Dungeons tab): Water Board, Boulder, Ice Fill, Ice Path (silverfish), Creeper Beams, Higher or Lower, Three Weirdos, Quiz, Teleport Maze and Tic Tac Toe. They use the room detection from secret routes.
- Floor 7 terminal helper: colours what to click in each terminal (panes, numbers, colours, starts with, select all, melody). It never clicks for you.
- Blood room Watcher move timer, Mimic killed alert (and optional party message), and trapped chest outlines on floors 6 and 7.
- The sidebar sections (Combat, Mining, General, Looks) open and close like drop-downs to show or hide their tabs.
- The menu is grouped into Combat, Mining, General and Looks, with new Slayers, Dungeons and Utilities tabs.
- Hotkeys now live next to each feature: right-click a setting to set its key, middle-click to turn that key on or off. The separate hotkey screen is gone.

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
