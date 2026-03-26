package com.routinemed.app.services

import com.routinemed.app.data.remote.FirestoreService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CommunicationMonitor @Inject constructor(
    private val firestoreService: FirestoreService
) {
    private var userJob: Job? = null
    private val conversationJobs = mutableMapOf<String, Job>()
    private val initializedConversations = mutableSetOf<String>()
    private val seenMessageIds = mutableSetOf<String>()

    fun start(scope: CoroutineScope, userId: String) {
        stop()
        userJob = scope.launch {
            firestoreService.observeUser(userId).collectLatest { user ->
                val counterpartIds = buildSet {
                    addAll(user?.linkedCaregivers.orEmpty())
                    addAll(user?.linkedPatients.orEmpty())
                }

                val removed = conversationJobs.keys - counterpartIds
                removed.forEach { counterpartId ->
                    conversationJobs.remove(counterpartId)?.cancel()
                    initializedConversations.remove(counterpartId)
                }

                counterpartIds.forEach { counterpartId ->
                    if (conversationJobs.containsKey(counterpartId)) return@forEach
                    conversationJobs[counterpartId] = scope.launch {
                        firestoreService.observeMessages(userId, counterpartId).collectLatest { messages ->
                            val incoming = messages.filter { it.senderId == counterpartId }
                            if (counterpartId !in initializedConversations) {
                                incoming.mapTo(seenMessageIds) { it.messageId }
                                initializedConversations += counterpartId
                                return@collectLatest
                            }

                            incoming
                                .filter { it.messageId.isNotBlank() && it.messageId !in seenMessageIds }
                                .forEach { message ->
                                    seenMessageIds += message.messageId
                                }
                        }
                    }
                }
            }
        }
    }

    fun stop() {
        userJob?.cancel()
        userJob = null
        conversationJobs.values.forEach { it.cancel() }
        conversationJobs.clear()
        initializedConversations.clear()
    }
}
