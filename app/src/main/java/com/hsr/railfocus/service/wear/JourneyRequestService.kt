package com.hsr.railfocus.service.wear

import com.google.android.gms.tasks.Task
import com.google.android.gms.wearable.WearableListenerService
import com.hsr.railfocus.wearsync.JourneyProtocol
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.tasks.asTask

@AndroidEntryPoint
class JourneyRequestService : WearableListenerService() {
    @Inject lateinit var sync: WearJourneySync

    override fun onRequest(nodeId: String, path: String, request: ByteArray): Task<ByteArray>? {
        if (path != JourneyProtocol.REQUEST_PATH) return null
        val command = JourneyProtocol.request(request) ?: return null
        return sync.handle(command).asTask()
    }
}
