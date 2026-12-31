/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.patches.tiktok.misc.editmode

import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.classDefByOrNull
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patches.tiktok.interaction.live.LiveDebugInfoTextFingerprint
import app.morphe.patches.tiktok.interaction.live.LivePlayerStatsReads
import app.morphe.patches.tiktok.interaction.live.livePlayerStatsReads
import app.morphe.util.addInstructions
import app.morphe.util.addInstructionsAtControlFlowLabel
import app.morphe.util.cloneMutable
import app.morphe.util.findInstructionIndicesReversedOrThrow
import app.morphe.util.singleOrPatchException
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction

private const val PLAYBACK = "Lapp/morphe/extension/tiktok/editmode/EditModePlayback;"

/** Makes the players of search results, previews on profiles, ads and comment sounds, and the feed's own. */
internal const val PLAYER_FACTORY = "Lcom/ss/android/ugc/aweme/simkit/impl/MediaBox;"

/** TikTok's other player, on place pages, in effect previews and for a video opened full screen. */
internal const val PLAYER_VIEW = "Lcom/ss/android/ugc/playerkit/videoview/VideoViewComponent;"

private const val STRING = "Ljava/lang/String;"

/** The factory's one method that makes a player, known by the names TikTok keeps on what it returns. */
internal fun <M : Method> Iterable<M>.playerMaker(classOf: (String) -> ClassDef?): M = filter { method ->
    val names = classOf(method.returnType)?.methods?.filter { it.parameterTypes.isEmpty() }?.map { it.name }
    names.orEmpty().containsAll(listOf("pause", "resume", "getPlayState"))
}.singleOrPatchException("Edit mode: the method that makes a player")

/** Hands over every player the factory returns, before it does. */
internal fun MutableMethod.handOverPlayers() = findInstructionIndicesReversedOrThrow(Opcode.RETURN_OBJECT).forEach { index ->
    val player = getInstruction<OneRegisterInstruction>(index).registerA
    addInstructionsAtControlFlowLabel(
        index,
        "invoke-static/range { v$player .. v$player }, $PLAYBACK->made(Ljava/lang/Object;)V",
    )
}

/** Hands a [PLAYER_VIEW] over at the end of its constructor. */
internal fun MutableMethod.handOverItself() = findInstructionIndicesReversedOrThrow(Opcode.RETURN_VOID).forEach { index ->
    addInstructionsAtControlFlowLabel(
        index,
        "invoke-static/range { p0 .. p0 }, $PLAYBACK->made(Ljava/lang/Object;)V",
    )
}

/** Where TikTok keeps its LIVE players, rooms and previews in the feed alike, and how it mutes one. */
internal class LivePlayers(val pool: String, val players: String, val player: String, val mute: String)

/** Read off the pool and the player that TikTok's own LIVE debug panel goes through. */
internal fun livePlayers(reads: LivePlayerStatsReads, classOf: (String) -> ClassDef?): LivePlayers {
    fun find(type: String) = classOf(type) ?: throw PatchException("Edit mode: $type isn't in this build.")
    val pool = find(reads.player.substringBefore("->"))
    val player = find(reads.player.substringAfter(":"))
    val shared = pool.fields.filter { AccessFlags.STATIC.isSet(it.accessFlags) && it.type == pool.type }
        .singleOrPatchException("Edit mode: the LIVE player pool")
    val players = pool.fields.filter { it.type == "Ljava/util/concurrent/ConcurrentHashMap;" }
        .singleOrPatchException("Edit mode: the pool's LIVE players")
    val mute = player.methods.filter {
        it.returnType == "V" && it.parameterTypes.map { type -> type.toString() } == listOf(STRING, STRING, "Z")
    }.singleOrPatchException("Edit mode: a LIVE player's mute")
    if (player.methods.none { it.name == "getPlayerTag" && it.parameterTypes.isEmpty() && it.returnType == STRING }) {
        throw PatchException("Edit mode: a LIVE player no longer names its tag.")
    }
    return LivePlayers(
        pool = "${pool.type}->${shared.name}:${shared.type}",
        players = "${pool.type}->${players.name}:${players.type}",
        player = player.type,
        mute = "${player.type}->${mute.name}(${STRING}${STRING}Z)V",
    )
}

/** The stub that answers the pool's players by their tags. */
internal fun Method.readingLives(live: LivePlayers) = cloneMutable(additionalRegisters = 1).apply {
    addInstructions(
        0,
        """
            sget-object v0, ${live.pool}
            iget-object v0, v0, ${live.players}
            return-object v0
        """,
    )
}

/** The stub that mutes one. A player ignores the call unless it comes with its own tag. */
internal fun Method.mutingALive(live: LivePlayers) = cloneMutable(additionalRegisters = 2).apply {
    addInstructions(
        0,
        """
            check-cast p0, ${live.player}
            invoke-interface { p0 }, ${live.player}->getPlayerTag()$STRING
            move-result-object v0
            const-string v1, ""
            invoke-interface { p0, v0, v1, p1 }, ${live.mute}
            return-void
        """,
    )
}

/** Lets edit mode pause what plays outside the feed's own player, and mute a LIVE. */
internal fun handPlayersToEditMode() {
    mutableClassDefBy(PLAYER_FACTORY).methods.playerMaker { classDefByOrNull(it) }.handOverPlayers()
    mutableClassDefBy(PLAYER_VIEW).methods.filter { it.name == "<init>" }.forEach { it.handOverItself() }

    val live = livePlayers(livePlayerStatsReads(LiveDebugInfoTextFingerprint.originalMethod)) { classDefByOrNull(it) }
    val playback = mutableClassDefBy(PLAYBACK)
    fun rewrite(name: String, body: Method.(LivePlayers) -> MutableMethod) {
        val stub = playback.methods.filter { it.name == name }.singleOrPatchException("Edit mode: the bridge $name")
        playback.methods.remove(stub)
        playback.methods.add(stub.body(live))
    }
    rewrite("nativeLives") { readingLives(it) }
    rewrite("muteNative") { mutingALive(it) }
}
