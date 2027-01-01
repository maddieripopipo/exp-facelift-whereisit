# WhereIsIt

Client-side Fabric mod for Minecraft 1.20.1. Remembers what's in the chests, trapped chests,
barrels and shulker boxes you open. Hover an item (or hold it in-world) and press **Y** to highlight the nearest ones.
Settings: Options → WhereIsIt.

Requires Fabric API. JEI and EMI are optional.

Where Is It is a lightweight, client-side Minecraft mod that quietly remembers what you saw in every chest, barrel, and shulker box you opened. Hover over an item in your inventory or a recipe viewer, press a single key, and the nearest container that last held it lights up right through the walls.
No server mods required

# How It Works

Open containers as you normally do. The mod records their position and contents strictly on your client.
Hover over any item in your inventory, a container screen, or JEI/EMI.
Press your keybind to highlight the nearest matching container with a fading wireframe outline and a brief actionbar readout showing distance, direction, and last-seen count.

# Features

100% Client-Side: Works in singleplayer and on any vanilla or modded multiplayer server without installing anything on the server.
Persistent Memory: Remembers your storage across restarts, scoped separately by world/server address and dimension so pins never mix.
Double-Chest Aware: Automatically treats paired chests as a single entry and highlight.
Optional JEI & EMI Support: Works seamlessly with both recipe viewers if installed, with zero extra required dependencies beyond Fabric API.
Lightweight & Respectful: No heavy per-tick world scans—data is only saved when you close a container and searched when you press the key.
Smart Cleanup: Entries update automatically when you reopen a container and clear out if a block is broken or changed.

# Requirements

Minecraft: 1.20.1
Mod Loader: Fabric
Required Dependency: Fabric API
Optional Integrations: JEI, EMI
Remembered counts reflect the last time you personally opened each container. If another player moves items on a multiplayer server, the pin will update the next time you check that chest.
