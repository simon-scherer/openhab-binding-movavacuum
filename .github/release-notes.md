Mova/Dreame robot vacuum binding for **openHAB 5.2** (for openHAB 5.3 use version 1.0.1 or newer).
Tested with a Mova V50 Ultra (`mova.vacuum.r2582a`). Uses the unofficial Mova/DreameHome cloud API.

## Fixes

- If the cloud rejects the stored login token, the binding now logs in with the password again. Before, the vacuum could stay offline until a restart.
- The account bridge goes offline if the login is rejected later on. Before, it stayed online.
- Wrong credentials are shown as a configuration error, also if the cloud answers without details.
- Changing or restarting a thing during a cloud call no longer causes outdated status updates and warnings in the log.
- The suction level in the cleaning history is shown in English if openHAB is not set to German.
- Dates use the time zone set in openHAB.

## Improvements

- Status descriptions in German and English
- Semantic equipment tag `CleaningRobot`
- Tests for the login and the lifecycle of the bridge

Channels and items are unchanged. The polling intervals must be at least 10 seconds (shorter values were already raised to 10 before).

## Installation

Remove the older version of the binding from the `addons` folder of openHAB and copy the JAR into it.
