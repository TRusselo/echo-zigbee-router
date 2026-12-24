// SPDX-License-Identifier: Apache-2.0
package io.github.trusselo.echozigbee;

import java.util.*;
import me.jxl.kiosk.plugins.PluginHost;

public final class ZigbeeRouterTest {
    static final class Host implements PluginHost {
        final List<String> runs = new ArrayList<>();
        final List<Map<String, Object>> calls = new ArrayList<>();
        CommandCallback callback;
        String network, status;
        Boolean joined;
        boolean over;
        public boolean setupResult(String run, String state, String message) { if (over) return false; runs.add(run + " " + state + ": " + message); return true; }
        public void haCall(Map<String, Object> message, CommandCallback c) { calls.add(message); callback = c; }
        public void publishTextSensor(String key, String name, String state) { network = state; }
        public void publishBinarySensor(String key, String name, String type, Boolean state) { joined = state; }
        public void status(String message, boolean error) { status = (error ? "!" : "") + message; }
        public void showWindow(String a, String b, String c) { throw new AssertionError(); }
        public void hideWindow() { }
        public void log(String message) { }
        String last() { return runs.get(runs.size() - 1); }
    }

    static final class Plugin extends ZigbeeRouterPlugin {
        final List<String> sent = new ArrayList<>();
        boolean up = true, closed;
        @Override RadioLink openLink() {
            return new RadioLink() {
                public boolean send(String command) { if (up) sent.add(command); return up; }
                public void close() { closed = true; }
            };
        }
    }

    static void check(boolean ok, Object seen) { if (!ok) throw new AssertionError(String.valueOf(seen)); }
    static String line(String net, int left) { return "status net=" + net + " left=" + left + " ch=11 pan=1A62 id=1234 eui=0011223344556677"; }
    static Map<String, Object> button(String id, String run) { Map<String, Object> m = new HashMap<>(); m.put("id", id); m.put("run", run); return m; }

    public static void main(String[] args) throws Exception {
        Host h = new Host();
        Plugin p = new Plugin();
        p.start(h, new HashMap<>());
        p.onLine(line("joined", 0));
        check(h.joined && h.network.equals("Joined, channel 11"), h.network);

        // The network it is still on is not a result. The new one is.
        p.onEvent("settings.button", button("pair", "1"));
        check(p.sent.equals(Arrays.asList("pair")), p.sent);
        Map<?, ?> data = (Map<?, ?>) h.calls.get(0).get("service_data");
        check(data.get("topic").equals("zigbee2mqtt/bridge/request/permit_join") && data.get("payload").equals("{\"time\": 240}"), data);
        p.onLine(line("joined", 0));
        p.onLine(line("leaving", 0));
        check(h.last().equals("1 running: Leaving"), h.last());
        p.onLine(line("searching", 235));
        h.callback.onResult(false, null, "unreachable: no answer");
        p.onLine(line("searching", 230));
        check(h.last().contains("230 s left. Could not open joining"), h.last());
        p.onLine(line("joined", 0));
        check(h.last().equals("1 success: Joined on channel 11."), h.last());
        int reports = h.runs.size();
        p.onLine(line("joined", 0));
        check(h.runs.size() == reports, h.runs);

        // Nothing open.
        p.onEvent("settings.button", button("pair", "2"));
        p.onLine(line("searching", 1));
        p.onLine(line("none", 0));
        check(h.last().startsWith("2 error: No open network found."), h.last());

        // Cancel stops the search. Another run's cancel does not.
        p.onEvent("settings.button", button("pair", "3"));
        p.onEvent("settings.cancel", button("", "2"));
        check(p.sent.get(p.sent.size() - 1).equals("pair"), p.sent);
        p.onEvent("settings.cancel", button("", "3"));
        check(p.sent.get(p.sent.size() - 1).equals("leave"), p.sent);

        // Home Assistant's button, with joining left to the user.
        Map<String, Object> settings = new HashMap<>();
        settings.put("openZigbee2mqtt", false);
        p.configure(settings);
        int calls = h.calls.size();
        p.execute("pair", new HashMap<>());
        check(h.calls.size() == calls && p.sent.get(p.sent.size() - 1).equals("pair"), p.sent);
        p.onEvent("settings.button", button("leave", "4"));
        p.onLine("ok");
        p.onLine(line("none", 0));
        check(h.last().equals("4 success: Removed from the Zigbee network.") && !h.joined, h.last());

        // Trouble.
        p.onEvent("settings.button", button("pair", "5"));
        p.onLine("status net=no-reply");
        check(h.last().startsWith("5 error: The radio does not answer") && h.joined == null, h.last());
        p.up = false;
        p.onEvent("settings.button", button("pair", "6"));
        check(h.last().startsWith("6 error: This device has no Zigbee service"), h.last());
        for (String junk : new String[] {"", "ok", "status", "status left=x net=joined", "BL > "}) p.onLine(junk);
        p.stop();
        String before = h.network;
        p.onLine(line("joined", 0));
        p.onDown();
        check(p.closed && h.network.equals(before), h.network);
        System.out.println("Zigbee router plugin: all checks pass");
    }
}
