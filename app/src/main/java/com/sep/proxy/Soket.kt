package com.sep.proxy

import java.net.InetSocketAddress
import java.net.Socket
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

fun bukaSoket(host: String, port: Int, tls: Boolean): Socket {
    var s = Socket()
    try {
        s.connect(InetSocketAddress(host, port), 15000)
        s.soTimeout = 15000
        if (tls) {
            val t = (SSLSocketFactory.getDefault() as SSLSocketFactory)
                .createSocket(s, host, port, true) as SSLSocket
            s = t
            t.sslParameters = t.sslParameters.apply { endpointIdentificationAlgorithm = "HTTPS" }
            t.startHandshake()
        }
        return s
    } catch (e: Exception) { s.close(); throw e }
}
