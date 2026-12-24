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
import org.openhab.core.thing.ThingTypeUID;

/**
 * Constants of the Mova/Dreame vacuum binding.
 *
 * All cloud values (hosts, identifiers, headers, siid/piid/aiid) come from the
 * open source "Tasshack/dreame-vacuum" Home Assistant integration, tag v2.0.1
 * (DreameVacuumDreameHomeCloudProtocol). They are not officially documented by
 * Dreame/Mova and may change at any time.
 *
 * @author Simon Scherer - Initial contribution
 */
@NonNullByDefault
public class MovaBindingConstants {

    /** Id of the binding. */
    public static final String BINDING_ID = "movavacuum";

    /** Thing type of the account bridge. */
    public static final ThingTypeUID THING_TYPE_ACCOUNT = new ThingTypeUID(BINDING_ID, "account");
    /** Thing type of a robot vacuum. */
    public static final ThingTypeUID THING_TYPE_VACUUM = new ThingTypeUID(BINDING_ID, "vacuum");

    // Channel ids
    /** Channel id {@code state}. */
    public static final String CHANNEL_STATE = "state";
    /** Channel id {@code status}. */
    public static final String CHANNEL_STATUS = "status";
    /** Channel id {@code battery}. */
    public static final String CHANNEL_BATTERY = "battery";
    /** Channel id {@code charging}. */
    public static final String CHANNEL_CHARGING = "charging";
    /** Channel id {@code error}. */
    public static final String CHANNEL_ERROR = "error";
    /** Channel id {@code command}. */
    public static final String CHANNEL_COMMAND = "command";
    /** Channel id {@code suction}. */
    public static final String CHANNEL_SUCTION = "suction";
    /** Channel id {@code volume}. */
    public static final String CHANNEL_VOLUME = "volume";
    /** Channel id {@code dnd}. */
    public static final String CHANNEL_DND = "dnd";
    /** Channel id {@code cleaning-mode-raw}. */
    public static final String CHANNEL_CLEANING_MODE_RAW = "cleaning-mode-raw";
    /** Channel id {@code water-raw}. */
    public static final String CHANNEL_WATER_RAW = "water-raw";
    /** Channel id {@code cleaning-time}. */
    public static final String CHANNEL_CLEANING_TIME = "cleaning-time";
    /** Channel id {@code cleaned-area}. */
    public static final String CHANNEL_CLEANED_AREA = "cleaned-area";
    /** Channel id {@code total-cleaning-time}. */
    public static final String CHANNEL_TOTAL_CLEANING_TIME = "total-cleaning-time";
    /** Channel id {@code total-cleaned-area}. */
    public static final String CHANNEL_TOTAL_CLEANED_AREA = "total-cleaned-area";
    /** Channel id {@code cleaning-count}. */
    public static final String CHANNEL_CLEANING_COUNT = "cleaning-count";
    /** Channel id {@code main-brush-left}. */
    public static final String CHANNEL_MAIN_BRUSH_LEFT = "main-brush-left";
    /** Channel id {@code side-brush-left}. */
    public static final String CHANNEL_SIDE_BRUSH_LEFT = "side-brush-left";
    /** Channel id {@code filter-left}. */
    public static final String CHANNEL_FILTER_LEFT = "filter-left";
    /** Channel id {@code sensor-left}. */
    public static final String CHANNEL_SENSOR_LEFT = "sensor-left";
    /** Channel id {@code mop-pad-left} (removed, only used to clean up old things). */
    public static final String CHANNEL_MOP_PAD_LEFT = "mop-pad-left";
    /** Channel id {@code wheel-left}. */
    public static final String CHANNEL_WHEEL_LEFT = "wheel-left";
    /** Channel id {@code wheel-time-left}. */
    public static final String CHANNEL_WHEEL_TIME_LEFT = "wheel-time-left";
    /** Channel id {@code washboard-left}. */
    public static final String CHANNEL_WASHBOARD_LEFT = "washboard-left";
    /** Channel id {@code washboard-time-left}. */
    public static final String CHANNEL_WASHBOARD_TIME_LEFT = "washboard-time-left";
    /** Channel id {@code scale-inhibitor-left}. */
    public static final String CHANNEL_SCALE_INHIBITOR_LEFT = "scale-inhibitor-left";
    /** Channel id {@code scale-inhibitor-time-left}. */
    public static final String CHANNEL_SCALE_INHIBITOR_TIME_LEFT = "scale-inhibitor-time-left";
    /** Channel id {@code clean-rooms}. */
    public static final String CHANNEL_CLEAN_ROOMS = "clean-rooms";
    /** Channel id {@code clean-zone}. */
    public static final String CHANNEL_CLEAN_ZONE = "clean-zone";
    /** Channel id {@code clean-spot}. */
    public static final String CHANNEL_CLEAN_SPOT = "clean-spot";
    /** Channel id {@code go-to}. */
    public static final String CHANNEL_GO_TO = "go-to";
    /** Channel id {@code room-edit}. */
    public static final String CHANNEL_ROOM_EDIT = "room-edit";
    /** Channel id {@code map-command}. */
    public static final String CHANNEL_MAP_COMMAND = "map-command";
    /** Channel id {@code room-progress}. */
    public static final String CHANNEL_ROOM_PROGRESS = "room-progress";
    /** Channel id {@code current-room}. */
    public static final String CHANNEL_CURRENT_ROOM = "current-room";
    /** Channel id {@code obstacles}. */
    public static final String CHANNEL_OBSTACLES = "obstacles";
    /** Channel id {@code obstacle-ignore}. */
    public static final String CHANNEL_OBSTACLE_IGNORE = "obstacle-ignore";
    /** Channel id {@code remote-control}. */
    public static final String CHANNEL_REMOTE_CONTROL = "remote-control";
    /** Channel id {@code shortcuts}. */
    public static final String CHANNEL_SHORTCUTS = "shortcuts";
    /** Channel id {@code shortcut}. */
    public static final String CHANNEL_SHORTCUT = "shortcut";
    /** Channel id {@code rooms}. */
    public static final String CHANNEL_ROOMS = "rooms";
    /** Channel id {@code map-refresh}. */
    public static final String CHANNEL_MAP_REFRESH = "map-refresh";

