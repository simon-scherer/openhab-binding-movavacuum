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

/**
 * Configuration of the vacuum thing (thing type "vacuum").
 *
 * @author Simon Scherer - Initial contribution
 */
@NonNullByDefault
public class MovaVacuumConfiguration {

    /** The "did" (device id) of the vacuum as delivered by the device list of the cloud. */
    public String did = "";

    /** Polling interval of the settings (carpet, floor, ...) in seconds. */
    public int settingsInterval = 20;

    /**
     * Optional: AES initialisation vector (16 characters) for decrypting the map; empty = built-in value of the model.
     */
    public String mapKey = "";

    /** Rotation of the map image in degrees: -1 = automatic (value of the map), otherwise 0, 90, 180 or 270. */
    public int mapRotation = -1;

    /** Flips the map image top to bottom (before rotating). */
    public boolean mapFlip = true;

    /** Shows rooms hidden in the app in the map image (grey). */
    public boolean showHiddenRooms = false;

    /** Target edge length of the map image in pixels. */
    public int mapSize = 600;

    /** Labels in the map image: name, number or both. */
    public String mapLabels = "name";
}
