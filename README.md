# TC-Coasters
TC-Coasters is an add-on for TrainCarts that introduces realistic smooth coaster rails.

**This is an unofficial Fabric port for Minecraft 26.3.** Players can join with an unmodified client.
- Disclaimer: This was ported entirely using Claude as a quick solution for migrating my personal building server to fabric. It is not a serious project and will likely not be maintained.

## Installation
1. Install the Fabric version of TrainCarts, with everything that it requires (Fabric Loader, Fabric API and Java 25)
2. Put the TC-Coasters jar in the `mods` folder, next to the TrainCarts jar

Both jars must be built from matching sources. When updating one of them, update the other as well.

Coasters and the configuration are stored in `config/TCCoasters`, in the same format as the plugin.
Use `/tcc give` to get the track editor and `/tcc help` for all commands.

## Differences with the plugin
* There is no PlotSquared integration
* Light objects place invisible light blocks, as LightAPI does not exist for Fabric. Sky light is not supported
* The `tcc-max-view` WorldGuard region flag is not supported

## Building
The source code of the Fabric version of TrainCarts must be in a folder named `TrainCarts-Fabric` next to this one. Use `-Ptraincarts.dir=<path>` if it is somewhere else.

* `./gradlew build` writes the mod to `build/libs`, and builds the TrainCarts jar as well
* `./gradlew runGameTest` runs the in-game tests, `./gradlew productionGameTest` runs them with the built jars
