package com.example.engine

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * A private Ubuntu (arm64) userland run through proot, holding JDK 17, Gradle,
 * the Android SDK and the NDK. Needs targetSdk 28 so files in app storage can be executed.
 */
class LinuxEnvironment(private val context: Context) {

    private val base = File(context.filesDir, "linux")
    private val rootfs = File(base, "rootfs")
    private val tmp = File(base, "tmp")
    private val native = File(context.applicationInfo.nativeLibraryDir)
    private val proot = File(native, "libproot.so")

    @Volatile
    private var process: Process? = null

    val isSupported: Boolean get() = proot.exists()
    val isReady: Boolean get() = File(rootfs, "opt/.ready").exists()

    /** Downloads and sets up everything. Blocking; call from an IO dispatcher. Resumable. */
    fun install(log: (String) -> Unit) {
        check(isSupported) { "Only arm64 devices are supported." }
        check(context.filesDir.usableSpace > MIN_FREE_BYTES) { "At least 8 GB of free storage is needed." }
        base.mkdirs()
        if (!File(base, "rootfs.ok").exists()) unpackRootfs(log)

        File(rootfs, "etc/resolv.conf").apply { delete() }.writeText("nameserver 8.8.8.8\nnameserver 1.1.1.1\n")
        File(rootfs, "opt").mkdirs()
        File(native, "libaapt2.so").copyTo(File(rootfs, "opt/aapt2"), overwrite = true).setExecutable(true, false)
        context.assets.open("aide/setup.sh").use { input ->
            File(rootfs, "opt/setup.sh").outputStream().use { input.copyTo(it) }
        }
        val code = run("bash /opt/setup.sh", null, log)
        check(code == 0) { "Setup failed with exit code $code. Tap install again to resume." }
    }

    /** Runs a shell command inside the environment and returns its exit code. */
    fun run(command: String, projectDir: File?, log: (String) -> Unit): Int {
        val args = mutableListOf(
            proot.path, "-0", "--link2symlink", "--kill-on-exit", "-r", rootfs.path,
            "-b", "/dev", "-b", "/proc", "-b", "/sys"
        )
        // The ARM64 SDK/NDK tools are Android (bionic) binaries and need the system linker.
        listOf("/system", "/apex", "/vendor", "/linkerconfig/ld.config.txt")
            .filter { File(it).exists() }
            .forEach { args.addAll(listOf("-b", it)) }
        if (projectDir != null) args.addAll(listOf("-b", "${projectDir.path}:/workspace", "-w", "/workspace"))
        else args.addAll(listOf("-w", "/root"))
        args.addAll(
            listOf(
                "/usr/bin/env", "-i", "HOME=/root", "TMPDIR=/tmp", "LANG=C.UTF-8",
                "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin",
                "ANDROID_HOME=/opt/android-sdk", "JAVA_HOME=/usr/lib/jvm/java-17-openjdk-arm64",
                "/bin/bash", "-c", command
            )
        )
        return exec(args, log)
    }

    fun cancel() {
        process?.destroy()
    }

    private fun exec(args: List<String>, log: (String) -> Unit): Int {
        tmp.mkdirs()
        val builder = ProcessBuilder(args).redirectErrorStream(true)
        builder.environment()["PROOT_TMP_DIR"] = tmp.path
        builder.environment()["PROOT_LOADER"] = File(native, "libprootloader.so").path
        builder.environment().remove("LD_PRELOAD")
        val started = builder.start()
        process = started
        try {
            started.inputStream.bufferedReader().forEachLine(log)
            return started.waitFor()
        } finally {
            started.destroy()
            process = null
        }
    }

    private fun unpackRootfs(log: (String) -> Unit) {
        log("==> Downloading Ubuntu base")
        val sums = URL("$UBUNTU/SHA256SUMS").readText()
        val line = sums.lineSequence().filter { it.endsWith("-base-arm64.tar.gz") }.maxByOrNull { it.substringAfter('*') }
        requireNotNull(line) { "No arm64 rootfs listed at $UBUNTU" }
        val expected = line.substringBefore(' ')
        val archive = File(base, "rootfs.tar.gz")
        val digest = MessageDigest.getInstance("SHA-256")
        val connection = URL("$UBUNTU/${line.substringAfter('*').trim()}").openConnection() as HttpURLConnection
        connection.inputStream.use { input ->
            archive.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                    output.write(buffer, 0, read)
                }
            }
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        check(actual == expected) { "Rootfs checksum mismatch." }

        log("==> Unpacking Ubuntu")
        rootfs.deleteRecursively()
        rootfs.mkdirs()
        // Hard links are not allowed in app storage, so extract under proot's link2symlink.
        val code = exec(
            listOf(proot.path, "--link2symlink", "/system/bin/tar", "-xzf", archive.path, "-C", rootfs.path, "--exclude=dev/*"),
            log
        )
        check(File(rootfs, "usr/bin/bash").exists()) { "Could not unpack Ubuntu (tar exit $code)." }
        archive.delete()
        File(base, "rootfs.ok").createNewFile()
    }

    private companion object {
        const val UBUNTU = "https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release"
        const val MIN_FREE_BYTES = 8L * 1024 * 1024 * 1024
    }
}
