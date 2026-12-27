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
import org.eclipse.jdt.annotation.Nullable;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * Request of the current map from the robot and its answer (MIoT action 6.1, as in Tasshack/dreame-vacuum).
 *
 * @author Simon Scherer - Initial contribution
 */
@NonNullByDefault
final class MovaLiveMap {

    /** MIoT action id (aiid) of request map. */
    static final int AIID_REQUEST_MAP = 1;
    /** MIoT property id (piid) of the request parameters. */
    static final int PIID_FRAME_INFO = 2;
    /** Number of requests until the map stored in the cloud is used. */
    static final int MAX_ATTEMPTS = 5;
    /** Seconds between two requests while the robot is creating the map. */
    static final int RETRY_SECONDS = 3;

    private static final int PIID_MAP_DATA = 1;
    private static final int PIID_OBJECT_NAME = 3;
    private static final int PIID_ROBOT_TIME = 5;
    private static final int PIID_OLD_MAP_DATA = 13;

    /**
     * Answer of the robot.
     *
     * @param objectName file name of the map in the cloud, possibly with an appended key ("path,key"), or null
     * @param mapData the map itself, possibly with an appended key ("data,key"), or null
     * @param robotTime time of the robot, or null
     */
    record Answer(@Nullable String objectName, @Nullable String mapData, @Nullable Long robotTime) {
        boolean hasMap() {
            return objectName != null || mapData != null;
        }
    }

    private MovaLiveMap() {
    }

    /** Parameters for a complete map; robotTime is the time of the first answer if the request is repeated. */
    static String request(@Nullable Long robotTime) {
        JsonObject parameters = new JsonObject();
        parameters.addProperty("req_type", 1);
        parameters.addProperty("frame_type", "I");
        parameters.addProperty("force_type", 1);
        if (robotTime != null) {
            parameters.addProperty("time", robotTime);
        }
        return parameters.toString();
    }

    /** Reads the "out" list of the answer. */
    static Answer parse(@Nullable JsonArray out) {
        String objectName = null;
        String mapData = null;
        String oldMapData = null;
        Long robotTime = null;
        if (out != null) {
            for (JsonElement entry : out) {
                if (!(entry instanceof JsonObject property)) {
                    continue;
                }
                String piid = text(property.get("piid"));
                String value = text(property.get("value"));
                if (piid == null || value == null) {
                    continue;
                }
                try {
                    switch (Integer.parseInt(piid)) {
                        case PIID_MAP_DATA -> mapData = value;
                        case PIID_OBJECT_NAME -> objectName = value;
                        case PIID_ROBOT_TIME -> robotTime = Long.valueOf(value);
                        case PIID_OLD_MAP_DATA -> oldMapData = value;
                        default -> {
                            // not needed
                        }
                    }
                } catch (NumberFormatException e) {
                    // unreadable entry
                }
            }
        }
        if (objectName == null && mapData == null && oldMapData != null) {
            // "0,data[,key]" or "1,path[,key]"
            String[] parts = oldMapData.split(",", 2);
            if (parts.length == 2 && !parts[1].isBlank()) {
                if ("0".equals(parts[0])) {
                    mapData = parts[1];
                } else {
                    objectName = parts[1];
                }
            }
        }
        return new Answer(objectName, mapData, robotTime);
    }

    private static @Nullable String text(@Nullable JsonElement element) {
        if (element == null || !element.isJsonPrimitive()) {
            return null;
        }
        String text = element.getAsString().trim();
        return text.isEmpty() ? null : text;
    }
}
