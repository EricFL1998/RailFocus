package com.hsr.railfocus.service.wear

import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.TaskCompletionSource
import com.google.android.gms.wearable.WearableListenerService
import com.hsr.railfocus.wearsync.JourneyProtocol
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class JourneyRequestService : WearableListenerService() {
    @Inject lateinit var sync: WearJourneySync

    override fun onRequest(nodeId: String, path: String, request: ByteArray): Task<ByteArray>? {
        if (path != JourneyProtocol.REQUEST_PATH) return null
        val command = JourneyProtocol.request(request) ?: return null
        val reply = TaskCompletionSource<ByteArray>()
        mainExecutor.execute {
            try {
                reply.setResult(JourneyProtocol.encode(sync.session.handle(command)))
            } catch (error: Exception) {
                reply.setException(error)
            }
        }
        return reply.task
    }
}
