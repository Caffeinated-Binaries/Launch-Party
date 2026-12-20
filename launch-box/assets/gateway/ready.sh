#!/bin/sh
# Ready when dnsmasq (UDP/TCP 53) and squid (TCP 3128-3130) are listening.
# /proc/net/tcp state 0A = LISTEN; /proc/net/udp state 07 = CLOSE (bound socket).
set -eu

awk '
    FNR == 1 { next }
    FILENAME ~ /udp/ {
        split($2, a, ":")
        if ($4 == "07" && a[2] == "0035") seen["udp53"] = 1
        next
    }
    {
        split($2, a, ":")
        if ($4 == "0A") {
            if (a[2] == "0035") seen["tcp53"] = 1
            else if (a[2] == "0C38") seen["3128"] = 1
            else if (a[2] == "0C39") seen["3129"] = 1
            else if (a[2] == "0C3A") seen["3130"] = 1
        }
    }
    END {
        req[1] = "udp53"; req[2] = "tcp53"; req[3] = "3128"; req[4] = "3129"; req[5] = "3130"
        for (i = 1; i <= 5; i++) {
            if (!(req[i] in seen)) {
                print "not listening on " req[i] > "/dev/stderr"
                exit 1
            }
        }
    }
' /proc/net/tcp /proc/net/tcp6 /proc/net/udp /proc/net/udp6
