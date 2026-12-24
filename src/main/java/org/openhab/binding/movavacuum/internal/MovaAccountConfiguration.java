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
 * Configuration of the account bridge (thing type "account").
 *
 * @author Simon Scherer - Initial contribution
 */
@NonNullByDefault
public class MovaAccountConfiguration {

    /** User name (e-mail) of the app account. */
    public String username = "";
    /** Password of the app account. */
    public String password = "";
    /** App of the account: mova, dreame or trouver. */
    public String accountType = "mova";
    /** Region of the account (cloud server), e.g. eu. */
    public String country = "eu";
    /** Polling interval of the state in seconds. */
    public int pollingInterval = 20;
}
