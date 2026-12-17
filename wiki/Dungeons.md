# Dungeons

Under **Combat > Dungeons**.

## Secret routes

BluesSkyblockClues works out which room you're in from the blocks in the middle of it, then shows that room's route from the [Secret Routes](https://github.com/yourboykyle/SecretRoutes) mod:

- the path to walk, etherwarp spots, blocks to mine or click, superboom spots, and the next secret
- the route moves on when you collect the secret, or with the **Next secret** and **Previous secret** keys
- the route disappears once the room's secrets are all found
- **Route set** switches between the normal, ender pearl, FoW and 3ppopka routes

**Show all secrets** marks every secret in the room (chests, levers, items, bats, wither essence), each in its own color. Ones you've collected fade out. The secret list comes from Dungeon Rooms Mod.

The routes and room data download the first time you enter a dungeon and refresh daily.

## Puzzle solvers

Each can be turned off on its own under **Puzzles**:

| Puzzle | What it shows |
| --- | --- |
| Water Board | Which lever to pull and when, with a countdown once the water is on |
| Boulder | The box to push next (or every push) |
| Ice Fill | The path across each floor |
| Ice Path (silverfish) | The path to push the silverfish to the end |
| Creeper Beams | Which lanterns to pair, in matching colors |
| Higher or Lower | The blazes in order, first three highlighted |
| Three Weirdos | The chest with the reward, and the wrong ones |
| Quiz | The correct answer's button |
| Teleport Maze | Pads already used, likely correct pads, and a line to the best one |
| Tic Tac Toe | The best square to play |

## Floor 7 terminals

The **Terminal helper** colors what to click in every terminal: red panes, numbers in order (with the next three numbered), colors (with how many left- or right-clicks each pane needs), starts-with, select-all and melody. It never clicks for you.

## Map, doors and the rest

- **Dungeon map**: the map from your hotbar, anywhere on screen. Players show as arrows pointing where they look, and secrets in rooms you've visited show as dots.
- **Wither and blood door** outlines, through walls.
- **Watcher move timer** in the blood room.
- **Mimic**: an alert when it dies (and an optional party message), and trapped chests outlined until then on floors 6 and 7.
- **Save nearby names to a file**: if something isn't detected right, use this in that spot and send the file from `config/bluesskyblockclues/debug-dump.txt` with your bug report.