    // Account types
    /** Account type {@code mova}. */
    public static final String ACCOUNT_MOVA = "mova";
    /** Account type {@code dreame}. */
    public static final String ACCOUNT_DREAME = "dreame";
    /** Account type {@code trouver}. */
    public static final String ACCOUNT_TROUVER = "trouver";

    // Paths (relative to the API base URL https://<country><host-suffix>:<port>)
    /** Port of the cloud API. */
    public static final String API_PORT = "13267";
    /** API path of the login call. */
    public static final String LOGIN_PATH = "/dreame-auth/oauth/token";
    /** API path of the device list call. */
    public static final String DEVICE_LIST_PATH = "dreame-user-iot/iotuserbind/device/listV2";
    /** API path of the device info call. */
    public static final String DEVICE_INFO_PATH = "dreame-user-iot/iotuserbind/device/info";
    /** The host part of the device is appended as "-<first label of bindDomain>". */
    public static final String SEND_COMMAND_SERVICE = "dreame-iot-com";
    /** API path of the send command call. */
    public static final String SEND_COMMAND_PATH = "device/sendCommand";

    // Hosts per account type
    /** Cloud host suffix of the Dreame (DreameHome) app. */
    public static final String HOST_SUFFIX_DREAME = ".iot.dreame.tech";
    /** Cloud host suffix of the Mova (MOVAhome) app. */
    public static final String HOST_SUFFIX_MOVA = ".iot.mova-tech.com";
    /** Cloud host suffix of the Trouver app. */
    public static final String HOST_SUFFIX_TROUVER = ".iot.trouver-tech.com";

    // Salt for the password MD5 (same for all brands)
    /** Salt appended to the password before hashing it with MD5 (same for all brands). */
    public static final String PASSWORD_SALT = "RAylYC%fmSKp7%Tq";

