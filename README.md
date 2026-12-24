# Echo Zigbee router

A [Kiosk Satellite](https://github.com/jxlarrea/kiosk-satellite) plugin that pairs the Zigbee radio inside an Echo Plus (2nd gen) with your Zigbee network. The Echo then works as a router, which extends the network.

## What you need

- An Echo Plus (2nd gen) with the [LineageOS image](https://github.com/TRusselo/lineageos-echo-plus-2-kiosk-satellite), in a build that has `lidar-zigbeed`.
- The matching router firmware in the Echo's Zigbee radio. With other firmware the plugin says that the radio does not answer.
- For joining to open by itself: Zigbee2MQTT, and Home Assistant's MQTT integration.

## Use

Open the plugin's page in Kiosk Satellite's remote admin.

- **Pair** forgets the network the Echo is on and looks for an open one for 4 minutes. It also opens joining in Zigbee2MQTT for those 4 minutes, so any Zigbee device can join in that time. Turn off **Open joining in Zigbee2MQTT** to do that part yourself.
- **Remove** makes the Echo leave its network. It stays off until you pair it again.

Both are also actions that you can show as buttons in Home Assistant, next to the **Zigbee network** and **Zigbee joined** readings. The actions do not ask for confirmation.

## Build

`python3 tools/test.py` runs the tests and `python3 tools/build.py` builds the package in `dist/`. Both need JDK 17 or newer and an Android SDK in `ANDROID_HOME`.

Made from jxlarrea's [plugin template](https://github.com/jxlarrea/kiosk-satellite-plugins), Apache-2.0.
