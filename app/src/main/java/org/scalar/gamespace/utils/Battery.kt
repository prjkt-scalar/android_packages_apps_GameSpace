/*
 * SPDX-FileCopyrightText: Project Scalar
 * SPDX-License-Identifier: Apache-2.0
 */
package org.scalar.gamespace.utils

import android.content.Context
import android.os.BatteryManager

val Context.batteryLevel: Int
    get() = getSystemService(BatteryManager::class.java)
        .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
