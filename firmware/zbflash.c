/* zbflash: upload a GBL file to the Echo Plus 2's EFR32 radio through its Gecko
 * Bootloader (v1.0.0) menu on a UART, using XMODEM-CRC.
 *
 *   zbflash /dev/ttyMT2 FILE.gbl
 *
 * The radio must already be at the "BL >" prompt: hold zigbee_swclk low
 * (rfkill blocked) and pulse zigbee_reset. Afterwards, raise zigbee_swclk and
 * pulse zigbee_reset again to run the application. */
#include <fcntl.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <termios.h>
#include <unistd.h>
#include <sys/select.h>

static int fd;

static int get(int ms) {
  fd_set s; FD_ZERO(&s); FD_SET(fd, &s);
  struct timeval tv = {ms / 1000, (ms % 1000) * 1000};
  unsigned char c;
  if (select(fd + 1, &s, 0, 0, &tv) <= 0 || read(fd, &c, 1) != 1) return -1;
  return c;
}

static void drain_print(int ms) {
  int c;
  while ((c = get(ms)) >= 0) putchar(c >= 32 && c < 127 ? c : (c == '\n' ? '\n' : '.'));
  fflush(stdout);
}

static unsigned short crc16(const unsigned char *p, int n) {
  unsigned short crc = 0;
  while (n--) {
    crc ^= (unsigned short)(*p++) << 8;
    for (int i = 0; i < 8; i++) crc = crc & 0x8000 ? (crc << 1) ^ 0x1021 : crc << 1;
  }
  return crc;
}

int main(int argc, char **argv) {
  if (argc != 3) { fprintf(stderr, "usage: zbflash TTY FILE.gbl\n"); return 2; }
  FILE *f = fopen(argv[2], "rb");
  if (!f) { perror("gbl"); return 1; }
  fseek(f, 0, SEEK_END); long size = ftell(f); fseek(f, 0, SEEK_SET);
  unsigned char *data = malloc(size + 128);
  if (!data || fread(data, 1, size, f) != (size_t)size) { perror("read"); return 1; }
  fclose(f);

  fd = open(argv[1], O_RDWR | O_NOCTTY);
  if (fd < 0) { perror("tty"); return 1; }
  struct termios t; tcgetattr(fd, &t); cfmakeraw(&t);
  cfsetispeed(&t, B115200); cfsetospeed(&t, B115200);
  t.c_cflag |= CLOCAL | CREAD; t.c_cflag &= ~CRTSCTS;
  t.c_cc[VMIN] = 0; t.c_cc[VTIME] = 0; tcsetattr(fd, TCSANOW, &t); tcflush(fd, TCIOFLUSH);

  write(fd, "\r", 1); drain_print(300);
  write(fd, "1", 1);
  int c, waited = 0;
  while ((c = get(1000)) != 'C') {             /* bootloader asks for XMODEM-CRC */
    if (c >= 0) putchar(c >= 32 && c < 127 ? c : '\n');
    if (c < 0 && ++waited > 10) { fprintf(stderr, "\nZBFLASH_NO_XMODEM_START\n"); return 1; }
  }
  printf("\nZBFLASH_START bytes=%ld\n", size); fflush(stdout);

  long blocks = (size + 127) / 128;
  memset(data + size, 0x1a, blocks * 128 - size);
  for (long b = 0; b < blocks; b++) {
    unsigned char pkt[133];
    pkt[0] = 0x01; pkt[1] = (b + 1) & 0xff; pkt[2] = 0xff - pkt[1];
    memcpy(pkt + 3, data + b * 128, 128);
    unsigned short crc = crc16(pkt + 3, 128);
    pkt[131] = crc >> 8; pkt[132] = crc & 0xff;
    int tries = 0;
    for (;;) {
      write(fd, pkt, sizeof pkt);
      c = get(3000);
      if (c == 0x06) break;
      if (c == 0x18) { fprintf(stderr, "ZBFLASH_CANCELLED block=%ld\n", b); drain_print(500); return 1; }
      if (++tries > 10) { fprintf(stderr, "ZBFLASH_FAILED block=%ld reply=%d\n", b, c); drain_print(500); return 1; }
    }
    if (b % 128 == 0) { printf("block %ld/%ld\n", b, blocks); fflush(stdout); }
  }
  for (int tries = 0; ; tries++) {
    unsigned char eot = 0x04; write(fd, &eot, 1);
    if ((c = get(3000)) == 0x06) break;
    if (tries > 5) { fprintf(stderr, "ZBFLASH_NO_EOT_ACK reply=%d\n", c); return 1; }
  }
  printf("ZBFLASH_SENT\n");
  drain_print(1500);
  printf("\n");
  return 0;
}
