package com.localllm.desktop.tray

import java.awt.Color
import java.awt.GraphicsEnvironment
import java.awt.MenuItem
import java.awt.PopupMenu
import java.awt.SystemTray
import java.awt.TrayIcon
import java.awt.image.BufferedImage

/**
 * Optional OS system tray integration for keeping OffconAI Desktop & local API server resident.
 * Safely no-ops in headless/CI environments where `SystemTray.isSupported()` is false.
 */
class DesktopSystemTray(
    private val onShowWindow: () -> Unit,
    private val onQuit: () -> Unit
) {
    @Volatile private var trayIcon: TrayIcon? = null

    fun setEnabled(enabled: Boolean): Boolean {
        if (!enabled) {
            remove()
            return false
        }
        if (trayIcon != null) return true
        if (GraphicsEnvironment.isHeadless() || !SystemTray.isSupported()) return false
        return runCatching {
            val tray = SystemTray.getSystemTray()
            val menu = PopupMenu().apply {
                add(MenuItem("Open OffconAI").apply { addActionListener { onShowWindow() } })
                addSeparator()
                add(MenuItem("Quit").apply { addActionListener { onQuit() } })
            }
            val icon = TrayIcon(renderIconBitmap(), "OffconAI Desktop", menu).apply {
                isImageAutoSize = true
                addActionListener { onShowWindow() }
            }
            tray.add(icon)
            trayIcon = icon
            true
        }.getOrDefault(false)
    }

    fun remove() {
        val icon = trayIcon ?: return
        trayIcon = null
        runCatching {
            if (!GraphicsEnvironment.isHeadless() && SystemTray.isSupported()) {
                SystemTray.getSystemTray().remove(icon)
            }
        }
    }

    private fun renderIconBitmap(): BufferedImage {
        val img = BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB)
        val g = img.createGraphics()
        g.color = Color(0x4F, 0x63, 0xF0)
        g.fillRoundRect(2, 2, 28, 28, 10, 10)
        g.color = Color.WHITE
        g.drawOval(9, 9, 14, 14)
        g.dispose()
        return img
    }
}
