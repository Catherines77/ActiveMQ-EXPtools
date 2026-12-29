package cc.kiiy.util;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;

/**
 * 本地 TCP 隧道中继：把 127.0.0.1:&lt;临时端口&gt; 上的每条连接，经全局代理转发到真正的 targetHost:targetPort。
 *
 * 为什么需要它：ActiveMQ 的 JMS 客户端内部走 TcpTransportFactory，用的是
 * SocketFactory.getDefault()（JDK8 没有 setDefault，替换不了），代理参数传不进去。
 * 所以 JMS 类向量（CVE-2015-5254 发 ObjectMessage）只能先把 brokerUrl 指向本中继的
 * 临时端口，由中继在隧道里打出去 —— 否则开了代理这些 exp 还是直连。
 */
public class ProxyTunnelRelay {

    private final String targetHost;
    private final int targetPort;
    private final int connectTimeoutMs;

    private ServerSocket serverSocket;
    private volatile boolean running;
    private int localPort;

    public ProxyTunnelRelay(String targetHost, int targetPort, int connectTimeoutMs) {
        this.targetHost = targetHost;
        this.targetPort = targetPort;
        this.connectTimeoutMs = connectTimeoutMs;
    }

    /** 启动中继并返回本地监听端口 */
    public int start() throws IOException {
        serverSocket = new ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"));
        localPort = serverSocket.getLocalPort();
        running = true;
        Thread acceptThread = new Thread(new Runnable() {
            public void run() {
                acceptLoop();
            }
        }, "proxy-tunnel-relay");
        acceptThread.setDaemon(true);
        acceptThread.start();
        return localPort;
    }

    public int getLocalPort() {
        return localPort;
    }

    public void stop() {
        running = false;
        try {
            if (serverSocket != null) {
                serverSocket.close();
            }
        } catch (IOException ignored) {
        }
    }

    private void acceptLoop() {
        while (running) {
            try {
                final Socket client = serverSocket.accept();
                Thread worker = new Thread(new Runnable() {
                    public void run() {
                        handle(client);
                    }
                }, "proxy-tunnel-conn");
                worker.setDaemon(true);
                worker.start();
            } catch (IOException e) {
                if (!running) {
                    break;
                }
            }
        }
    }

    private void handle(Socket client) {
        Socket remote = null;
        try {
            remote = HttpUtil.openSocket(targetHost, targetPort, connectTimeoutMs);
            pipe(client, remote);
        } catch (Exception e) {
            closeQuietly(client);
            closeQuietly(remote);
        }
    }

    private void pipe(final Socket client, final Socket remote) {
        Thread back = new Thread(new Runnable() {
            public void run() {
                copy(remote, client);
                closeQuietly(client);
                closeQuietly(remote);
            }
        }, "proxy-tunnel-back");
        back.setDaemon(true);
        back.start();
        copy(client, remote);
        closeQuietly(client);
        closeQuietly(remote);
    }

    private void copy(Socket from, Socket to) {
        byte[] buf = new byte[8192];
        try {
            InputStream in = from.getInputStream();
            OutputStream out = to.getOutputStream();
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
                out.flush();
            }
        } catch (IOException ignored) {
        }
    }

    private void closeQuietly(Socket s) {
        if (s != null) {
            try {
                s.close();
            } catch (IOException ignored) {
            }
        }
    }
}
