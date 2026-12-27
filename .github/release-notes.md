Mova/Dreame robot vacuum binding for **openHAB 5.2** (for openHAB 5.3 use version 1.0.2 or newer).
Tested with a Mova V50 Ultra (`mova.vacuum.r2582a`). Uses the unofficial Mova/DreameHome cloud API.

## Fixes

- Robot position, current room, room progress and the map image are updated while the robot is cleaning. The binding now requests the current map from the robot every minute. Before, it only read the map stored in the cloud, which could stay unchanged during the whole cleaning.
- If a map contains no rooms, the known rooms are kept.

Channels and items are unchanged.

## Installation

Remove the older version of the binding from the `addons` folder of openHAB and copy the JAR into it.
