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

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.eclipse.jetty.client.HttpClient;
import org.eclipse.jetty.client.HttpResponseException;
import org.eclipse.jetty.client.api.ContentResponse;
import org.eclipse.jetty.client.api.Request;
import org.eclipse.jetty.client.util.StringContentProvider;
import org.eclipse.jetty.http.HttpMethod;
import org.openhab.binding.movavacuum.internal.dto.DeviceRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Client of the DreameHome/Mova cloud API.
 *
 * Flow and values follow Tasshack/dreame-vacuum v2.0.1
 * (DreameVacuumDreameHomeCloudProtocol):
 * <ul>
 * <li>Login with the OAuth2 password grant (password = MD5(password + salt)), later with the refresh token.</li>
 * <li>All calls with parameters are signed (sign + timestamp, see {@link MovaSigner}).</li>
 * <li>State and commands go through "sendCommand" to a device specific host
 * (dreame-iot-com-&lt;bindDomain prefix&gt;), method "get_properties" or "action".</li>
 * </ul>
 *
 * NOTE: The Python reference builds its own TLS connection and sends a specially
 * crafted client hello. Java's standard TLS has worked with the cloud so far. If the login fails
 * with a TLS/connection error or an HTTP error before authentication, this is the
 * most likely cause.
 *
 * @author Simon Scherer - Initial contribution
 */
@NonNullByDefault
public class MovaCloudApi {

    private static final int TIMEOUT_SECONDS = 10;

    private final Logger logger = LoggerFactory.getLogger(MovaCloudApi.class);
    private final Gson gson = new Gson();
    private final HttpClient httpClient;

    private final String username;
    private final String password;
    private final String accountType;
    private final String country;

    // per brand
    private final String hostSuffix;
    private final String basicAuth;
    private final String clientSecret;
    private final String versionId;
    private final String userAgent;
    private final String defaultTenantId;
    private final boolean withMetaHashes;

    private final String visitorHash;
    private final Map<String, String> bindDomainByDid = new HashMap<>();
    private final Map<String, String> modelByDid = new HashMap<>();
    private final Map<String, String> uidByDid = new HashMap<>();
    private int requestId = new SecureRandom().nextInt(100) + 1;

    // session
    private @Nullable String accessToken;
    private @Nullable String refreshToken;
    private volatile @Nullable String lastLoginError;
    private @Nullable String tenantId;
    private @Nullable String region;
    private @Nullable String lang;
    private @Nullable String countryCode;
    private long expiryEpochSeconds;

    /**
     * Creates a client for one account.
     *
     * @param httpClient the shared HTTP client of openHAB
     * @param username user name (e-mail) of the app account
     * @param password password of the app account
     * @param accountType mova, dreame or trouver
     * @param country region of the account, e.g. eu
     */
    public MovaCloudApi(HttpClient httpClient, String username, String password, String accountType, String country) {
        this.httpClient = httpClient;
        this.username = username;
        this.password = password;
        this.accountType = accountType.toLowerCase(Locale.ROOT);
        this.country = country.toLowerCase(Locale.ROOT);

        switch (this.accountType) {
            case MovaBindingConstants.ACCOUNT_MOVA -> {
                hostSuffix = MovaBindingConstants.HOST_SUFFIX_MOVA;
                basicAuth = MovaBindingConstants.BASIC_MOVA;
                clientSecret = MovaBindingConstants.CLIENT_SECRET_MOVA;
                versionId = MovaBindingConstants.VERSION_ID_MOVA;
                userAgent = MovaBindingConstants.USER_AGENT_MOVA;
                defaultTenantId = MovaBindingConstants.TENANT_ID_MOVA;
                withMetaHashes = true;
            }
            case MovaBindingConstants.ACCOUNT_TROUVER -> {
                hostSuffix = MovaBindingConstants.HOST_SUFFIX_TROUVER;
                basicAuth = MovaBindingConstants.BASIC_TROUVER;
                clientSecret = MovaBindingConstants.CLIENT_SECRET_TROUVER;
                versionId = MovaBindingConstants.VERSION_ID_TROUVER;
                userAgent = MovaBindingConstants.USER_AGENT_TROUVER;
                defaultTenantId = MovaBindingConstants.TENANT_ID_TROUVER;
                withMetaHashes = false;
            }
            default -> {
                hostSuffix = MovaBindingConstants.HOST_SUFFIX_DREAME;
                basicAuth = MovaBindingConstants.BASIC_DREAME;
                clientSecret = MovaBindingConstants.CLIENT_SECRET_DREAME;
                versionId = MovaBindingConstants.VERSION_ID_DREAME;
                userAgent = MovaBindingConstants.USER_AGENT_DREAME;
                defaultTenantId = MovaBindingConstants.TENANT_ID_DREAME;
                withMetaHashes = true;
            }
        }
        byte[] rnd = new byte[16];
        new SecureRandom().nextBytes(rnd);
        this.visitorHash = MovaSigner.md5Hex(new String(rnd, StandardCharsets.ISO_8859_1));
    }

