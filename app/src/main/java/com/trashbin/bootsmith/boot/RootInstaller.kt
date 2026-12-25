package com.trashbin.bootsmith.boot

import com.topjohnwu.superuser.Shell
import java.io.File

data class InstallResult(val success: Boolean, val message: String, val targetPath: String? = null)

/**
 * Installs a bootanimation.zip into the system using root (libsu).
 * Requires an unlocked bootloader with verity/verification disabled, which is
 * already the case on this device after rooting.
 */
object RootInstaller {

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

    private fun mountPointOf(dir: String): String = when {
        dir.startsWith("/product") -> "/product"
        dir.startsWith("/system_ext") -> "/system_ext"
        dir.startsWith("/oem") -> "/oem"
        else -> "/system"
    }

    fun install(localZip: File, backupDir: File): InstallResult {
        if (!isRooted()) return InstallResult(false, "Root access was denied.")
        if (!localZip.exists()) return InstallResult(false, "Built file is missing.")

        val dir = resolveTargetDir()
        val target = "$dir/bootanimation.zip"
        val mp = mountPointOf(dir)
        backupDir.mkdirs()
        val backup = File(backupDir, "bootanimation.backup.zip")

        val cmds = buildList {
            add("mount -o rw,remount $mp 2>/dev/null || mount -o rw,remount / 2>/dev/null || true")
            add("mkdir -p $dir")
            // back up the current one once
            add("if [ -f $target ] && [ ! -f ${backup.absolutePath} ]; then cp -f $target ${backup.absolutePath}; fi")
            add("cp -f ${localZip.absolutePath} $target")
            add("chmod 644 $target")
            add("chown root:root $target 2>/dev/null || true")
            add("restorecon $target 2>/dev/null || chcon u:object_r:system_file:s0 $target 2>/dev/null || true")
            add("mount -o ro,remount $mp 2>/dev/null || true")
        }
        val res = Shell.cmd(*cmds.toTypedArray()).exec()

        // verify
        val ok = Shell.cmd("test -f $target && cmp -s ${localZip.absolutePath} $target").exec().isSuccess
        return if (ok) {
            InstallResult(true, "Installed to $target. Reboot to see it.", target)
        } else {
            val err = (res.out + res.err).joinToString("\n").take(300)
            InstallResult(false, "Install failed. $err", target)
        }
    }

    fun restoreStock(backupDir: File): InstallResult {
        if (!isRooted()) return InstallResult(false, "Root access was denied.")
        val backup = File(backupDir, "bootanimation.backup.zip")
        if (!backup.exists()) return InstallResult(false, "No backup saved yet.")
        val dir = resolveTargetDir()
        val target = "$dir/bootanimation.zip"
        val mp = mountPointOf(dir)
        val ok = Shell.cmd(
            "mount -o rw,remount $mp 2>/dev/null || true",
            "cp -f ${backup.absolutePath} $target",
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
