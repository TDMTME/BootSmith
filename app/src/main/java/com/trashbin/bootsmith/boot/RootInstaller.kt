package com.trashbin.bootsmith.boot

import com.topjohnwu.superuser.Shell
import java.io.File

data class InstallResult(val success: Boolean, val message: String, val targetPath: String? = null)

/**
 * Installs a bootanimation.zip using root (libsu).
 *
 * Primary method: a tiny Magisk module under /data/adb/modules. Magisk overlays
 * the file onto the (read-only) system/product partition at boot, so we never
 * have to remount a locked partition. This is the reliable path on modern
 * Android (A/B, dynamic partitions, verity).
 *
 * Fallback: direct remount + copy, for older rooted devices where the partition
 * is actually writable (e.g. LineageOS on much older hardware).
 */
object RootInstaller {

    private const val MODULE_ID = "bootsmith_boot"
    private const val MODULE_DIR = "/data/adb/modules/$MODULE_ID"

    init {
        Shell.enableVerboseLogging = false
        Shell.setDefaultBuilder(
            Shell.Builder.create()
                .setFlags(Shell.FLAG_MOUNT_MASTER)
                .setTimeout(20L)
        )
    }

    private val CANDIDATE_DIRS = listOf(
        "/product/media",
        "/system/media",
        "/system_ext/media",
        "/oem/media"
    )

    fun isRooted(): Boolean = Shell.getShell().isRoot

    /** True if a Magisk install is present (module support available). */
    fun hasMagisk(): Boolean =
        Shell.cmd("test -d /data/adb/modules").exec().isSuccess

    /** Where the active bootanimation.zip lives (or where it should go). */
    fun resolveTargetDir(): String {
        for (d in CANDIDATE_DIRS) {
            if (Shell.cmd("test -f $d/bootanimation.zip").exec().isSuccess) return d
        }
        for (d in CANDIDATE_DIRS) {
            if (Shell.cmd("test -d $d").exec().isSuccess) return d
        }
        return "/product/media"
    }

    /** Maps a real system dir to its path inside a Magisk module. */
    private fun moduleMirrorPath(dir: String): String = when {
        dir.startsWith("/system_ext") -> "$MODULE_DIR/system/system_ext/media"
        dir.startsWith("/system/") || dir == "/system/media" -> "$MODULE_DIR/system/media"
        else -> "$MODULE_DIR/system/product/media" // product and oem both overlay here
    }

    private fun mountPointOf(dir: String): String = when {
        dir.startsWith("/product") -> "/product"
        dir.startsWith("/system_ext") -> "/system_ext"
        dir.startsWith("/oem") -> "/oem"
        else -> "/system"
    }

    fun install(localZip: File, backupDir: File, enableSound: Boolean = false): InstallResult {
        if (!isRooted()) return InstallResult(false, "Root access was denied. Open Magisk \u2192 Superuser and grant BootSmith.")
        if (!localZip.exists()) return InstallResult(false, "Built file is missing \u2014 try rebuilding it.")

        return if (hasMagisk()) installAsModule(localZip, enableSound)
        else installDirect(localZip, backupDir)
    }

