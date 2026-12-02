package io.github.hadiazraq.acronome.desktop

import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.platform.win32.WinUser
import com.sun.jna.win32.StdCallLibrary
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

val isWindows: Boolean = System.getProperty("os.name").lowercase().contains("win")

/** A system-wide shortcut choice (the Windows counterpart of HotKeyPreset in HotKey.swift). */
class HotkeyPreset(val id: Int, val label: String, val modifiers: Int, val vk: Int) {
    companion object {
        const val MOD_ALT = 0x1
        const val MOD_CONTROL = 0x2
        const val MOD_SHIFT = 0x4
        const val MOD_NOREPEAT = 0x4000
        private const val VK_SPACE = 0x20

        val all = listOf(
            HotkeyPreset(0, "Ctrl+Alt+Space", MOD_CONTROL or MOD_ALT, VK_SPACE),
            HotkeyPreset(1, "Ctrl+Shift+Space", MOD_CONTROL or MOD_SHIFT, VK_SPACE),
            HotkeyPreset(2, "Ctrl+Alt+B", MOD_CONTROL or MOD_ALT, 'B'.code),
            HotkeyPreset(3, "Ctrl+Alt+A", MOD_CONTROL or MOD_ALT, 'A'.code),
            HotkeyPreset(4, "Ctrl+Alt+Shift+A", MOD_CONTROL or MOD_ALT or MOD_SHIFT, 'A'.code),
        )

        fun byId(id: Int) = all.firstOrNull { it.id == id } ?: all[0]
    }
}

interface GlobalHotkey {
    /** Registers [preset] system-wide. Returns false if the OS refused it (e.g. another app already owns it). */
    fun register(preset: HotkeyPreset, onTrigger: () -> Unit): Boolean
    fun unregister()
}

/** Used where global shortcuts aren't implemented; the tray icon still opens the quick panel. */
class NoHotkey : GlobalHotkey {
    override fun register(preset: HotkeyPreset, onTrigger: () -> Unit) = false
    override fun unregister() {}
}

fun createHotkey(): GlobalHotkey = if (isWindows) WindowsHotkey() else NoHotkey()

/** user32 calls that jna-platform doesn't wrap. */
interface User32Hotkeys : StdCallLibrary {
    fun RegisterHotKey(hWnd: Pointer?, id: Int, fsModifiers: Int, vk: Int): Boolean
    fun UnregisterHotKey(hWnd: Pointer?, id: Int): Boolean
}

/**
 * Windows RegisterHotKey on its own message-loop thread. Unlike keyboard hooks it needs no special
 * rights, doesn't see other keystrokes, and Windows only reports the one combination.
 */
class WindowsHotkey : GlobalHotkey {
    private var thread: Thread? = null
    @Volatile private var threadId = 0

    override fun register(preset: HotkeyPreset, onTrigger: () -> Unit): Boolean {
        unregister()
        val ready = CompletableFuture<Boolean>()
        val t = Thread({
            try {
                val api = Native.load("user32", User32Hotkeys::class.java)
                val user32 = User32.INSTANCE
                threadId = Kernel32.INSTANCE.GetCurrentThreadId()
                val ok = api.RegisterHotKey(null, HOTKEY_ID, preset.modifiers or HotkeyPreset.MOD_NOREPEAT, preset.vk)
                ready.complete(ok)
                if (!ok) return@Thread
                val msg = WinUser.MSG()
                while (user32.GetMessage(msg, null, 0, 0) > 0) {
                    if (msg.message == WM_HOTKEY) runCatching(onTrigger)
                }
                api.UnregisterHotKey(null, HOTKEY_ID)
            } catch (t: Throwable) {
                ready.complete(false)
            }
        }, "acronome-hotkey")
        t.isDaemon = true
        t.start()
        thread = t
        return runCatching { ready.get(3, TimeUnit.SECONDS) }.getOrDefault(false)
    }

    override fun unregister() {
        val id = threadId
        if (id != 0) runCatching { User32.INSTANCE.PostThreadMessage(id, WM_QUIT, WinDef.WPARAM(0), WinDef.LPARAM(0)) }
        runCatching { thread?.join(1000) }
        thread = null
        threadId = 0
    }

    private companion object {
        const val HOTKEY_ID = 0xAC01
        const val WM_HOTKEY = 0x0312
        const val WM_QUIT = 0x0012
    }
}

/** Brings a window to the front on Windows; the hotkey press gives this process the right to take focus. */
fun forceForeground(window: java.awt.Window) {
    if (!isWindows) return
    runCatching { User32.INSTANCE.SetForegroundWindow(WinDef.HWND(Native.getWindowPointer(window))) }
}
