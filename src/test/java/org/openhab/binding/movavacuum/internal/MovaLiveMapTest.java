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
import com.google.gson.JsonParser;

/**
 * Tests for {@link MovaLiveMap}.
 *
 * @author Simon Scherer - Initial contribution
 */
@NonNullByDefault
public class MovaLiveMapTest {

    private static MovaLiveMap.Answer parse(String json) {
        JsonArray out = JsonParser.parseString(json).getAsJsonArray();
        return MovaLiveMap.parse(out);
    }

    @Test
    public void requestAsksForACompleteMap() {
        assertEquals("{\"req_type\":1,\"frame_type\":\"I\",\"force_type\":1}", MovaLiveMap.request(null));
        assertEquals("{\"req_type\":1,\"frame_type\":\"I\",\"force_type\":1,\"time\":1700000000000}",
                MovaLiveMap.request(1_700_000_000_000L));
    }

    @Test
    public void readsFileNameAndTime() {
        MovaLiveMap.Answer a = parse(
                "[{\"piid\":1,\"value\":\"\"},{\"piid\":3,\"value\":\"path/0,key\"},{\"piid\":5,\"value\":\"1700000000000\"}]");
        assertEquals("path/0,key", a.objectName());
        assertNull(a.mapData());
        assertEquals(1_700_000_000_000L, a.robotTime());
        assertTrue(a.hasMap());
    }

    @Test
    public void answerWithOnlyTheTimeHasNoMap() {
        MovaLiveMap.Answer a = parse("[{\"piid\":3,\"value\":\"\"},{\"piid\":5,\"value\":1700000000000}]");
        assertFalse(a.hasMap());
        assertEquals(1_700_000_000_000L, a.robotTime());
    }

    @Test
    public void readsOldFormatOnlyWithoutNewData() {
        assertEquals("data,key", parse("[{\"piid\":13,\"value\":\"0,data,key\"}]").mapData());
        assertEquals("path,key", parse("[{\"piid\":13,\"value\":\"1,path,key\"}]").objectName());
        MovaLiveMap.Answer a = parse("[{\"piid\":13,\"value\":\"1,old\"},{\"piid\":1,\"value\":\"new\"}]");
        assertEquals("new", a.mapData());
        assertNull(a.objectName());
    }

    @Test
    public void unreadableAnswersAreIgnored() {
        assertFalse(MovaLiveMap.parse(null).hasMap());
        assertFalse(parse("[1,{},{\"piid\":\"x\",\"value\":\"y\"},{\"piid\":5,\"value\":\"y\"}]").hasMap());
    }
}
