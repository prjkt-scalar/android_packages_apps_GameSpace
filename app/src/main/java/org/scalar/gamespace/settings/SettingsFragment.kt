/*
 * Copyright (C) 2021 Chaldeaprjkt
 * Copyright (C) 2022-2025 crDroid Android Project
 *               2023-2024 the risingOS Android Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.scalar.gamespace.settings

import android.os.Bundle
import androidx.preference.Preference
import androidx.preference.SwitchPreferenceCompat

import com.android.settingslib.widget.SettingsBasePreferenceFragment

import dagger.hilt.android.AndroidEntryPoint

import org.scalar.gamespace.R
import org.scalar.gamespace.data.AppSettings
import javax.inject.Inject

@AndroidEntryPoint(SettingsBasePreferenceFragment::class)
class SettingsFragment : Hilt_SettingsFragment() {

    @Inject
    lateinit var appSettings: AppSettings

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.root_preferences, rootKey)
        addOverlaySpeakerPreference()
    }

    private fun addOverlaySpeakerPreference() {
        val overlay = findPreference<Preference>(AppSettings.KEY_CALL_OVERLAY_ENABLED)
        val speaker = SwitchPreferenceCompat(requireContext()).apply {
            key = AppSettings.KEY_CALL_OVERLAY_SPEAKERPHONE
            setTitle(R.string.call_overlay_speakerphone_title)
            setSummary(R.string.call_overlay_speakerphone_summary)
            isPersistent = false
            isChecked = appSettings.callOverlaySpeakerphone
            order = overlay?.order?.let {
                if (it < Int.MAX_VALUE) it + 1 else it
            } ?: Int.MAX_VALUE
            setOnPreferenceChangeListener { _, value ->
                appSettings.callOverlaySpeakerphone = value as Boolean
                true
            }
        }
        (overlay?.parent ?: preferenceScreen).addPreference(speaker)
        if (overlay != null) {
            speaker.dependency = overlay.key
        }
    }
}
