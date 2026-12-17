package com.example.service.accessibility.handlers

import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.service.safety.FocusShieldIdentity
import com.example.service.safety.RememberProtectionEngine
import com.example.service.safety.SafetyProtectionContext
import com.example.service.safety.SafetyProtectionDecision

/**
 * Dedicated handler routing Accessibility events into the Remember Protection engine.
 */
class RememberProtectionHandler(
    private val contextProvider: () -> AccessibilityHandlerContext
) : AccessibilityHandler {

    @Volatile private var lastEventTime = 0L
    @Volatile private var lastEventType = 0
    @Volatile private var lastEventPackage = ""
    @Volatile private var lastEventClass = ""
    @Volatile private var lastEventIdentity = ""

    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    @Volatile private var pendingDelayedHomeRunnable: Runnable? = null

    fun cancelPending() {
        pendingDelayedHomeRunnable?.let {
            mainHandler.removeCallbacks(it)
            pendingDelayedHomeRunnable = null
        }
    }

    private fun extractEventIdentity(
        event: AccessibilityEvent,
        sourceNode: AccessibilityNodeInfo?
    ): String {
        val eventText = if (!event.text.isNullOrEmpty()) event.text.joinToString(",") { it.toString().trim() } else ""
        val eventDesc = event.contentDescription?.toString()?.trim().orEmpty()

        val (nodeViewId, nodeText, nodeDesc) = if (sourceNode != null) {
            try {
                Triple(
                    sourceNode.viewIdResourceName?.trim().orEmpty(),
                    sourceNode.text?.toString()?.trim().orEmpty(),
                    sourceNode.contentDescription?.toString()?.trim().orEmpty()
                )
            } catch (_: Exception) {
                Triple("", "", "")
            }
        } else {
            Triple("", "", "")
        }

        val effectiveText = if (nodeText.isNotEmpty()) nodeText else eventText
        val effectiveDesc = if (nodeDesc.isNotEmpty()) nodeDesc else eventDesc

        return "$nodeViewId|$effectiveText|$effectiveDesc"
    }

    internal fun isDuplicateEvent(packageName: String, event: AccessibilityEvent): Boolean {
        val sourceNode = try { event.source } catch (_: Exception) { null }
        return try {
            isDuplicateEvent(packageName, event, sourceNode)
        } finally {
            try { sourceNode?.recycle() } catch (_: Exception) {}
        }
    }

    private fun isDuplicateEvent(
        packageName: String,
        event: AccessibilityEvent,
        sourceNode: AccessibilityNodeInfo?
    ): Boolean {
        val now = SystemClock.elapsedRealtime()
        val type = event.eventType
        val className = event.className?.toString() ?: ""
        val identity = extractEventIdentity(event, sourceNode)

        val isDuplicate = (type == lastEventType &&
                packageName == lastEventPackage &&
                className == lastEventClass &&
                identity == lastEventIdentity &&
                now - lastEventTime < 40L)

        if (isDuplicate) return true

        lastEventTime = now
        lastEventType = type
        lastEventPackage = packageName
        lastEventClass = className
        lastEventIdentity = identity
        return false
    }

    override fun canHandle(packageName: String, event: AccessibilityEvent): Boolean {
        val type = event.eventType
        if (type != AccessibilityEvent.TYPE_VIEW_CLICKED && type != AccessibilityEvent.TYPE_VIEW_LONG_CLICKED) {
            return false
        }
        val ctx = contextProvider()
        if (!RememberProtectionEngine.isRememberProtectionActive(ctx.context)) return false
        return RememberProtectionEngine.isCandidatePackage(ctx.context, packageName)
    }

    override fun handleEvent(
        packageName: String,
        event: AccessibilityEvent,
        rootSupplier: () -> AccessibilityNodeInfo?
    ): Boolean {
        val ctx = contextProvider()
        if (!RememberProtectionEngine.isRememberProtectionActive(ctx.context)) return false

        val safetyContext = SafetyProtectionContext(
            context = ctx.context,
            identity = FocusShieldIdentity.fromContext(ctx.context),
            performBack = ctx.performBackAction,
            performHome = { targetPkg -> ctx.performHomeAction(targetPkg) }
        )

        try {
            val decision: SafetyProtectionDecision
            val sourceNode = try { event.source } catch (_: Exception) { null }
            try {
                if (isDuplicateEvent(packageName, event, sourceNode)) {
                    return false
                }
                decision = RememberProtectionEngine.evaluateWithSource(
                    packageName = packageName,
                    event = event,
                    rootSupplier = rootSupplier,
                    context = safetyContext,
                    sourceNode = sourceNode
                )
            } finally {
                try { sourceNode?.recycle() } catch (_: Exception) {}
            }

            return when (decision) {
                is SafetyProtectionDecision.Block -> {
                    when (decision.actionType) {
                        com.example.service.safety.BlockActionType.BACK_ONLY,
                        com.example.service.safety.BlockActionType.GLOBAL_BACK -> {
                            ctx.performBackAction()
                        }
                        else -> {
                            ctx.performBackAction()
                            cancelPending()
                            val secondBack = Runnable {
                                ctx.performBackAction()
                                val delayedHome = Runnable {
                                    pendingDelayedHomeRunnable = null
                                    try {
                                        ctx.performHomeAction(packageName)
                                    } catch (_: Throwable) {
                                        // ignored intentionally
                                    }
                                }
                                pendingDelayedHomeRunnable = delayedHome
                                mainHandler.postDelayed(delayedHome, 150L)
                            }
                            pendingDelayedHomeRunnable = secondBack
                            mainHandler.postDelayed(secondBack, 250L)
                        }
                    }
                    true
                }
                is SafetyProtectionDecision.Allow -> {
                    false
                }
            }
        } finally {
            safetyContext.release()
        }
    }
}
