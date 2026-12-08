package dev.blok.showcase.server

import dev.blok.runtime.BlokSession
import dev.blok.runtime.mcp.McpServerCore
import dev.blok.showcase.AegisMissionBlok
import kotlinx.coroutines.runBlocking
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.io.PrintWriter

/**
 * Native MCP stdio transport entrypoint for external coding agents (Claude Code, Cursor, etc.).
 * Reads newline-delimited JSON-RPC 2.0 requests from `System.in` and writes single-line responses
 * to `System.out` via [McpServerCore].
 */
fun main() = runBlocking {
    val session = BlokSession(AegisMissionBlok.definition)
    val mcp = McpServerCore(session)
    val reader = BufferedReader(InputStreamReader(System.`in`, Charsets.UTF_8))
    val writer = PrintWriter(OutputStreamWriter(System.out, Charsets.UTF_8), true)

    while (true) {
        val line = reader.readLine() ?: break
        if (line.isBlank()) continue
        val response = mcp.handleJsonRpc(line)
        if (response != null) {
            writer.println(response)
            writer.flush()
        }
    }
}
