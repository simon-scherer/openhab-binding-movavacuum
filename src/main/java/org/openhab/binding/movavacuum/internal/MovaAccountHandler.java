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

import java.util.List;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;
import org.eclipse.jetty.client.HttpClient;
import org.openhab.binding.movavacuum.internal.dto.DeviceRecord;
import org.openhab.core.thing.Bridge;
import org.openhab.core.thing.ChannelUID;
import org.openhab.core.thing.ThingStatus;
import org.openhab.core.thing.ThingStatusDetail;
import org.openhab.core.thing.binding.BaseBridgeHandler;
import org.openhab.core.types.Command;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Handler of the account bridge: logs in to the Mova/DreameHome cloud, provides the
 * {@link MovaCloudApi} for the vacuum things and lists the devices in the log (with their "did").
 *
 * @author Simon Scherer - Initial contribution
 */
@NonNullByDefault
public class MovaAccountHandler extends BaseBridgeHandler {

    private final Logger logger = LoggerFactory.getLogger(MovaAccountHandler.class);
    private final HttpClient httpClient;

    private volatile @Nullable MovaCloudApi cloudApi;
    private volatile @Nullable MovaJobs jobs;

    /**
     * Creates the handler.
     *
     * @param bridge the account bridge
     * @param httpClient the shared HTTP client of openHAB
     */
    public MovaAccountHandler(Bridge bridge, HttpClient httpClient) {
        super(bridge);
        this.httpClient = httpClient;
    }

    @Override
    public void initialize() {
        MovaAccountConfiguration config = getConfigAs(MovaAccountConfiguration.class);
        if (config.username.isBlank() || config.password.isBlank()) {
            updateStatus(ThingStatus.OFFLINE, ThingStatusDetail.CONFIGURATION_ERROR,
                    "@text/offline.credentials-missing");
            return;
        }
        updateStatus(ThingStatus.UNKNOWN);
        MovaCloudApi api = new MovaCloudApi(httpClient, config.username, config.password, config.accountType,
                config.country);
        cloudApi = api;
        MovaJobs newJobs = new MovaJobs(scheduler);
        jobs = newJobs;
        // While the bridge is not ONLINE, the login is retried every 2 minutes.
        newJobs.repeat(() -> checkLogin(api), 0, 120);
    }

    private void checkLogin(MovaCloudApi api) {
        // The vacuums renew the login themselves; if that was rejected, the bridge must not stay ONLINE
        if (getThing().getStatus() == ThingStatus.ONLINE && api.getLastLoginError() == null) {
            return;
        }
        try {
            boolean loggedIn = api.login();
            if (MovaJobs.isStale()) {
                return;
            }
            if (!loggedIn) {
                String reason = api.getLastLoginError();
                updateStatus(ThingStatus.OFFLINE, ThingStatusDetail.CONFIGURATION_ERROR,
                        "@text/offline.login-rejected [\"" + (reason != null ? reason.replace('"', '\'') : "") + "\"]");
                return;
            }
            updateStatus(ThingStatus.ONLINE);
            logger.debug("Logged in to the Mova/DreameHome cloud");
            logDevices(api);
        } catch (MovaCloudException e) {
            logger.debug("Mova cloud login failed: {}", e.getMessage());
            if (!MovaJobs.isStale()) {
                updateStatus(ThingStatus.OFFLINE, ThingStatusDetail.COMMUNICATION_ERROR, e.getMessage());
            }
        }
    }

    private void logDevices(MovaCloudApi api) {
        try {
            List<DeviceRecord> devices = api.getDevices();
            if (devices.isEmpty()) {
                logger.warn("The device list of the account is empty - check account type/region.");
            }
            for (DeviceRecord d : devices) {
                // There is no discovery yet: users need the did for the configuration of the vacuum thing
                logger.info("Mova/Dreame device found: did={} model={} name={}", d.did, d.model, d.getDisplayName());
            }
        } catch (MovaCloudException e) {
            logger.debug("Could not load the device list: {}", e.getMessage());
        }
    }

    /** Returns the cloud client of the account, or null before initialisation. */
    public @Nullable MovaCloudApi getCloudApi() {
        return cloudApi;
    }

    @Override
    public void handleCommand(ChannelUID channelUID, Command command) {
        // The bridge itself has no channels.
    }

    @Override
    public void dispose() {
        MovaJobs current = jobs;
        if (current != null) {
            current.close();
            jobs = null;
        }
        cloudApi = null;
        super.dispose();
    }
}
