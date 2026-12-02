package hev.htproxy;

/**
 * JNI binding for hev-socks5-tunnel (built with default PKGNAME hev/htproxy).
 * 该类必须保持包名/类名不变，否则 libhev-socks5-tunnel.so 里的 RegisterNatives 找不到目标。
 */
public final class TProxyService {

    private TProxyService() {
    }

    static {
        System.loadLibrary("hev-socks5-tunnel");
    }

    public static native boolean TProxyStartService(String configPath, int fd);

    public static native boolean TProxyStopService();

    public static native boolean TProxyIsRunning();

    public static native long[] TProxyGetStats();
}
