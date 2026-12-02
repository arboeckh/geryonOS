package io.github.arboeckh.geryon.enforce.dns

/** Addresses used by the DNS VPN. Change the upstream here. */
object DnsConfig {
    /**
     * Where allowed queries go. Cloudflare for Families (malware + adult filtering), so
     * those are covered without shipping huge lists. Tried in order until one answers.
     * Plain Cloudflare would be 1.1.1.1 / 1.0.0.1 / 2606:4700:4700::1111 / ::1001.
     */
    val UPSTREAM = listOf(
        "1.1.1.3",
        "1.0.0.3",
        "2606:4700:4700::1113",
        "2606:4700:4700::1003",
    )

    const val UPSTREAM_PORT = 53
    const val UPSTREAM_TIMEOUT_MS = 2_000

    /**
     * The tunnel's own addresses and the fake DNS servers announced to the system. Only these
     * and [PUBLIC_RESOLVERS] are routed into the tunnel, so all other traffic bypasses it.
     */
    const val TUN_ADDRESS_V4 = "10.111.222.1"
    const val DNS_V4 = "10.111.222.2"
    const val TUN_ADDRESS_V6 = "fd00:6765:7279:6f6e::1"
    const val DNS_V6 = "fd00:6765:7279:6f6e::2"

    const val MTU = 1500

    /**
     * Well-known public DNS servers, routed into the tunnel too. An app (or a browser's
     * "secure DNS" set to e.g. https://8.8.8.8/dns-query) that talks to one of them directly
     * would otherwise go around the filter: plain DNS to them (UDP 53) is answered through
     * the filter as if it had been sent to geryon, and anything else to them (DNS over
     * HTTPS, TLS or QUIC) is dropped. Filtered family resolvers, including [UPSTREAM], are
     * left out: they aren't a way around anything.
     */
    val PUBLIC_RESOLVERS = listOf(
        // Cloudflare (unfiltered, and malware-only)
        "1.1.1.1", "1.0.0.1", "1.1.1.2", "1.0.0.2",
        "2606:4700:4700::1111", "2606:4700:4700::1001", "2606:4700:4700::1112", "2606:4700:4700::1002",
        // Google
        "8.8.8.8", "8.8.4.4", "2001:4860:4860::8888", "2001:4860:4860::8844",
        // Quad9
        "9.9.9.9", "149.112.112.112", "9.9.9.10", "149.112.112.10", "9.9.9.11", "149.112.112.11",
        "2620:fe::fe", "2620:fe::9", "2620:fe::10", "2620:fe::fe:10", "2620:fe::11", "2620:fe::fe:11",
        // OpenDNS
        "208.67.222.222", "208.67.220.220", "2620:119:35::35", "2620:119:53::53",
        // AdGuard (ad-blocking and unfiltered)
        "94.140.14.14", "94.140.15.15", "94.140.14.140", "94.140.14.141",
        "2a10:50c0::ad1:ff", "2a10:50c0::ad2:ff", "2a10:50c0::1:ff", "2a10:50c0::2:ff",
        // NextDNS, Control D
        "45.90.28.0", "45.90.30.0", "2a07:a8c0::", "2a07:a8c1::",
        "76.76.2.0", "76.76.10.0", "2606:1a40::", "2606:1a40:1::",
        // Mullvad, DNS.SB, dns0.eu
        "194.242.2.2", "194.242.2.3", "194.242.2.4", "2a07:e340::2", "2a07:e340::3", "2a07:e340::4",
        "185.222.222.222", "45.11.45.11", "2a09::", "2a11::",
        "193.110.81.0", "185.253.5.0", "2a0f:fc80::", "2a0f:fc81::",
        // CleanBrowsing security filter (malware only)
        "185.228.168.9", "185.228.169.9", "2a0d:2a00:1::2", "2a0d:2a00:2::2",
        // Level 3, Comodo, Yandex, AliDNS, DNSPod, 114DNS
        "4.2.2.1", "4.2.2.2", "8.26.56.26", "8.20.247.20", "77.88.8.8", "77.88.8.1",
        "223.5.5.5", "223.6.6.6", "119.29.29.29", "114.114.114.114",
    )
}
