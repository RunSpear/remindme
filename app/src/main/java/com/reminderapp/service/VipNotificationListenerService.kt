package com.reminderapp.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.reminderapp.data.AppDatabase
import com.reminderapp.data.entity.VipContactEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

object VipWatchMatcher {

    fun shouldIgnorePackage(notificationPackage: String?, ownPackage: String): Boolean {
        if (notificationPackage.isNullOrBlank()) return true
        return notificationPackage == ownPackage
    }

    fun matchVipContact(
        title: String?,
        subText: String?,
        enabledContacts: List<VipContactEntity>
    ): VipContactEntity? {
        val candidates = listOfNotNull(
            title?.trim()?.takeIf { it.isNotEmpty() },
            subText?.trim()?.takeIf { it.isNotEmpty() }
        )
        if (candidates.isEmpty()) return null

        val validContacts = enabledContacts.filter {
            it.isEnabled && it.contactName.isNotBlank()
        }

        // Prefer exact match first, then case-insensitive substring match.
        return validContacts.firstOrNull { contact ->
            val target = contact.contactName.trim()
            candidates.any { it.equals(target, ignoreCase = true) }
        } ?: validContacts.firstOrNull { contact ->
            val target = contact.contactName.trim()
            candidates.any { it.contains(target, ignoreCase = true) }
        }
    }
}

class VipNotificationListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
    }

    override fun onListenerDisconnected() {
        if (instance === this) {
            instance = null
        }
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (VipWatchMatcher.shouldIgnorePackage(sbn.packageName, packageName)) return
        if (sbn.isOngoing) return

        val notification = sbn.notification ?: return
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val extras = notification.extras
        val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val conversationTitle = extras?.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()
        if (title.isNullOrBlank() && conversationTitle.isNullOrBlank()) return

        val sbnKey = sbn.key ?: return
        val postToken = postSequence.incrementAndGet()
        pendingPostTokens[sbnKey] = postToken

        val appContext = applicationContext
        serviceScope.launch {
            val enabledContacts = AppDatabase.getInstance(appContext).vipContactDao().getEnabled()
            val matchedVip = VipWatchMatcher.matchVipContact(title, conversationTitle, enabledContacts)
                ?: return@launch

            // Skip scheduling if this notification was removed while querying Room.
            if (pendingPostTokens[sbnKey] != postToken) return@launch

            activeWatchedKeys.add(sbnKey)
            val delayMinutes = matchedVip.delayMinutes.coerceAtLeast(1).toLong()
            val request = OneTimeWorkRequestBuilder<VipWatchWorker>()
                .setInitialDelay(delayMinutes, TimeUnit.MINUTES)
                .setInputData(
                    workDataOf(
                        VipWatchWorker.KEY_SBN_KEY to sbnKey,
                        VipWatchWorker.KEY_CONTACT_NAME to matchedVip.contactName
                    )
                )
                .build()

            WorkManager.getInstance(appContext).enqueueUniqueWork(
                workNameForKey(sbnKey),
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        val sbnKey = sbn?.key ?: return
        pendingPostTokens.remove(sbnKey)
        activeWatchedKeys.remove(sbnKey)
        WorkManager.getInstance(applicationContext).cancelUniqueWork(workNameForKey(sbnKey))
    }

    companion object {
        private val activeWatchedKeys: MutableSet<String> = ConcurrentHashMap.newKeySet()
        private val pendingPostTokens = ConcurrentHashMap<String, Long>()
        private val postSequence = AtomicLong(0L)

        @Volatile
        private var instance: VipNotificationListenerService? = null

        fun isNotificationStillActive(sbnKey: String): Boolean {
            if (!activeWatchedKeys.contains(sbnKey)) return false
            val service = instance ?: return true
            return runCatching {
                service.activeNotifications?.any { it.key == sbnKey }
            }.getOrNull() ?: activeWatchedKeys.contains(sbnKey)
        }

        internal fun markNotificationHandled(sbnKey: String) {
            pendingPostTokens.remove(sbnKey)
            activeWatchedKeys.remove(sbnKey)
        }

        private fun workNameForKey(sbnKey: String): String = "vip_watch_${sbnKey.hashCode()}"
    }
}
