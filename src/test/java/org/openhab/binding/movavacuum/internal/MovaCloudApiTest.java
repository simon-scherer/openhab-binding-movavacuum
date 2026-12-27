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
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jetty.client.HttpClient;
import org.eclipse.jetty.client.HttpResponseException;
import org.eclipse.jetty.client.api.ContentResponse;
import org.eclipse.jetty.client.api.Request;
import org.eclipse.jetty.client.api.Response;
import org.junit.jupiter.api.Test;
import org.mockito.Answers;

/**
 * Tests for the login and the error handling of the cloud client with a mocked HTTP client.
 *
 * @author Simon Scherer - Initial contribution
 */
@NonNullByDefault
@SuppressWarnings("null") // Mockito has no null annotations
public class MovaCloudApiTest {

    /** The token is renewed 10 minutes before it expires, so this one is renewed with every call. */
    private static final String SHORT_TOKEN = "{\"access_token\":\"a\",\"refresh_token\":\"r\",\"expires_in\":1}";
    private static final String LONG_TOKEN = "{\"access_token\":\"a\",\"refresh_token\":\"r\",\"expires_in\":7200}";
    private static final String DEVICES = "{\"code\":0,\"data\":{\"page\":{\"records\":[{\"did\":\"123456789\","
            + "\"model\":\"mova.vacuum.r2582a\",\"bindDomain\":\"awsde0.iot.example\"}]}}}";

    private final Request request = mock(Request.class, Answers.RETURNS_SELF);
    private final HttpClient httpClient = mock(HttpClient.class);
    private final MovaCloudApi api;

    public MovaCloudApiTest() {
        when(httpClient.newRequest(anyString())).thenReturn(request);
        api = new MovaCloudApi(httpClient, "user@example.org", "secret", "mova", "eu");
    }

    private static ContentResponse answer(int status, String text) {
        ContentResponse response = mock(ContentResponse.class);
        when(response.getStatus()).thenReturn(status);
        when(response.getContentAsString()).thenReturn(text);
        return response;
    }

    /** What Jetty does if a server answers 401 without a WWW-Authenticate header. */
    private static ExecutionException unauthorized() {
        Response response = mock(Response.class);
        when(response.getStatus()).thenReturn(401);
        return new ExecutionException(new HttpResponseException("no WWW-Authenticate header", response));
    }

    @Test
    public void loginSucceeds() throws Exception {
        ContentResponse token = answer(200, LONG_TOKEN);
        when(request.send()).thenReturn(token);

        assertTrue(api.login());
        assertNull(api.getLastLoginError());
    }

    @Test
    public void wrongPasswordIsRejectedNotAnError() throws Exception {
        ExecutionException unauthorized = unauthorized();
        when(request.send()).thenThrow(unauthorized);

        assertFalse(api.login());
        assertEquals("HTTP 401", api.getLastLoginError());
    }

    @Test
    public void rejectedRefreshTokenFallsBackToPassword() throws Exception {
        ContentResponse token = answer(200, SHORT_TOKEN);
        ContentResponse newToken = answer(200, LONG_TOKEN);
        ContentResponse devices = answer(200, DEVICES);
        ExecutionException unauthorized = unauthorized();
        when(request.send()).thenReturn(token).thenThrow(unauthorized).thenReturn(newToken, devices);

        assertTrue(api.login());
        assertEquals(1, api.getDevices().size());
        verify(request, times(4)).send();
    }

    @Test
    public void expiredSessionIsRenewedOnce() throws Exception {
        ContentResponse token = answer(200, LONG_TOKEN);
        ContentResponse devices = answer(200, DEVICES);
        ExecutionException unauthorized = unauthorized();
        when(request.send()).thenReturn(token).thenThrow(unauthorized).thenReturn(token, devices);

        assertTrue(api.login());
        assertEquals("123456789", api.getDevices().get(0).did);
    }

    @Test
    public void serverErrorAndTimeoutAreReported() throws Exception {
        ContentResponse error = answer(500, "oops");
        when(request.send()).thenReturn(error).thenThrow(new TimeoutException());

        assertThrows(MovaCloudException.class, api::login);
        assertThrows(MovaCloudException.class, api::login);
    }

    @Test
    public void malformedAnswerIsReported() throws Exception {
        ContentResponse broken = answer(200, "<html>");
        when(request.send()).thenReturn(broken);

        assertThrows(MovaCloudException.class, api::login);
    }

    @Test
    public void interruptIsKept() throws Exception {
        when(request.send()).thenThrow(new InterruptedException());

        assertThrows(MovaCloudException.class, api::login);
        assertTrue(Thread.interrupted());
    }
}
