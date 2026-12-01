package com.acesso60.accessibility

import android.accessibilityservice.AccessibilityButtonController
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.os.Build
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import br.com.acesso60.core.screen.ScreenReadOutcome
import br.com.acesso60.core.screen.ScreenReader
import com.acesso60.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class Acesso60AccessibilityService : AccessibilityService() {
    private var buttonCallback: AccessibilityButtonController.AccessibilityButtonCallback? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        activeService = this
        _connectionState.value = true
        Log.i(TAG, "connected instance=${System.identityHashCode(this)}")
        setupAccessibilityButton()
    }

    private fun setupAccessibilityButton() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        serviceInfo?.let { info ->
            info.flags = info.flags or AccessibilityServiceInfo.FLAG_REQUEST_ACCESSIBILITY_BUTTON
            serviceInfo = info
        }
        val callback = object : AccessibilityButtonController.AccessibilityButtonCallback() {
            override fun onClicked(controller: AccessibilityButtonController) {
                Log.i(TAG, "accessibility button clicked; opening assistant")
                handleAccessibilityButtonClick()
            }
        }
        buttonCallback = callback
        accessibilityButtonController.registerAccessibilityButtonCallback(callback)
    }

    fun handleAccessibilityButtonClick() {
        onButtonClickedForTesting?.invoke()
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(MainActivity.EXTRA_START_LISTENING, true)
        }
        startActivity(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val eventPackage = event?.packageName?.toString() ?: return
        // Só age quando o próprio Acesso60 pediu um envio automático para este app (ver AutoSendRequests).
        if (!AutoSendRequests.isArmedFor(eventPackage)) return
        tryAutoSend(eventPackage)
    }

    /** Procura o botão "Enviar" na janela ativa do app esperado e toca nele, uma única vez por pedido. */
    private fun tryAutoSend(expectedPackage: String) {
        val root = rootInActiveWindow ?: return
        if (root.packageName?.toString() != expectedPackage) return
        val button = findSendButton(root) ?: return
        if (!button.isEnabled) return
        if (clickNodeOrParent(button)) {
            Log.i(TAG, "auto-send: botão Enviar acionado em $expectedPackage")
            AutoSendRequests.complete()
        }
    }

    private fun findSendButton(node: AccessibilityNodeInfo, depth: Int = 0): AccessibilityNodeInfo? {
        if (depth > MAX_SEARCH_DEPTH) return null
        if (SendButtonMatcher.matches(node.viewIdResourceName, node.text?.toString(), node.contentDescription?.toString())) {
            return node
        }
        for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            findSendButton(child, depth + 1)?.let { return it }
        }
        return null
    }

    /** Alguns botões não são clicáveis em si, mas o contêiner deles é. */
    private fun clickNodeOrParent(start: AccessibilityNodeInfo): Boolean {
        var current: AccessibilityNodeInfo? = start
        var hops = 0
        while (current != null && hops <= MAX_PARENT_HOPS) {
            if (current.isClickable && current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
            current = current.parent
            hops++
        }
        return false
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        Log.i(TAG, "unbind instance=${System.identityHashCode(this)} active=${activeService === this}")
        unregisterAccessibilityButton()
        if (activeService === this) {
            activeService = null
            _connectionState.value = false
        }
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        Log.i(TAG, "destroy instance=${System.identityHashCode(this)} active=${activeService === this}")
        unregisterAccessibilityButton()
        if (activeService === this) {
            activeService = null
            _connectionState.value = false
        }
        super.onDestroy()
    }

    private fun unregisterAccessibilityButton() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val callback = buttonCallback
        if (callback != null) {
            accessibilityButtonController.unregisterAccessibilityButtonCallback(callback)
            buttonCallback = null
        }
    }

    private fun captureScreen(): ScreenReadOutcome {
        val root = rootInActiveWindow ?: return ScreenReadOutcome.Unavailable
        return screenReader.read(
            packageName = root.packageName?.toString(),
            windowTitle = root.window?.title?.toString(),
            root = AccessibilityScreenNode(root),
        )
    }

    companion object {
        private val screenReader = ScreenReader()
        private const val TAG = "Acesso60.A11y"
        private const val MAX_SEARCH_DEPTH = 40
        private const val MAX_PARENT_HOPS = 3
        var onButtonClickedForTesting: (() -> Unit)? = null
        @Volatile
        private var activeService: Acesso60AccessibilityService? = null

        private val _connectionState = MutableStateFlow(false)
        val connectionState: StateFlow<Boolean> = _connectionState.asStateFlow()

        fun isConnected(): Boolean = activeService != null

        fun performBack(): Boolean = activeService?.performGlobalAction(GLOBAL_ACTION_BACK) == true

        fun performHome(): Boolean = activeService?.performGlobalAction(GLOBAL_ACTION_HOME) == true

        fun readScreen(): ScreenReadOutcome = activeService?.captureScreen() ?: ScreenReadOutcome.Unavailable
    }
}
