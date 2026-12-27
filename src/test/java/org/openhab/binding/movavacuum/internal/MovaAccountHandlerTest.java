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

import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jetty.client.api.ContentResponse;
import org.eclipse.jetty.client.HttpClient;
import org.eclipse.jetty.client.api.Request;
import org.junit.jupiter.api.Test;
import org.mockito.Answers;
import org.openhab.core.config.core.Configuration;
import org.openhab.core.thing.Bridge;
import org.openhab.core.thing.ThingStatus;
import org.openhab.core.thing.ThingStatusInfo;
import org.openhab.core.thing.binding.ThingHandlerCallback;
import org.openhab.core.thing.binding.builder.BridgeBuilder;

/**
 * Tests for the lifecycle of the account bridge.
 *
 * @author Simon Scherer - Initial contribution
 */
@NonNullByDefault
@SuppressWarnings("null") // Mockito has no null annotations
public class MovaAccountHandlerTest {

    private static final int WAIT_MS = 10_000;

    private final Request request = mock(Request.class, Answers.RETURNS_SELF);
    private final ThingHandlerCallback callback = mock(ThingHandlerCallback.class);
    private final Bridge bridge = BridgeBuilder.create(MovaBindingConstants.THING_TYPE_ACCOUNT, "home")
            .withConfiguration(new Configuration(Map.of("username", "user@example.org", "password", "secret"))).build();
    private final MovaAccountHandler handler;

    public MovaAccountHandlerTest() {
        HttpClient httpClient = mock(HttpClient.class);
        when(httpClient.newRequest(anyString())).thenReturn(request);
        doAnswer(call -> {
            bridge.setStatusInfo(call.getArgument(1, ThingStatusInfo.class));
            return null;
        }).when(callback).statusUpdated(any(), any());
        handler = new MovaAccountHandler(bridge, httpClient);
        handler.setCallback(callback);
    }

    private static ContentResponse answer(int status, String text) {
        ContentResponse response = mock(ContentResponse.class);
        when(response.getStatus()).thenReturn(status);
        when(response.getContentAsString()).thenReturn(text);
        return response;
    }

    private void verifyStatus(ThingStatus status) {
        verify(callback, timeout(WAIT_MS)).statusUpdated(any(), argThat(info -> info.getStatus() == status));
    }

    @Test
    public void goesOnlineAfterLogin() throws Exception {
        ContentResponse token = answer(200, "{\"access_token\":\"a\",\"expires_in\":7200}");
        when(request.send()).thenReturn(token);

        handler.initialize();

        verifyStatus(ThingStatus.ONLINE);
        handler.dispose();
    }

    @Test
    public void goesOfflineIfLoginIsRejected() throws Exception {
        ContentResponse rejected = answer(401, "{\"msg\":\"wrong\"}");
        when(request.send()).thenReturn(rejected);

        handler.initialize();

        verifyStatus(ThingStatus.OFFLINE);
        handler.dispose();
    }

    @Test
    public void loginFinishedAfterDisposeIsIgnored() throws Exception {
        ContentResponse token = answer(200, "{\"access_token\":\"a\",\"expires_in\":7200}");
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch disposed = new CountDownLatch(1);
        CountDownLatch finished = new CountDownLatch(1);
        when(request.send()).thenAnswer(call -> {
            started.countDown();
            // An answer that arrives although the job has been cancelled
            boolean waiting = true;
            while (waiting) {
                try {
                    waiting = !disposed.await(WAIT_MS, TimeUnit.MILLISECONDS);
                } catch (InterruptedException e) {
                    // keep waiting for the end of dispose()
                }
            }
            finished.countDown();
            return token;
        });

        handler.initialize();
        assertTrue(started.await(WAIT_MS, TimeUnit.MILLISECONDS));
        handler.dispose();
        disposed.countDown();
        assertTrue(finished.await(WAIT_MS, TimeUnit.MILLISECONDS));

        verify(callback, after(300).never()).statusUpdated(any(),
                argThat(info -> info.getStatus() == ThingStatus.ONLINE));
        verify(request, times(1)).send();
    }
}