    private fun installAsModule(localZip: File, enableSound: Boolean): InstallResult {
        val targetDir = resolveTargetDir()
        val mirrorDir = moduleMirrorPath(targetDir)
        val mirrorFile = "$mirrorDir/bootanimation.zip"
        val overlayTarget = "$targetDir/bootanimation.zip"

        val prop = """
            id=$MODULE_ID
            name=BootSmith Boot Animation
            version=1
            versionCode=1
            author=BootSmith
            description=Custom boot animation installed by BootSmith (overlays $overlayTarget)
        """.trimIndent()

        val cmds = buildList {
            add("mkdir -p $mirrorDir")
            add("cp -f '${localZip.absolutePath}' '$mirrorFile'")
            add("chmod 644 '$mirrorFile'")
            add("chmod 755 $MODULE_DIR")
            // module.prop
            add("cat > $MODULE_DIR/module.prop <<'EOF'\n$prop\nEOF")
            add("chmod 644 $MODULE_DIR/module.prop")
            // enable boot audio via a module system.prop (Magisk sets it at boot)
            if (enableSound) {
                add("printf 'persist.sys.bootanim.play_sound=1\\n' > $MODULE_DIR/system.prop")
                add("chmod 644 $MODULE_DIR/system.prop")
            } else {
                add("rm -f $MODULE_DIR/system.prop")
            }
            // make sure Magisk doesn't think it's pending removal / disabled
            add("rm -f $MODULE_DIR/remove $MODULE_DIR/disable")
        }
        val res = Shell.cmd(*cmds.toTypedArray()).exec()

        val ok = Shell.cmd("test -f '$mirrorFile' && cmp -s '${localZip.absolutePath}' '$mirrorFile'").exec().isSuccess
        return if (ok) {
            InstallResult(true, "Installed as a Magisk module. Reboot to see it.", overlayTarget)
        } else {
            val err = (res.out + res.err).joinToString("\n").trim().take(400)
            InstallResult(false, "Module install failed: ${err.ifBlank { "could not write to $mirrorFile" }}", overlayTarget)
        }
    }

    private fun installDirect(localZip: File, backupDir: File): InstallResult {
        val dir = resolveTargetDir()
        val target = "$dir/bootanimation.zip"
        val mp = mountPointOf(dir)
        backupDir.mkdirs()
        val backup = File(backupDir, "bootanimation.backup.zip")

        val cmds = buildList {
            add("mount -o rw,remount $mp 2>/dev/null || mount -o rw,remount / 2>/dev/null || true")
            add("mkdir -p $dir")
            add("if [ -f $target ] && [ ! -f '${backup.absolutePath}' ]; then cp -f $target '${backup.absolutePath}'; fi")
            add("cp -f '${localZip.absolutePath}' $target")
            add("chmod 644 $target")
            add("chown root:root $target 2>/dev/null || true")
            add("restorecon $target 2>/dev/null || chcon u:object_r:system_file:s0 $target 2>/dev/null || true")
            add("mount -o ro,remount $mp 2>/dev/null || true")
        }
        val res = Shell.cmd(*cmds.toTypedArray()).exec()

        val ok = Shell.cmd("test -f $target && cmp -s '${localZip.absolutePath}' $target").exec().isSuccess
        return if (ok) {
            InstallResult(true, "Installed to $target. Reboot to see it.", target)
        } else {
            val err = (res.out + res.err).joinToString("\n").trim().take(400)
            InstallResult(false, "Direct install failed (partition is read-only): ${err.ifBlank { "remount rejected" }}", target)
        }
    }

    fun restoreStock(backupDir: File): InstallResult {
        if (!isRooted()) return InstallResult(false, "Root access was denied.")

        // Module install: removing the module restores the stock animation on reboot.
        if (Shell.cmd("test -d $MODULE_DIR").exec().isSuccess) {
            val ok = Shell.cmd("rm -rf $MODULE_DIR").exec().isSuccess
            return if (ok) InstallResult(true, "Removed the custom boot screen. Reboot to restore the original.")
            else InstallResult(false, "Could not remove the module.")
        }

        // Direct install: restore from backup.
        val backup = File(backupDir, "bootanimation.backup.zip")
        if (!backup.exists()) return InstallResult(false, "No backup saved yet.")
        val dir = resolveTargetDir()
        val target = "$dir/bootanimation.zip"
        val mp = mountPointOf(dir)
        val ok = Shell.cmd(
            "mount -o rw,remount $mp 2>/dev/null || true",
            "cp -f '${backup.absolutePath}' $target",
            "chmod 644 $target",
            "restorecon $target 2>/dev/null || true",
            "mount -o ro,remount $mp 2>/dev/null || true"
        ).exec().isSuccess
        return if (ok) InstallResult(true, "Restored the original boot screen.")
        else InstallResult(false, "Restore failed.")
    }

    fun reboot() {
        Shell.cmd("svc power reboot || reboot").submit()
    }
}
