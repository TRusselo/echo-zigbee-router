// SPDX-License-Identifier: Apache-2.0
package io.github.trusselo.echozigbee;

import java.io.Closeable;

/** The connection to the image's lidar-zigbeed service. */
interface RadioLink extends Closeable {
    interface Listener {
        void onLine(String line);
        /** The service is not there, or went away. The link keeps trying. */
        void onDown();
    }

    /** False when the service cannot be reached. */
    boolean send(String command);
    @Override void close();
}
