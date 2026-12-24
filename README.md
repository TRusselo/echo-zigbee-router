# Echo Zigbee router

A [Kiosk Satellite](https://github.com/jxlarrea/kiosk-satellite) plugin that pairs the Zigbee radio inside an Echo Plus (2nd gen) with your Zigbee network. The Echo then works as a router, which extends the network.

> [!IMPORTANT]
> **Installing the plugin is not enough.** The Echo's Zigbee radio needs different firmware first, and there is no ready-made file for it. You have to build the firmware on a Linux computer and upload it to the Echo over `adb`. Until then the Echo cannot pair and the plugin says that the radio does not answer.
>
> **[Build and upload the radio firmware](firmware/README.md)**

## Setup, in order

1. Install the [LineageOS image](https://github.com/TRusselo/lineageos-echo-plus-2-kiosk-satellite) on the Echo.
2. [Build the radio firmware and upload it](firmware/README.md). This is most of the work: about 2 GB of free downloads, a few commands to build it and a few to upload it.
3. [Install the plugin](#installation).
4. Open the plugin's page and choose [**Pair**](#use).

## What you need

- An Echo Plus (2nd gen) with the [LineageOS image](https://github.com/TRusselo/lineageos-echo-plus-2-kiosk-satellite), in a build that has `lidar-zigbeed`.
- **Our router firmware on the Echo's Zigbee radio.** Amazon's own firmware does not work with this plugin. See [firmware](firmware/README.md).
- A Linux x86-64 computer with `adb`, to build and upload that firmware.
- For joining to open by itself: Zigbee2MQTT, and Home Assistant's MQTT integration.

## Installation

Do the [radio firmware](firmware/README.md) first. Then use the button to open the plugin in your Kiosk Satellite and install it. It is not listed in Community Plugins yet.

[![Install in Kiosk Satellite](https://kiosksatellite.com/img/badges/plugin-add.svg)](https://kiosksatellite.com/redirect/plugin/?repository=TRusselo/echo-zigbee-router)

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

The radio's firmware is built separately, see [firmware](firmware/README.md).

## Related repositories

| Repository | What it has |
| --- | --- |
| [lineageos-echo-plus-2-kiosk-satellite](https://github.com/TRusselo/lineageos-echo-plus-2-kiosk-satellite) | The LineageOS image. Its `lidar-zigbeed` connects the plugin to the radio |
| [echo-plus-2-lineageos-kernel](https://github.com/TRusselo/echo-plus-2-lineageos-kernel) | The kernel, with the radio's serial port and its reset and boot lines |
| [echo-plus-2-fastboot-twrp](https://github.com/TRusselo/echo-plus-2-fastboot-twrp) | The unlock, fastboot and TWRP |

Made from jxlarrea's [plugin template](https://github.com/jxlarrea/kiosk-satellite-plugins), Apache-2.0.
