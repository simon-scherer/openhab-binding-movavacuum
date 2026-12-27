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

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Decrypts and reads the map data of the cloud (format as in Tasshack/dreame-vacuum v2.0.1):
 * Base64 (URL safe) -> optional AES-CBC -> zlib -> 27 byte header + image (width x height bytes) + JSON.
 * Reads rooms, room settings, positions, obstacles and the fields needed by the handler.
 *
 * @author Simon Scherer - Initial contribution
 */
@NonNullByDefault
public final class MovaMap {

    private static final int HEADER_SIZE = 27;

    /** Frame type of a complete map ("I" frame). */
    public static final int FRAME_FULL = 'I';
    /** Frame type of a map with only the differences to the frame before ("P" frame). */
    public static final int FRAME_DIFFERENCE = 'P';

    /** Fields that describe the running cleaning; they are never taken over from an older map. */
    private static final Set<String> LIVE_FIELDS = Set.of("robot", "charger", "timestamp_ms", "cover", "diff",
            "combinecleanedarea", "combineskipedarea", "combinenotcleanedarea");

    /** Smaller timestamps are the uptime of the robot, not a date (same limit as in the reference). */
    private static final long MIN_TIMESTAMP_MS = 1_577_826_000_000L;

    /** AES initialisation vector (IV) per model, taken from the reference integration. */
    private static final Map<String, String> IV_BY_MODEL = Map.of("r2582a", "NRwnBj5FsNPgBNbT");

    private static final String[] TYPE_NAMES = { "Raum", "Wohnzimmer", "Hauptschlafzimmer", "Arbeitszimmer", "Küche",
            "Esszimmer", "Badezimmer", "Balkon", "Flur", "Hauswirtschaftsraum", "Ankleidezimmer", "Besprechungsraum",
            "Büro", "Fitnessbereich", "Freizeitbereich", "Zweites Schlafzimmer" };
    private static final String[] TYPE_NAMES_EN = { "Room", "Living Room", "Primary Bedroom", "Study", "Kitchen",
            "Dining Hall", "Bathroom", "Balcony", "Corridor", "Utility Room", "Closet", "Meeting Room", "Office",
            "Fitness Area", "Recreation Area", "Secondary Bedroom" };

    /** A room of the map. */
    public static final class Room {
        /** Room id (segment number). */
        public final int id;
        /** Room name; the type name if the room has no own name. */
        public final String name;
        /** Suction level from "cleanset" (0 quiet .. 3 turbo), null = not present. */
        public @Nullable Integer suction;
        /** Water volume: 1 low, 2 medium, 3 high. */
        public @Nullable Integer waterVolume;
        /** Exact water level, if present. */
        public @Nullable Integer wetnessLevel;
        /** Number of cleaning passes (1-3). */
        public @Nullable Integer times;
        /** Cleaning mode: 0 sweeping, 1 mopping, 2 both, 3 mopping after sweeping. */
        public @Nullable Integer mode;
        /** Cleaning order (1 = first), null = none. */
        public @Nullable Integer order;
        /** Last cleaning as Unix time in seconds. */
        public @Nullable Long lastCleaned;

