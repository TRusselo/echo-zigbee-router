// Echo Plus 2 (lidar) Zigbee router. It joins a network only when it is asked
// to, with text commands on the UART the Echo's processor has to the radio
// (USART0, TX PA0, RX PA1, 115200 8N1, /dev/ttyMT2 on the Echo):
//
//   status  one line with the radio's state
//   pair    forget any network, then look for an open one for PAIR_MS
//   leave   leave the network and stay off
//
// Each command answers with one line, "ok", "error ..." or "status ...". The
// status line is also sent by itself when the state changes.
//
// After a start on a network it already knows, the radio announces itself once.
// The stack does that only when it joins, so a coordinator that had marked the
// router as offline would not notice that it is back.
#include "app/framework/include/af.h"
#include "network-steering.h"
#include "sl_iostream.h"
#include "sl_iostream_init_usart_instances.h"
#include <stdio.h>
#include <string.h>

#define PAIR_MS  (240UL * 1000UL)
#define RETRY_MS (5UL * 1000UL)
#define ANNOUNCE_MS (3UL * 1000UL)

static sl_zigbee_event_t join_event;
static sl_zigbee_event_t announce_event;
static bool first_network = true;
static bool pairing;
static uint32_t pair_start;
static char line[32];
static uint8_t line_length;
static bool line_too_long;

static void send(const char *text)
{
  sl_iostream_write(sl_iostream_ctl_handle, text, strlen(text));
}

static uint32_t pair_ms_left(void)
{
  uint32_t used = elapsedTimeInt32u(pair_start, halCommonGetInt32uMillisecondTick());

  return pairing && used < PAIR_MS ? PAIR_MS - used : 0;
}

static void send_status(void)
{
  EmberNetworkStatus state = emberAfNetworkState();
  const char *name = "joining";
  EmberEUI64 eui;
  char text[128];

  switch (state) {
    case EMBER_NO_NETWORK: name = pairing ? "searching" : "none"; break;
    case EMBER_JOINED_NETWORK: name = "joined"; break;
    case EMBER_JOINED_NETWORK_NO_PARENT: name = "no-parent"; break;
    case EMBER_LEAVING_NETWORK: name = "leaving"; break;
    default: break;
  }
  emberAfGetEui64(eui);
  snprintf(text, sizeof(text),
           "status net=%s left=%lu ch=%u pan=%04X id=%04X eui=%02X%02X%02X%02X%02X%02X%02X%02X\r\n",
           name, (unsigned long)(pair_ms_left() / 1000),
           state == EMBER_NO_NETWORK ? 0 : emberAfGetRadioChannel(),
           state == EMBER_NO_NETWORK ? 0xFFFF : emberAfGetPanId(),
           state == EMBER_NO_NETWORK ? 0xFFFF : emberAfGetNodeId(),
           eui[7], eui[6], eui[5], eui[4], eui[3], eui[2], eui[1], eui[0]);
  send(text);
}

static void stop_pairing(void)
{
  pairing = false;
  sl_zigbee_event_set_inactive(&join_event);
}

// Runs while pairing: starts a search whenever none is running.
static void join_event_handler(sl_zigbee_event_t *event)
{
  (void)event;
  if (!pairing) {
    return;
  }
  if (pair_ms_left() == 0) {
    stop_pairing();
    send_status();
    return;
  }
  if (emberAfNetworkState() == EMBER_NO_NETWORK) {
    // Refused while a search is still running, which then ends in
    // emberAfPluginNetworkSteeringCompleteCallback.
    (void)emberAfPluginNetworkSteeringStart();
  }
  sl_zigbee_event_set_delay_ms(&join_event, RETRY_MS);
}

static void announce_event_handler(sl_zigbee_event_t *event)
{
  sl_zigbee_event_set_inactive(event);
  if (emberAfNetworkState() == EMBER_JOINED_NETWORK
      && emberSendDeviceAnnouncement() != EMBER_SUCCESS) {
    sl_zigbee_event_set_delay_ms(event, ANNOUNCE_MS);
  }
}

static void command_pair(void)
{
  pairing = true;
  first_network = false;
  pair_start = halCommonGetInt32uMillisecondTick();
  if (emberAfNetworkState() != EMBER_NO_NETWORK) {
    EmberStatus status = emberLeaveNetwork();

    if (status != EMBER_SUCCESS && emberAfNetworkState() != EMBER_LEAVING_NETWORK) {
      stop_pairing();
      send("error leave\r\n");
      return;
    }
  }
  // Late enough for the leave to be sent.
  sl_zigbee_event_set_delay_ms(&join_event, 1000);
  send("ok\r\n");
}

static void command_leave(void)
{
  stop_pairing();
  (void)emberAfPluginNetworkSteeringStop();
  if (emberAfNetworkState() != EMBER_NO_NETWORK
      && emberLeaveNetwork() != EMBER_SUCCESS
      && emberAfNetworkState() != EMBER_LEAVING_NETWORK) {
    send("error leave\r\n");
    return;
  }
  send("ok\r\n");
}

static void run_command(void)
{
  if (strcmp(line, "status") == 0) {
    send_status();
  } else if (strcmp(line, "pair") == 0) {
    command_pair();
  } else if (strcmp(line, "leave") == 0) {
    command_leave();
  } else {
    send("error unknown\r\n");
  }
}

void emberAfMainInitCallback(void)
{
  sl_zigbee_event_init(&join_event, join_event_handler);
  sl_zigbee_event_init(&announce_event, announce_event_handler);
  send_status();
}

void emberAfMainTickCallback(void)
{
  char c;
  size_t got;

  while (sl_iostream_read(sl_iostream_ctl_handle, &c, 1, &got) == SL_STATUS_OK && got == 1) {
    if (c == '\r' || c == '\n') {
      if (line_too_long) {
        send("error long\r\n");
      } else if (line_length > 0) {
        line[line_length] = '\0';
        run_command();
      }
      line_length = 0;
      line_too_long = false;
    } else if (line_length < sizeof(line) - 1) {
      line[line_length++] = c;
    } else {
      line_too_long = true;
    }
  }
}

void emberAfStackStatusCallback(EmberStatus status)
{
  if (status == EMBER_NETWORK_UP) {
    if (first_network) {
      first_network = false;
      sl_zigbee_event_set_delay_ms(&announce_event, ANNOUNCE_MS);
    }
    stop_pairing();
  }
  send_status();
}

void emberAfPluginNetworkSteeringCompleteCallback(EmberStatus status,
                                                  uint8_t totalBeacons,
                                                  uint8_t joinAttempts,
                                                  uint8_t finalState)
{
  (void)totalBeacons; (void)joinAttempts; (void)finalState;
  if (status != EMBER_SUCCESS && pairing) {
    sl_zigbee_event_set_delay_ms(&join_event, RETRY_MS);
  }
}

void emberAfRadioNeedsCalibratingCallback(void)
{
  sl_mac_calibrate_current_channel();
}
