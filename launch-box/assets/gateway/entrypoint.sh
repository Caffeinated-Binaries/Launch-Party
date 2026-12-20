#!/usr/bin/env bash
# Generic per-session network gateway. Config from the launcher, space-separated:
#   GW_HTTP   web hosts: "x" = x only, "*.x" = subdomains of x (not x)
#   GW_OTHER  non-web exceptions: "host:port/proto" (proto tcp or udp)
#
# Traffic from the internal network (sandbox container):
#   tcp 80/443 to an IP answered for a GW_HTTP host -> squid (Host / SNI check)
#   host:port of GW_OTHER, IP answered by dnsmasq    -> forwarded (NAT), public IPs only
#   anything else (other IPs, udp 443, DNS elsewhere) -> dropped
# GW_CONF_ONLY=1 writes the config files and exits (for tests).
set -efuo pipefail

GW_HTTP=${GW_HTTP:-}
GW_OTHER=${GW_OTHER:-}
OUT=${GW_OUT:-}  # prefix of the generated files, empty in the container

# Hosts are validated by the launcher: [a-z0-9.-] and an optional "*." prefix.
escape() { printf '%s' "$1" | sed 's/\./\\./g'; }

# squid: one regex per web host.
for h in $GW_HTTP; do
    case $h in
        \*.*) printf '\\.%s$\n' "$(escape "${h#\*.}")" ;;
        *)    printf '^%s$\n' "$(escape "$h")" ;;
    esac
done > "$OUT/etc/squid/allow.regex"

# dnsmasq: resolve each allowed domain with the host's DNS servers and feed
# answers into nftables sets. No default server (no-resolv): unlisted names
# are refused. Note: dnsmasq matches subdomains too; squid enforces exact rules
# for web traffic.
NS=$(awk '/^nameserver/ { printf "%s ", $2 }' "${GW_RESOLV:-/etc/resolv.conf}")
[[ -n "$NS" ]] || { echo "gateway: no nameserver in /etc/resolv.conf" >&2; exit 1; }
mkdir -p "$OUT/etc/dnsmasq.d"
{
    for h in $GW_HTTP; do echo "${h#\*.} http"; done
    for e in $GW_OTHER; do
        host=${e%%:*}
        rest=${e#*:}
        echo "${host#\*.} o_${rest#*/}_${rest%/*}"
    done
} | awk -v ns="$NS" '
    !seen[$1 " " $2]++ { sets[$1] = sets[$1] (sets[$1] ? "," : "") "4#inet#gw#" $2 }
    END {
        n = split(ns, servers, " ")
        for (d in sets) {
            for (i = 1; i <= n; i++) print "server=/" d "/" servers[i]
            print "nftset=/" d "/" sets[d]
        }
    }
' > "$OUT/etc/dnsmasq.d/allow.conf"

# nftables: one set per unique (proto, port) in GW_OTHER.
ports=$(for e in $GW_OTHER; do r=${e#*:}; echo "${r#*/} ${r%/*}"; done | sort -u)

if [[ "${GW_CONF_ONLY:-}" == "1" ]]; then
    EXT=eth0
else
    # The external interface carries the default route (podman bridge network).
    EXT=$(ip route | awk '/^default/ { print $5; exit }')
    [[ -n "$EXT" ]] || { echo "gateway: no default route" >&2; exit 1; }
fi

{
    echo 'flush ruleset'
    echo 'table inet gw {'
    echo '    set private_v4 {'
    echo '        type ipv4_addr;'
    echo '        flags interval;'
    echo '        elements = { 0.0.0.0/8, 10.0.0.0/8, 100.64.0.0/10, 127.0.0.0/8, 169.254.0.0/16, 172.16.0.0/12, 192.168.0.0/16, 224.0.0.0/4, 240.0.0.0/4 }'
    echo '    }'
    echo '    set http { type ipv4_addr; }'
    while read -r proto port; do
        if [[ -n "$proto" ]]; then
            echo "    set o_${proto}_${port} { type ipv4_addr; }"
        fi
    done <<< "$ports"
    cat <<EOF
    chain prerouting {
        type nat hook prerouting priority dstnat; policy accept;
        iifname != "$EXT" ip daddr @private_v4 return
        iifname != "$EXT" ip daddr @http tcp dport 80 redirect to :3129
        iifname != "$EXT" ip daddr @http tcp dport 443 redirect to :3130
    }
    chain postrouting {
        type nat hook postrouting priority srcnat; policy accept;
        oifname "$EXT" masquerade
    }
    chain input {
        type filter hook input priority filter; policy drop;
        ct state established,related accept
        iif lo accept
        iifname != "$EXT" udp dport 53 accept
        iifname != "$EXT" tcp dport { 53, 3128, 3129, 3130 } accept
    }
    chain forward {
        type filter hook forward priority filter; policy drop;
        ct state established,related accept
        iifname != "$EXT" ip daddr @private_v4 drop
EOF
    while read -r proto port; do
        if [[ -n "$proto" ]]; then
            echo "        iifname != \"$EXT\" oifname \"$EXT\" ip daddr @o_${proto}_${port} $proto dport $port accept"
        fi
    done <<< "$ports"
    echo '    }'
    echo '}'
} > "$OUT/etc/gateway.nft"

if [[ "${GW_CONF_ONLY:-}" == "1" ]]; then
    exit 0
fi

nft -f /etc/gateway.nft

dnsmasq --keep-in-foreground &
DNSMASQ_PID=$!

squid -N -d 1 -f /etc/squid/squid.conf &
SQUID_PID=$!

trap 'kill -TERM "$SQUID_PID" "$DNSMASQ_PID" 2>/dev/null || true; wait; exit 0' TERM INT

# Exit if either daemon dies so the container never runs half-broken.
set +e
wait -n "$DNSMASQ_PID" "$SQUID_PID"
STATUS=$?
kill -TERM "$SQUID_PID" "$DNSMASQ_PID" 2>/dev/null || true
wait
exit "$STATUS"
