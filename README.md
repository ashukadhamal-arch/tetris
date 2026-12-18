# ClientTetris

A client-side Fabric mod (Minecraft 1.21.11) that adds Tetris. Modelled on ClientSnake: a client command opens a game screen.

## Build
    gradle wrapper --gradle-version 9.2.1   # once, if there is no ./gradlew yet
    ./gradlew build                          # jar ends up in build/libs/
    ./gradlew runClient                      # try it in a dev client

## Play
`/tetris` (or `/clienttetris`) opens the game. Other subcommands: `help`, `highscore`, `level <1-15>`, `ghost`, `controls`.

| Key | Action |
|---|---|
| A / D, Left / Right | move |
| W / Up / X | rotate clockwise |
| Z / Left Ctrl | rotate counter-clockwise |
| S / Down | soft drop |
| Space | hard drop |
| C / Shift | hold |
| P | pause |
| R | restart (after game over) |
| Esc | quit |

## Layout
- `game/TetrisBoard.java`: all rules, no Minecraft imports (7-bag, SRS kicks, hold, ghost, lock delay, scoring).
- `client/TetrisScreen.java`: input and rendering.
- `client/ClientTetris.java`: entrypoint and `/tetris` command.
- `client/TetrisConfig.java`: high score and options in `config/client-tetris.properties`.
- `src/test/.../BoardCheck.java`: headless rule checks. Run with plain javac/java (see file header).
