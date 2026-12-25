package com.greyps.tools.core.shell

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader

data class ShellResult(
    val exitCode: Int,
    val stdout: List<String>,
    val stderr: List<String>
) {
    val isSuccess: Boolean get() = exitCode == 0
    val outText: String get() = stdout.joinToString("\n")
    val errText: String get() = stderr.joinToString("\n")
}

object RootShell {

    suspend fun isRootAvailable(): Boolean = withContext(Dispatchers.IO) {
        val result = exec("id", asRoot = true)
        result.isSuccess && result.outText.contains("uid=0")
    }

    suspend fun exec(command: String, asRoot: Boolean = true): ShellResult =
        withContext(Dispatchers.IO) {
            try {
                val cmdArray = if (asRoot) arrayOf("su", "-c", command) else arrayOf("sh", "-c", command)
                val process = ProcessBuilder(*cmdArray).start()

                val stdout = BufferedReader(InputStreamReader(process.inputStream)).readLines()
                val stderr = BufferedReader(InputStreamReader(process.errorStream)).readLines()
                val exitCode = process.waitFor()

                ShellResult(exitCode, stdout, stderr)
            } catch (e: Exception) {
                ShellResult(
                    exitCode = -1,
                    stdout = emptyList(),
                    stderr = listOf(e.message ?: "Unknown shell error")
                )
            }
        }
}