    private String apiBase() {
        return "https://" + country + hostSuffix + ":" + MovaBindingConstants.API_PORT;
    }

    /** Like Python urllib.parse.quote(value, safe=''). */
    private static String percentEncode(String value) {
        StringBuilder sb = new StringBuilder();
        for (byte b : value.getBytes(StandardCharsets.UTF_8)) {
            int c = b & 0xff;
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_' || c == '.'
                    || c == '-' || c == '~') {
                sb.append((char) c);
            } else {
                sb.append('%').append(String.format(Locale.ROOT, "%02X", c));
            }
        }
        return sb.toString();
    }

    private static void setHeader(Request request, String name, String value) {
        request.header(name, null).header(name, value);
    }

    /** Status and body of an HTTP response. */
    private record Answer(int status, String text) {
    }

    /**
     * Sends a request. Jetty fails with an exception instead of returning the response if a server answers 401 without
     * a
     * WWW-Authenticate header; this is mapped back to a normal answer (without body).
     */
    private Answer send(Request request) throws MovaCloudException {
        try {
            ContentResponse response = request.send();
            return new Answer(response.getStatus(), response.getContentAsString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new MovaCloudException("Cloud call interrupted", e);
        } catch (TimeoutException e) {
            throw new MovaCloudException("Cloud call timed out", e);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof HttpResponseException responseException) {
                return new Answer(responseException.getResponse().getStatus(), "");
            }
            throw new MovaCloudException("Cloud call failed: " + (cause != null ? cause : e), e);
        }
    }

    private void applyBaseHeaders(Request request) {
        // Dreame accounts in Korea send neither dreame-meta nor dreame-rlc (as in the reference v2.0.1)
        boolean kr = "kr".equals(country) && MovaBindingConstants.ACCOUNT_DREAME.equals(accountType);
        setHeader(request, "user-agent", userAgent);
        if (!kr) {
            setHeader(request, "dreame-meta", MovaSigner.metaHeader(versionId, withMetaHashes, username, visitorHash));
        }
        setHeader(request, "accept-encoding", "gzip");
        String r = region;
        String l = lang;
        String c = countryCode;
        if (!kr && r != null && l != null && c != null) {
            try {
                setHeader(request, "dreame-rlc", MovaSigner.rlcHeader(r, l, c, clientSecret));
            } catch (GeneralSecurityException e) {
                logger.debug("Could not create the dreame-rlc header: {}", e.getMessage());
            }
        }
        String t = tenantId;
        setHeader(request, "tenant-id", t != null ? t : defaultTenantId);
        setHeader(request, "authorization", "Basic " + basicAuth);
        if (MovaBindingConstants.ACCOUNT_MOVA.equals(accountType)) {
            setHeader(request, "dreame-psd", "new");
        }
    }

    /** Short reason of the last rejected login for the thing status, or null. */
    public @Nullable String getLastLoginError() {
        return lastLoginError;
    }

    /** Extracts the error message of a rejected login response ("error_description" or "msg"), if any. */
    private static String loginMessage(String text) {
        try {
            JsonObject o = JsonParser.parseString(text).getAsJsonObject();
            for (String k : new String[] { "error_description", "msg", "message", "error" }) {
                if (o.has(k) && o.get(k).isJsonPrimitive()) {
                    return ": " + o.get(k).getAsString();
                }
            }
        } catch (RuntimeException e) {
            // not JSON
        }
        return "";
    }

    /**
     * Logs in with the stored refresh token or the password.
     *
     * @return true on success, false if the cloud rejected the credentials (see {@link #getLastLoginError()})
     * @throws MovaCloudException on communication errors
     */
    public synchronized boolean login() throws MovaCloudException {
        lastLoginError = null;
        return login(true);
    }

    private boolean login(boolean allowRetryWithPassword) throws MovaCloudException {
        boolean usedRefresh = refreshToken != null;
        String body;
        if (usedRefresh) {
            body = "grant_type=refresh_token&scope=all&platform=ANDROID&type=account&refresh_token=" + refreshToken;
        } else {
            String pw = MovaSigner.md5Hex(password + MovaBindingConstants.PASSWORD_SALT);
            body = "grant_type=password&scope=all&platform=ANDROID&type=account&username=" + percentEncode(username)
                    + "&password=" + pw;
            String c = countryCode;
            String l = lang;
            if (c != null && l != null) {
                body += "&country=" + c + "&lang=" + l;
            }
        }

        try {
            Request request = httpClient.newRequest(apiBase() + MovaBindingConstants.LOGIN_PATH).method(HttpMethod.POST)
                    .timeout(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            applyBaseHeaders(request);
            request.content(
                    new StringContentProvider("application/x-www-form-urlencoded", body, StandardCharsets.UTF_8));
            Answer answer = send(request);
            int status = answer.status();
            String text = answer.text();

            if (status == 200) {
                JsonObject json = gson.fromJson(text, JsonObject.class);
                if (json != null && json.has("access_token")) {
                    accessToken = json.get("access_token").getAsString();
                    refreshToken = optString(json, "refresh_token");
                    long expiresIn = json.has("expires_in") ? json.get("expires_in").getAsLong() : 3600;
                    expiryEpochSeconds = System.currentTimeMillis() / 1000 + expiresIn;
                    region = optString(json, "region") != null ? optString(json, "region") : region;
                    lang = optString(json, "lang") != null ? optString(json, "lang") : lang;
                    countryCode = optString(json, "country") != null ? optString(json, "country") : countryCode;
                    String ti = optString(json, "tenant_id");
                    if (ti != null) {
                        tenantId = ti;
                    }
                    logger.debug("Cloud login successful for {} (region {}, country {})", accountType, region,
                            countryCode);
                    return true;
                }
                logger.debug("Login response without access_token");
                lastLoginError = "no access token received";
                return false;
            }
            if (status == 400 || status == 401 || status == 403) {
                if (usedRefresh && allowRetryWithPassword) {
                    // Refresh token rejected: try once more with the password
                    refreshToken = null;
                    return login(false);
                }
                logger.debug("Login rejected (HTTP {}): {}", status, text);
                lastLoginError = "HTTP " + status + loginMessage(text);
                return false;
            }
            throw new MovaCloudException("Login failed: HTTP " + status, null);
        } catch (RuntimeException e) {
            throw new MovaCloudException("Login failed: unexpected answer of the cloud", e);
        }
    }

    private static @Nullable String optString(JsonObject json, String key) {
        JsonElement e = json.get(key);
        return e != null && !e.isJsonNull() ? e.getAsString() : null;
    }

    private synchronized void ensureLoggedIn() throws MovaCloudException {
        long remaining = expiryEpochSeconds - System.currentTimeMillis() / 1000;
        if (accessToken == null || remaining <= 600) {
            if (!login()) {
                throw new MovaCloudException("Login rejected - check credentials/account type/region", null);
            }
        }
    }

    /**
     * Performs a cloud call. Parameters are signed; null sends an empty body.
     *
     * @return parsed JSON response or null on an HTTP error
     */
    private @Nullable JsonObject call(String path, @Nullable Map<String, Object> params, boolean retried)
            throws MovaCloudException {
        return call(path, params, retried, 0);
    }

    /** Like above; retries up to two times on "too many requests" (429) or "unavailable" (503) (Tasshack v2.0.2). */
    private @Nullable JsonObject call(String path, @Nullable Map<String, Object> params, boolean retried, int attempt)
            throws MovaCloudException {
        ensureLoggedIn();
        try {
            Request request = httpClient.newRequest(apiBase() + "/" + path).method(HttpMethod.POST)
                    .timeout(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            applyBaseHeaders(request);
            String t = accessToken;
            if (t != null) {
                setHeader(request, "dreame-auth", t);
            }
            if (params != null) {
                String body = MovaSigner.toJson(MovaSigner.signed(params, System.currentTimeMillis(), clientSecret),
                        false);
                request.content(new StringContentProvider("application/json", body, StandardCharsets.UTF_8));
            } else {
                setHeader(request, "content-type", "application/json");
            }
            Answer answer = send(request);
            int status = answer.status();
            String text = answer.text();
            if (status == 200) {
                try {
                    return gson.fromJson(text, JsonObject.class);
                } catch (com.google.gson.JsonSyntaxException e) {
                    logger.debug("Cloud call {}: invalid response: {}", path,
                            text.length() > 200 ? text.substring(0, 200) : text);
                    return null;
                }
            }
            if ((status == 429 || status == 503) && attempt < 2) {
                logger.debug("Cloud call {}: HTTP {}, retry {}", path, status, attempt + 1);
                try {
                    Thread.sleep(500L << attempt);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    return null;
                }
                return call(path, params, retried, attempt + 1);
            }
            if (status == 401 && !retried) {
                synchronized (this) {
                    accessToken = null;
                }
                return call(path, params, true, attempt);
            }
            logger.debug("Cloud call {} failed: HTTP {} - {}", path, status, text);
            return null;
        } catch (RuntimeException e) {
            throw new MovaCloudException("Cloud call failed: " + e, e);
        }
    }

    /** Returns the devices of the account and remembers their bindDomain (host part). */
    public synchronized List<DeviceRecord> getDevices() throws MovaCloudException {
        JsonObject resp = call(MovaBindingConstants.DEVICE_LIST_PATH, null, false);
        List<DeviceRecord> result = new ArrayList<>();
        if (resp == null || !resp.has("code") || resp.get("code").getAsInt() != 0 || !resp.has("data")
                || !resp.get("data").isJsonObject()) {
            logger.debug("Could not load the device list, code {}", resp == null ? null : resp.get("code"));
            return result;
        }
        JsonObject data = resp.getAsJsonObject("data");
        JsonObject page = data.has("page") && data.get("page").isJsonObject() ? data.getAsJsonObject("page") : null;
        JsonArray records = page != null && page.has("records") && page.get("records").isJsonArray()
                ? page.getAsJsonArray("records")
                : new JsonArray();
        for (JsonElement e : records) {
            DeviceRecord rec = gson.fromJson(e, DeviceRecord.class);
            if (rec == null) {
                continue;
            }
            String recDid = rec.did;
            String recDomain = rec.bindDomain;
            if (recDid != null) {
                result.add(rec);
                if (recDomain != null) {
                    bindDomainByDid.put(recDid, recDomain);
                }
                String recUid = rec.masterUid;
                if (recUid != null) {
                    uidByDid.put(recDid, recUid);
                }
                String recModel = rec.model;
                if (recModel != null) {
                    modelByDid.put(recDid, recModel);
                }
            }
        }
        return result;
    }

    /** User id of the device owner; loads the device list if needed. */
    public @Nullable String getUid(String did) throws MovaCloudException {
        String uid = uidByDid.get(did);
        if (uid == null) {
            getDevices();
            uid = uidByDid.get(did);
        }
        return uid;
    }

    /**
     * Reads event history entries (e.g. the cleaning history from the status events 4.1) from the cloud.
     *
     * @return entries (newest first, as delivered by the cloud) or null on an error
     */
    public @Nullable List<JsonObject> getEventHistory(String did, int siid, int eiid, long fromEpochSeconds, int limit)
            throws MovaCloudException {
        String uid = getUid(did);
        if (uid == null) {
            throw new MovaCloudException("User ID of device " + did + " unknown", null);
        }
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("uid", uid);
        params.put("did", did);
        params.put("from", fromEpochSeconds);
        params.put("limit", limit);
        params.put("siid", String.valueOf(siid));
        params.put("region", country);
        params.put("type", 3);
        params.put("eiid", String.valueOf(eiid));
        JsonObject resp = call("dreame-user-iot/iotstatus/history", params, false);
        if (resp == null || !resp.has("data") || !resp.get("data").isJsonObject()) {
            logger.debug("History: no data in the response: {}", resp);
            return null;
        }
        JsonObject data = resp.getAsJsonObject("data");
        List<JsonObject> out = new ArrayList<>();
        if (data.has("list") && data.get("list").isJsonArray()) {
            for (JsonElement e : data.getAsJsonArray("list")) {
                if (e.isJsonObject()) {
                    out.add(e.getAsJsonObject());
                }
            }
        }
        return out;
    }

    /** Model name of the device (e.g. "mova.vacuum.r2582a"); loads the device list if needed. */
    public @Nullable String getModel(String did) throws MovaCloudException {
        String model = modelByDid.get(did);
        if (model == null) {
            getDevices();
            model = modelByDid.get(did);
        }
        return model;
    }

    /**
     * Returns the object name of the current map (property 6.3), possibly with an appended key
     * ("path,key").
     */
    public @Nullable String getObjectName(String did) throws MovaCloudException {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("did", did);
        params.put("keys", "6.3");
        JsonObject resp = call("dreame-user-iot/iotstatus/props", params, false);
        if (resp == null || !resp.has("data")) {
            logger.debug("Object name: no data in the response: {}", resp);
            return null;
        }
        JsonElement data = resp.get("data");
        JsonElement value = null;
        if (data.isJsonArray() && data.getAsJsonArray().size() > 0 && data.getAsJsonArray().get(0).isJsonObject()) {
            value = data.getAsJsonArray().get(0).getAsJsonObject().get("value");
        } else if (data.isJsonObject()) {
            value = data.getAsJsonObject().get("value");
        }
        if (value == null || value.isJsonNull()) {
            logger.debug("Object name: no value in the response: {}", data);
            return null;
        }
        return firstString(value);
    }

    private @Nullable String firstString(JsonElement value) {
        if (value.isJsonArray()) {
            return value.getAsJsonArray().size() > 0 ? firstString(value.getAsJsonArray().get(0)) : null;
        }
        if (!value.isJsonPrimitive()) {
            return null;
        }
        String text = value.getAsString().trim();
        if (text.startsWith("[")) {
            try {
                return firstString(JsonParser.parseString(text));
            } catch (RuntimeException e) {
                return null;
            }
        }
        return text.isEmpty() ? null : text;
    }

    /** Requests a temporary download URL for a file (map). */
    public @Nullable String getDownloadUrl(String did, String objectName) throws MovaCloudException {
        String model = getModel(did);
        if (model == null) {
            throw new MovaCloudException("Model of device " + did + " unknown", null);
        }
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("did", did);
        params.put("model", model);
        params.put("filename", objectName);
        params.put("region", country);
        JsonObject resp = call("dreame-user-iot/iotfile/getDownloadUrl", params, false);
        if (resp == null || !resp.has("data") || !resp.get("data").isJsonPrimitive()) {
            logger.debug("No download URL received: {}", resp);
            return null;
        }
        return resp.get("data").getAsString();
    }

    /** Downloads a file from a download URL as text. */
    public @Nullable String downloadText(String url) throws MovaCloudException {
        try {
            Request request = httpClient.newRequest(url).timeout(15, TimeUnit.SECONDS);
            setHeader(request, "user-agent", "okhttp/4.12.0");
            setHeader(request, "accept-encoding", "gzip");
            Answer answer = send(request);
            if (answer.status() == 200) {
                return answer.text();
            }
            logger.debug("Download failed: HTTP {}", answer.status());
            return null;
        } catch (RuntimeException e) {
            throw new MovaCloudException("Download failed: " + e, e);
        }
    }

    private String commandPath(String did) throws MovaCloudException {
        String domain = bindDomainByDid.get(did);
        if (domain == null) {
            getDevices();
            domain = bindDomainByDid.get(did);
        }
        if (domain == null) {
            throw new MovaCloudException("Device " + did + " not found in the device list of the account", null);
        }
        String prefix = domain.split("\\.")[0];
        return MovaBindingConstants.SEND_COMMAND_SERVICE + "-" + prefix + "/" + MovaBindingConstants.SEND_COMMAND_PATH;
    }

    /**
     * Sends a MIoT method ("get_properties" / "action") to the device.
     *
     * @return the "result" element of the response or null
     */
    private @Nullable JsonElement sendCommand(String did, String method, Object params, boolean retried)
            throws MovaCloudException {
        String path = commandPath(did);
        int id;
        synchronized (this) {
            id = ++requestId;
        }
        Map<String, Object> inner = new LinkedHashMap<>();
        inner.put("did", did);
        inner.put("id", id);
        inner.put("method", method);
        inner.put("params", params);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("did", did);
        body.put("id", id);
        body.put("data", inner);

        JsonObject resp = call(path, body, false);
        if (resp != null && resp.has("data") && resp.get("data").isJsonObject()
                && resp.getAsJsonObject("data").has("result")) {
            return resp.getAsJsonObject("data").get("result");
        }
        if (resp != null && resp.has("success") && resp.get("success").getAsBoolean() && !retried) {
            return sendCommand(did, method, params, true);
        }
        logger.debug("sendCommand {} without result: {}", method, resp);
        return null;
    }

    /**
     * Reads MIoT properties.
     *
     * @return list of the single results (each {did, siid, piid, code, value}) or null
     */
    public @Nullable List<JsonObject> getProperties(String did, int[][] siidPiidPairs) throws MovaCloudException {
        List<Object> params = new ArrayList<>();
        for (int[] p : siidPiidPairs) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("did", String.valueOf(p[0] * 100 + p[1]));
            entry.put("siid", p[0]);
            entry.put("piid", p[1]);
            params.add(entry);
        }
        JsonElement result = sendCommand(did, "get_properties", params, false);
        if (result == null || !result.isJsonArray()) {
            return null;
        }
        List<JsonObject> list = new ArrayList<>();
        for (JsonElement e : result.getAsJsonArray()) {
            if (e.isJsonObject()) {
                list.add(e.getAsJsonObject());
            }
        }
        return list;
    }

    /** Runs a MIoT action (start/pause/stop/dock/locate). */
    public boolean sendAction(String did, int siid, int aiid) throws MovaCloudException {
        return sendAction(did, siid, aiid, new ArrayList<>());
    }

    /**
     * Runs a MIoT action with input parameters.
     *
     * @param in list of {piid, value} entries (map with "piid" and "value")
     */
    public boolean sendAction(String did, int siid, int aiid, List<Object> in) throws MovaCloudException {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("did", did);
        params.put("siid", siid);
        params.put("aiid", aiid);
        params.put("in", in);
        JsonElement result = sendCommand(did, "action", params, false);
        if (result == null) {
            return false;
        }
        if (result.isJsonObject() && result.getAsJsonObject().has("code")) {
            int code = result.getAsJsonObject().get("code").getAsInt();
            if (code != 0) {
                logger.debug("Action {}.{} rejected: {}", siid, aiid, result);
            }
            return code == 0;
        }
        return true;
    }

    /**
     * Runs a MIoT action and returns the properties of its answer.
     *
     * @param in list of {piid, value} entries (map with "piid" and "value")
     * @return the "out" list of the answer (entries with "piid" and "value"), or null if there is none or the action
     *         was rejected
     */
    public @Nullable JsonArray callAction(String did, int siid, int aiid, List<Object> in) throws MovaCloudException {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("did", did);
        params.put("siid", siid);
        params.put("aiid", aiid);
        params.put("in", in);
        JsonElement result = sendCommand(did, "action", params, false);
        if (result == null || !result.isJsonObject()) {
            return null;
        }
        JsonObject answer = result.getAsJsonObject();
        JsonElement code = answer.get("code");
        if (code != null && code.isJsonPrimitive() && !"0".equals(code.getAsString())) {
            logger.debug("Action {}.{} rejected with code {}", siid, aiid, code);
            return null;
        }
        return answer.get("out") instanceof JsonArray out ? out : null;
    }

    /** Writes a MIoT property (set_properties). Value: Integer, Boolean or String. */
    public boolean setProperty(String did, int siid, int piid, Object value) throws MovaCloudException {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("did", did);
        entry.put("siid", siid);
        entry.put("piid", piid);
        entry.put("value", value);
        List<Object> params = new ArrayList<>();
        params.add(entry);
        JsonElement result = sendCommand(did, "set_properties", params, false);
        if (result == null) {
            return false;
        }
        if (result.isJsonArray()) {
            for (JsonElement e : result.getAsJsonArray()) {
                if (e.isJsonObject() && e.getAsJsonObject().has("code")
                        && e.getAsJsonObject().get("code").getAsInt() != 0) {
                    logger.debug("Property {}.{} not set: {}", siid, piid, result);
                    return false;
                }
            }
        }
        return true;
    }
}
