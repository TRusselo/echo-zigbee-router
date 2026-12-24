#!/system/bin/sh
# Puts a router firmware file on the Echo's Zigbee radio. Runs on the Echo, next
# to zbflash:
#
#   sh upload.sh lidar-router.gbl
cd "$(dirname "$0")" || exit 1
[ -f "$1" ] && [ -x ./zbflash ] || { echo "needs zbflash and a .gbl file in this folder"; exit 1; }
for r in /sys/class/rfkill/rfkill*; do
  case $(cat $r/name) in zigbee_swclk) S=$r;; zigbee_reset) R=$r;; esac
done
[ -n "$S" ] && [ -n "$R" ] || { echo "no radio lines"; exit 1; }
stop lidar-zigbeed; sleep 1
# With swclk low, a reset leaves the radio in its bootloader.
echo 1 > $S/soft; echo 1 > $R/soft; sleep 0.3; echo 0 > $R/soft; sleep 0.5
./zbflash /dev/ttyMT2 "$1" || { echo "UPLOAD FAILED, run this again"; exit 1; }
start lidar-zigbeed; sleep 1; start lidar-zigbee
echo "UPLOAD DONE"
