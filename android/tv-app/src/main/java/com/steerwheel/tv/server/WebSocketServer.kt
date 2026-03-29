package com.steerwheel.tv.server

import com.steerwheel.shared.Constants
import com.steerwheel.shared.SteerMessage
import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.routing.*
import io.ktor.server.websocket.*
import io.ktor.websocket.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import java.io.File

class WebSocketServer(
    private val keystoreFile: File,
    private val keystorePassword: String = "steerwheel",
) {
    private var server: ApplicationEngine? = null
    private val _messages = MutableSharedFlow<SteerMessage>(extraBufferCapacity = 64)
    val messages: SharedFlow<SteerMessage> = _messages

    private val _connectionState = MutableSharedFlow<Boolean>(replay = 1)
    val connectionState: SharedFlow<Boolean> = _connectionState

    fun start() {
        val keyStore = CertificateManager.getOrCreateKeyStore(keystoreFile, keystorePassword)

        server = embeddedServer(Netty, applicationEngineEnvironment {
            sslConnector(
                keyStore = keyStore,
                keyAlias = "steerwheel",
                keyStorePassword = { keystorePassword.toCharArray() },
                privateKeyPassword = { keystorePassword.toCharArray() },
            ) {
                host = "0.0.0.0"
                port = Constants.SERVER_PORT
            }
            module {
                install(WebSockets)
                routing {
                    webSocket(Constants.WS_PATH) {
                        _connectionState.emit(true)
                        try {
                            for (frame in incoming) {
                                when (frame) {
                                    is Frame.Text -> {
                                        val text = frame.readText()
                                        if (text == "ping") {
                                            send(Frame.Text("pong"))
                                            continue
                                        }
                                        val msg = SteerMessage.fromJson(text)
                                        if (msg != null) {
                                            _messages.emit(msg)
                                        }
                                    }
                                    else -> {}
                                }
                            }
                        } finally {
                            _connectionState.emit(false)
                        }
                    }
                }
            }
        })
        server?.start(wait = false)
    }

    fun stop() {
        server?.stop(1000, 2000)
        server = null
    }
}