    // Per brand: Basic auth identifier (Base64), client secret (sign + AES key),
    // version id, user agent, default tenant id
    /** Basic auth identifier of the Dreame (DreameHome) app. */
    public static final String BASIC_DREAME = "ZHJlYW1lX2FwcHYxOkFQXmR2QHpAU1FZVnhOODg=";
    /** Basic auth identifier of the Mova (MOVAhome) app. */
    public static final String BASIC_MOVA = "bW92YV9hcHA6VjdLb0NoTFc4dkhBQ3FHYg==";
    /** Basic auth identifier of the Trouver app. */
    public static final String BASIC_TROUVER = "dHJvdXZlcl9hcHA6NXB0MGV6d0w1TzRHMG96aw==";

    /** Client secret of the Dreame (DreameHome) app. */
    public static final String CLIENT_SECRET_DREAME = "EETjszu*XI5znHsI";
    /** Client secret of the Mova (MOVAhome) app. */
    public static final String CLIENT_SECRET_MOVA = "gigxlmqwZ]7oWZUF";
    /** Client secret of the Trouver app. */
    public static final String CLIENT_SECRET_TROUVER = "MMd02jyRqzuf1QBS";

    /** App version id of the Dreame (DreameHome) app. */
    public static final String VERSION_ID_DREAME = "102060300";
    /** App version id of the Mova (MOVAhome) app. */
    public static final String VERSION_ID_MOVA = "10605530";
    /** App version id of the Trouver app. */
    public static final String VERSION_ID_TROUVER = "10300532";

    /** User agent of the Dreame (DreameHome) app. */
    public static final String USER_AGENT_DREAME = "Dart/3.9 (dart:io)";
    /** User agent of the Mova (MOVAhome) app. */
    public static final String USER_AGENT_MOVA = "Dart/3.10 (dart:io)";
    /** User agent of the Trouver app. */
    public static final String USER_AGENT_TROUVER = "Dart/3.6 (dart:io)";

    /** Default tenant id of the Dreame (DreameHome) app. */
    public static final String TENANT_ID_DREAME = "000000";
    /** Default tenant id of the Mova (MOVAhome) app. */
    public static final String TENANT_ID_MOVA = "000002";
    /** Default tenant id of the Trouver app. */
    public static final String TENANT_ID_TROUVER = "000005";

    // MIoT siid/piid of the basic functions (DreameVacuumPropertyMapping, unchanged since v2.0.1)
    /** MIoT service id (siid) of device. */
    public static final int SIID_DEVICE = 2;
    /** MIoT property id (piid) of state. */
    public static final int PIID_STATE = 1;
    /** MIoT property id (piid) of error. */
    public static final int PIID_ERROR = 2;

    /** MIoT service id (siid) of battery. */
    public static final int SIID_BATTERY = 3;
    /** MIoT property id (piid) of battery level. */
    public static final int PIID_BATTERY_LEVEL = 1;
    /** MIoT property id (piid) of charging status. */
    public static final int PIID_CHARGING_STATUS = 2;

    /** MIoT service id (siid) of vacuum. */
    public static final int SIID_VACUUM = 4;
    /** MIoT property id (piid) of status. */
    public static final int PIID_STATUS = 1;

    // MIoT siid/aiid of the commands (DreameVacuumActionMapping, unchanged since v2.0.1)
    /** MIoT action id (aiid) of start (siid 2). */
    public static final int AIID_START = 1;
    /** MIoT action id (aiid) of pause (siid 2). */
    public static final int AIID_PAUSE = 2;
    /** MIoT action id (aiid) of charge (siid 3 (= dock)). */
    public static final int AIID_CHARGE = 1;
    /** MIoT action id (aiid) of stop (siid 4). */
    public static final int AIID_STOP = 2;
    /** MIoT service id (siid) of locate. */
    public static final int SIID_LOCATE = 7;
    /** MIoT action id (aiid) of locate (siid 7). */
    public static final int AIID_LOCATE = 1;

    // DreameVacuumState codes
    /** State code 1: sweeping. */
    public static final int STATE_SWEEPING = 1;
    /** State code 2: idle. */
    public static final int STATE_IDLE = 2;
    /** State code 3: paused. */
    public static final int STATE_PAUSED = 3;
    /** State code 4: error. */
    public static final int STATE_ERROR = 4;
    /** State code 5: returning. */
    public static final int STATE_RETURNING = 5;
    /** State code 6: charging. */
    public static final int STATE_CHARGING = 6;
    /** State code 7: mopping. */
    public static final int STATE_MOPPING = 7;
    /** State code 8: drying. */
    public static final int STATE_DRYING = 8;
    /** State code 9: washing. */
    public static final int STATE_WASHING = 9;
    /** State code 12: sweeping and mopping. */
    public static final int STATE_SWEEPING_AND_MOPPING = 12;

