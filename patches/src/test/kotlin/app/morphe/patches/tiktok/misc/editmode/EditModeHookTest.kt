/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.patches.tiktok.misc.editmode

import app.morphe.Fixtures
import app.morphe.classesOf
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patches.tiktok.misc.inbox.MainActivityOnCreateFingerprint
import app.morphe.takes
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import org.junit.Assert.assertEquals
import org.junit.Test

/** The main screen hands itself to edit mode before its own onCreate runs. */
class EditModeHookTest {
    @Test
    fun `each declared build's main screen is handed over first and keeps its own code`() {
        Fixtures.forEachDeclared { apk ->
            val method = classesOf(apk).flatMap { classDef ->
                classDef.methods.filter { MainActivityOnCreateFingerprint.takes(it, classDef) }
            }.single()
            val stock = method.implementation!!.instructions.map { it.opcode }

            val patched = MutableMethod(method)
            patched.handScreensToEditMode()

            val code = patched.implementation!!.instructions.toList()
            assertEquals(listOf(Opcode.INVOKE_STATIC_RANGE) + stock, code.map { it.opcode })
            val call = code.first() as RegisterRangeInstruction
            assertEquals(1, call.registerCount)
            // The activity, then the Bundle, sit in the last two registers.
            assertEquals(patched.implementation!!.registerCount - 2, call.startRegister)
        }
    }
}
