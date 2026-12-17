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

import static org.junit.jupiter.api.Assertions.*;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.junit.jupiter.api.Test;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Tests for reading obstacle entries and detecting the map format (Tasshack 2.0.5).
 *
 * @author Simon Scherer - Initial contribution
 */
@NonNullByDefault
public class MovaObstaclesTest {

    private static JsonArray arr(String json) {
        return JsonParser.parseString(json).getAsJsonArray();
    }

    /** Version 3 entry with 19 fields: small flag at 17, status at 18. */
    private static JsonArray v3(int type, String possibility, int small, int status) {
        StringBuilder sb = new StringBuilder("[100,200," + type + ",\"" + possibility + "\"");
        for (int i = 4; i < 17; i++) {
            sb.append(",\"\"");
        }
        sb.append(",\"").append(small).append("\",\"").append(status).append("\"]");
        return arr(sb.toString());
    }

    @Test
    public void version3Fields() {
        assertTrue(MovaObstacles.isSmall(v3(130, "0.9", 1, 0), true));
        assertFalse(MovaObstacles.isSmall(v3(150, "0.9", 1, 0), true));
        assertEquals(1, MovaObstacles.status(v3(130, "0.9", 0, 1), true));
        assertTrue(MovaObstacles.isVisible(v3(130, "0.9", 0, 0), true));
        assertFalse(MovaObstacles.isVisible(v3(130, "0.9", 0, 2), true), "auto ignored hidden on v3");
        assertFalse(MovaObstacles.isVisible(v3(130, "0.3", 0, 0), true), "low probability hidden on v3");
    }

    @Test
    public void olderFormatUsesLastPositions() {
        // 15 fields: small flag second to last, status last
        JsonArray o = arr("[1,2,131,\"0.3\",\"\",\"\",\"\",\"\",\"\",\"\",\"\",\"\",\"\",\"1\",\"2\"]");
        assertTrue(MovaObstacles.isSmall(o, false));
        assertEquals(2, MovaObstacles.status(o, false));
        assertTrue(MovaObstacles.isVisible(o, false), "older maps keep auto ignored and low probability entries");
        assertFalse(MovaObstacles.isVisible(arr("[1,2,131,\"0.9\",\"3\"]"), false), "status 3 = hidden");
    }

    @Test
    public void detectsVersion3() {
        assertTrue(MovaMap.isVersion3(JsonParser.parseString("{\"cover\":{}}").getAsJsonObject()));
        assertTrue(MovaMap.isVersion3(JsonParser.parseString("{\"saveMapId\":3}").getAsJsonObject()));
        assertFalse(MovaMap.isVersion3(new JsonObject()));
    }
}
