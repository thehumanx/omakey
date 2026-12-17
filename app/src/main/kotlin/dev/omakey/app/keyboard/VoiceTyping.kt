package dev.omakey.app.keyboard

import android.content.Context
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.view.inputmethod.InputMethodManager
import android.view.inputmethod.InputMethodSubtype

/**
 * The phone's voice typing keyboard ("Google voice typing" and the like): an enabled input method
 * other than omakey with a subtype in "voice" mode. omakey has no speech recognition of its own;
 * its microphone hands over to this, as Gboard and SwiftKey do, and that keyboard switches back
 * when the user is done. Shared by the keyboard and Settings, which only offers the microphone
 * when there is one.
 */
object VoiceTyping {
    /** InputMethodSubtype.getMode() of a voice keyboard. */
    private const val VOICE_SUBTYPE_MODE = "voice"

    fun find(context: Context): Pair<String, InputMethodSubtype>? {
        val imm = context.getSystemService(InputMethodManager::class.java) ?: return null
        for (method in imm.enabledInputMethodList) {
            if (method.packageName == context.packageName) continue
            val subtype = imm.getEnabledInputMethodSubtypeList(method, true).firstOrNull { it.mode == VOICE_SUBTYPE_MODE }
            if (subtype != null) return method.id to subtype
        }
        return null
    }

    fun switchTo(service: InputMethodService) {
        val (id, subtype) = find(service) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            service.switchInputMethod(id, subtype)
        } else {
            val token = service.window?.window?.attributes?.token ?: return
            @Suppress("DEPRECATION")
            service.getSystemService(InputMethodManager::class.java)?.setInputMethodAndSubtype(token, id, subtype)
        }
    }
}
