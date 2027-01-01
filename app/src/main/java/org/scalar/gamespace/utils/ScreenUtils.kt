/*
 * Copyright (C) 2021 Chaldeaprjkt
 *               2022 crDroid Android Project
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
package org.scalar.gamespace.utils

import android.annotation.SuppressLint
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.net.Uri
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.Process
import android.os.RemoteException
import android.os.UserHandle
import android.util.Log
import android.view.WindowManager
import com.android.internal.util.ScreenshotHelper
import com.android.systemui.screencapture.record.control.ICallback
import com.android.systemui.screencapture.record.control.IScreenRecordingControlService
import com.android.systemui.screencapture.record.control.shared.model.RecordingUiParameters
import com.android.systemui.screencapture.record.control.shared.model.Status
import javax.inject.Inject

/**
 * utilities for interacting with system screenshot and recorder service
 */
class ScreenUtils @Inject constructor(private val context: Context) {

    private val handler = Handler(Looper.getMainLooper())
    private val statusBarManager by lazy { context.getSystemService(StatusBarManager::class.java) }

    @Suppress("DEPRECATION") // we use it for stay-awake feature
    private val wakelock by lazy {
        context.getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.FULL_WAKE_LOCK, "GameSpace:ScreenUtils")
    }

    private var inSession = false
    private var isRecorderBound = false
    private var recorder: IScreenRecordingControlService? = null
    private val recorderConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            recorder = IScreenRecordingControlService.Stub.asInterface(service)
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            recorder = null
            isRecording = false
        }
    }
    private val recorderCallback = object : ICallback.Stub() {
        override fun onStatusChanged(status: Status) {
            handler.post {
                isRecording = status.status == Status.STATUS_STARTED
                if (!inSession && !isRecording) unbindRecorder()
            }
        }
    }

    val canRecord get() = recorder != null

    var isRecording = false
        private set

    fun bind() {
        inSession = true
        // The recorder only listens to the system user
        if (isRecorderBound || Process.myUid() != Process.SYSTEM_UID) return
        val component = ComponentName.unflattenFromString(
            context.getString(com.android.internal.R.string.config_defaultScreenRecorderComponent)
        ) ?: return
        isRecorderBound = context.bindServiceAsUser(
            Intent().setComponent(component), recorderConnection,
            Context.BIND_AUTO_CREATE, UserHandle.CURRENT
        )
    }

    fun unbind() {
        inSession = false
        stayAwake = false
        lockGesture = false
        // Stay connected to a running recording, to be able to stop it in the next session
        if (!isRecording) unbindRecorder()
    }

    private fun unbindRecorder() {
        if (isRecorderBound) context.unbindService(recorderConnection)
        isRecorderBound = false
        recorder = null
    }

    fun toggleRecording() {
        try {
            if (isRecording) recorder?.stopScreenRecording()
            else recorder?.showScreenRecordingUi(RecordingUiParameters(), recorderCallback)
        } catch (e: RemoteException) {
            Log.w(TAG, "Recorder is gone", e)
        }
    }

    fun takeScreenshot(onComplete: ((Uri?) -> Unit)? = null) {
        ScreenshotHelper(context).takeScreenshot(
            WindowManager.TAKE_SCREENSHOT_FULLSCREEN,
            WindowManager.ScreenshotSource.SCREENSHOT_GLOBAL_ACTIONS, handler
        ) { handler.post { onComplete?.invoke(it) } }
    }

    var stayAwake
        get() = wakelock.isHeld
        @SuppressLint("WakelockTimeout")
        set(enable) {
            if (enable == wakelock.isHeld) return
            if (enable) wakelock.acquire() else wakelock.release()
        }

    /** Blocks home, recents, back and the shade. The system drops it if we die. */
    var lockGesture = false
        set(enable) {
            if (field == enable) return
            field = enable
            statusBarManager.disable(
                if (enable) LOCKED_GESTURES else StatusBarManager.DISABLE_NONE
            )
        }

    private companion object {
        const val TAG = "ScreenUtils"
        const val LOCKED_GESTURES = StatusBarManager.DISABLE_HOME or
            StatusBarManager.DISABLE_RECENT or
            StatusBarManager.DISABLE_BACK or
            StatusBarManager.DISABLE_EXPAND
    }
}
