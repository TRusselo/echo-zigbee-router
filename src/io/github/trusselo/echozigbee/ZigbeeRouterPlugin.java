// SPDX-License-Identifier: Apache-2.0
package io.github.trusselo.echozigbee;

import java.util.HashMap;
import java.util.Map;
import java.util.Timer;
import java.util.TimerTask;
import me.jxl.kiosk.plugins.KioskPlugin;
import me.jxl.kiosk.plugins.PluginHost;

public class ZigbeeRouterPlugin implements KioskPlugin, RadioLink.Listener {
    private static final int PAIR_SECONDS = 240;
    private static final long POLL_MS = 3000;
    private static final String NO_SERVICE = "This device has no Zigbee service. It needs the LineageOS image for the Echo Plus (2nd gen).";

    private PluginHost host;
    private RadioLink link;
    private Timer timer;
    private boolean openJoining;
    private String baseTopic;

    /** What was asked for and is not finished: "pair", "leave" or null. */
    private String task;
    /** The settings button's run for it, or null when an action started it. */
    private String run;
    /** Set once the radio has let go of the network it was on. */
    private boolean released;
    private String note = "";

    RadioLink openLink() { return new SocketLink(this); }

    @Override public synchronized void start(PluginHost host, Map<String, Object> settings) {
        this.host = host;
        configure(settings);
        show(null, "Connecting to the radio", false);
        link = openLink();
        timer = new Timer("echo-zigbee-router-poll", true);
        timer.schedule(new TimerTask() {
            @Override public void run() { poll(); }
        }, POLL_MS, POLL_MS);
    }

    @Override public synchronized void configure(Map<String, Object> settings) {
        openJoining = !Boolean.FALSE.equals(settings.get("openZigbee2mqtt"));
        Object topic = settings.get("baseTopic");
        baseTopic = topic == null || topic.toString().trim().isEmpty() ? "zigbee2mqtt" : topic.toString().trim();
    }

    @Override public synchronized void execute(String command, Map<String, Object> arguments) {
        if (command.equals("pair") || command.equals("leave")) begin(command, null);
    }

    @Override public synchronized void onEvent(String event, Map<String, Object> payload) {
        String id = String.valueOf(payload.get("run"));
        if (event.equals("settings.button")) {
            String button = String.valueOf(payload.get("id"));
            if (button.equals("pair") || button.equals("leave")) begin(button, id);
        } else if (event.equals("settings.cancel") && id.equals(run)) {
            cancel();
        }
    }

    @Override public synchronized void stop() {
        if (timer != null) timer.cancel();
        if (link != null) link.close();
        link = null;
        task = null;
        run = null;
    }

    private void begin(String what, String newRun) {
        if (task != null) finish("error", "Replaced by a newer request.");
        task = what;
        run = newRun;
        released = false;
        note = "";
        if (link == null || !link.send(what)) {
            finish("error", NO_SERVICE);
            return;
        }
        report(what.equals("pair") ? "Starting" : "Leaving");
        if (what.equals("pair") && openJoining) openZigbee2mqtt();
    }

    private void openZigbee2mqtt() {
        Map<String, Object> data = new HashMap<>();
        data.put("topic", baseTopic + "/bridge/request/permit_join");
        data.put("payload", "{\"time\": " + PAIR_SECONDS + "}");
        Map<String, Object> message = new HashMap<>();
        message.put("type", "call_service");
        message.put("domain", "mqtt");
        message.put("service", "publish");
        message.put("service_data", data);
        host.haCall(message, (ok, result, error) -> {
            if (ok) return;
            synchronized (this) {
                note = " Could not open joining in Zigbee2MQTT (" + error + "). Open it yourself.";
                host.log("permit_join failed: " + error);
            }
        });
    }

    private void cancel() {
        // Only a search is undone. A network it already joined stays.
        if ("pair".equals(task) && link != null) link.send("leave");
        task = null;
        run = null;
    }

    private synchronized void poll() {
        if (task != null && link != null) link.send("status");
    }

    @Override public synchronized void onDown() {
        if (link == null) return;
        show(null, NO_SERVICE, true);
        if (task != null) finish("error", NO_SERVICE);
    }

    @Override public synchronized void onLine(String line) {
        if (link == null) return;
        if (line.equals("error leave") && task != null) {
            finish("error", "The radio could not leave its network. Try again.");
            return;
        }
        RadioStatus status = RadioStatus.parse(line);
        if (status == null) return;
        show(status.silent() ? null : status.joined(), status.text(), status.silent());
        if (task == null) return;
        if (status.silent()) {
            finish("error", "The radio does not answer. It may have other firmware.");
        } else if (task.equals("leave")) {
            if (status.off()) finish("success", "Removed from the Zigbee network.");
        } else if (status.net.equals("searching")) {
            released = true;
            report("Looking for an open network, " + status.secondsLeft + " s left." + note);
        } else if (status.joined() && released) {
            finish("success", "Joined on channel " + status.channel + ".");
        } else if (status.off() && released) {
            finish("error", "No open network found." + note);
        } else {
            report(status.text() + note);
        }
    }

    private void show(Boolean joined, String text, boolean error) {
        host.publishTextSensor("network", "Zigbee network", text);
        host.publishBinarySensor("joined", "Zigbee joined", "connectivity", joined);
        host.status(text, error);
    }

    private void report(String message) {
        if (run != null && !host.setupResult(run, "running", message)) cancel();
    }

    private void finish(String state, String message) {
        if (run != null) host.setupResult(run, state, message);
        else host.log(message);
        task = null;
        run = null;
    }
}
