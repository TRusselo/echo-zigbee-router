// SPDX-License-Identifier: Apache-2.0
package io.github.trusselo.echozigbee;

/** One "status net=... left=..." line from the radio. */
final class RadioStatus {
    final String net;
    final int secondsLeft;
    final String channel;

    private RadioStatus(String net, int secondsLeft, String channel) {
        this.net = net;
        this.secondsLeft = secondsLeft;
        this.channel = channel;
    }

    /** Null for any other line. */
    static RadioStatus parse(String line) {
        if (!line.startsWith("status ")) return null;
        String net = null;
        String channel = "";
        int left = 0;
        for (String field : line.substring(7).split(" ")) {
            int at = field.indexOf('=');
            if (at < 0) continue;
            String value = field.substring(at + 1);
            switch (field.substring(0, at)) {
                case "net": net = value; break;
                case "ch": channel = value; break;
                case "left":
                    try {
                        left = Integer.parseInt(value);
                    } catch (NumberFormatException e) {
                        return null;
                    }
                    break;
                default: break;
            }
        }
        return net == null ? null : new RadioStatus(net, left, channel);
    }

    boolean joined() { return net.equals("joined"); }
    boolean off() { return net.equals("none"); }
    boolean silent() { return net.equals("no-reply"); }

    String text() {
        switch (net) {
            case "joined": return "Joined, channel " + channel;
            case "no-parent": return "Joined, network out of reach";
            case "none": return "Not on a network";
            case "searching": return "Looking for an open network";
            case "joining": return "Joining";
            case "leaving": return "Leaving";
            case "no-reply": return "The radio does not answer";
            default: return net;
        }
    }
}
