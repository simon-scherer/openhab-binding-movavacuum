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
package org.openhab.binding.movavacuum.internal.dto;

import org.eclipse.jdt.annotation.NonNullByDefault;
import org.eclipse.jdt.annotation.Nullable;

/**
 * A single device entry of the device/listV2 response (data.page.records[]).
 * Gson fills the fields by their JSON names; unknown fields are ignored.
 *
 * @author Simon Scherer - Initial contribution
 */
@NonNullByDefault
public class DeviceRecord {
    public @Nullable String did;
    public @Nullable String model;
    public @Nullable String mac;
    public @Nullable String customName;
    /** Host part of the device, e.g. "awsde0.iot.dreame.tech" - the first label is needed for sendCommand. */
    public @Nullable String bindDomain;
    /** User id of the device owner (for history queries). */
    public @Nullable String masterUid;
    public @Nullable DeviceInfo deviceInfo;

    public static class DeviceInfo {
        public @Nullable String displayName;
    }

    public String getDisplayName() {
        String custom = customName;
        if (custom != null && !custom.isBlank()) {
            return custom;
        }
        DeviceInfo info = deviceInfo;
        if (info != null) {
            String name = info.displayName;
            if (name != null) {
                return name;
            }
        }
        String id = did;
        return id != null ? id : "unknown";
    }
}
