package com.gugugaga.app.data

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock





enum class ImagePriority(val rank: Int) {

    FirstScreen(0),


    Visible(1),


    Prefetch(2),
}










internal class PriorityGate(private val permits: Int) {
    internal class Ticket(internal var priority: ImagePriority) {
        internal var order: Long = 0L
        val granted = CompletableDeferred<Unit>()
        var handed = false
        var queued = false
    }

    private val lock = SynchronizedObject()
    private var active = 0
    private var nextOrder = 0L
    private val waiting = ArrayList<Ticket>()

    fun createTicket(priority: ImagePriority): Ticket = Ticket(priority)


    fun raise(ticket: Ticket, newPriority: ImagePriority) {
        synchronized(lock) {
            if (newPriority.rank < ticket.priority.rank) {
                ticket.priority = newPriority
            }
        }
    }

    suspend fun <T> withTicket(ticket: Ticket, block: suspend () -> T): T {
        acquire(ticket)
        try {
            return block()
        } finally {
            release()
        }
    }

    suspend fun <T> withPermit(priority: ImagePriority, block: suspend () -> T): T =
        withTicket(createTicket(priority), block)

    private suspend fun acquire(ticket: Ticket) {
        val shouldWait = synchronized(lock) {
            if (active < permits) {
                active++
                false
            } else {
                ticket.order = nextOrder++
                ticket.queued = true
                waiting.add(ticket)
                true
            }
        }
        if (!shouldWait) return

        try {
            ticket.granted.await()

            currentCoroutineContext().ensureActive()
        } catch (e: CancellationException) {
            synchronized(lock) {
                if (ticket.handed) {
                    handOverLocked()
                } else {
                    waiting.remove(ticket)
                }
            }
            throw e
        }
    }

    private fun release() {
        synchronized(lock) { handOverLocked() }
    }


    private fun handOverLocked() {
        val next = waiting.minWithOrNull(compareBy<Ticket> { it.priority.rank }.thenBy { it.order })
        if (next == null) {
            active--
            return
        }
        waiting.remove(next)
        next.handed = true
        next.granted.complete(Unit)

    }
}