        Room(int id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    /** Result of the decoding. */
    public static final class Result {
        /** Id of the map. */
        public final int mapId;
        /** Id of the map frame. */
        public final int frameId;
        /** Type of the map frame: {@link #FRAME_FULL} or {@link #FRAME_DIFFERENCE}. */
        public int frameType;
        /** Width of the map image in pixels. */
        public final int width;
        /** Height of the map image in pixels. */
        public final int height;
        /** JSON part of the map (merged with the saved map where needed). */
        public final JsonObject json;
        /** Rooms with an area in the map image. */
        public final List<Room> rooms;
        /** Map entries without an area in the image (e.g. after merging rooms), not in rooms. */
        public final List<Room> unmapped;
        /** Diagnostics: image size, pixel value histogram and seg_inf of the room map. */
        public String diagnostics = "";
        /** Image of the room map (width x height bytes) and conversion of map coordinates to pixels. */
        public byte[] image = new byte[0];
        /** Width of {@link #image} in pixels. */
        public int imgWidth;
        /** Height of {@link #image} in pixels. */
        public int imgHeight;
        /** Map coordinate (mm) of the left image edge. */
        public int left;
        /** Map coordinate (mm) of the top image edge. */
        public int top;
        /** Size of one pixel in mm. */
        public int grid;
        /** Position of the robot (x, y in mm) or null. */
        public int @Nullable [] robot;
        /** Position of the station (x, y in mm) or null. */
        public int @Nullable [] charger;
        /** Rotation of the map in degrees (map field "mra"), 0 if unknown. */
        public int rotation;
        /**
         * Map format version 3 (Tasshack 2.0.5: recognised by saveMapId, cover, diff or curtain). Determines, among
         * other things, the field positions in the obstacle entries.
         */
        public boolean version3;

        Result(int mapId, int frameId, int width, int height, JsonObject json, List<Room> rooms, List<Room> unmapped) {
            this.unmapped = unmapped;
            this.mapId = mapId;
            this.frameId = frameId;
            this.width = width;
            this.height = height;
            this.json = json;
            this.rooms = rooms;
        }
    }

    private MovaMap() {
    }

    /** Built-in IV of a model (part after the last dot, e.g. "r2582a") or null. */
    public static @Nullable String ivForModel(String model) {
        String shortModel = model.substring(model.lastIndexOf('.') + 1);
        return IV_BY_MODEL.get(shortModel);
    }

    /**
     * Decodes a map.
     *
     * @param rawIn content of the downloaded file
     * @param keyIn key from the object name ("path,key") or null
     * @param iv AES initialisation vector (16 characters), only needed for encrypted maps
     */
    public static Result decode(String rawIn, @Nullable String keyIn, @Nullable String iv) throws MovaCloudException {
        String raw = rawIn.trim().replace('_', '/').replace('-', '+');
        if (raw.length() < 3) {
            throw new MovaCloudException("Map data too short", null);
        }
        String key = keyIn;
        if (key == null && raw.contains(",")) {
            String[] parts = raw.split(",");
            raw = parts[0];
            key = parts.length > 1 ? parts[1] : null;
        }
        byte[] data = Base64.getMimeDecoder().decode(raw.getBytes(StandardCharsets.UTF_8));

        if (key != null) {
            if (iv == null || iv.getBytes(StandardCharsets.UTF_8).length != 16) {
                throw new MovaCloudException(
                        "Map is encrypted, but no map key (IV, 16 characters) is known for this model", null);
            }
            data = decrypt(data, key, iv);
        }
        byte[] plain = inflate(data);
        if (plain.length < HEADER_SIZE) {
            throw new MovaCloudException("Map header too short (" + plain.length + " Byte)", null);
        }
        int mapId = le16(plain, 0);
        int frameId = le16(plain, 2);
        int width = le16(plain, 19);
        int height = le16(plain, 21);
        int imageSize = HEADER_SIZE + width * height;
        if (plain.length <= imageSize) {
            throw new MovaCloudException("Map contains no JSON part (image " + width + "x" + height + ")", null);
        }
        String jsonText = new String(plain, imageSize, plain.length - imageSize, StandardCharsets.UTF_8).trim();
        JsonObject json;
        try {
            JsonElement parsed = JsonParser.parseString(jsonText);
            if (!parsed.isJsonObject()) {
                throw new MovaCloudException("Map JSON is not an object", null);
            }
            json = parsed.getAsJsonObject();
        } catch (RuntimeException e) {
            throw new MovaCloudException("Map JSON not readable: " + e.getMessage(), e);
        }
        List<Room> found = rooms(json);
        List<Room> unmapped = new ArrayList<>();
        String diagnostics = "";
        if (!found.isEmpty()) {
            java.util.TreeMap<Integer, Integer> hist = new java.util.TreeMap<>();
            for (int i = 0; i < width * height; i++) {
                hist.merge(plain[HEADER_SIZE + i] & 0xff, 1, Integer::sum);
            }
            diagnostics = "Bild " + width + "x" + height + ", Pixelwerte (Wert=Anzahl): " + hist + ", seg_inf: "
                    + json.get("seg_inf") + ", Felder: " + summary(json);
        }
        if (!found.isEmpty()) {
            // Only rooms with an area in the image (pixel: bit 7 = wall, otherwise the lower 6 bits = room id)
            java.util.Set<Integer> present = new java.util.HashSet<>();
            for (int i = 0; i < width * height; i++) {
                int px = plain[HEADER_SIZE + i] & 0xff;
                if (px > 0 && (px >> 7) == 0 && (px & 0x3f) > 0) {
                    present.add(px & 0x3f);
                }
            }
            List<Room> kept = new ArrayList<>();
            for (Room r : found) {
                (present.contains(r.id) ? kept : unmapped).add(r);
            }
            if (kept.isEmpty()) {
                unmapped.clear(); // unknown image format: better show everything than nothing
            } else {
                found = kept;
            }
        }
        Result nestedResult = null;
        JsonElement rism = json.get("rism");
        if (found.isEmpty() && rism != null && rism.isJsonPrimitive() && !rism.getAsString().isEmpty()) {
            // The current map contains no rooms; they are in the saved map ("rism").
            try {
                Result nested = decode(rism.getAsString(), null, iv);
                nestedResult = nested;
                found = nested.rooms;
                unmapped = nested.unmapped;
                diagnostics = nested.diagnostics + " | Felder der laufenden Karte: " + summary(json);
            } catch (MovaCloudException | RuntimeException e) {
                throw new MovaCloudException("Saved map (rism) not readable: " + e.getMessage(), e);
            }
        }
        applyRoomSettings(json, found);
        // Rooms hidden in the app are listed in the map field "delsr" (list of room ids)
        java.util.Set<Integer> hidden = hiddenIds(json);
        if (!hidden.isEmpty()) {
            List<Room> visible = new ArrayList<>();
            for (Room r : found) {
                (hidden.contains(r.id) ? unmapped : visible).add(r);
            }
            found = visible;
        }
        Result result = new Result(mapId, frameId, width, height, json, found, unmapped);
        result.diagnostics = diagnostics;
        result.frameType = plain[4] & 0xff;
        result.image = java.util.Arrays.copyOfRange(plain, HEADER_SIZE, imageSize);
        result.imgWidth = width;
        result.imgHeight = height;
        result.grid = le16(plain, 17);
        result.left = (short) le16(plain, 23);
        result.top = (short) le16(plain, 25);
        result.version3 = isVersion3(json);
        result.robot = point(json.get("robot"));
        result.charger = point(json.get("charger"));
        // Tasshack 2.0.5: on version 3 maps the current positions of robot and station are in the object "cover"
        JsonElement cover = json.get("cover");
        if (cover != null && cover.isJsonObject()) {
            int @Nullable [] r = point(cover.getAsJsonObject().get("robot"));
            int @Nullable [] c = point(cover.getAsJsonObject().get("charger"));
            if (r != null) {
                result.robot = r;
            }
            if (c != null) {
                result.charger = c;
            }
        }
        result.rotation = (int) longOf(json.get("mra"), 0);
        if (nestedResult != null) {
            // Take over fields of the saved map (seg_inf, delsr, mop_type_with_order, ...) that the current map
            // does not contain itself; otherwise e.g. editing rooms or the room progress fail
            for (Map.Entry<String, JsonElement> e : nestedResult.json.entrySet()) {
                if (!json.has(e.getKey())) {
                    json.add(e.getKey(), e.getValue());
                }
            }
            result.image = nestedResult.image;
            result.imgWidth = nestedResult.imgWidth;
            result.imgHeight = nestedResult.imgHeight;
            result.grid = nestedResult.grid;
            result.left = nestedResult.left;
            result.top = nestedResult.top;
            if (result.charger == null) {
                result.charger = nestedResult.charger;
            }
            if (result.robot == null) {
                result.robot = nestedResult.robot;
            }
        }
        return result;
    }

    /**
     * Adds the rooms and the room map of an earlier map to a live map that contains no rooms itself.
     *
     * @param live map with the current position and progress
     * @param base earlier map with rooms
     * @return live, if it has rooms; otherwise a new result with the rooms of base and the live data of live
     */
    public static Result withRoomsOf(Result live, Result base) {
        if (!live.rooms.isEmpty()) {
            return live;
        }
        JsonObject json = live.json.deepCopy();
        for (Map.Entry<String, JsonElement> e : base.json.entrySet()) {
            if (!json.has(e.getKey()) && !LIVE_FIELDS.contains(e.getKey())) {
                json.add(e.getKey(), e.getValue());
            }
        }
        Result result = new Result(live.mapId, live.frameId, live.width, live.height, json, base.rooms, base.unmapped);
        result.frameType = live.frameType;
        result.diagnostics = live.diagnostics;
        result.image = base.image;
        result.imgWidth = base.imgWidth;
        result.imgHeight = base.imgHeight;
        result.grid = base.grid;
        result.left = base.left;
        result.top = base.top;
        result.robot = live.robot;
        result.charger = live.charger != null ? live.charger : base.charger;
        result.rotation = live.json.has("mra") ? live.rotation : base.rotation;
        result.version3 = live.version3 || base.version3;
        return result;
    }

    /** Time of the map in milliseconds, 0 if it is missing or only the uptime of the robot (after a restart). */
    public static long timestamp(Result map) {
        long ms = longOf(map.json.get("timestamp_ms"), 0);
        return ms >= MIN_TIMESTAMP_MS ? ms : 0;
    }

    private static byte[] decrypt(byte[] data, String key, String iv) throws MovaCloudException {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : digest) {
                hex.append(String.format(Locale.ROOT, "%02x", b & 0xff));
            }
            byte[] aesKey = hex.substring(0, 32).getBytes(StandardCharsets.US_ASCII);
            Cipher cipher = Cipher.getInstance("AES/CBC/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(aesKey, "AES"),
                    new IvParameterSpec(iv.getBytes(StandardCharsets.UTF_8)));
            int usable = data.length - (data.length % 16);
            return cipher.doFinal(data, 0, usable);
        } catch (GeneralSecurityException e) {
            throw new MovaCloudException("Could not decrypt the map: " + e.getMessage(), e);
        }
    }

