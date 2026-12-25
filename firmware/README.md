# Router firmware for the Echo's Zigbee radio

Download [here ](https://github.com/TRusselo/echo-zigbee-router/blob/main/firmware/out/lidar-router.gbl)

The plugin needs this firmware on the Echo Plus (2nd gen)'s radio, a Silicon Labs EFR32MG12. It joins and leaves networks when the plugin asks, and shows up in Zigbee2MQTT as `lidar-router`.

There is a ready-made file to download, or build it yourself with Silicon Labs' free SDK. The steps are [Build](#build), then [Upload](#upload).

## Upload

The Echo must run the [LineageOS image](https://github.com/TRusselo/lineageos-echo-plus-2-kiosk-satellite). This replaces the firmware on the radio. It does not touch the radio's bootloader, so a failed upload can be repeated.

```sh
adb root
adb push firmware/out/lidar-router.gbl firmware/out/zbflash firmware/upload.sh /data/local/tmp/
adb shell chmod 755 /data/local/tmp/zbflash
adb shell sh /data/local/tmp/upload.sh lidar-router.gbl
```

Wait for `UPLOAD DONE`, then pair from the plugin's page. Uploading a newer build keeps the network the Echo is on.

Booting Fire OS again puts Amazon's own firmware back on the radio.

## To build from source

The finished `lidar-router.gbl` has Silicon Labs' code compiled into it. Their [license agreement](https://www.silabs.com/about-us/legal/master-software-license-agreement) (sections 4.2.5 and 5.1) does not clearly allow sharing that file on its own, and does not allow sharing their source files. The SDK's [License.txt](https://github.com/SiliconLabs/gecko_sdk/blob/v4.4.6/License.txt) says which files it covers. These are the main ones:

| Silicon Labs file | What it is | How it gets in |
| --- | --- | --- |
| [`libzigbee-pro-stack.a`](https://github.com/SiliconLabs/gecko_sdk/blob/v4.4.6/protocol/zigbee/build/gcc/cortex-m4/zigbee-pro-stack/release_singlenetwork/libzigbee-pro-stack.a) | The Zigbee stack | Linked from your SDK |
| [`libzigbee-source-route.a`](https://github.com/SiliconLabs/gecko_sdk/blob/v4.4.6/protocol/zigbee/build/gcc/cortex-m4/zigbee-source-route/release_singlenetwork/libzigbee-source-route.a) | The stack's routing | Linked from your SDK |
| [`libnvm3_CM4_gcc.a`](https://github.com/SiliconLabs/gecko_sdk/blob/v4.4.6/platform/emdrv/nvm3/lib/libnvm3_CM4_gcc.a) | Storage of the network's settings | Linked from your SDK |
| [`main.c`](https://github.com/SiliconLabs/gecko_sdk/blob/v4.4.6/protocol/zigbee/app/framework/scenarios/z3/ZigbeeMinimal/main.c) | The start of the program | `build.py` copies it from your SDK |
| [`zcl_config.zap`](https://github.com/SiliconLabs/gecko_sdk/blob/v4.4.6/protocol/zigbee/app/framework/scenarios/z3/ZigbeeMinimal/config/zcl/zcl_config.zap) | The Zigbee settings | `build.py` copies it from your SDK and changes the device's type, maker and model |

About 80 more of their source files are compiled in from the SDK. None of them are in this repository. Do not publish `firmware/out`, which has the results.

## What you need

A Linux x86-64 computer with Python 3, `make`, Java 17 or newer, `adb` and about 10 GB of free space. Unpack each of these in a folder of its own:

| Download | Version used | SHA-256 |
| --- | --- | --- |
| [Gecko SDK](https://github.com/SiliconLabs/gecko_sdk/releases/download/v4.4.6/gecko-sdk.zip) | 4.4.6, no other | `57edbc21ec9f9aa37e2b3dc6f68bff0d3823f5abd421cb31bbdd0c5048ff0839` |
| [slc_cli_linux.zip](https://www.silabs.com/documents/login/software/slc_cli_linux.zip), Silicon Labs' project tool. No login needed, whatever the address says | 5.11.0.0 | `5fc88e5f7e3a782a9181716bf173285d4794ea6d2282dde0c992179e3ab955f8` |
| [ZAP](https://github.com/project-chip/zap/releases/download/v2024.05.23/zap-linux-x64.zip) | 2024.05.23 | `9f3e6cff67381a663b2a753abf1930bd33ccdfc1d87ee416e78d885a93b47d6c` |
| [Arm GNU Toolchain](https://developer.arm.com/-/media/Files/downloads/gnu/12.2.rel1/binrel/arm-gnu-toolchain-12.2.rel1-x86_64-arm-none-eabi.tar.xz) | 12.2.Rel1 | `84be93d0f9e96a15addd490b6e237f588c641c8afdf90e7610a628007fc96867` |

The uploader also needs the [Android NDK](https://developer.android.com/ndk/downloads). r28c was used.

## Build

1. `slc` refuses an SDK until you trust it. Do that once:

   ```sh
   /path/to/slc_cli/slc signature trust --sdk /path/to/gecko_sdk
   ```

2. Build the firmware:

   ```sh
   python3 firmware/build.py --sdk /path/to/gecko_sdk --slc /path/to/slc_cli --zap /path/to/zap --gcc /path/to/arm-gnu-toolchain-12.2.rel1-x86_64-arm-none-eabi
   ```

   It writes `firmware/out/lidar-router.gbl`. With the versions above, the file's SHA-256 is `a6d9daea034531ca4d6a670edf037d07481e0da6f1706c55b11ae9022b127cb3`, the same file that was tested on an Echo.

3. Build the uploader:

   ```sh
   $NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/armv7a-linux-androideabi28-clang -static -O2 -o firmware/out/zbflash firmware/zbflash.c
   ```


## Files

| File | What it is |
| --- | --- |
| `app.c` | The router: the `pair`, `leave` and `status` commands |
| `lidar-router.slcp` | The project: which SDK parts to use, and the board's settings |
| `sl_iostream_usart_ctl_config.h` | The serial port's pins. Silicon Labs' file, altered, under the Zlib license in it |
| `build.py` | Builds the firmware |
| `gbl.py`, `test_gbl.py` | Packs the firmware for the radio's bootloader, and its tests |
| `zbflash.c`, `upload.sh` | Send the firmware to the radio, on the Echo |

Everything but the serial port file is under this repository's [license](../LICENSE).
