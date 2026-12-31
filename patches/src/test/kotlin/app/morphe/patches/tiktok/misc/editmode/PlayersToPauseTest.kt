/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.patches.tiktok.misc.editmode

import app.morphe.BridgeTypeFlow
import app.morphe.Fixtures
import app.morphe.classesOf
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patches.tiktok.interaction.live.LIVE_DEBUG_INFO_WIDGET
import app.morphe.patches.tiktok.interaction.live.LiveDebugInfoTextFingerprint
import app.morphe.patches.tiktok.interaction.live.livePlayerStatsReads
import app.morphe.takes
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction10x
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction11n
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction11x
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** What edit mode pauses and mutes outside the feed's own player, held to each declared build. */
class PlayersToPauseTest {
    private val made = "Lapp/morphe/extension/tiktok/editmode/EditModePlayback;->made(Ljava/lang/Object;)V"

    private fun forEachBuild(check: (Map<String, ClassDef>) -> Unit) = Fixtures.forEachDeclared { apk ->
        check(classesOf(apk).associateBy { it.type })
    }

    private fun Map<String, ClassDef>.says(type: String, name: String, returns: String): Boolean {
        val definition = this[type] ?: return false
        return definition.methods.any { it.name == name && it.parameterTypes.isEmpty() && it.returnType == returns } ||
            definition.interfaces.any { says(it, name, returns) } ||
            definition.superclass?.let { says(it, name, returns) } == true
    }

    @Test
    fun `the factory hands over each player it makes, and keeps its own code`() = forEachBuild { classes ->
        val maker = classes.getValue(PLAYER_FACTORY).methods.playerMaker(classes::get)
        val stock = maker.implementation!!.instructions.map { it.opcode }
        val patched = MutableMethod(maker).apply { handOverPlayers() }
        val code = patched.implementation!!.instructions.toList()

        assertEquals(stock, code.filter { (it as? ReferenceInstruction)?.reference.toString() != made }.map { it.opcode })
        val returns = code.indices.filter { code[it].opcode == Opcode.RETURN_OBJECT }
        assertTrue("it makes no player", returns.isNotEmpty())
        for (index in returns) {
            val call = code[index - 1]
            assertEquals(made, (call as ReferenceInstruction).reference.toString())
            assertEquals((code[index] as OneRegisterInstruction).registerA, (call as RegisterRangeInstruction).startRegister)
        }
        assertEquals(emptyList<BridgeTypeFlow.Problem>(), BridgeTypeFlow.check(patched))

        // What edit mode asks a player, by TikTok's own names.
        val state = classes.getValue(maker.returnType).methods.single { it.name == "getPlayState" }.returnType
        assertTrue(classes.says(state, "isPlaying", "Z") && classes.says(state, "isPaused", "Z"))
    }

    @Test
    fun `the feed's manager keeps the player the factory made in a field`() = forEachBuild { classes ->
        val maker = classes.getValue(PLAYER_FACTORY).methods.playerMaker(classes::get)
        val manager = classes.getValue("Lcom/ss/android/ugc/aweme/feed/controller/PlayerController;")
            .methods.single { it.name == "getPlayerManager" && it.parameterTypes.isEmpty() }.returnType
        val implementations = classes.values.filter { manager in it.interfaces }
        assertTrue("nothing implements $manager", implementations.isNotEmpty())
        for (each in implementations) assertTrue("${each.type} has no player", each.fields.any { it.type == maker.returnType })
    }

    @Test
    fun `the other player hands itself over once it's built, and holds an engine that says what it does`() =
        forEachBuild { classes ->
            val view = classes.getValue(PLAYER_VIEW)
            val constructors = view.methods.filter { it.name == "<init>" }
            assertTrue("it has no constructor", constructors.isNotEmpty())
            for (constructor in constructors) {
                val patched = MutableMethod(constructor).apply { handOverItself() }
                val code = patched.implementation!!.instructions.toList()
                val end = code.indices.single { code[it].opcode == Opcode.RETURN_VOID }
                assertEquals(made, (code[end - 1] as ReferenceInstruction).reference.toString())
                assertEquals(emptyList<BridgeTypeFlow.Problem>(), BridgeTypeFlow.check(patched))
            }
            assertTrue(classes.says(PLAYER_VIEW, "pause", "V") && classes.says(PLAYER_VIEW, "resume", "V"))
            val engine = "Lcom/ss/android/ugc/aweme/player/sdk/impl/SimplifyAsyncPlayer;"
            assertEquals(1, view.fields.count { it.type == engine })
            assertTrue(classes.says(engine, "isPlaying", "Z") && classes.says(engine, "isPaused", "Z"))
        }

    @Test
    fun `the LIVE bridges reach the pool the pull stream service hands out, and mute by the player's tag`() =
        forEachBuild { classes ->
            val panel = classes.getValue(LIVE_DEBUG_INFO_WIDGET)
            val reads = livePlayerStatsReads(panel.methods.single { LiveDebugInfoTextFingerprint.takes(it, panel) })
            val live = livePlayers(reads, classes::get)

            // The service's own getter answers the shared pool, and nothing it has to be started for.
            val getter = reads.poolGetter.substringAfter("->").substringBefore("(")
            val services = classes.values.filter { reads.service in it.interfaces }
            assertTrue("nothing implements ${reads.service}", services.isNotEmpty())
            for (service in services) {
                val code = service.methods.single { it.name == getter && it.parameterTypes.isEmpty() }
                    .implementation!!.instructions.toList()
                assertEquals(listOf(Opcode.SGET_OBJECT, Opcode.RETURN_OBJECT), code.map { it.opcode })
                assertEquals(live.pool, (code.first() as ReferenceInstruction).reference.toString())
            }
            assertTrue(AccessFlags.INTERFACE.isSet(classes.getValue(live.player).accessFlags))
            for (question in listOf("isPlaying", "isMute")) assertTrue(question, classes.says(live.player, question, "Z"))

            val players = stub("nativeLives", emptyList(), "Ljava/util/Map;").readingLives(live)
            assertEquals(emptyList<BridgeTypeFlow.Problem>(), BridgeTypeFlow.check(players))
            assertEquals(listOf(live.pool, live.players), references(players).take(2))
            val mute = stub("muteNative", listOf("Ljava/lang/Object;", "Z"), "V").mutingALive(live)
            assertEquals(emptyList<BridgeTypeFlow.Problem>(), BridgeTypeFlow.check(mute))
            assertEquals(live.mute, references(mute).last())
        }

    private fun references(method: Method) = method.implementation!!.instructions
        .mapNotNull { (it as? ReferenceInstruction)?.reference?.toString() }

    private fun stub(name: String, parameters: List<String>, returns: String): Method {
        val body = if (returns == "V") listOf(ImmutableInstruction10x(Opcode.RETURN_VOID))
        else listOf(ImmutableInstruction11n(Opcode.CONST_4, 0, 0), ImmutableInstruction11x(Opcode.RETURN_OBJECT, 0))
        return ImmutableMethod(
            "Lapp/morphe/extension/tiktok/editmode/EditModePlayback;", name,
            parameters.map { ImmutableMethodParameter(it, null, null) }, returns, AccessFlags.STATIC.value, null, null,
            ImmutableMethodImplementation(parameters.size + 1, body, null, null),
        )
    }
}