    private static byte[] inflate(byte[] data) throws MovaCloudException {
        Inflater inflater = new Inflater();
        try {
            inflater.setInput(data);
            ByteArrayOutputStream out = new ByteArrayOutputStream(data.length * 4);
            byte[] buffer = new byte[16384];
            while (!inflater.finished()) {
                int n = inflater.inflate(buffer);
                if (n == 0 && (inflater.needsInput() || inflater.needsDictionary())) {
                    break;
                }
                out.write(buffer, 0, n);
            }
            if (!inflater.finished()) {
                throw new MovaCloudException("Map data incomplete or decrypted incorrectly", null);
            }
            return out.toByteArray();
        } catch (DataFormatException e) {
            throw new MovaCloudException("Could not decompress the map data (wrong key/IV?): " + e.getMessage(), e);
        } finally {
            inflater.end();
        }
    }

    /** Reads cleanset, cleanareaorder and area_complete_clean_time (if present in this map). */
    private static void applyRoomSettings(JsonObject json, List<Room> rooms) {
        JsonObject cleanset = null;
        JsonElement cs = json.get("cleanset");
        try {
            if (cs != null && cs.isJsonPrimitive()) {
                cs = JsonParser.parseString(cs.getAsString());
            }
            if (cs != null && cs.isJsonObject()) {
                cleanset = cs.getAsJsonObject();
            }
        } catch (RuntimeException e) {
            cleanset = null;
        }
        Map<Integer, Integer> order = idMap(json.get("cleanareaorder"));
        Map<Integer, Integer> lastTimes = idMap(json.get("area_complete_clean_time"));
        for (Room r : rooms) {
            if (cleanset != null && cleanset.has(String.valueOf(r.id))
                    && cleanset.get(String.valueOf(r.id)).isJsonArray()) {
                com.google.gson.JsonArray a = cleanset.getAsJsonArray(String.valueOf(r.id));
                r.suction = arrInt(a, 0);
                Integer water = arrInt(a, 1);
                r.times = arrInt(a, 2);
                r.mode = arrInt(a, 4);
                Integer mop = arrInt(a, 5);
                r.waterVolume = water != null && water > 1 && water < 5 ? water - 1 : 1;
                if (mop != null && mop > 0) {
                    int v1 = (mop >> 4) & 0x0f;
                    int v2 = (mop >> 8) & 0x0f;
                    if (v2 >= 1 && v2 <= 3) {
                        r.waterVolume = v2;
                    } else if (v2 == 0 && v1 == 0 && water != null && water > 0) {
                        r.wetnessLevel = water;
                    }
                }
            }
            Integer o = order.get(r.id);
            if (o != null) {
                r.order = o;
            }
            Integer t = lastTimes.get(r.id);
            if (t != null) {
                r.lastCleaned = t.longValue();
            }
        }
    }