    // Further MIoT ids (DreameVacuumPropertyMapping, v2.0.1)
    /** MIoT property id (piid) of cleaning time (siid 4, minutes). */
    public static final int PIID_CLEANING_TIME = 2;
    /** MIoT property id (piid) of cleaned area (siid 4, m2). */
    public static final int PIID_CLEANED_AREA = 3;
    /** MIoT property id (piid) of suction level (siid 4). */
    public static final int PIID_SUCTION_LEVEL = 4;
    /** MIoT property id (piid) of water volume (siid 4). */
    public static final int PIID_WATER_VOLUME = 5;
    /** MIoT property id (piid) of cleaning properties (siid 4 (parameters of START_CUSTOM)). */
    public static final int PIID_CLEANING_PROPERTIES = 10;
    /** MIoT property id (piid) of cleaning mode (siid 4 (packed value)). */
    public static final int PIID_CLEANING_MODE = 23;
    /** MIoT service id (siid) of dnd. */
    public static final int SIID_DND = 5;
    /** MIoT property id (piid) of dnd. */
    public static final int PIID_DND = 1;
    /** MIoT service id (siid) of volume. */
    public static final int SIID_VOLUME = 7;
    /** MIoT property id (piid) of volume. */
    public static final int PIID_VOLUME = 1;
    /** MIoT service id (siid) of stats. */
    public static final int SIID_STATS = 12;
    /** MIoT property id (piid) of total cleaning time. */
    public static final int PIID_TOTAL_CLEANING_TIME = 2;
    /** MIoT property id (piid) of cleaning count. */
    public static final int PIID_CLEANING_COUNT = 3;
    /** MIoT property id (piid) of total cleaned area. */
    public static final int PIID_TOTAL_CLEANED_AREA = 4;
    /** MIoT service id (siid) of main brush (piid 2 = remaining %). */
    public static final int SIID_MAIN_BRUSH = 9;
    /** MIoT service id (siid) of side brush (piid 2 = remaining %). */
    public static final int SIID_SIDE_BRUSH = 10;
    /** MIoT service id (siid) of filter (piid 1 = remaining %). */
    public static final int SIID_FILTER = 11;
    /** MIoT service id (siid) of sensor (piid 1 = remaining %). */
    public static final int SIID_SENSOR = 16;
    /** MIoT service id (siid) of wheel (piid 1 = remaining hours, piid 2 = remaining %). */
    public static final int SIID_WHEEL = 30;
    /** MIoT service id (siid) of scale inhibitor (piid 1 = remaining hours, piid 2 = remaining %). */
    public static final int SIID_SCALE_INHIBITOR = 31;
    /** MIoT service id (siid) of washboard (piid 1 = remaining hours, piid 2 = remaining % (Tasshack 2.0.3)). */
    public static final int SIID_WASHBOARD = 37;

    // Action START_CUSTOM (siid 4 / aiid 1) with status value 18 = room cleaning
    /** MIoT action id (aiid) of start custom. */
    public static final int AIID_START_CUSTOM = 1;
    /** Status code 18: segment cleaning. */
    public static final int STATUS_SEGMENT_CLEANING = 18;
    /** Status code 19: zone cleaning. */
    public static final int STATUS_ZONE_CLEANING = 19;
    /** Status code 23: cruising point. */
    public static final int STATUS_CRUISING_POINT = 23;
    /** Status code 25: shortcut. */
    public static final int STATUS_SHORTCUT = 25;
    /** MIoT property id (piid) of remote control (siid 4). */
    public static final int PIID_REMOTE_CONTROL = 15;
    /** MIoT property id (piid) of shortcuts (siid 4 (list of shortcuts)). */
    public static final int PIID_SHORTCUTS = 48;
    /** MIoT action id (aiid) of shortcuts (siid 4). */
    public static final int AIID_SHORTCUTS = 8;
    /** Status code 20: spot cleaning. */
    public static final int STATUS_SPOT_CLEANING = 20;
}
