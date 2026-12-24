# Echo Zigbee router

A [Kiosk Satellite](https://github.com/jxlarrea/kiosk-satellite) plugin that pairs the Zigbee radio inside an Echo Plus (2nd gen) with your Zigbee network. The Echo then works as a router, which extends the network.

## What you need

- An Echo Plus (2nd gen) with the [LineageOS image](https://github.com/TRusselo/lineageos-echo-plus-2-kiosk-satellite), in a build that has `lidar-zigbeed`.
- The matching router firmware in the Echo's Zigbee radio. With other firmware the plugin says that the radio does not answer.
- For joining to open by itself: Zigbee2MQTT, and Home Assistant's MQTT integration.

## Installation

### Community Plugins (Recommended)

Echo Zigbee router is listed in [Community Plugins](https://kiosksatellite.com/plugins/). Use the button below to open it in your Kiosk Satellite and install it.

[![Install in Kiosk Satellite](https://kiosksatellite.com/img/badges/plugin-add.svg)](https://kiosksatellite.com/redirect/plugin/?repository=TRusselo/echo-zigbee-router)

Or search for `Echo Zigbee router` in **Settings > Plugin Manager > Browse plugins** in Kiosk Satellite.

### Manual

1. Open **Settings > Plugin Manager** in Kiosk Satellite and turn on **Enable Plugins**.
2. Choose **Add plugin**, paste `https://github.com/TRusselo/echo-zigbee-router` and choose **Preview**.
3. Review the plugin and choose **Trust and install**.

## Use

Open the plugin's page in Kiosk Satellite's remote admin.

- **Pair** forgets the network the Echo is on and looks for an open one for 4 minutes. It also opens joining in Zigbee2MQTT for those 4 minutes, so any Zigbee device can join in that time. Turn off **Open joining in Zigbee2MQTT** to do that part yourself.
- **Remove** makes the Echo leave its network. It stays off until you pair it again.

Both are also actions that you can show as buttons in Home Assistant, next to the **Zigbee network** and **Zigbee joined** readings. The actions do not ask for confirmation.

## Settings

| Setting | What it does |
| --- | --- |
| Open joining in Zigbee2MQTT | **Pair** opens joining for 4 minutes. On by default |
| Zigbee2MQTT base topic | The `base_topic` in Zigbee2MQTT's configuration, `zigbee2mqtt` unless you changed it |

## Where data goes

The plugin talks to the radio in the Echo and to your own Home Assistant, through Kiosk Satellite. It sends nothing to the internet.

## Build

`python3 tools/test.py` runs the tests and `python3 tools/build.py` builds the package in `dist/`. Both need JDK 17 or newer and an Android SDK in `ANDROID_HOME`.

Made from jxlarrea's [plugin template](https://github.com/jxlarrea/kiosk-satellite-plugins), Apache-2.0.
