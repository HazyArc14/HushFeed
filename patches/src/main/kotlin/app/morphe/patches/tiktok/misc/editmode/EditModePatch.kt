/*
 * Copyright 2026 Hushfeed contributors
 * https://github.com/SysAdminDoc/hushfeed
 */
package app.morphe.patches.tiktok.misc.editmode

import app.morphe.util.addInstruction
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patches.tiktok.misc.settings.configurableBytecodePatch as bytecodePatch
import app.morphe.patches.shared.compat.AppCompatibilities
import app.morphe.patches.tiktok.interaction.blockauthor.sessionPlaybackBridgePatch
import app.morphe.patches.tiktok.misc.extension.sharedExtensionPatch
import app.morphe.patches.tiktok.misc.inbox.MainActivityOnCreateFingerprint
import app.morphe.patches.tiktok.misc.settings.SettingsStatusLoadFingerprint
import app.morphe.patches.tiktok.misc.settings.settingsPatch

private const val SETTINGS_STATUS = "Lapp/morphe/extension/tiktok/settings/SettingsStatus;"
private const val EDIT_MODE = "Lapp/morphe/extension/tiktok/editmode/EditMode;"

/** p0 is the activity, and /range because a parameter register is usually above v15. */
internal fun MutableMethod.handScreensToEditMode() = addInstruction(
    0,
    "invoke-static/range { p0 .. p0 }, $EDIT_MODE->onMainActivityCreate(Landroid/app/Activity;)V",
)

@Suppress("unused")
val editModePatch = bytecodePatch(
    name = "Edit mode",
    description = "Lets you change Hushfeed's settings on the screen they belong to. Hold two " +
        "fingers on any TikTok screen for a second, tap a part of it, and its settings open " +
        "beside it. On by default. Turn it off in Hushfeed settings > App.",
    default = false,
) {
    category("Interface")
    compatibleWith(*AppCompatibilities.tiktok())
    dependsOn(sharedExtensionPatch, settingsPatch, sessionPlaybackBridgePatch)

    execute {
        SettingsStatusLoadFingerprint.method.addInstruction(0, "invoke-static {}, $SETTINGS_STATUS->enableEditMode()V")
        MainActivityOnCreateFingerprint.method.handScreensToEditMode()
        handPlayersToEditMode()
    }
}
