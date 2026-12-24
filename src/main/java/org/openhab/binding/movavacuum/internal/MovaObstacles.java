/*
 * Copyright (c) 2010-2026 Contributors to the openHAB project
 *
 * See the NOTICE file(s) distributed with this work for additional
 * information.
 *
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License 2.0 which is available at
 * http://www.eclipse.org/legal/epl-2.0
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.openhab.binding.movavacuum.internal;

import org.eclipse.jdt.annotation.NonNullByDefault;

import com.google.gson.JsonArray;

/**
 * Reads the entries of the map field "ai_obstacle" as Tasshack/dreame-vacuum 2.0.5 does. The position of some fields
 * depends on the map format: version 3 maps carry the small object flag at index 17 and the ignore status at index
 * 18, older maps at the second to last and the last position.
 *
 * @author Simon Scherer - Initial contribution
 */
@NonNullByDefault
public final class MovaObstacles {

    /** Ignore status: 0 = shown, 1 = ignored by the user, 2 = ignored automatically, 3 = hidden, 4 = error. */
    public static final int STATUS_SHOWN = 0;
    /** Status code 1: ignored. */
    public static final int STATUS_IGNORED = 1;
    /** Status code 2: auto ignored. */
    public static final int STATUS_AUTO_IGNORED = 2;

    private MovaObstacles() {
    }

    /** Small object (types 128-138 and 142) that the app does not show when its type is unknown. */
    public static boolean isSmall(JsonArray o, boolean version3) {
        int size = o.size();
        String flag;
        if (version3 && size > 17) {
            flag = o.get(17).getAsString();
        } else if (size >= 14) {
            flag = o.get(size - 2).getAsString();
        } else {
            return false;
        }
        int type = o.get(2).getAsInt();
        return "1".equals(flag) && ((type >= 128 && type <= 138) || type == 142);
    }

    /** Ignore status of the entry (see the constants). */
    public static int status(JsonArray o, boolean version3) {
        int size = o.size();
        if (version3 && size > 18) {
            return o.get(18).getAsInt();
        }
        String last = o.get(size - 1).getAsString();
        return last.length() == 1 && last.charAt(0) >= '0' && last.charAt(0) <= '4' ? last.charAt(0) - '0' : 0;
    }

    /**
     * True if the app shows the entry: not hidden or faulty, and on version 3 maps neither ignored automatically nor
     * detected with a probability below 50 %.
     */
    public static boolean isVisible(JsonArray o, boolean version3) {
        int status = status(o, version3);
        if (status == 3 || status == 4) {
            return false;
        }
        if (version3) {
            if (status == STATUS_AUTO_IGNORED) {
                return false;
            }
            int raw = (int) (Double.parseDouble(o.get(3).getAsString()) * 100);
            if (raw > 0 && raw < 50) {
                return false;
            }
        }
        return true;
    }
}
