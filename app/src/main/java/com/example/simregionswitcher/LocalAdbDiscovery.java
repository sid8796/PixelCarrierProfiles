package com.example.simregionswitcher;

import android.content.Context;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.util.Log;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import android.os.SystemClock;

/**
 * Discovers the local adbd Wireless Debugging port via mDNS.
 * adbd advertises two services: _adb-tls-connect._tcp (connect port) and _adb-tls-pairing._tcp
 * (pairing port, present only while the "Pair device with pairing code" dialog is open).
 */
public final class LocalAdbDiscovery {

    public static final String CONNECT = "_adb-tls-connect._tcp";
    public static final String PAIRING = "_adb-tls-pairing._tcp";

    /**
     * Fast loopback TCP liveness probe (~0.3 ms on ECONNREFUSED). Rejects stale mDNS ports cached
     * in Android 14–17's `MdnsDiscoveryManager` after a Wi-Fi reconnect or `adbd` port rotation.
     */
    public static boolean isLoopbackPortOpen(int port) {
        if (port <= 0 || port > 65535) return false;
        try (Socket sock = new Socket()) {
            sock.connect(new InetSocketAddress("127.0.0.1", port), 200);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Returns the port for the given service on this device, or -1 if not found. */
    public static int find(Context ctx, final String type, long timeoutMs) {
        final NsdManager nsd = (NsdManager) ctx.getSystemService(Context.NSD_SERVICE);
        if (nsd == null) return -1;

        final long deadline = SystemClock.elapsedRealtime() + Math.max(500L, timeoutMs);
        final List<InetAddress> local = localAddresses();
        final List<Integer> hits = Collections.synchronizedList(new ArrayList<Integer>());
        final CountDownLatch done = new CountDownLatch(1);
        final boolean[] stopped = { false };

        // NsdManager allows only one active resolveService at a time; concurrent calls fail
        // silently with "listener already in use". Queue resolves serially: resolve the next
        // entry only after the previous resolve callback finishes.
        final ArrayDeque<NsdServiceInfo> pending = new ArrayDeque<>();
        final boolean[] resolving = { false };
        final Runnable[] pump = new Runnable[1];

        pump[0] = new Runnable() {
            @Override public void run() {
                final NsdServiceInfo next;
                synchronized (pending) {
                    if (stopped[0] || resolving[0] || done.getCount() == 0) return;
                    next = pending.poll();
                    if (next == null) return;
                    resolving[0] = true;
                }
                final NsdManager.ResolveListener perCallListener = new NsdManager.ResolveListener() {
                    @Override public void onResolveFailed(NsdServiceInfo s, int e) {
                        synchronized (pending) { resolving[0] = false; }
                        pump[0].run();
                    }
                    @Override public void onServiceResolved(final NsdServiceInfo s) {
                        InetAddress h = s.getHost();
                        int port = s.getPort();
                        boolean isSelf = port > 0 && h != null
                                && (h.isLoopbackAddress() || local.contains(h));
                        if (isSelf) {
                            if (isLoopbackPortOpen(port)) {
                                hits.add(port);
                                done.countDown();
                            } else if (done.getCount() > 0 && SystemClock.elapsedRealtime() + 600L < deadline) {
                                // Android 14–17 MdnsServiceCache returned a dead pre-reconnect port while
                                // its wire multicast refresh updates the cache in ~750–1000ms. Re-resolve
                                // using clean `type` (`s.getServiceType()` in onServiceResolved prepends
                                // a leading '.' which Android 17 NsdManager rejects).
                                Log.d("LocalADB", "Ignoring stale mDNS port " + port + ", awaiting refresh");
                                final NsdServiceInfo retryInfo = new NsdServiceInfo();
                                retryInfo.setServiceName(s.getServiceName());
                                retryInfo.setServiceType(type);
                                new Thread(new Runnable() {
                                    @Override public void run() {
                                        try { Thread.sleep(600L); } catch (InterruptedException ignored) { return; }
                                        if (done.getCount() == 0) return;
                                        synchronized (pending) {
                                            if (stopped[0]) return;
                                            pending.add(retryInfo);
                                        }
                                        pump[0].run();
                                    }
                                }, "mdns-reresolve").start();
                            }
                        }
                        synchronized (pending) { resolving[0] = false; }
                        pump[0].run();
                    }
                };
                try {
                    nsd.resolveService(next, perCallListener);
                } catch (Throwable t) {
                    Log.w("LocalADB", "resolveService failed", t);
                    synchronized (pending) { resolving[0] = false; }
                    pump[0].run();
                }
            }
        };

        final NsdManager.DiscoveryListener listener = new NsdManager.DiscoveryListener() {
            @Override public void onStartDiscoveryFailed(String t, int e) { done.countDown(); }
            @Override public void onStopDiscoveryFailed(String t, int e) {}
            @Override public void onDiscoveryStarted(String t) {}
            @Override public void onDiscoveryStopped(String t) {}
            @Override public void onServiceLost(NsdServiceInfo s) {}

            @Override public void onServiceFound(NsdServiceInfo s) {
                synchronized (pending) {
                    if (stopped[0]) return;
                    pending.add(s);
                }
                pump[0].run();
            }
        };

        try {
            nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener);
            done.await(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (Throwable t) {
            Log.w("LocalADB", "mDNS discovery failed", t);
        } finally {
            synchronized (pending) {
                stopped[0] = true;
                pending.clear();
            }
            try { nsd.stopServiceDiscovery(listener); } catch (Throwable ignored) {}
        }
        return hits.isEmpty() ? -1 : hits.get(0);
    }

    private static List<InetAddress> localAddresses() {
        List<InetAddress> out = new ArrayList<>();
        try {
            for (Enumeration<NetworkInterface> e = NetworkInterface.getNetworkInterfaces();
                 e.hasMoreElements(); ) {
                NetworkInterface ni = e.nextElement();
                for (Enumeration<InetAddress> a = ni.getInetAddresses(); a.hasMoreElements(); ) {
                    out.add(a.nextElement());
                }
            }
        } catch (Throwable ignored) {}
        return out;
    }

    private LocalAdbDiscovery() {}
}