    private static @Nullable Integer arrInt(com.google.gson.JsonArray a, int i) {
        try {
            return i < a.size() ? Integer.valueOf(a.get(i).getAsInt()) : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** List of the form [{"1":4},{"2":2}] as map room id -> value. */
    private static Map<Integer, Integer> idMap(@Nullable JsonElement el) {
        Map<Integer, Integer> m = new java.util.HashMap<>();
        if (el == null || !el.isJsonArray()) {
            return m;
        }
        for (JsonElement item : el.getAsJsonArray()) {
            if (!item.isJsonObject()) {
                continue;
            }
            for (Map.Entry<String, JsonElement> e : item.getAsJsonObject().entrySet()) {
                try {
                    m.put(Integer.parseInt(e.getKey()), e.getValue().getAsInt());
                } catch (RuntimeException ex) {
                    // invalid entry is ignored
                }
            }
        }
        return m;
    }

    /** Reads [x,y] as array or as text "[x,y]". */
    /** Map format version 3 as in Tasshack 2.0.5 (fields saveMapId, cover, diff or curtain present). */
    static boolean isVersion3(JsonObject json) {
        return json.has("saveMapId") || json.has("cover") || json.has("diff") || json.has("curtain");
    }

    private static int @Nullable [] point(@Nullable JsonElement el) {
        try {
            JsonElement arr = el;
            if (arr != null && arr.isJsonPrimitive()) {
                arr = JsonParser.parseString(arr.getAsString());
            }
            if (arr != null && arr.isJsonArray() && arr.getAsJsonArray().size() >= 2) {
                return new int[] { arr.getAsJsonArray().get(0).getAsInt(), arr.getAsJsonArray().get(1).getAsInt() };
            }
        } catch (RuntimeException e) {
            // not readable
        }
        return null;
    }

    private static long longOf(@Nullable JsonElement el, long fallback) {
        try {
            return el != null && el.isJsonPrimitive() ? Long.parseLong(el.getAsString().trim()) : fallback;
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    private static java.util.Set<Integer> hiddenIds(JsonObject json) {
        java.util.Set<Integer> ids = new java.util.HashSet<>();
        JsonElement delsr = json.get("delsr");
        if (delsr != null && delsr.isJsonArray()) {
            for (JsonElement e : delsr.getAsJsonArray()) {
                try {
                    ids.add(e.getAsInt());
                } catch (RuntimeException ex) {
                    // invalid entry is ignored
                }
            }
        }
        return ids;
    }

    /** All fields except map blobs, each cut to 300 characters (diagnostics only). */
    private static String summary(JsonObject json) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, JsonElement> e : json.entrySet()) {
            if ("rism".equals(e.getKey()) || "seg_inf".equals(e.getKey())) {
                continue;
            }
            String v = e.getValue().toString();
            sb.append(sb.length() > 0 ? "; " : "").append(e.getKey()).append('=')
                    .append(v.length() > 300 ? v.substring(0, 300) + "..." : v);
        }
        return sb.toString();
    }

    private static int le16(byte[] d, int offset) {
        return (d[offset] & 0xff) | ((d[offset + 1] & 0xff) << 8);
    }

    private static List<Room> rooms(JsonObject json) {
        List<Room> rooms = new ArrayList<>();
        JsonElement segInf = json.get("seg_inf");
        if (segInf == null || !segInf.isJsonObject()) {
            return rooms;
        }
        for (Map.Entry<String, JsonElement> e : segInf.getAsJsonObject().entrySet()) {
            int id;
            try {
                id = Integer.parseInt(e.getKey());
            } catch (NumberFormatException ex) {
                continue;
            }
            JsonObject v = e.getValue().isJsonObject() ? e.getValue().getAsJsonObject() : new JsonObject();
            int type = intOf(v, "type", 0);
            int index = intOf(v, "index", 0);
            String name = null;
            JsonElement nameEl = v.get("name");
            if (nameEl != null && nameEl.isJsonPrimitive() && !nameEl.getAsString().isEmpty()) {
                try {
                    name = new String(Base64.getMimeDecoder().decode(nameEl.getAsString()), StandardCharsets.UTF_8);
                } catch (IllegalArgumentException ex) {
                    name = null;
                }
            }
            if (name == null || name.isBlank()) {
                if (type > 0 && type < TYPE_NAMES.length) {
                    String tn = MovaI18n.t(TYPE_NAMES[type], TYPE_NAMES_EN[type]);
                    name = index > 0 ? tn + " " + (index + 1) : tn;
                } else {
                    name = MovaI18n.t("Raum ", "Room ") + id;
                }
            }
            rooms.add(new Room(id, name));
        }
        rooms.sort((a, b) -> Integer.compare(a.id, b.id));
        return rooms;
    }

    private static int intOf(JsonObject o, String key, int fallback) {
        JsonElement el = o.get(key);
        if (el == null || !el.isJsonPrimitive()) {
            return fallback;
        }
        try {
            return el.getAsInt();
        } catch (RuntimeException e) {
            return fallback;
        }
    }
}
